package com.pedrowyu.rpm.service

import android.service.notification.NotificationListenerService

/**
 * Não lê notificações: existe apenas porque o Android só libera as sessões de mídia
 * (música/vídeo tocando) para apps com acesso a notificações concedido.
 */
class RpmNotificationListener : NotificationListenerService()
