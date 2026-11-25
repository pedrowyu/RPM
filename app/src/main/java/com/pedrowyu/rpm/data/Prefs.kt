package com.pedrowyu.rpm.data

import android.content.Context

/** Ajustes simples do app (não sensíveis). */
class Prefs(context: Context) {
    private val p = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    /** Application ID usado para processar imagens. Criado sozinho na conta do usuário. */
    var appId: String
        get() = p.getString("app_id", "").orEmpty()
        set(v) = p.edit().putString("app_id", v.trim()).apply()

    /**
     * Apps escolhidos para a detecção automática.
     * Conjunto vazio = qualquer app que for aberto.
     */
    var selectedApps: Set<String>
        get() = p.getStringSet("auto_apps", emptySet())?.toSet() ?: emptySet()
        set(v) = p.edit().putStringSet("auto_apps", v).apply()
}
