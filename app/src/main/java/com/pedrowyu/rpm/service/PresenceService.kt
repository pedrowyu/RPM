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
import com.pedrowyu.rpm.data.ActivityEngine
import com.pedrowyu.rpm.data.AnimeMatch
import com.pedrowyu.rpm.data.AppDetector
import com.pedrowyu.rpm.data.COMO_APPS
import com.pedrowyu.rpm.data.DiscordApi
import com.pedrowyu.rpm.data.FilmesSeries
import com.pedrowyu.rpm.data.DiscordCatalog
import com.pedrowyu.rpm.data.MusicArt
import com.pedrowyu.rpm.data.GameArt
import com.pedrowyu.rpm.data.MediaReader
import com.pedrowyu.rpm.data.Prefs
import com.pedrowyu.rpm.data.RobloxApi
import com.pedrowyu.rpm.data.YouTubeThumb
import com.pedrowyu.rpm.data.TokenStore
import com.pedrowyu.rpm.gateway.DiscordGateway
import com.pedrowyu.rpm.gateway.DiscordLocal
import com.pedrowyu.rpm.gateway.SaidaPresenca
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
        /** Passo a passo da detecção automática, mostrado na tela dela. */
        private val _autoDiag = MutableStateFlow<List<String>>(emptyList())
        val autoDiag: StateFlow<List<String>> = _autoDiag
        private val _autoActivity = MutableStateFlow<RpcActivity?>(null)
        val autoActivity: StateFlow<RpcActivity?> = _autoActivity

        private val _detected = MutableStateFlow<String?>(null)
        val detected: StateFlow<String?> = _detected
        private val _media = MutableStateFlow(false)
        val media: StateFlow<Boolean> = _media
        private val _imageError = MutableStateFlow<String?>(null)
        val imageError: StateFlow<String?> = _imageError
        private val _roblox = MutableStateFlow(false)
        val roblox: StateFlow<Boolean> = _roblox
        /** Passo a passo da capa/thumbnail, mostrado na tela de Vídeos/Músicas. */
        private val _mediaDiag = MutableStateFlow<String?>(null)
        val mediaDiag: StateFlow<String?> = _mediaDiag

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
                .putExtra("end", a.endTimestamp ?: -1L)
                .putExtra("largeImage", a.largeImage)
                .putExtra("largeText", a.largeText)
                .putExtra("smallImage", a.smallImage)
                .putExtra("smallText", a.smallText)
                .putExtra("appId", a.applicationId)
                .putExtra("platform", a.platform)
                .putExtra("btnLabels", a.buttons.map { it.first }.toTypedArray())
                .putExtra("btnUrls", a.buttons.map { it.second }.toTypedArray())
            ContextCompat.startForegroundService(context, intent)
        }

        fun startAuto(context: Context) {
            val intent = Intent(context, PresenceService::class.java).putExtra("auto", true)
            ContextCompat.startForegroundService(context, intent)
        }

        /** Espelha o jogo do Roblox em que a conta vinculada está. */
        fun startRoblox(context: Context) {
            val intent = Intent(context, PresenceService::class.java).putExtra("roblox", true)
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
            paradoPeloUsuario = true
            context.stopService(Intent(context, PresenceService::class.java))
        }

        /** Parado pelo botão "Parar" (aí não volta sozinho). */
        @Volatile private var paradoPeloUsuario = false
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var gateway: SaidaPresenca? = null
    private var autoJob: Job? = null
    private var fatal = false
    private var ultimoIntent: Intent? = null

    // Mantém o processador acordado para a conexão com o Discord não cair com a tela apagada.
    private val wakeLock by lazy {
        (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager)
            .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "RPM:presenca")
            .apply { setReferenceCounted(false) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        paradoPeloUsuario = false
        if (!startInForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }

        val token = TokenStore(this).get()
        if (token == null) {
            fatal = true
            _status.value = "Faça login primeiro"
            stopSelf()
            return START_NOT_STICKY
        }

        _running.value = true
        // Sem intent = o Android reiniciou o serviço; usa o último pedido.
        val intent = intent?.takeIf { it.extras != null } ?: ultimoIntent
        if (intent != null) ultimoIntent = Intent(intent)
        runCatching { if (!wakeLock.isHeld) wakeLock.acquire() }
        val aoStatus: (String, Boolean) -> Unit = { text, online ->
            _status.value = text
            _online.value = online
            updateNotification(text)
        }
        // Sem login: o status vai pelo app do Discord do celular. Com login: pela conexão da conta.
        val gw = gateway ?: (
            if (token == TokenStore.LOCAL) DiscordLocal(
                contexto = this,
                applicationId = Prefs(this).appId.ifBlank { DiscordApi.DEFAULT_APP_ID }.toLongOrNull()
                    ?: DiscordApi.DEFAULT_APP_ID.toLong(),
                scope = scope,
                onStatus = aoStatus,
            ) else DiscordGateway(
                token = token,
                scope = scope,
                onStatus = aoStatus,
                onFatal = { fatal = true; _status.value = it; stopSelf() },
            )
        ).also { gateway = it; it.connect() }

        val isAuto = intent?.getBooleanExtra("auto", false) ?: false
        val isMedia = intent?.getBooleanExtra("media", false) ?: false
        val isRoblox = intent?.getBooleanExtra("roblox", false) ?: false
        _auto.value = isAuto
        _autoActivity.value = null
        _media.value = isMedia
        _roblox.value = isRoblox
        autoJob?.cancel()
        com.pedrowyu.rpm.data.GamePresenceBridge.store.clear()
        when {
            isAuto -> startAutoLoop(gw)
            isRoblox -> startRobloxLoop(gw)
            isMedia -> startMediaLoop(gw, intent?.getBooleanExtra("listening", true) ?: true)
            else -> {
                _detected.value = null
                intent?.toActivity()?.let { gw.setPresence(it) }
            }
        }
        return START_REDELIVER_INTENT
    }

    /** Loop que troca a presença conforme o app aberto. */
    private fun startAutoLoop(gw: SaidaPresenca) {
        val detector = AppDetector(this)
        val prefs = Prefs(this)
        val token = TokenStore(this).get()
        val engine = ActivityEngine(this)
        autoJob = scope.launch {
            var last: List<Any?>? = null
            var lastApp: String? = null
            var lastGame: String? = null
            var appSince = 0L
            var gameSince = 0L
            var detail: ActivityEngine.Detail? = null
            val robloxResult = java.util.concurrent.atomic.AtomicReference<ActivityEngine.Detail?>(null)
            var robloxJob: Job? = null
            var nextRoblox = 0L
            var catalogJob: Job? = null
            var catalogKey: String? = null
            val catalogResult = java.util.concurrent.atomic.AtomicReference<Pair<String, ActivityEngine.Decoration?>?>(null)
            var appId: String? = null
            val icones = java.util.concurrent.ConcurrentHashMap<String, String>()
            val falhasIcone = java.util.concurrent.ConcurrentHashMap<String, Long>()
            // Para o diagnóstico (a pessoa volta para o RPM para ver, então guarda o que veio antes).
            var ultimoApp: AppDetector.Foreground? = null   // último app da lista que apareceu
            var fora = 0L                                    // desde quando a pessoa saiu dele
            var ultimoVisto = "nenhum ainda"
            var ultimoEnvio = "nada ainda"
            val hora = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
            var iconeJob: Job? = null
            val ativa = java.util.concurrent.atomic.AtomicReference<RpcActivity?>(null)
            var renovarEm = 0L
            while (isActive) {
                val usageAllowed = AppDetector.hasPermission(this@PresenceService)
                val leitura = runCatching { if (usageAllowed) detector.current() else null }
                val fg = leitura.getOrNull()
                // Lista vazia = qualquer app; com itens, só os escolhidos.
                val allowed = prefs.selectedApps
                // Abrir o Discord (para ver o perfil) ou o próprio RPM não conta como troca de app.
                val transparente = detector.bruto.let { it == packageName || it?.startsWith("com.discord") == true }
                val naLista = fg?.takeIf { !transparente && (allowed.isEmpty() || it.packageName in allowed) }
                val manter = prefs.autoManter
                val agora = System.currentTimeMillis()
                if (naLista != null) {
                    fora = 0L
                    ultimoApp = naLista
                } else if (!transparente && fora == 0L) {
                    fora = agora
                }
                if (!usageAllowed || ultimoApp?.let { allowed.isNotEmpty() && it.packageName !in allowed } == true) {
                    ultimoApp = null
                    fora = 0L
                }
                val app = when {
                    !usageAllowed -> null
                    naLista != null -> naLista
                    ultimoApp == null -> null
                    transparente -> ultimoApp
                    manter < 0 -> ultimoApp                                   // até abrir outro da lista
                    manter > 0 && agora - fora < manter * 60_000L -> ultimoApp // ainda dentro do tempo
                    else -> null
                }
                if (app == null) ultimoApp = null
                val pkg = app?.packageName
                val elapsed = android.os.SystemClock.elapsedRealtime()
                if (!prefs.deepPresence || !prefs.gameBridge || !usageAllowed) {
                    com.pedrowyu.rpm.data.GamePresenceBridge.store.clear()
                }
                val detailed = prefs.deepPresence && pkg != null && pkg !in prefs.basicOnlyApps
                if (pkg != lastApp || !detailed) {
                    robloxJob?.cancel()
                    robloxResult.set(null)
                    nextRoblox = 0L
                    detail = null
                }
                if (pkg != lastApp) {
                    appSince = agora
                    lastApp = pkg
                    lastGame = null
                }
                // Only read the selected foreground app. Opening RPM/Discord keeps
                // the previous card, without inspecting either app's content.
                if (detailed && (naLista != null || transparente)) {
                    if (pkg == "com.roblox.client") {
                        if (elapsed >= nextRoblox && robloxJob?.isActive != true) {
                            nextRoblox = elapsed + 15_000
                            robloxJob = launch {
                                val result = engine.roblox()
                                if (isActive) robloxResult.set(result)
                            }
                        }
                        detail = robloxResult.get()
                    } else {
                        // Refresh the same selected app while the user checks Discord/RPM.
                        // Never inspect the transparent app itself.
                        detail = app?.let { engine.game(it) ?: engine.media(it.packageName) }
                    }
                } else if (!transparente) {
                    // A held app name is safe, but don't keep publishing old media.
                    robloxJob?.cancel()
                    robloxResult.set(null)
                    nextRoblox = 0L
                    detail = null
                }
                if (detail?.source == "Game Bridge" &&
                    (app == null || !prefs.gameBridge || app.packageName !in allowed ||
                        com.pedrowyu.rpm.data.GamePresenceBridge.store.get(app.packageName) == null)) detail = null
                // Network enrichment is optional, asynchronous and associated
                // with the precise media identity. Never replace a newer track.
                val hint = detail?.catalog
                val wantCatalog = detailed && prefs.activityCatalogs && hint != null
                val wantedKey = if (wantCatalog) detail?.identity else null
                if (wantedKey != catalogKey) {
                    catalogJob?.cancel()
                    catalogKey = null
                    catalogResult.set(null)
                    if (wantedKey != null && hint != null && naLista != null) {
                        catalogKey = wantedKey
                        catalogJob = launch {
                            val result = try { engine.decorate(hint) } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) { null }
                            if (isActive) catalogResult.set(wantedKey to result)
                        }
                    }
                }
                val current = detail?.let { d ->
                    catalogResult.get()?.takeIf { wantedKey != null && it.first == wantedKey }?.second?.applyTo(d) ?: d
                }
                val game = current?.takeIf { it.type == 0 }?.identity
                if (game != lastGame) { gameSince = agora; lastGame = game }
                val missingMedia = detailed && pkg != null && current == null && ActivityEngine.isKnownMediaApp(pkg)
                val chave = app?.let { listOf<Any?>(it.packageName, current?.key, missingMedia) }
                val oldStart = ativa.get()?.startTimestamp
                val newStart = current?.start(agora)
                val seeked = naLista != null && oldStart != null && newStart != null &&
                    kotlin.math.abs(oldStart - newStart) > 5_000L
                if (fg != null) {
                    val naLista = allowed.isEmpty() || fg.packageName in allowed
                    ultimoVisto = "${fg.label} (${fg.packageName}) · " + if (naLista) "na lista" else "fora da lista"
                }
                if (chave != last) {
                    ultimoEnvio = (app?.label ?: "status limpo") + " às " + hora.format(java.util.Date())
                }
                _autoDiag.value = listOf(
                    "Último app visto (antes de voltar ao RPM): $ultimoVisto",
                    "Último envio ao Discord: $ultimoEnvio",
                    "Conexão com o Discord: " + if (_online.value) "ok" else "desconectado (${_status.value})",
                    "Permissão de uso: " + if (AppDetector.hasPermission(this@PresenceService)) "ok" else "FALTANDO",
                    "Eventos lidos agora: ${detector.eventosLidos}" + (leitura.exceptionOrNull()?.let { " · erro: ${it.message}" } ?: ""),
                    "Android diz que está aberto: ${detector.bruto ?: "nada ainda"}",
                    "App considerado: " + (fg?.let { "${it.label} (${it.packageName})" } ?: "nenhum (tela inicial, RPM ou sistema)"),
                    "Sua lista: " + if (allowed.isEmpty()) "vazia (vale qualquer app)" else
                        "${allowed.size} app(s) · ${if (fg != null && fg.packageName in allowed) "este está na lista" else "este NÃO está na lista"}",
                    "Mandado ao Discord: " + (current?.name ?: app?.label ?: "nada") +
                        if (naLista == null && app != null) " (mantido depois de sair do app)" else "",
                    "Deep Presence: " + (current?.source ?: when {
                        !prefs.deepPresence -> "desligado"
                        !detailed -> "somente nome do app"
                        pkg == "com.roblox.client" -> engine.robloxDiag
                        missingMedia -> engine.mediaDiag
                        else -> "sem dados detalhados"
                    }),
                    "Acesso à mídia: " + if (MediaReader.hasAccess(this@PresenceService)) "autorizado" else "FALTANDO",
                    "Serviço de mídia: " + if (RpmNotificationListener.connected()) "conectado" else "desconectado",
                )
                if (chave != last || seeked) {
                    last = chave
                    ativa.set(null)
                    renovarEm = android.os.SystemClock.elapsedRealtime() + 180_000L
                    _detected.value = current?.let { it.details ?: it.name } ?: app?.label
                    iconeJob?.cancel()
                    if (app == null || missingMedia) {
                        _autoActivity.value = null
                        gw.setPresence(null)
                    } else {
                        val inicio = if (game != null) gameSince else appSince
                        val assetKey = if (current == null) "app|${app.packageName}" else "detail|${current.artwork.orEmpty()}"
                        fun presenca(img: String?) = RpcActivity(
                            name = (current?.name ?: app.label).take(128),
                            type = current?.type ?: 0,
                            details = current?.details?.take(128),
                            state = current?.state?.take(128),
                            startTimestamp = if (current == null || current.type == 0) inicio else current.start(agora),
                            endTimestamp = current?.end(agora),
                            largeImage = img,
                            largeText = (current?.label ?: app.label).take(128),
                            applicationId = if (img != null || current?.publicLink != null) appId ?: DiscordApi.DEFAULT_APP_ID else null,
                            buttons = current?.publicLink?.let { listOf((if (current.type == 0) "Página do jogo" else "Ver mídia") to it) } ?: emptyList(),
                        )
                        // Send the real activity at once; resolve public artwork independently.
                        // Local Discord accepts public HTTPS artwork directly.
                        val pronto = if (token == TokenStore.LOCAL && current != null) current.artwork else icones[assetKey]
                        val inicial = presenca(pronto)
                        ativa.set(inicial)
                        _autoActivity.value = inicial
                        gw.setPresence(inicial)
                        if (token != null && current == null && !icones.containsKey(assetKey) &&
                            (falhasIcone[assetKey] ?: 0L) <= android.os.SystemClock.elapsedRealtime()) {
                            iconeJob = launch {
                                val ref = try {
                                    if (appId == null) appId = DiscordApi.ensureAppId(token, prefs.appId).also { prefs.appId = it }
                                    // Por link primeiro (funciona para qualquer pessoa): catálogo de jogos do
                                    // Discord e Play Store. A imagem do celular só hospeda para o dono do app.
                                    val link = current?.artwork ?: if (current == null) {
                                        DiscordCatalog.icone(this@PresenceService, listOf(app.label), 1024)
                                            ?: GameArt.playIcon(app.packageName)?.let { "$it=s512" }
                                    } else null
                                    // Never upload private media bitmaps. A generic app can keep its existing icon fallback.
                                    link?.let { runCatching { DiscordApi.externalAsset(token, appId!!, it) }.getOrNull() }
                                        ?: if (current == null) detector.iconPng(app.packageName)?.let { png ->
                                            runCatching { DiscordApi.imageRef(token, appId!!, png) }.getOrNull()
                                        } else null
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    _imageError.value = e.message?.take(120)
                                    null
                                }
                                if (!isActive) return@launch
                                if (ref != null) {
                                    if (icones.size >= 128) icones.clear()
                                    icones[assetKey] = ref
                                    falhasIcone.remove(assetKey)
                                } else {
                                    if (falhasIcone.size >= 128) falhasIcone.clear()
                                    falhasIcone[assetKey] = android.os.SystemClock.elapsedRealtime() + 60_000L
                                }
                                _imageError.value = if (ref == null) "sem ícone para ${app.label}" else null
                                if (ref != null && isActive) {
                                    val completa = presenca(ref)
                                    if (ativa.compareAndSet(inicial, completa)) {
                                        _autoActivity.value = completa
                                        gw.setPresence(completa)
                                    }
                                }
                            }
                        } else if (appId == null && pronto != null) {
                            appId = prefs.appId.ifBlank { DiscordApi.DEFAULT_APP_ID }
                        }
                    }
                } else if (app != null && android.os.SystemClock.elapsedRealtime() >= renovarEm) {
                    // Renova a mesma atividade sem reiniciar o relógio nem estender o prazo de saída.
                    ativa.get()?.let {
                        gw.setPresence(it)
                        ultimoEnvio = app.label + " (renovado) às " + hora.format(java.util.Date())
                    }
                    renovarEm = android.os.SystemClock.elapsedRealtime() + 180_000L
                }
                delay(3_000)
            }
        }
    }

    /**
     * Loop que espelha a música/vídeo tocando: título, artista, capa e a barra
     * de progresso (via timestamps de início e fim).
     */
    private fun startMediaLoop(gw: SaidaPresenca, listening: Boolean) {
        val reader = MediaReader(this)
        val token = TokenStore(this).get()
        val prefs = Prefs(this)
        val kind = if (listening) MediaReader.Kind.MUSIC else MediaReader.Kind.VIDEO

        autoJob = scope.launch {
            var lastKey: String? = null
            var sentStart = 0L
            var artTrack: String? = null
            var artMp: String? = null
            val comoIcone = mutableMapOf<String, String?>()   // nome do app -> ícone pronto
            var appId: String? = null
            var ytId: String? = null
            var anime: AnimeMatch.Resultado? = null
            var filme: FilmesSeries.Resultado? = null
            var capaTentadaEm = 0L
            var capaFalhou = false

            while (isActive) {
                val m = reader.active(kind)
                if (m == null) {
                    if (lastKey != null) {
                        lastKey = null
                        _detected.value = null
                        gw.setPresence(null)
                    }
                    delay(4_000)
                    continue
                }

                // Capa / thumbnail: uma vez por faixa. Primeiro o link que o próprio
                // app fornece; senão a imagem, hospedada pelo CDN do Discord.
                // Trocar o "anime que estou vendo" também refaz a busca da capa.
                val trilha = m.trackKey + "|" + prefs.animeManual + "|" + prefs.serieNome + "|" +
                    prefs.serieEhSerie + prefs.serieTemporada + "x" + prefs.serieEpisodio
                // Se o proxy recusou (ex.: 401), tenta a capa de novo em 1 min
                // sem esperar trocar de episódio; enquanto isso a presença já
                // está no perfil, só sem capa (largeImage = null abaixo).
                val repetirCapa = capaFalhou && artMp == null &&
                    System.currentTimeMillis() - capaTentadaEm > 60_000L
                if (token != null && (trilha != artTrack || repetirCapa)) {
                    artTrack = trilha
                    capaTentadaEm = System.currentTimeMillis()
                    ytId = null
                    anime = null
                    filme = null
                    val passos = mutableListOf<String>()
                    artMp = try {
                        if (appId == null) appId = DiscordApi.ensureAppId(token, prefs.appId).also { prefs.appId = it }
                        var ref: String? = null

                        // Filme/série (Seekee): o nome vem do que a pessoa escreveu em Vídeos.
                        if (!listening && MediaReader.ehFilmeSerie(m.pkg)) {
                            val nome = prefs.serieNome
                            if (nome.isBlank()) passos += "escreva o filme ou a série em Vídeos"
                            else {
                                filme = FilmesSeries.buscar(
                                    nome, prefs.serieEhSerie,
                                    prefs.serieTemporada.takeIf { prefs.serieEhSerie },
                                    prefs.serieEpisodio.takeIf { prefs.serieEhSerie },
                                )
                                val f = filme
                                if (f == null) passos += "\"$nome\" não achado"
                                else {
                                    passos += f.diag
                                    f.capa?.let { c ->
                                        ref = runCatching { DiscordApi.externalAsset(token, appId!!, GameArt.preencher(c)) }
                                            .recoverCatching { DiscordApi.externalAsset(token, appId!!, c) }
                                            .onFailure { passos += "proxy da capa: ${it.message?.take(60)}" }
                                            .getOrNull()
                                    }
                                }
                            }
                        }

                        // Anime (Tomato, Crunchyroll…): capa e nome oficiais pelo AniList.
                        if (!listening && MediaReader.ehAnime(m.pkg)) {
                            anime = AnimeMatch.achar(m.title, listOfNotNull(m.artist, m.album) + m.textos, prefs.animeManual)
                            val a = anime
                            if (a == null) passos += "anime não achado (escreva o nome em Vídeos)"
                            else {
                                passos += a.diag
                                a.anime.capa?.let { c ->
                                    // Capa direto da fonte (o Discord corta no quadrado); se falhar,
                                    // tenta pelo redimensionador.
                                    ref = runCatching { DiscordApi.externalAsset(token, appId!!, c) }
                                        .recoverCatching { DiscordApi.externalAsset(token, appId!!, GameArt.preencher(c)) }
                                        .onFailure { passos += "proxy da capa: ${it.message?.take(60)}" }
                                        .getOrNull()
                                    if (ref != null) passos += "capa: ${c.substringAfter("://").substringBefore("/")}"
                                }
                            }
                        }

                        // YouTube: acha o vídeo e usa a thumbnail pública, quadrada.
                        if (ref == null && !listening && YouTubeThumb.ehYouTube(m.pkg)) {
                            val r = YouTubeThumb.achar(m.title, m.artist, m.mediaId, prefs.youtubeApiKey, m.mediaUri)
                            passos += r.diag
                            r.id?.let { id ->
                                ytId = id
                                val thumb = YouTubeThumb.thumbQuadrada(id)
                                ref = runCatching { DiscordApi.externalAsset(token, appId!!, thumb) }
                                    .onFailure { passos += "proxy da thumb: ${it.message?.take(60)}" }
                                    .getOrNull()
                            }
                        }
                        // Link de capa que o próprio app fornece.
                        if (ref == null && m.artUrl != null) {
                            ref = runCatching { DiscordApi.externalAsset(token, appId!!, GameArt.quadrado(m.artUrl)) }
                                .onFailure { passos += "proxy da capa: ${it.message?.take(60)}" }
                                .getOrNull()
                            if (ref != null) passos += "capa pelo link do app"
                        }
                        // Música sem link de capa: busca a capa do álbum no iTunes/Deezer.
                        if (ref == null && listening) {
                            MusicArt.capa(m.title, m.artist)?.let { url ->
                                ref = runCatching { DiscordApi.externalAsset(token, appId!!, url) }.getOrNull()
                                if (ref != null) passos += "capa pelo iTunes/Deezer"
                            }
                        }
                        // Imagem pronta (só hospeda para o dono do aplicativo).
                        if (ref == null && m.art != null) {
                            ref = runCatching { DiscordApi.imageRef(token, appId!!, with(MediaReader) { m.art.toPng() }) }
                                .onFailure { passos += "imagem: ${it.message?.take(60)}" }
                                .getOrNull()
                            if (ref != null) passos += "capa pela imagem do app"
                        }
                        if (ref == null && m.artUrl == null && m.art == null && ytId == null && anime == null) passos += "o app não mandou capa"
                        ref
                    } catch (e: Exception) {
                        passos += e.message?.take(80) ?: "erro"
                        null
                    }
                    capaFalhou = artMp == null && passos.any { it.contains("proxy") }
                    if (artMp != null) {
                        passos += if (token == TokenStore.LOCAL) "capa por link direto (sem login)"
                                  else "ok: ${artMp!!.take(40)}"
                    } else if (capaFalhou) {
                        passos += "presença enviada sem capa; nova tentativa em 1 min"
                    }
                    _mediaDiag.value = passos.joinToString(" · ")
                    _imageError.value = if (artMp == null) passos.lastOrNull() else null
                }

                // Reenvia quando muda a faixa, o play/pause, a opção de nome, a capa
                // ou quando a pessoa pula para outro ponto (barra fora de sincronia).
                // Opção de nome (App/Artista/Música) separada do ícone oficial: antes as duas
                // viravam um número só e o modo Artista caía sempre em "App".
                val nameMode = if (listening) prefs.musicNameMode else -1
                val oficial = prefs.officialAppIcon
                // "Aparecer como" (ex.: Spotify): troca o nome do app e põe o ícone dele embaixo da capa.
                val como = if (listening) COMO_APPS[prefs.musicComo] else null
                if (como != null && token != null && !comoIcone.containsKey(como.first)) {
                    comoIcone[como.first] = runCatching {
                        if (appId == null) appId = DiscordApi.ensureAppId(token, prefs.appId).also { prefs.appId = it }
                        val link = GameArt.playIcon(como.second)?.let { "$it=s256" } ?: return@runCatching null
                        DiscordApi.externalAsset(token, appId!!, link)
                    }.getOrNull()
                }
                val iconeComo = como?.let { comoIcone[it.first] }
                val rotulo = como?.first ?: m.appLabel
                val now = System.currentTimeMillis()
                val pulou = m.playing && lastKey != null && kotlin.math.abs((now - sentStart) - m.positionMs) > 4_000
                val key = "${m.trackKey}|${m.playing}|$nameMode|$oficial|$artMp|${anime?.nomeExibido}|${como?.first}|$iconeComo|${filme?.titulo}|${filme?.detalhe}"
                if (key != lastKey || pulou) {
                    lastKey = key
                    _detected.value = m.title
                    val start = now - m.positionMs
                    sentStart = start
                    val end = if (m.playing && m.durationMs > 0) start + m.durationMs else null

                    // Sem o ícone oficial, o nome leva um caractere invisível para o Discord
                    // não trocar pela versão oficial do app (que ignora a nossa capa).
                    val app = if (oficial && como == null) rotulo else rotulo + "\u200B"
                    val a = anime
                    val f = filme
                    val (nome, detalhes, estado) = if (f != null) {
                        // "Assistindo Breaking Bad" · T1:E3 · nome do episódio · Seekee
                        Triple(f.titulo, f.detalhe ?: m.appLabel, m.appLabel)
                    } else if (a != null) {
                        // "Assistindo Black Clover" · nome do episódio · Tomato
                        Triple(a.nomeExibido, m.title, m.appLabel)
                    } else if (!listening && MediaReader.ehAnime(m.pkg)) {
                        // Anime ainda não identificado: episódio e, embaixo, o nome do app.
                        Triple(app, m.title, m.appLabel)
                    } else if (!listening) {
                        Triple(app, m.title, m.artist)
                    } else when (nameMode) {
                        1 -> Triple(m.artist ?: app, m.title, "no $app")
                        2 -> Triple(m.title, m.artist ?: app, "no $app")
                        else -> Triple(app, m.title, m.artist)
                    }

                    gw.setPresence(
                        RpcActivity(
                            name = nome,
                            type = if (listening) 2 else 3,
                            details = detalhes,
                            state = if (m.playing) estado else "Pausado",
                            startTimestamp = if (m.playing) start else null,
                            endTimestamp = end,
                            largeImage = artMp,
                            largeText = filme?.titulo ?: a?.nomeExibido ?: m.album ?: rotulo,
                            smallImage = iconeComo,
                            smallText = iconeComo?.let { rotulo },
                            applicationId = if (artMp != null || ytId != null || a?.anime?.url != null || iconeComo != null || f?.link != null) appId else null,
                            buttons = ytId?.let { listOf("Assistir no YouTube" to YouTubeThumb.watch(it)) }
                                ?: a?.anime?.url?.let { listOf("Ver no AniList" to it) }
                                ?: f?.link?.let { listOf((if (prefs.serieEhSerie) "Ver a série" else "Ver o filme") to it) }
                                ?: emptyList(),
                        )
                    )
                }
                delay(4_000)
            }
        }
    }

    /**
     * Roblox: com detalhe ligado mostra o jogo (capa, criador, botões de entrar e
     * ver a página e o ícone do Roblox embaixo); desligado mostra só "Roblox".
     */
    private fun startRobloxLoop(gw: SaidaPresenca) {
        val prefs = Prefs(this)
        val token = TokenStore(this).get()
        val cookie = RobloxApi.store(this).get()
        val detector = AppDetector(this)

        autoJob = scope.launch {
            if (cookie == null) {
                _detected.value = "Conecte sua conta Roblox"
                return@launch
            }
            val usuario = try {
                RobloxApi.eu(cookie)
            } catch (e: Exception) {
                _detected.value = e.message
                return@launch
            }

            var appId: String? = null
            var iconeRoblox: String? = null
            val capas = mutableMapOf<Long, String?>()
            var lastKey: String? = null
            var desde = 0L

            suspend fun garantirAppId(): String? {
                if (token == null) return null
                if (appId == null) appId = runCatching {
                    DiscordApi.ensureAppId(token, prefs.appId).also { prefs.appId = it }
                }.getOrNull()
                return appId
            }

            while (isActive) {
                val pres = runCatching { RobloxApi.presenca(cookie, usuario.id) }
                    .onFailure { _detected.value = it.message }
                    .getOrNull()

                if (pres == null || !pres.emJogo) {
                    if (pres != null) _detected.value = "Fora de um jogo"
                    if (lastKey != null) { lastKey = null; gw.setPresence(null) }
                    delay(15_000)
                    continue
                }

                val detalhe = prefs.robloxDetail
                val universo = pres.universeId ?: pres.placeId?.let { RobloxApi.universoDoLugar(it) }
                val jogo = if (detalhe && universo != null) RobloxApi.jogo(universo, cookie, pres.local) else null

                val key = "$detalhe|${pres.placeId}|${pres.serverId}|${jogo?.nome}"
                if (key != lastKey) {
                    if (lastKey == null || !lastKey!!.startsWith("$detalhe|${pres.placeId}|")) {
                        desde = System.currentTimeMillis()
                    }
                    lastKey = key

                    val id = garantirAppId()
                    // Ícone do app Roblox instalado (sem desenhar logo de marca).
                    if (iconeRoblox == null && token != null && id != null) {
                        iconeRoblox = runCatching {
                            detector.iconPng("com.roblox.client")?.let { DiscordApi.imageRef(token, id, it) }
                        }.getOrNull()
                    }
                    // Capa do jogo, uma vez por jogo.
                    val capa = if (jogo?.icone != null && universo != null && token != null && id != null) {
                        capas.getOrPut(universo) {
                            runCatching { DiscordApi.externalAsset(token, id, GameArt.quadrado(jogo.icone)) }.getOrNull()
                        }
                    } else null

                    val activity = if (jogo != null && pres.placeId != null) {
                        _detected.value = jogo.nome
                        RpcActivity(
                            name = jogo.nome,
                            type = 0,
                            details = jogo.criador?.let { "por $it" },
                            state = "No Roblox",
                            startTimestamp = desde,
                            largeImage = capa ?: iconeRoblox,
                            largeText = jogo.nome,
                            smallImage = if (capa != null) iconeRoblox else null,
                            smallText = "Roblox",
                            applicationId = if (capa != null || iconeRoblox != null) id else null,
                            buttons = listOf(
                                "Entrar no jogo" to RobloxApi.linkEntrar(pres.placeId, pres.serverId),
                                "Página do jogo" to RobloxApi.linkPagina(pres.placeId),
                            ),
                        )
                    } else {
                        _detected.value = "Roblox"
                        RpcActivity(
                            name = "Roblox",
                            type = 0,
                            startTimestamp = desde,
                            largeImage = iconeRoblox,
                            largeText = "Roblox",
                            applicationId = if (iconeRoblox != null) id else null,
                        )
                    }
                    gw.setPresence(activity)
                }
                delay(15_000)
            }
        }
    }

    /**
     * O app foi tirado da tela de recentes. Em alguns celulares (Xiaomi, Samsung…) isso
     * mata o serviço junto; agenda para ele voltar sozinho com o mesmo status.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val pedido = ultimoIntent
        if (pedido != null && !paradoPeloUsuario) runCatching {
            val pi = PendingIntent.getForegroundService(
                this, 7, pedido, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            (getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager)
                .setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, android.os.SystemClock.elapsedRealtime() + 1_500, pi)
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        com.pedrowyu.rpm.data.GamePresenceBridge.store.clear()
        runCatching { if (wakeLock.isHeld) wakeLock.release() }
        autoJob?.cancel()
        gateway?.close()
        scope.cancel()
        _running.value = false
        _online.value = false
        _auto.value = false
        _autoActivity.value = null
        _media.value = false
        _detected.value = null
        _imageError.value = null
        _roblox.value = false
        _mediaDiag.value = null
        if (!fatal) _status.value = "Desligado"
        super.onDestroy()
    }

    /** false se o Android não deixar (ex.: ligado de fundo); aí o serviço para sem travar o app. */
    private fun startInForeground(): Boolean = runCatching {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(_status.value), type)
    }.isSuccess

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
            endTimestamp = getLongExtra("end", -1L).takeIf { it > 0 },
            largeImage = getStringExtra("largeImage"),
            largeText = getStringExtra("largeText"),
            smallImage = getStringExtra("smallImage"),
            smallText = getStringExtra("smallText"),
            applicationId = getStringExtra("appId"),
            platform = getStringExtra("platform"),
            buttons = run {
                val l = getStringArrayExtra("btnLabels") ?: emptyArray()
                val u = getStringArrayExtra("btnUrls") ?: emptyArray()
                l.zip(u).toList()
            },
        )
    }
}
