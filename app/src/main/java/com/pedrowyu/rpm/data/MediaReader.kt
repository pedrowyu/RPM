package com.pedrowyu.rpm.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.provider.Settings
import com.pedrowyu.rpm.service.RpmNotificationListener
import java.io.ByteArrayOutputStream

/**
 * Lê o que está tocando agora em qualquer app (Spotify, YouTube, YT Music, Netflix…)
 * usando as sessões de mídia do Android.
 */
class MediaReader(private val context: Context) {

    /** Que tipo de app a tela quer: Músicas, Vídeos ou qualquer um. */
    enum class Kind { ANY, MUSIC, VIDEO }

    data class Playing(
        val pkg: String,
        val appLabel: String,
        val title: String,
        val artist: String?,
        val album: String?,
        val durationMs: Long,
        val positionMs: Long,
        val playing: Boolean,
        val art: Bitmap?,
        /** Link https da capa, quando o app fornece um (mais rápido e confiável que o bitmap). */
        val artUrl: String?,
        /** Identificador que o app dá à mídia; no YouTube costuma ser o ID do vídeo. */
        val mediaId: String?,
        /** Endereço da mídia, quando o app informa (pode trazer o link do vídeo). */
        val mediaUri: String?,
        /** Todos os outros textos que o app mandou (campos da sessão, fila, notificação). */
        val textos: List<String> = emptyList(),
        val playbackSpeed: Float = 1f,
        val source: String = "MediaSession",
    ) {
        /** Identifica a faixa (sem o tempo), para saber quando mudou de verdade. */
        val trackKey: String get() = "$pkg|$title|$artist"
    }

    private val pm = context.packageManager

    /** Última explicação de por que não há mídia, para mostrar na tela. */
    var diag: String = "ainda não verificado"
        private set

