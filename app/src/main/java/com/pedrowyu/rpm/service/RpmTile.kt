package com.pedrowyu.rpm.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.pedrowyu.rpm.MainActivity
import com.pedrowyu.rpm.data.Prefs
import com.pedrowyu.rpm.data.TokenStore

/**
 * Bloco "RPM" nas configurações rápidas do Android: liga o último status do Custom
 * ou desliga o que estiver ativo, sem abrir o app.
 */
class RpmTile : TileService() {

    override fun onStartListening() = marcar(PresenceService.running.value)

    override fun onClick() {
        if (PresenceService.running.value) {
            PresenceService.stop(this)
            marcar(false)
            return
        }
        val prefs = Prefs(this)
        val ultimo = prefs.ultimo
        if (ultimo == null || TokenStore(this).get() == null) {
            abrirApp(ligar = false)   // nada para religar ainda: abre o app
            return
        }
        try {
            PresenceService.start(this, ultimo.toActivity(prefs.appId))
            marcar(true)
        } catch (e: Exception) {
            // Alguns Androids não deixam ligar de fundo: abre o app, que liga na hora.
            abrirApp(ligar = true)
        }
    }

    private fun abrirApp(ligar: Boolean) {
        val i = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(MainActivity.EXTRA_LIGAR_ULTIMO, ligar)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }

    private fun marcar(ligado: Boolean) {
        val t = qsTile ?: return
        t.state = if (ligado) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = if (ligado) "Ligado" else "Desligado"
        t.updateTile()
    }
}
