package com.pedrowyu.rpm.data

import android.content.Context
import kotlinx.coroutines.CancellationException

/**
 * Enriches only the foreground app selected by Auto. No screen scraping, private
 * notification text, invented game state or new permission is needed.
 */
class ActivityEngine(context: Context) {
    private val app = context.applicationContext
    private val reader = MediaReader(app)
    val mediaDiag: String get() = reader.diag
    @Volatile var robloxDiag = "ainda não consultado"
        private set
    private var robloxUser: Long? = null
    private var robloxSession: String? = null

    data class Detail(
        val identity: String,
        val name: String,
        val type: Int,
        val details: String?,
        val state: String?,
        val artwork: String?,
        val label: String,
        val source: String,
        val playing: Boolean = true,
        val positionMs: Long = 0,
        val durationMs: Long = 0,
        val speed: Float = 1f,
        val publicLink: String? = null,
        val catalog: CatalogHint? = null,
    ) {
        // No position in the key: progress is calculated from the timestamps.
        val key: List<Any?> get() = listOf(identity, name, type, details, state, artwork, playing, durationMs, speed, publicLink)

        fun start(now: Long): Long? =
            if (type == 0 || !playing) null else now - (positionMs / speed.toDouble()).toLong()

        fun end(now: Long): Long? =
            if (type == 0 || !playing || durationMs <= 0) null
            else now + ((durationMs - positionMs).coerceAtLeast(0L) / speed.toDouble()).toLong()
    }

    data class CatalogHint(
        val kind: String,
        val title: String,
        val artist: String? = null,
        val season: Int? = null,
        val episode: Int? = null,
    )

    data class Decoration(val artwork: String?, val link: String?, val source: String) {
        fun applyTo(d: Detail): Detail = d.copy(
            artwork = d.artwork ?: artwork,
            publicLink = d.publicLink ?: link,
            source = d.source + " + " + source,
        )
    }

    fun game(fg: AppDetector.Foreground): Detail? {
        val prefs = Prefs(app)
        if (!prefs.deepPresence || !prefs.gameBridge || fg.packageName !in prefs.selectedApps ||
            fg.packageName in prefs.basicOnlyApps) return null
        val r = GamePresenceBridge.store.get(fg.packageName) ?: return null
        return Detail(identity = "game|${fg.packageName}|${r.session.orEmpty()}", name = fg.label,
            type = 0, details = r.details, state = r.state, artwork = null,
            label = fg.label, source = "Game Bridge")
    }

    fun media(pkg: String): Detail? {
        val m = reader.foregroundMedia(pkg) ?: return null
        val video = MediaReader.ehVideo(pkg)
        val hasTitle = m.title.isNotBlank() && !m.title.equals(m.appLabel, true)
        val episode = if (video) episodeTitle(m.title) else null
        val ytId = if (video && YouTubeThumb.ehYouTube(pkg)) videoId(m.mediaId, m.mediaUri) else null
        val hint = when {
            !hasTitle -> null
            video && MediaReader.ehAnime(pkg) && episode != null -> CatalogHint("anime", episode.series)
            video && episode != null && isFilmApp(pkg) -> CatalogHint("series", episode.series, season = episode.season, episode = episode.number)
            video && isFilmApp(pkg) -> CatalogHint("film", m.title)
            !video && isMusicApp(pkg) && !m.artist.isNullOrBlank() -> CatalogHint("music", m.title, m.artist)
            else -> null
        }
        val speed = m.playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
        val position = if (m.durationMs > 0) m.positionMs.coerceIn(0L, m.durationMs) else m.positionMs.coerceAtLeast(0L)
        return Detail(
            identity = "media|${m.trackKey}|${m.mediaId.orEmpty()}",
            name = episode?.series ?: m.appLabel,
            type = if (video) 3 else 2,
            details = episode?.detail ?: m.title.takeIf { hasTitle },
            state = if (!hasTitle) "Título indisponível" else if (!m.playing) "Pausado" else if (episode != null) m.appLabel else
                m.artist?.takeIf { it.isNotBlank() && it != m.title }
                    ?: m.album?.takeIf { it.isNotBlank() && it != m.title },
            artwork = publicArtwork(m.artUrl) ?: ytId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" },
            label = m.album?.takeIf { it.isNotBlank() } ?: m.appLabel,
            source = m.source,
            playing = m.playing,
            positionMs = position,
            durationMs = m.durationMs,
            speed = speed,
            publicLink = ytId?.let(YouTubeThumb::watch),
            catalog = hint,
        )
    }

