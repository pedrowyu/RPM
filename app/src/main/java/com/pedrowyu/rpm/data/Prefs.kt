package com.pedrowyu.rpm.data

import android.content.Context

/** Ajustes simples do app (não sensíveis). */
class Prefs(context: Context) {
    private val p = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    /** application_id usado para processar imagens no proxy do Discord. */
    var appId: String
        get() = p.getString("app_id", "").orEmpty()
        set(v) = p.edit().putString("app_id", v.trim()).apply()
}
