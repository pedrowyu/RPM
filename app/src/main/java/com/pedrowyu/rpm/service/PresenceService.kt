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
import com.pedrowyu.rpm.data.TokenStore
import com.pedrowyu.rpm.gateway.DiscordGateway
import com.pedrowyu.rpm.gateway.RpcActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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

        private const val CHANNEL = "presence"
        private const val NOTIF_ID = 1

        fun start(context: Context, a: RpcActivity) {
            val intent = Intent(context, PresenceService::class.java)
                .putExtra("name", a.name)
                .putExtra("type", a.type)
                .putExtra("details", a.details)
                .putExtra("state", a.state)
                .putExtra("start", a.startTimestamp ?: -1L)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PresenceService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var gateway: DiscordGateway? = null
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

        intent?.toActivity()?.let { gw.setPresence(it) }
        return START_REDELIVER_INTENT
    }

    override fun onDestroy() {
        gateway?.close()
        scope.cancel()
        _running.value = false
        _online.value = false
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
            .setColor(0xFF8B5CF6.toInt())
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
        )
    }
}
