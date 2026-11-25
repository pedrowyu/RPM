package com.pedrowyu.rpm.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** Conversa com a API pública do Roblox usando a sessão da própria pessoa. */
object RobloxApi {
    private val client = OkHttpClient()
    private val JSON = "application/json".toMediaType()

    class SessaoInvalida : Exception("Sessão do Roblox expirou. Conecte de novo.")

    data class Usuario(val id: Long, val nome: String, val apelido: String)

    data class Presenca(
        val tipo: Int,              // 0 offline, 1 online, 2 em jogo, 3 no Studio
        val placeId: Long?,
        val universeId: Long?,
        val serverId: String?,
        val local: String?,
    ) {
        val emJogo: Boolean get() = tipo == 2
    }

    data class Jogo(val nome: String, val criador: String?, val icone: String?)

    /** Onde a sessão fica guardada (cifrada, só no aparelho). */
    fun store(context: Context) = TokenStore(context, "roblox")

    private fun Request.Builder.sessao(cookie: String) =
        header("Cookie", ".ROBLOSECURITY=$cookie").header("User-Agent", "Mozilla/5.0 RPM")

    suspend fun eu(cookie: String): Usuario = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("https://users.roblox.com/v1/users/authenticated").sessao(cookie).build()
        client.newCall(req).execute().use { r ->
            if (r.code == 401) throw SessaoInvalida()
            check(r.isSuccessful) { "Roblox HTTP ${r.code}" }
            val j = JSONObject(r.body!!.string())
            Usuario(j.getLong("id"), j.getString("name"), j.optString("displayName").ifBlank { j.getString("name") })
        }
    }

    /** Presença da própria conta. POST no Roblox exige o token anti-CSRF: a 1ª resposta traz ele. */
    suspend fun presenca(cookie: String, userId: Long): Presenca = withContext(Dispatchers.IO) {
        val body = JSONObject().put("userIds", JSONArray().put(userId)).toString()
        fun chamar(csrf: String?) = client.newCall(
            Request.Builder().url("https://presence.roblox.com/v1/presence/users").sessao(cookie)
                .apply { csrf?.let { header("X-CSRF-TOKEN", it) } }
                .post(body.toRequestBody(JSON)).build()
        ).execute()

        var r = chamar(null)
        if (r.code == 403 && r.header("x-csrf-token") != null) {
            val csrf = r.header("x-csrf-token")
            r.close()
            r = chamar(csrf)
        }
        r.use {
            if (it.code == 401) throw SessaoInvalida()
            check(it.isSuccessful) { "presença HTTP ${it.code}" }
            val p = JSONObject(it.body!!.string()).getJSONArray("userPresences").getJSONObject(0)
            fun longOrNull(k: String) = if (p.isNull(k)) null else p.optLong(k).takeIf { v -> v > 0 }
            Presenca(
                tipo = p.optInt("userPresenceType"),
                placeId = longOrNull("rootPlaceId") ?: longOrNull("placeId"),
                universeId = longOrNull("universeId"),
                serverId = if (p.isNull("gameId")) null else p.optString("gameId").ifBlank { null },
                local = if (p.isNull("lastLocation")) null else p.optString("lastLocation").ifBlank { null },
            )
        }
    }

    /** GET simples; com a sessão, o Roblox não esconde o nome do jogo ("[TITLE UNAVAILABLE]"). */
    private fun get(url: String, cookie: String? = null): JSONObject? = runCatching {
        val b = Request.Builder().url(url)
        if (cookie != null) b.sessao(cookie) else b.header("User-Agent", "Mozilla/5.0 RPM")
        client.newCall(b.build()).execute().use {
            if (it.isSuccessful) JSONObject(it.body!!.string()) else null
        }
    }.getOrNull()

    /** O Roblox responde assim quando esconde o nome; nesses casos usamos outra fonte. */
    private fun escondido(s: String?) =
        s.isNullOrBlank() || s.contains("UNAVAILABLE", true) || s.contains("UNKNOWN", true) || s.startsWith("[")

    private val cacheJogo = mutableMapOf<Long, Jogo>()

    suspend fun universoDoLugar(placeId: Long): Long? = withContext(Dispatchers.IO) {
        get("https://apis.roblox.com/universes/v1/places/$placeId/universe")?.optLong("universeId")?.takeIf { it > 0 }
    }

    /** Nome, criador e ícone do jogo (com cache). */
    suspend fun jogo(universeId: Long, cookie: String? = null, nomeDaPresenca: String? = null): Jogo? = withContext(Dispatchers.IO) {
        cacheJogo[universeId]?.let { return@withContext it }
        val info = get("https://games.roblox.com/v1/games?universeIds=$universeId", cookie)
            ?.optJSONArray("data")?.optJSONObject(0) ?: return@withContext null
        val icone = get(
            "https://thumbnails.roblox.com/v1/games/icons?universeIds=$universeId" +
                "&returnPolicy=PlaceHolder&size=512x512&format=Png&isCircular=false"
        )?.optJSONArray("data")?.optJSONObject(0)?.optString("imageUrl")?.ifBlank { null }
        val nome = info.optString("name").takeUnless { escondido(it) }
            ?: nomeDaPresenca?.takeUnless { escondido(it) }
            ?: "Roblox"
        val criador = info.optJSONObject("creator")?.optString("name")?.takeUnless { escondido(it) }
        Jogo(nome = nome, criador = criador, icone = icone)
            .also { if (nome != "Roblox") cacheJogo[universeId] = it }
    }

    suspend fun avatar(userId: Long): String? = withContext(Dispatchers.IO) {
        get("https://thumbnails.roblox.com/v1/users/avatar-headshot?userIds=$userId&size=150x150&format=Png&isCircular=false")
            ?.optJSONArray("data")?.optJSONObject(0)?.optString("imageUrl")?.ifBlank { null }
    }

    fun linkEntrar(placeId: Long, serverId: String?) =
        "https://www.roblox.com/games/start?placeId=$placeId" + (serverId?.let { "&gameInstanceId=$it" } ?: "")

    fun linkPagina(placeId: Long) = "https://www.roblox.com/games/$placeId"
}
