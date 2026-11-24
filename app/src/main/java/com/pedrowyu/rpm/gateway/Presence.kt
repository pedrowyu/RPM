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
    val largeImage: String? = null,   // ex.: "mp:external/..." (próximo passo)
    val largeText: String? = null,
    val applicationId: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("type", type)
        details?.let { put("details", it) }
        state?.let { put("state", it) }
        startTimestamp?.let { put("timestamps", JSONObject().put("start", it)) }
        applicationId?.let { put("application_id", it) }
        largeImage?.let { img ->
            put("assets", JSONObject().put("large_image", img).apply {
                largeText?.let { put("large_text", it) }
            })
        }
    }
}

/** Payload do opcode 3 (Presence Update), também usado dentro do IDENTIFY. */
fun presencePayload(activity: RpcActivity?, status: String = "online"): JSONObject =
    JSONObject()
        .put("since", 0)
        .put("activities", JSONArray().apply { activity?.let { put(it.toJson()) } })
        .put("status", status)
        .put("afk", false)
