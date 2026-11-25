package com.pedrowyu.rpm.data

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings

/** Lê qual app está em primeiro plano, via permissão de Acesso de uso. */
class AppDetector(private val context: Context) {

    private val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val pm = context.packageManager

    data class Foreground(val packageName: String, val label: String)

    /** Pacote em primeiro plano agora, ou null. Ignora o próprio launcher e o RPM. */
    fun current(): Foreground? {
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 10_000, now)
        val event = android.app.usage.UsageEvents.Event()
        var lastPkg: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND) {
                lastPkg = event.packageName
            }
        }
        val pkg = lastPkg ?: return null
        if (pkg == context.packageName || isLauncher(pkg)) return null
        val label = runCatching {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))
        return Foreground(pkg, label)
    }

    /** Todos os apps com ícone na gaveta, em ordem alfabética. */
    fun installedApps(): List<InstalledApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .asSequence()
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .map { InstalledApp(it, runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(it, 0)).toString()
            }.getOrDefault(it)) }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    data class InstalledApp(val packageName: String, val label: String)

    private fun isLauncher(pkg: String): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val def = pm.resolveActivity(intent, 0)?.activityInfo?.packageName
        return pkg == def || pkg.contains("launcher")
    }

    companion object {
        fun hasPermission(context: Context): Boolean {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
            return mode == AppOpsManager.MODE_ALLOWED
        }

        fun permissionIntent() = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
    }
}