    /**
     * Auto mode: use only sessions belonging to the selected app and, when
     * needed, the matching media notification. No arbitrary notification text.
     */
    fun foregroundMedia(pkg: String): Playing? {
        if (!hasAccess(context)) {
            diag = "acesso às notificações de mídia não autorizado"
            return null
        }
        return try {
            val cards = RpmNotificationListener.mediaCards(pkg)
            val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val component = ComponentName(context, RpmNotificationListener::class.java)
            val active = runCatching { msm.getActiveSessions(component) }.getOrDefault(emptyList())
            val fromCards = cards.mapNotNull { card -> runCatching { MediaController(context, card.token) }.getOrNull() }
            val sessions = (active + fromCards).filter { it.packageName == pkg }.distinctBy { it.sessionToken }
            val candidates = sessions.mapNotNull { c ->
                val state = c.playbackState ?: return@mapNotNull null
                if (state.state !in listOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_PAUSED, PlaybackState.STATE_BUFFERING)) return@mapNotNull null
                val md = c.metadata
                val card = cards.firstOrNull { it.token == c.sessionToken }
                val appLabel = label(pkg)
                val sessionTitle = listOf(md?.getString(MediaMetadata.METADATA_KEY_TITLE),
                    md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE), md?.description?.title?.toString())
                    .firstOrNull { !it.isNullOrBlank() && !it.equals(appLabel, true) }
                val title = sessionTitle ?: card?.title?.takeUnless { it.equals(appLabel, true) }
                val artist = listOf(md?.getString(MediaMetadata.METADATA_KEY_ARTIST),
                    md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
                    md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE), card?.artist)
                    .firstOrNull { !it.isNullOrBlank() && it != title }
                Playing(pkg = pkg, appLabel = appLabel, title = title ?: appLabel, artist = artist,
                    album = md?.getString(MediaMetadata.METADATA_KEY_ALBUM),
                    durationMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L,
                    positionMs = posicaoAtual(state), playing = state.state == PlaybackState.STATE_PLAYING,
                    art = null, artUrl = md?.let(::capaUrl),
                    mediaId = md?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID),
                    mediaUri = md?.getString("android.media.metadata.MEDIA_URI"),
                    playbackSpeed = state.playbackSpeed,
                    source = if (sessionTitle != null) "MediaSession" else if (title != null) "Notificação de mídia" else "Reprodução sem título")
            }
            val best = candidates.sortedWith(compareByDescending<Playing> { it.playing }
                .thenByDescending { it.title != it.appLabel }).firstOrNull()
            diag = when {
                best != null -> best.source
                !RpmNotificationListener.connected() -> "serviço de notificações ainda não conectado"
                sessions.isEmpty() -> "nenhuma sessão de mídia deste app"
                else -> "sessão sem reprodução ativa ou pausada"
            }
            best
        } catch (e: SecurityException) {
            diag = "Android bloqueou o acesso à sessão de mídia"
            null
        } catch (e: Exception) {
            diag = "falha ao ler sessão: " + e.javaClass.simpleName
            null
        }
    }

    fun active(kind: Kind = Kind.ANY, packageName: String? = null, includeNotificationText: Boolean = true): Playing? {
        return try {
            val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val component = ComponentName(context, RpmNotificationListener::class.java)
            val todas = msm.getActiveSessions(component)
            if (todas.isEmpty()) {
                diag = "nenhuma sessão de mídia ativa"
                return null
            }
            val controllers = todas.filter { aceita(it.packageName, kind) && (packageName == null || it.packageName == packageName) }
            if (controllers.isEmpty()) {
                diag = when (kind) {
                    Kind.MUSIC -> "tocando só app de vídeo (${todas.first().packageName})"
                    Kind.VIDEO -> "tocando só app de música (${todas.first().packageName})"
                    Kind.ANY -> "nenhuma sessão compatível"
                }
                return null
            }

            // Prefere a sessão que está realmente tocando.
            val c = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: controllers.first()

            val md = c.metadata
            if (md == null) {
                diag = "${c.packageName}: sem metadados"
                return null
            }
            val titleSessao = md.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            // Alguns apps de filmes/séries (ex.: Seekee) tocam sem mandar o nome: segue com o nome
            // do app, e o filme/série vem do que a pessoa escreveu em Vídeos.
            val title = titleSessao ?: if (ehFilmeSerie(c.packageName)) label(c.packageName) else null
            if (title == null) {
                diag = "${c.packageName}: sem título"
                return null
            }

            val state = c.playbackState
            val (bitmapSessao, url) = if (includeNotificationText) capa(md) else null to capaUrl(md)
            // Sem imagem na sessão, tenta a imagem da notificação de mídia do app.
            val bitmap = bitmapSessao ?: if (includeNotificationText) RpmNotificationListener.imagem(c.packageName) else null

            // Tudo que o app escreveu: campos da sessão, título da fila e notificação.
            val textos = if (includeNotificationText) buildList {
                md.keySet().forEach { k -> runCatching { md.getString(k) }.getOrNull()?.trim()?.ifBlank { null }?.let { add(it) } }
                c.queueTitle?.toString()?.trim()?.ifBlank { null }?.let { add(it) }
                addAll(com.pedrowyu.rpm.service.RpmNotificationListener.textos(c.packageName))
            }.filter { !it.startsWith("http") && !it.startsWith("content://") && it != title }.distinct() else emptyList()
            diag = "${controllers.size} sessão(ões) · capa: " + when {
                url != null -> "link"
                bitmap != null -> "imagem"
                else -> "nenhuma"
            }
            Playing(
                pkg = c.packageName,
                appLabel = label(c.packageName),
                title = title,
                artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                    ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
                album = md.getString(MediaMetadata.METADATA_KEY_ALBUM),
                durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0),
                positionMs = posicaoAtual(state),
                playing = state?.state == PlaybackState.STATE_PLAYING,
                art = bitmap,
                artUrl = url,
                mediaId = md.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)?.ifBlank { null },
                mediaUri = md.getString("android.media.metadata.MEDIA_URI")?.ifBlank { null },
                textos = textos,
                playbackSpeed = state?.playbackSpeed ?: 1f,
            )
        } catch (e: SecurityException) {
            diag = "sem permissão de notificações"
            null
        } catch (e: Exception) {
            diag = "erro: ${e.javaClass.simpleName}"
            null
        }
    }

    /**
     * Cada app entrega a capa de um jeito: uns mandam a imagem pronta, outros só um
     * endereço (https ou content://). Antes só a imagem pronta era lida, e por isso
     * alguns apps ficavam sem capa.
     */
    private fun capaUrl(md: MediaMetadata): String? = listOf(
        MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
        MediaMetadata.METADATA_KEY_ART_URI,
        MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,
    ).mapNotNull { md.getString(it) }.firstOrNull { it.startsWith("https://") }

    private fun capa(md: MediaMetadata): Pair<Bitmap?, String?> {
        val uris = listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
            MediaMetadata.METADATA_KEY_ART_URI,
            MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,
        ).mapNotNull { md.getString(it)?.ifBlank { null } }

        val https = uris.firstOrNull { it.startsWith("https://") || it.startsWith("http://") }

        val bitmap = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: uris.firstOrNull { it.startsWith("content://") || it.startsWith("android.resource://") || it.startsWith("file://") }
                ?.let { carregar(it) }

        return bitmap to https
    }

    private fun carregar(uri: String): Bitmap? = runCatching {
        context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) }
    }.getOrNull()

    /** A posição informada fica velha; corrige pelo tempo desde a última atualização. */
    private fun posicaoAtual(state: PlaybackState?): Long {
        if (state == null) return 0
        var pos = state.position
        if (state.state == PlaybackState.STATE_PLAYING && state.lastPositionUpdateTime > 0) {
            val decorrido = android.os.SystemClock.elapsedRealtime() - state.lastPositionUpdateTime
            pos += (decorrido * state.playbackSpeed).toLong()
        }
        return pos.coerceAtLeast(0)
    }

    private fun aceita(pkg: String, kind: Kind): Boolean = when (kind) {
        Kind.ANY -> true
        Kind.VIDEO -> ehVideo(pkg)
        Kind.MUSIC -> !ehVideo(pkg)
    }

    private fun label(pkg: String): String = runCatching {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() })

    companion object {
        /** Apps de vídeo e navegadores. Todo o resto é tratado como música. */
        private val VIDEO = setOf(
            "com.google.android.youtube", "app.revanced.android.youtube", "app.rvx.android.youtube",
            "com.google.android.apps.youtube.kids", "com.netflix.mediaclient", "tv.twitch.android.app",
            "com.amazon.avod.thirdpartyclient", "com.crunchyroll.crunchyroid", "com.disney.disneyplus",
            "com.hbo.hbonow", "com.wbd.stream", "com.globo.globotv", "br.com.globo.globoplay",
            "com.kick.mobile", "com.vimeo.android.videoapp", "org.videolan.vlc", "com.mxtech.videoplayer.ad",
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.instagram.android",
            "com.android.chrome", "org.mozilla.firefox", "com.opera.browser", "com.brave.browser",
            "com.sec.android.app.sbrowser", "com.microsoft.emmx", "com.plexapp.android",
            "com.funimation.FunimationNow", "com.hidive.hidiveapp",
            "com.tomatos.appclient", "com.tomatos.clientapp", "com.enzo.paulo",
        )

        /** Apps de filmes e séries que não mandam o nome do que está passando. */
        private val FILME_SERIE = setOf("com.enzo.paulo")

        fun ehFilmeSerie(pkg: String): Boolean = pkg in FILME_SERIE

        /** Apps de anime: a presença ganha capa e nome do anime pelo AniList. */
        private val ANIME = setOf(
            "com.tomatos.appclient", "com.tomatos.clientapp", "com.crunchyroll.crunchyroid", "com.hidive.hidiveapp",
            "com.funimation.FunimationNow", "xyz.jmir.tachiyomi.mi", "eu.kanade.tachiyomi.animiru",
            "app.anikku", "ani.dantotsu", "ani.awery", "com.lagradost.cloudstream3",
        )

        fun ehAnime(pkg: String): Boolean =
            pkg in ANIME || pkg.startsWith("com.tomatos") || pkg.contains("anime", true) ||
                pkg.contains("aniyomi") || pkg.contains("animiru")

        fun ehVideo(pkg: String): Boolean =
            pkg in VIDEO || ehAnime(pkg) || pkg.contains("youtube") && !pkg.contains("music") || pkg.contains("browser")

        /** O acesso a notificações é o que libera as sessões de mídia. */
        fun hasAccess(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            val component = ComponentName(context, RpmNotificationListener::class.java)
            return flat.orEmpty().split(':').any { ComponentName.unflattenFromString(it) == component }
        }

        fun settingsIntent() = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

        fun Bitmap.toPng(maxSize: Int = 512): ByteArray {
            val scaled = if (width > maxSize || height > maxSize) {
                val s = maxSize.toFloat() / maxOf(width, height)
                Bitmap.createScaledBitmap(this, (width * s).toInt(), (height * s).toInt(), true)
            } else this
            return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }
    }
}
