package com.pedrowyu.rpm.service

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.session.MediaSession
import android.service.notification.NotificationListenerService

/**
 * Existe porque o Android só libera as sessões de mídia para apps com acesso a
 * notificações. Também lê o texto da notificação de mídia de um app (alguns
 * players, como o do Tomato, põem ali o nome do anime e a imagem do episódio).
 */
class RpmNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() { instancia = this }
    override fun onListenerDisconnected() { if (instancia === this) instancia = null }

    companion object {
        @Volatile private var instancia: RpmNotificationListener? = null

        data class MediaCard(val token: MediaSession.Token, val title: String?, val artist: String?)

        fun connected(): Boolean = instancia != null

        /** Only notifications carrying a real media session, never chat or ordinary notifications. */
        @Suppress("DEPRECATION")
        fun mediaCards(pkg: String): List<MediaCard> = runCatching {
            val l = instancia ?: return emptyList()
            l.activeNotifications.filter { it.packageName == pkg }.mapNotNull { sbn ->
                val extras = sbn.notification.extras
                val token = extras.getParcelable<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION)
                    ?: return@mapNotNull null
                MediaCard(token,
                    extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()?.ifBlank { null },
                    extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()?.ifBlank { null })
            }
        }.getOrDefault(emptyList())

        /** Textos das notificações ativas do pacote (título, texto, subtexto…). */
        fun textos(pkg: String): List<String> = runCatching {
            val l = instancia ?: return emptyList()
            l.activeNotifications.filter { it.packageName == pkg }.flatMap { sbn ->
                val e = sbn.notification.extras
                listOf(
                    Notification.EXTRA_TITLE, Notification.EXTRA_TITLE_BIG, Notification.EXTRA_TEXT,
                    Notification.EXTRA_SUB_TEXT, Notification.EXTRA_INFO_TEXT, Notification.EXTRA_BIG_TEXT,
                    Notification.EXTRA_SUMMARY_TEXT, Notification.EXTRA_CONVERSATION_TITLE,
                ).mapNotNull { k -> e.getCharSequence(k)?.toString()?.trim()?.ifBlank { null } }
            }.distinct()
        }.getOrDefault(emptyList())

        /** Imagem grande da notificação de mídia do pacote, se houver. */
        fun imagem(pkg: String): Bitmap? = runCatching {
            val l = instancia ?: return null
            l.activeNotifications.filter { it.packageName == pkg }.firstNotNullOfOrNull { sbn ->
                val e = sbn.notification.extras
                (e.get(Notification.EXTRA_PICTURE) as? Bitmap)
                    ?: (e.get(Notification.EXTRA_LARGE_ICON_BIG) as? Bitmap)
                    ?: (e.get(Notification.EXTRA_LARGE_ICON) as? Bitmap)
                    ?: (sbn.notification.getLargeIcon()?.let { ic -> iconeParaBitmap(l, ic) })
            }
        }.getOrNull()

        private fun iconeParaBitmap(l: NotificationListenerService, ic: Icon): Bitmap? = runCatching {
            val d = ic.loadDrawable(l) ?: return null
            val w = d.intrinsicWidth.coerceIn(1, 512)
            val h = d.intrinsicHeight.coerceIn(1, 512)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(bmp)
            d.setBounds(0, 0, w, h)
            d.draw(c)
            bmp
        }.getOrNull()
    }
}
