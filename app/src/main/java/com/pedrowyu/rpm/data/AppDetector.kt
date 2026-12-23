package com.pedrowyu.rpm.data

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.graphics.Bitmap
import android.provider.Settings
import androidx.core.graphics.drawable.toBitmap
import java.io.ByteArrayOutputStream

/** Lê qual app está em primeiro plano, via permissão de Acesso de uso. */
class AppDetector(private val context: Context) {

    private val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val pm = context.packageManager

    data class Foreground(val packageName: String, val label: String)

    // Estado entre leituras: só olha os eventos novos desde a última vez.
    private var desde = 0L
    private var atual: String? = null

    /** Para o diagnóstico: último pacote que o Android informou (mesmo os ignorados) e quantos eventos vieram. */
    var bruto: String? = null
        private set
    var eventosLidos: Int = 0
        private set

    /** Pacotes que aparecem "na frente" sem serem um app de verdade (cortina, teclado, permissões…). */
    private val ignorados: Set<String> by lazy {
        val teclados = runCatching {
            (context.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .enabledInputMethodList.map { it.packageName }
        }.getOrDefault(emptyList())
        setOf(
            "android", "com.android.systemui", "com.android.permissioncontroller",
            "com.google.android.permissioncontroller", "com.android.packageinstaller",
            "com.google.android.packageinstaller", "com.android.intentresolver",
            "com.miui.securitycenter", "com.samsung.android.app.aodservice",
        ) + teclados
    }

    /**
     * App em primeiro plano agora, ou null (RPM, tela inicial). Com a tela apagada, ou
     * quando só a cortina/teclado aparece, continua valendo o último app de verdade.
     */
    fun current(): Foreground? {
        val now = System.currentTimeMillis()
        val inicio = if (desde == 0L) now - 6 * 60 * 60 * 1000L else desde - 2_000
        val events = usm.queryEvents(inicio, now)
        val event = android.app.usage.UsageEvents.Event()
        var n = 0
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            n++
            if (event.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND) {
                val pkg = event.packageName
                bruto = pkg
                if (pkg !in ignorados) atual = pkg
            }
        }
        eventosLidos = n
        desde = now
        val pkg = atual ?: return null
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

    /** Ícone do app em PNG, para virar a imagem da presença. */
    fun iconPng(pkg: String, size: Int = 256): ByteArray? = runCatching {
        val bmp = pm.getApplicationIcon(pkg).toBitmap(size, size, Bitmap.Config.ARGB_8888)
        ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }.getOrNull()

    private val telasIniciais: Set<String> by lazy {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }.toSet()
    }

    private fun isLauncher(pkg: String): Boolean =
        pkg in telasIniciais || pkg.contains("launcher") || pkg == "com.miui.home"

    companion object {
        fun hasPermission(context: Context): Boolean {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = if (android.os.Build.VERSION.SDK_INT >= 29) {
                appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            }
            return mode == AppOpsManager.MODE_ALLOWED
        }

        fun permissionIntent() = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
    }
}
