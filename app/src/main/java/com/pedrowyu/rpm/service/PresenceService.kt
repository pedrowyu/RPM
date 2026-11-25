package com.pedrowyu.rpm.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.pedrowyu.rpm.MainActivity
import com.pedrowyu.rpm.R
import com.pedrowyu.rpm.data.AppDetector
import com.pedrowyu.rpm.data.DiscordApi
import com.pedrowyu.rpm.data.MediaReader
import com.pedrowyu.rpm.data.Prefs
import com.pedrowyu.rpm.data.TokenStore
import com.pedrowyu.rpm.gateway.DiscordGateway
import com.pedrowyu.rpm.gateway.RpcActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Serviço em primeiro plano que mantém a conexão com o gateway viva. */
class PresenceService : Service() {

    companion object {
        private val _status = MutableStateFlow("Desligado")
        val status: StateFlow<String> = _status
        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running
        private val _online = MutableStateFlow(false)
        val online: StateFlow<Boolean> = _online
        private val _auto = MutableStateFlow(false)
        val auto: StateFlow<Boolean> = _auto
        private val _detected = MutableStateFlow<String?>(null)
        val detected: StateFlow<String?> = _detected
        private val _media = MutableStateFlow(false)
        val media: StateFlow<Boolean> = _media
        private val _imageError = MutableStateFlow<String?>(null)
        val imageError: StateFlow<String?> = _imageError

        private const val CHANNEL = "presence"
        private const val NOTIF_ID = 1

        fun start(context: Context, a: RpcActivity) {
            val intent = Intent(context, PresenceService::class.java)
                .putExtra("auto", false)
                .putExtra("name", a.name)
                .putExtra("type", a.type)
                .putExtra("details", a.details)
                .putExtra("state", a.state)
                .putExtra("start", a.startTimestamp ?: -1L)
                .putExtra("largeImage", a.largeImage)
                .putExtra("largeText", a.largeText)
                .putExtra("smallImage", a.smallImage)
                .putExtra("smallText", a.smallText)
                .putExtra("appId", a.applicationId)
                .putExtra("platform", a.platform)
            ContextCompat.startForegroundService(context, intent)
        }

        fun startAuto(context: Context) {
            val intent = Intent(context, PresenceService::class.java).putExtra("auto", true)
            ContextCompat.startForegroundService(context, intent)
        }

        /** listening = true mostra como "Ouvindo" (música); false mostra como "Assistindo". */
        fun startMedia(context: Context, listening: Boolean) {
            val intent = Intent(context, PresenceService::class.java)
                .putExtra("media", true)
                .putExtra("listening", listening)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PresenceService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var gateway: DiscordGateway? = null
    private var autoJob: Job? = null
    private var fatal = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground()

        val token = TokenStore(this).get()
        if (token == null) {
            fatal = true
            _status.value = "Faça login primeiro"
            stopSelf()
            return START_NOT_STICKY
        }

        _running.value = true
        val gw = gateway ?: DiscordGateway(
            token = token,
            scope = scope,
            onStatus = { text, online ->
                _status.value = text
                _online.value = online
                updateNotification(text)
            },
            onFatal = { fatal = true; _status.value = it; stopSelf() },
        ).also { gateway = it; it.connect() }

        val isAuto = intent?.getBooleanExtra("auto", false) ?: false
        val isMedia = intent?.getBooleanExtra("media", false) ?: false
        _auto.value = isAuto
        _media.value = isMedia
        autoJob?.cancel()
        when {
            isAuto -> startAutoLoop(gw)
            isMedia -> startMediaLoop(gw, intent?.getBooleanExtra("listening", true) ?: true)
            else -> {
                _detected.value = null
                intent?.toActivity()?.let { gw.setPresence(it) }
            }
        }
        return START_REDELIVER_INTENT
    }

    /** Loop que troca a presença conforme o app aberto. */
    private fun startAutoLoop(gw: DiscordGateway) {
        val detector = AppDetector(this)
        val prefs = Prefs(this)
        val token = TokenStore(this).get()
        autoJob = scope.launch {
            var last: String? = null
            var appId: String? = null
            var iconAsset: String? = null
            while (isActive) {
                val fg = runCatching { detector.current() }.getOrNull()
                // Lista vazia = qualquer app; com itens, só os escolhidos.
                val allowed = prefs.selectedApps
                val label = fg?.takeIf { allowed.isEmpty() || it.packageName in allowed }?.label
                if (label != last) {
                    last = label
                    _detected.value = label
                    if (label != null && fg != null) {
                        // Usa o ícone do próprio app como imagem da presença.
                        val anterior = iconAsset
                        iconAsset = if (token != null) try {
                            if (appId == null) appId = DiscordApi.ensureAppId(token, prefs.appId).also { prefs.appId = it }
                            val png = detector.iconPng(fg.packageName)
                            if (png == null) null else DiscordApi.imageRef(token, appId!!, png)
                                .also { _imageError.value = null }
                        } catch (e: Exception) {
                            _imageError.value = e.message?.take(120)
                            null
                        } else null
                        if (anterior != null && anterior.all { it.isDigit() }) {
                            appId?.let { DiscordApi.deleteAppAsset(token!!, it, anterior) }
                        }

                        gw.setPresence(
                            RpcActivity(
                                name = label,
                                type = 0,
                                startTimestamp = System.currentTimeMillis(),
                                largeImage = iconAsset,
                                largeText = label,
                                applicationId = if (iconAsset != null) appId else null,
                            )
                        )
                    } else {
                        gw.setPresence(null)
                    }
                }
                delay(5_000)
            }
        }
    }

    /**
     * Loop que espelha a música/vídeo tocando: título, artista, capa e a barra
     * de progresso (via timestamps de início e fim).
     */
    private fun startMediaLoop(gw: DiscordGateway, listening: Boolean) {
        val reader = MediaReader(this)
        val token = TokenStore(this).get()
        val prefs = Prefs(this)

        autoJob = scope.launch {
            var lastKey: String? = null
            var artTrack: String? = null
            var artMp: String? = null
            var appId: String? = null

            while (isActive) {
                val m = reader.active()
                if (m == null) {
                    if (lastKey != null) {
                        lastKey = null
                        _detected.value = null
                        gw.setPresence(null)
                    }
                    delay(5_000)
                    continue
                }

                // Envia a capa uma vez por faixa, não a cada checagem.
                // Capa do álbum / thumbnail do vídeo: vira asset do aplicativo.
                if (token != null && m.art != null && m.trackKey != artTrack) {
                    artTrack = m.trackKey
                    val anterior = artMp
                    artMp = try {
                        if (appId == null) appId = DiscordApi.ensureAppId(token, prefs.appId).also { prefs.appId = it }
                        DiscordApi.imageRef(token, appId!!, with(MediaReader) { m.art.toPng() })
                            .also { _imageError.value = null }
                    } catch (e: Exception) {
                        _imageError.value = e.message?.take(120)
                        null
                    }
                    if (anterior != null && artMp != null && anterior.all { it.isDigit() }) {
                        appId?.let { DiscordApi.deleteAppAsset(token, it, anterior) }
                    }
                }

                val key = "${m.trackKey}|${m.playing}"
                if (key != lastKey) {
                    lastKey = key
                    _detected.value = m.title
                    val start = System.currentTimeMillis() - m.positionMs
                    val end = if (m.playing && m.durationMs > 0) start + m.durationMs else null
                    gw.setPresence(
                        RpcActivity(
                            name = m.appLabel,
                            type = if (listening) 2 else 3,
                            details = m.title,
                            state = m.artist ?: if (m.playing) null else "Pausado",
                            startTimestamp = if (m.playing) start else null,
                            endTimestamp = end,
                            largeImage = artMp,
                            largeText = m.album ?: m.appLabel,
                            applicationId = if (artMp != null) appId else null,
                        )
                    )
                }
                delay(5_000)
            }
        }
    }

    override fun onDestroy() {
        autoJob?.cancel()
        gateway?.close()
        scope.cancel()
        _running.value = false
        _online.value = false
        _auto.value = false
        _media.value = false
        _detected.value = null
        _imageError.value = null
        if (!fatal) _status.value = "Desligado"
        super.onDestroy()
    }

    private fun startInForeground() {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(_status.value), type)
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "RPM", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_rpm)
            .setContentTitle("RPM ativo")
            .setColor(0xFFECC241.toInt())
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }

    private fun Intent.toActivity(): RpcActivity? {
        val name = getStringExtra("name") ?: return null
        return RpcActivity(
            name = name,
            type = getIntExtra("type", 0),
            details = getStringExtra("details"),
            state = getStringExtra("state"),
            startTimestamp = getLongExtra("start", -1L).takeIf { it > 0 },
            largeImage = getStringExtra("largeImage"),
            largeText = getStringExtra("largeText"),
            smallImage = getStringExtra("smallImage"),
            smallText = getStringExtra("smallText"),
            applicationId = getStringExtra("appId"),
            platform = getStringExtra("platform"),
        )
    }
}
