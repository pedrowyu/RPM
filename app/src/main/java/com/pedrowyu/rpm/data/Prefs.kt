package com.pedrowyu.rpm.data

import android.content.Context

/** Ajustes simples do app (não sensíveis). */
class Prefs(context: Context) {
    private val p = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    /** Application ID usado para processar imagens. Criado sozinho na conta do usuário. */
    // Chave nova de propósito: o valor antigo ("app_id") podia ser um app/bot do usuário
    // e passa a ser ignorado. O RPM cria o próprio aplicativo na próxima imagem.
    var appId: String
        get() = p.getString("rpm_app_id", "").orEmpty()
        set(v) = p.edit().putString("rpm_app_id", v.trim()).remove("app_id").apply()

    /**
     * Apps escolhidos para a detecção automática.
     * Conjunto vazio = qualquer app que for aberto.
     */
    /** Imagem escolhida pelo usuário para um preset (link). */
    fun presetImage(name: String): String? = p.getString("img_$name", null)?.ifBlank { null }

    fun setPresetImage(name: String, url: String?) {
        p.edit().apply { if (url.isNullOrBlank()) remove("img_$name") else putString("img_$name", url.trim()) }.apply()
    }

    /** Logo escolhida pelo usuário para uma plataforma (Xbox, PlayStation…). */
    fun platformImage(platform: String): String? = p.getString("plat_$platform", null)?.ifBlank { null }

    fun setPlatformImage(platform: String, url: String?) {
        p.edit().apply { if (url.isNullOrBlank()) remove("plat_$platform") else putString("plat_$platform", url.trim()) }.apply()
    }

    /** O que aparece como nome na Música: 0 = app, 1 = artista, 2 = música. */
    var musicNameMode: Int
        get() = p.getInt("music_name", 0)
        set(v) = p.edit().putInt("music_name", v).apply()

    /** Roblox: true mostra o jogo específico; false mostra só "Roblox". */
    var robloxDetail: Boolean
        get() = p.getBoolean("roblox_detail", true)
        set(v) = p.edit().putBoolean("roblox_detail", v).apply()

    var selectedApps: Set<String>
        get() = p.getStringSet("auto_apps", emptySet())?.toSet() ?: emptySet()
        set(v) = p.edit().putStringSet("auto_apps", v).apply()
}