    /**
     * Optional network enrichment. Only called on explicit opt-in, and never
     * replaces a detected title with a fuzzy catalog result.
     */
    suspend fun decorate(h: CatalogHint): Decoration? {
        return when (h.kind) {
            "anime" -> {
                val a = AniList.anime(h.title)?.takeIf { result ->
                    result.nomes.any { sameTitle(it, h.title) }
                } ?: return null
                Decoration(publicArtwork(a.capa), publicCatalogLink(a.url, "anilist.co"), "AniList")
            }
            "series", "film" -> {
                val f = FilmesSeries.buscar(h.title, h.kind == "series", h.season, h.episode, strict = true) ?: return null
                val source = if (h.kind == "series") "TVmaze" else "iTunes"
                Decoration(publicArtwork(f.capa), publicCatalogLink(f.link, if (h.kind == "series") "tvmaze.com" else "apple.com"), source)
            }
            "music" -> {
                val cover = publicArtwork(MusicArt.capa(h.title, h.artist, strict = true)) ?: return null
                Decoration(cover, null, "iTunes/Deezer")
            }
            else -> null
        }
    }

    /** Only the already-linked Roblox account; never publish a private server ID. */
    suspend fun roblox(): Detail? {
        val cookie = RobloxApi.store(app).get() ?: run {
            robloxDiag = "conta Roblox não vinculada"
            return null
        }
        if (!Prefs(app).robloxDetail) {
            robloxDiag = "detalhes do Roblox desligados"
            return null
        }
        robloxDiag = "consultando experiência"
        return try {
            if (cookie != robloxSession || robloxUser == null) {
                robloxUser = RobloxApi.eu(cookie).id
                robloxSession = cookie
            }
            val user = robloxUser ?: return null
            val presence = RobloxApi.presenca(cookie, user)
            if (!presence.emJogo) {
                robloxDiag = "Roblox não informou uma experiência ativa"
                return null
            }
            val universe = presence.universeId ?: presence.placeId?.let { RobloxApi.universoDoLugar(it) }
            val game = universe?.let { RobloxApi.jogo(it, cookie, presence.local) }
            val title = game?.nome?.takeIf { it != "Roblox" }
                ?: presence.local?.takeIf { it.isNotBlank() && !it.startsWith("[") &&
                    !it.contains("UNAVAILABLE", true) && !it.contains("UNKNOWN", true) }
                ?: run {
                    robloxDiag = "nome da experiência indisponível"
                    return null
                }
            robloxDiag = "experiência identificada"
            Detail(
                identity = "roblox|${presence.placeId ?: universe ?: title}",
                name = title,
                type = 0,
                details = game?.criador?.let { "por $it" },
                state = "No Roblox",
                artwork = publicArtwork(game?.icone),
                label = title,
                source = "Roblox",
                publicLink = presence.placeId?.let(RobloxApi::linkPagina),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            robloxUser = null
            robloxSession = null
            robloxDiag = if (e is RobloxApi.SessaoInvalida) "sessão Roblox expirada" else "falha na consulta Roblox"
            null
        }
    }

    companion object {
        data class Episode(val series: String, val detail: String, val season: Int? = null, val number: Int? = null)

        private val knownFilmApps = setOf(
            "com.netflix.mediaclient", "com.amazon.avod.thirdpartyclient", "com.disney.disneyplus",
            "com.hbo.hbonow", "com.wbd.stream", "com.globo.globotv", "br.com.globo.globoplay",
            "com.enzo.paulo", "com.plexapp.android",
        )
        private val knownMusicApps = setOf(
            "com.spotify.music", "com.google.android.apps.youtube.music", "com.apple.android.music",
            "deezer.android.app", "com.amazon.mp3", "com.aspiro.tidal", "com.soundcloud.android",
        )
        private fun isFilmApp(pkg: String) = pkg in knownFilmApps
        private fun isMusicApp(pkg: String) = pkg in knownMusicApps

        /** Don't report opening a known media app as playing a game. */
        fun isKnownMediaApp(pkg: String): Boolean = isMusicApp(pkg) || isFilmApp(pkg) ||
            MediaReader.ehVideo(pkg) || pkg.contains("music", true) || pkg == "com.lyner.app"

        internal fun sameTitle(a: String, b: String): Boolean {
            fun normalize(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "").lowercase(java.util.Locale.ROOT)
                .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
            val x = normalize(a)
            return x.isNotEmpty() && x == normalize(b)
        }

        private val ytIdPattern = Regex("[A-Za-z0-9_-]{11}")
        internal fun videoId(vararg values: String?): String? {
            for (value in values.filterNotNull()) {
                if (ytIdPattern.matches(value)) return value
                val uri = runCatching { java.net.URI(value) }.getOrNull() ?: continue
                val host = uri.host?.lowercase(java.util.Locale.ROOT) ?: continue
                if (uri.scheme !in listOf("http", "https") || uri.userInfo != null) continue
                val path = uri.path.orEmpty().trim('/').split('/')
                val id = when {
                    host == "youtu.be" -> path.singleOrNull()
                    host == "youtube.com" || host.endsWith(".youtube.com") -> when (path.firstOrNull()) {
                        "watch" -> uri.rawQuery?.split('&')?.firstOrNull { it.startsWith("v=") }?.substringAfter('=')
                        "shorts", "live", "embed" -> path.getOrNull(1)
                        else -> null
                    }
                    else -> null
                }
                if (id != null && ytIdPattern.matches(id)) return id
            }
            return null
        }

        private fun publicCatalogLink(url: String?, domain: String): String? {
            val uri = runCatching { java.net.URI(url ?: return null) }.getOrNull() ?: return null
            val host = uri.host?.lowercase(java.util.Locale.ROOT) ?: return null
            return url.takeIf { uri.scheme == "https" && uri.userInfo == null &&
                uri.port in listOf(-1, 443) && (host == domain || host.endsWith(".$domain")) }
        }

        // Only split explicitly labelled episode numbers. A number in a film
        // title is not evidence of a season or episode.
        private val seasonEpisode = Regex("""(?i)^(.+?)\s+[-–—|]\s*(?:S|T)\s*(\d{1,3})\s*[: ]?\s*E\s*(\d{1,4})(?:\s*[-–—|:]\s*(.+))?$""")
        private val episodeOnly = Regex("""(?i)^(.+?)\s+[-–—|]\s*(?:ep\.?|epis[oó]dio|episode)\s*(\d{1,4})(?:\s*[-–—|:]\s*(.+))?$""")

        fun episodeTitle(title: String): Episode? {
            seasonEpisode.matchEntire(title.trim())?.let { m ->
                val (series, season, episode, rest) = m.destructured
                val detail = "S" + season.toInt() + "E" + episode.toInt() + rest.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                return Episode(series.trim(), detail, season.toInt(), episode.toInt())
            }
            episodeOnly.matchEntire(title.trim())?.let { m ->
                val (series, episode, rest) = m.destructured
                val detail = "EP " + episode.toInt() + rest.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                return Episode(series.trim(), detail, number = episode.toInt())
            }
            return null
        }

        /** Only public artwork CDNs; don't forward arbitrary signed or local URLs. */
        fun publicArtwork(url: String?): String? {
            if (url.isNullOrBlank()) return null
            val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
            if (uri.scheme != "https" || uri.userInfo != null || uri.port !in listOf(-1, 443)) return null
            val host = uri.host?.lowercase(java.util.Locale.ROOT) ?: return null
            val cdns = listOf("ytimg.com", "googleusercontent.com", "scdn.co", "mzstatic.com", "dzcdn.net", "rbxcdn.com", "anilist.co", "tvmaze.com")
            if (cdns.none { host == it || host.endsWith(".$it") }) return null
            if (uri.rawQuery?.contains(Regex("(?i)(token|signature|credential|auth|key)=")) == true) return null
            return url
        }
    }
}
