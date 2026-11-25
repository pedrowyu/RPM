package com.pedrowyu.rpm.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import com.pedrowyu.rpm.service.RpmNotificationListener
import java.io.ByteArrayOutputStream

/**
 * Lê o que está tocando agora em qualquer app (Spotify, YouTube, YT Music, Netflix…)
 * usando as sessões de mídia do Android.
 */
class MediaReader(private val context: Context) {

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
    ) {
        /** Identifica a faixa (sem o tempo), para saber quando mudou de verdade. */
        val trackKey: String get() = "$pkg|$title|$artist"
    }

    private val pm = context.packageManager

    /** Última explicação de por que não há mídia, para mostrar na tela. */
    var diag: String = "ainda não verificado"
        private set

    fun active(): Playing? {
      return try {
        val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val component = ComponentName(context, RpmNotificationListener::class.java)
        val controllers = msm.getActiveSessions(component)
        if (controllers.isEmpty()) {
            diag = "nenhuma sessão de mídia ativa"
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
        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        if (title == null) {
            diag = "${c.packageName}: sem título"
            return null
        }

        val state = c.playbackState
        diag = "${controllers.size} sessão(ões)"
        Playing(
            pkg = c.packageName,
            appLabel = label(c.packageName),
            title = title,
            artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
            album = md.getString(MediaMetadata.METADATA_KEY_ALBUM),
            durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0),
            positionMs = (state?.position ?: 0L).coerceAtLeast(0),
            playing = state?.state == PlaybackState.STATE_PLAYING,
            art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
        )
      } catch (e: SecurityException) {
        diag = "sem permissão de notificações"
        null
      } catch (e: Exception) {
        diag = "erro: ${e.javaClass.simpleName}"
        null
      }
    }

    private fun label(pkg: String): String = runCatching {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() })

    companion object {
        /** O acesso a notificações é o que libera as sessões de mídia. */
        fun hasAccess(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            return flat?.contains(context.packageName) == true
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
