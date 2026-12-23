package com.pedrowyu.rpm.service

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import com.pedrowyu.rpm.data.AppDetector
import com.pedrowyu.rpm.data.GamePresenceBridge
import com.pedrowyu.rpm.data.GamePresenceStore
import com.pedrowyu.rpm.data.Prefs

/** One-way bound service. Android Messenger supplies the caller UID. */
class GamePresenceBridgeService : Service() {
    private val endpoint = Messenger(Handler(Looper.getMainLooper()) { msg ->
        runCatching { receive(msg) }
        true
    })
    override fun onBind(intent: Intent?): IBinder? =
        if (intent?.action == "com.rpm.mobile.GAME_PRESENCE_V1") endpoint.binder else null

    private fun receive(msg: Message) {
        if (msg.what != 1 && msg.what != 2 || msg.sendingUid < 0) return
        val prefs = Prefs(this)
        if (!PresenceService.auto.value || !prefs.deepPresence || !prefs.gameBridge ||
            !AppDetector.hasPermission(this)) return
        val data = msg.data
        val pkg = data.getString("package") ?: return
        val packages = packageManager.getPackagesForUid(msg.sendingUid)?.toList().orEmpty()
        if (!GamePresenceStore.authorizedPackage(pkg, packages, prefs.selectedApps) || pkg in prefs.basicOnlyApps) return
        if (pkg == packageName || pkg.startsWith("com.discord") || pkg == "com.roblox.client") return
        if (msg.what == 2) {
            GamePresenceBridge.store.remove(pkg)
            return
        }
        val report = GamePresenceStore.report(data.getString("map"), data.getString("mode"), data.getString("phase"),
            data.getInt("current", -1).takeIf { it >= 0 }, data.getInt("total", -1).takeIf { it > 0 },
            data.getString("session")) ?: return
        GamePresenceBridge.store.put(pkg, report)
    }
}
