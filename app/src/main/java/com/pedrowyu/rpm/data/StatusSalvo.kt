package com.pedrowyu.rpm.data

import com.pedrowyu.rpm.gateway.RpcActivity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Um status do Custom RPC guardado com nome. Também é o "último status" que o
 * bloco das configurações rápidas religa, por isso sabe virar uma [RpcActivity].
 *
 * tempoModo: 0 sem tempo, 1 desde agora, 2 já faz…, 3 restante, 4 barra de progresso.
 * plataforma: "" (nenhuma), "ps5" ou "xbox".
 */
data class StatusSalvo(
    val nome: String,
    val name: String,
    val type: Int = 0,
    val details: String = "",
    val state: String = "",
    val tempoModo: Int = 1,
    val jaFaz: String = "1:00:00",
    val restante: String = "30:00",
    val posicao: String = "1:30",
    val total: String = "3:45",
    val plataforma: String = "",
    val b1Texto: String = "",
    val b1Link: String = "",
    val b2Texto: String = "",
    val b2Link: String = "",
    val grandeLink: String? = null,
    val grandeMp: String? = null,
    val pequenaLink: String? = null,
    val pequenaMp: String? = null,
) {
    /** Começo e fim do tempo, calculados a partir de [agora]. */
    fun tempos(agora: Long = System.currentTimeMillis()): Pair<Long?, Long?> = when (tempoModo) {
        1 -> agora to null
        2 -> (agora - segundos(jaFaz) * 1000) to null
        3 -> null to (agora + segundos(restante) * 1000)
        4 -> {
            val dur = segundos(total).coerceAtLeast(1)
            val ini = agora - segundos(posicao).coerceIn(0, dur) * 1000
            ini to (ini + dur * 1000)
        }
        else -> null to null
    }

    fun botoes(): List<Pair<String, String>> = listOf(b1Texto to b1Link, b2Texto to b2Link)
        .filter { (t, l) -> t.isNotBlank() && l.isNotBlank() }
        .map { (t, l) -> t.trim().take(32) to linkCompleto(l) }

    fun toActivity(appIdSalvo: String, agora: Long = System.currentTimeMillis()): RpcActivity {
        val (ini, fim) = tempos(agora)
        val botoes = botoes()
        val precisaApp = grandeMp != null || pequenaMp != null || botoes.isNotEmpty()
        return RpcActivity(
            name = name.ifBlank { "App" },
            type = type,
            details = details.ifBlank { null },
            state = state.ifBlank { null },
            startTimestamp = ini,
            endTimestamp = fim,
            largeImage = grandeMp,
            largeText = name.ifBlank { null },
            smallImage = pequenaMp,
            // Botões e imagens só funcionam com um aplicativo; usa o do RPM se não houver outro.
            applicationId = if (precisaApp) appIdSalvo.ifBlank { DiscordApi.DEFAULT_APP_ID } else null,
            platform = plataforma.ifBlank { null },
            buttons = botoes,
        )
    }

    fun toJson(): JSONObject = JSONObject()
        .put("nome", nome).put("name", name).put("type", type).put("details", details).put("state", state)
        .put("tempoModo", tempoModo).put("jaFaz", jaFaz).put("restante", restante)
        .put("posicao", posicao).put("total", total).put("plataforma", plataforma)
        .put("b1Texto", b1Texto).put("b1Link", b1Link).put("b2Texto", b2Texto).put("b2Link", b2Link)
        .put("grandeLink", grandeLink ?: JSONObject.NULL).put("grandeMp", grandeMp ?: JSONObject.NULL)
        .put("pequenaLink", pequenaLink ?: JSONObject.NULL).put("pequenaMp", pequenaMp ?: JSONObject.NULL)

    companion object {
        private fun JSONObject.txt(k: String): String? = if (isNull(k)) null else optString(k).ifBlank { null }

        fun fromJson(o: JSONObject) = StatusSalvo(
            nome = o.optString("nome"), name = o.optString("name"), type = o.optInt("type"),
            details = o.optString("details"), state = o.optString("state"),
            tempoModo = o.optInt("tempoModo", 1), jaFaz = o.optString("jaFaz", "1:00:00"),
            restante = o.optString("restante", "30:00"), posicao = o.optString("posicao", "1:30"),
            total = o.optString("total", "3:45"), plataforma = o.optString("plataforma"),
            b1Texto = o.optString("b1Texto"), b1Link = o.optString("b1Link"),
            b2Texto = o.optString("b2Texto"), b2Link = o.optString("b2Link"),
            grandeLink = o.txt("grandeLink"), grandeMp = o.txt("grandeMp"),
            pequenaLink = o.txt("pequenaLink"), pequenaMp = o.txt("pequenaMp"),
        )

        fun lista(json: String?): List<StatusSalvo> = runCatching {
            val arr = JSONArray(json ?: "[]")
            (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())

        fun paraJson(lista: List<StatusSalvo>): String = JSONArray().apply { lista.forEach { put(it.toJson()) } }.toString()

        /** "1:30:00" → 5400, "45:00" → 2700, "90" → 5400 (só número = minutos). */
        fun segundos(texto: String): Long {
            val partes = texto.trim().split(":").map { it.trim().toLongOrNull() ?: 0L }
            return when (partes.size) {
                1 -> partes[0] * 60
                2 -> partes[0] * 60 + partes[1]
                else -> partes[0] * 3600 + partes[1] * 60 + partes[2]
            }.coerceAtLeast(0)
        }

        fun linkCompleto(l: String): String {
            val x = l.trim()
            return if (x.startsWith("http://") || x.startsWith("https://")) x else "https://$x"
        }
    }
}
