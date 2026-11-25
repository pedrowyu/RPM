package com.pedrowyu.rpm.data

import android.content.Context

/** Ajustes simples do app (não sensíveis). */
class Prefs(context: Context) {
    private val p = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    /** O que o usuário digitou em Ajustes (vazio = usar o padrão embutido). */
    var appId: String
        get() = p.getString("app_id", "").orEmpty()
        set(v) = p.edit().putString("app_id", v.trim()).apply()

    /** application_id realmente usado para processar imagens. */
    val effectiveAppId: String get() = appId.ifBlank { DiscordApi.DEFAULT_APP_ID }
}
