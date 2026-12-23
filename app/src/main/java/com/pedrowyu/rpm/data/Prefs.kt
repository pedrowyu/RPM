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

    /**
     * true: usa o nome exato do app ("YouTube", "Spotify"), que o Discord reconhece e
     * mostra com o ícone oficial, mas aí ele ignora a nossa imagem (aparece "?").
     * false (padrão): nome sem casar com o app oficial, e a capa aparece.
     */
    var officialAppIcon: Boolean
        get() = p.getBoolean("official_icon", false)
        set(v) = p.edit().putBoolean("official_icon", v).apply()

    /** Chave opcional da YouTube Data API v3 (a pessoa cria a dela no Google Cloud). */
    var youtubeApiKey: String
        get() = p.getString("yt_key", "").orEmpty()
        set(v) = p.edit().putString("yt_key", v.trim()).apply()

    /** Anime que a pessoa disse estar vendo (para apps que não mandam o nome do anime). */
    var animeManual: String
        get() = p.getString("anime_manual", "").orEmpty()
        set(v) = p.edit().putString("anime_manual", v.trim()).apply()

    /** Explicit opt-in: the old Auto mode only shares app names. */
    var deepPresence: Boolean
        get() = p.getBoolean("deep_presence", false)
        set(v) = p.edit().putBoolean("deep_presence", v).apply()

    /** Opt-in to sending the current media title to supported public catalogs. */
    var activityCatalogs: Boolean
        get() = p.getBoolean("activity_catalogs", false)
        set(v) = p.edit().putBoolean("activity_catalogs", v).apply()

    var gameBridge: Boolean
        get() = p.getBoolean("game_bridge", false)
        set(v) = p.edit().putBoolean("game_bridge", v).apply()

    /** Explicit privacy rule: these apps never disclose media or game details. */
    var basicOnlyApps: Set<String>
        get() = p.getStringSet("basic_only_apps", emptySet())?.toSet() ?: emptySet()
        set(v) = p.edit().putStringSet("basic_only_apps", v).apply()

    var selectedApps: Set<String>
        get() = p.getStringSet("auto_apps", emptySet())?.toSet() ?: emptySet()
        set(v) = p.edit().putStringSet("auto_apps", v).apply()

    /**
     * Detecção automática: por quantos minutos o status continua depois que a pessoa sai
     * do app. 0 = some na hora; -1 = só troca quando abrir outro app da lista.
     */
    var autoManter: Int
        get() = p.getInt("auto_manter", 10)
        set(v) = p.edit().putInt("auto_manter", v).apply()

    /** Músicas: aparecer como outro app ("" = o app de verdade, ou uma chave de [COMO_APPS]). */
    var musicComo: String
        get() = p.getString("music_como", "") ?: ""
        set(v) = p.edit().putString("music_como", v).apply()

    /** Filme/série que a pessoa está vendo em apps sem nome (Seekee). */
    var serieNome: String
        get() = p.getString("serie_nome", "") ?: ""
        set(v) = p.edit().putString("serie_nome", v.trim()).apply()
    var serieEhSerie: Boolean
        get() = p.getBoolean("serie_eh_serie", true)
        set(v) = p.edit().putBoolean("serie_eh_serie", v).apply()
    var serieTemporada: Int
        get() = p.getInt("serie_temp", 1)
        set(v) = p.edit().putInt("serie_temp", v).apply()
    var serieEpisodio: Int
        get() = p.getInt("serie_ep", 1)
        set(v) = p.edit().putInt("serie_ep", v).apply()

    // ---------- 2.3 ----------

    /** Status do Custom guardados com nome. */
    var salvos: List<StatusSalvo>
        get() = StatusSalvo.lista(p.getString("salvos", null))
        set(v) = p.edit().putString("salvos", StatusSalvo.paraJson(v)).apply()

    /** Último status do Custom ligado (o bloco das configurações rápidas religa este). */
    var ultimo: StatusSalvo?
        get() = p.getString("ultimo", null)?.let { runCatching { StatusSalvo.fromJson(org.json.JSONObject(it)) }.getOrNull() }
        set(v) = p.edit().apply { if (v == null) remove("ultimo") else putString("ultimo", v.toJson().toString()) }.apply()

    /** Presets fixados no topo: "Plataforma/Nome". */
    var favoritos: Set<String>
        get() = p.getStringSet("favoritos", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("favoritos", v).apply()

    /** Última versão cujas novidades a pessoa já viu. */
    var novidadesVistas: Long
        get() = p.getLong("novidades_vistas", 0)
        set(v) = p.edit().putLong("novidades_vistas", v).apply()

    /** Todas as preferências (para o backup). Tokens ficam em outro lugar e não entram. */
    fun exportar(): org.json.JSONObject {
        val o = org.json.JSONObject()
        p.all.forEach { (k, v) ->
            when (v) {
                is Set<*> -> o.put(k, org.json.JSONObject().put("set", org.json.JSONArray(v.map { it.toString() })))
                is Long -> o.put(k, org.json.JSONObject().put("long", v))
                is Float -> o.put(k, org.json.JSONObject().put("float", v.toDouble()))
                null -> {}
                else -> o.put(k, v)
            }
        }
        return o
    }

    fun importar(o: org.json.JSONObject) {
        val e = p.edit()
        o.keys().forEach { k ->
            when (val v = o.get(k)) {
                is org.json.JSONObject -> when {
                    v.has("set") -> e.putStringSet(k, v.getJSONArray("set").let { a -> (0 until a.length()).map(a::getString).toSet() })
                    v.has("long") -> e.putLong(k, v.getLong("long"))
                    v.has("float") -> e.putFloat(k, v.getDouble("float").toFloat())
                }
                is Boolean -> e.putBoolean(k, v)
                is Int -> e.putInt(k, v)
                is Long -> e.putLong(k, v)
                is String -> e.putString(k, v)
                else -> {}
            }
        }
        e.apply()
    }
}

/** Apps que a música pode "fingir" ser: chave -> (nome, pacote na Play Store para o ícone). */
val COMO_APPS = linkedMapOf(
    "spotify" to ("Spotify" to "com.spotify.music"),
    "ytmusic" to ("YouTube Music" to "com.google.android.apps.youtube.music"),
    "apple" to ("Apple Music" to "com.apple.android.music"),
    "deezer" to ("Deezer" to "deezer.android.app"),
)
