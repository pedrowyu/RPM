package com.pedrowyu.rpm.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder

/**
 * Descobre a capa oficial de um jogo na Steam a partir do nome.
 * Cobre a maioria dos jogos de PC, Xbox e PlayStation que têm versão na Steam.
 */
object SteamArt {
    private val client = OkHttpClient()
    private val cache = mutableMapOf<String, String?>()

    private fun normaliza(s: String) =
        s.lowercase().replace(Regex("[^a-z0-9 ]"), "").replace(Regex(" +"), " ").trim()

    suspend fun headerUrl(gameName: String): String? {
        cache[gameName]?.let { return it }
        if (cache.containsKey(gameName)) return null

        val url = withContext(Dispatchers.IO) {
            runCatching {
                val q = URLEncoder.encode(gameName, "UTF-8")
                val request = Request.Builder()
                    .url("https://steamcommunity.com/actions/SearchApps/$q")
                    .header("User-Agent", "Mozilla/5.0")
                    .build()
                client.newCall(request).execute().use { r ->
                    if (!r.isSuccessful) return@use null
                    val arr = JSONArray(r.body?.string().orEmpty())
                    if (arr.length() == 0) return@use null

                    // Só aceita resultado exato ou que comece com o nome, para não
                    // trazer capa errada (ex.: "Ruined King" ao buscar League of Legends).
                    val alvo = normaliza(gameName)
                    var escolhido: String? = null
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val nome = normaliza(item.optString("name"))
                        if (nome == alvo) { escolhido = item.getString("appid"); break }
                        if (escolhido == null && nome.startsWith(alvo)) escolhido = item.getString("appid")
                    }
                    val appId = escolhido ?: return@use null
                    "https://cdn.cloudflare.steamstatic.com/steam/apps/$appId/header.jpg"
                }
            }.getOrNull()
        }
        cache[gameName] = url
        return url
    }
}
