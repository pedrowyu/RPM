package com.pedrowyu.rpm.gateway

import org.json.JSONArray
import org.json.JSONObject

/**
 * Uma atividade do Rich Presence.
 * type: 0 = Jogando, 2 = Ouvindo, 3 = Assistindo, 5 = Competindo
 */
data class RpcActivity(
    val name: String,
    val type: Int = 0,
    val details: String? = null,
    val state: String? = null,
    val startTimestamp: Long? = null,
    val endTimestamp: Long? = null,
    val largeImage: String? = null,   // "mp:external/..." vindo do proxy do Discord
    val largeText: String? = null,
    val smallImage: String? = null,
    val smallText: String? = null,
    val applicationId: String? = null,
    /** "xbox" ou "ps5": o Discord mostra "Jogando no Xbox/PlayStation" com a logo dele. */
    val platform: String? = null,
    /** Até 2 botões: (texto, link https). */
    val buttons: List<Pair<String, String>> = emptyList(),
    /**
     * O que aparece no card pequeno (lista de membros/DM):
     * 0 = name, 1 = state, 2 = details. Null mantém o padrão de cada saída.
     * Anime/filme usa 0 para o card pequeno mostrar o título, não o app (ex.: Tomato).
     */
    val statusDisplayType: Int? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("type", type)
        statusDisplayType?.let { put("status_display_type", it) }
        details?.let { put("details", it) }
        state?.let { put("state", it) }
        if (startTimestamp != null || endTimestamp != null) {
            val ts = JSONObject()
            startTimestamp?.let { ts.put("start", it) }
            endTimestamp?.let { ts.put("end", it) }
            put("timestamps", ts)
        }
        applicationId?.let { put("application_id", it) }
        platform?.let { put("platform", it) }
        // Botões só valem com application_id; sem ele o Discord pode recusar a presença inteira.
        val validos = buttons.filter { it.first.isNotBlank() && it.second.startsWith("http") }.take(2)
        if (validos.isNotEmpty() && applicationId != null) {
            put("buttons", JSONArray().apply { validos.forEach { put(it.first.take(32)) } })
            put("metadata", JSONObject().put("button_urls", JSONArray().apply { validos.forEach { put(it.second) } }))
        }
        val assets = JSONObject()
        largeImage?.let { assets.put("large_image", it) }
        largeText?.let { assets.put("large_text", it) }
        smallImage?.let { assets.put("small_image", it) }
        smallText?.let { assets.put("small_text", it) }
        if (assets.length() > 0) put("assets", assets)
    }
}

/** Payload do opcode 3 (Presence Update), também usado dentro do IDENTIFY. */
fun presencePayload(activity: RpcActivity?, status: String = "online"): JSONObject =
    JSONObject()
        .put("since", 0)
        .put("activities", JSONArray().apply { activity?.let { put(it.toJson()) } })
        .put("status", status)
        .put("afk", false)
