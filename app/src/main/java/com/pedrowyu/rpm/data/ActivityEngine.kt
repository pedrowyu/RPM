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
    ) {
        // No position in the key: progress is calculated from the timestamps.
        val key: List<Any?> get() = listOf(identity, name, type, details, state, artwork, playing, durationMs, speed, publicLink)

        fun start(now: Long): Long? =
            if (type == 0 || !playing) null else now - (positionMs / speed.toDouble()).toLong()

        fun end(now: Long): Long? =
            if (type == 0 || !playing || durationMs <= 0) null
            else now + ((durationMs - positionMs).coerceAtLeast(0L) / speed.toDouble()).toLong()
    }

    fun media(pkg: String): Detail? {
        val m = reader.active(MediaReader.Kind.ANY, packageName = pkg, includeNotificationText = false) ?: return null
        if (m.title.isBlank() || m.title.equals(m.appLabel, true)) return null
        val video = MediaReader.ehVideo(pkg)
        val episode = if (video) episodeTitle(m.title) else null
        val speed = m.playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
        val position = if (m.durationMs > 0) m.positionMs.coerceIn(0L, m.durationMs) else m.positionMs.coerceAtLeast(0L)
        return Detail(
            identity = "media|${m.trackKey}|${m.mediaId.orEmpty()}",
            name = episode?.series ?: m.appLabel,
            type = if (video) 3 else 2,
            details = episode?.detail ?: m.title,
            state = if (!m.playing) "Pausado" else if (episode != null) m.appLabel else
                m.artist?.takeIf { it.isNotBlank() && it != m.title }
                    ?: m.album?.takeIf { it.isNotBlank() && it != m.title },
            artwork = publicArtwork(m.artUrl),
            label = m.album?.takeIf { it.isNotBlank() } ?: m.appLabel,
            source = "MediaSession",
            playing = m.playing,
            positionMs = position,
            durationMs = m.durationMs,
            speed = speed,
        )
    }

    /** Only the already-linked Roblox account; never publish a private server ID. */
    suspend fun roblox(): Detail? {
        val cookie = RobloxApi.store(app).get() ?: return null
        if (!Prefs(app).robloxDetail) return null
        return try {
            if (cookie != robloxSession || robloxUser == null) {
                robloxUser = RobloxApi.eu(cookie).id
                robloxSession = cookie
            }
            val user = robloxUser ?: return null
            val presence = RobloxApi.presenca(cookie, user)
            if (!presence.emJogo) return null
            val universe = presence.universeId ?: presence.placeId?.let { RobloxApi.universoDoLugar(it) }
            val game = universe?.let { RobloxApi.jogo(it, cookie, presence.local) }
            val title = game?.nome?.takeIf { it != "Roblox" }
                ?: presence.local?.takeIf { it.isNotBlank() && !it.startsWith("[") &&
                    !it.contains("UNAVAILABLE", true) && !it.contains("UNKNOWN", true) }
                ?: return null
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
            null
        }
    }

    companion object {
        data class Episode(val series: String, val detail: String)

        // Only split explicitly labelled episode numbers. A number in a film
        // title is not evidence of a season or episode.
        private val seasonEpisode = Regex("""(?i)^(.+?)\s+[-–—|]\s*(?:S|T)\s*(\d{1,3})\s*[: ]?\s*E\s*(\d{1,4})(?:\s*[-–—|:]\s*(.+))?$""")
        private val episodeOnly = Regex("""(?i)^(.+?)\s+[-–—|]\s*(?:ep\.?|epis[oó]dio|episode)\s*(\d{1,4})(?:\s*[-–—|:]\s*(.+))?$""")

        fun episodeTitle(title: String): Episode? {
            seasonEpisode.matchEntire(title.trim())?.let { m ->
                val (series, season, episode, rest) = m.destructured
                val detail = "S" + season.toInt() + "E" + episode.toInt() + rest.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                return Episode(series.trim(), detail)
            }
            episodeOnly.matchEntire(title.trim())?.let { m ->
                val (series, episode, rest) = m.destructured
                val detail = "EP " + episode.toInt() + rest.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                return Episode(series.trim(), detail)
            }
            return null
        }

        /** Only public artwork CDNs; don't forward arbitrary signed or local URLs. */
        fun publicArtwork(url: String?): String? {
            if (url.isNullOrBlank()) return null
            val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
            if (uri.scheme != "https" || uri.userInfo != null || uri.port !in listOf(-1, 443)) return null
            val host = uri.host?.lowercase(java.util.Locale.ROOT) ?: return null
            val cdns = listOf("ytimg.com", "googleusercontent.com", "scdn.co", "mzstatic.com", "dzcdn.net", "rbxcdn.com")
            if (cdns.none { host == it || host.endsWith(".$it") }) return null
            if (uri.rawQuery?.contains(Regex("(?i)(token|signature|credential|auth|key)=")) == true) return null
            return url
        }
    }
}
