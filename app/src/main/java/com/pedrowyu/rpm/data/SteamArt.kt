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
                    val appId = arr.getJSONObject(0).getString("appid")
                    "https://cdn.cloudflare.steamstatic.com/steam/apps/$appId/header.jpg"
                }
            }.getOrNull()
        }
        cache[gameName] = url
        return url
    }
}
