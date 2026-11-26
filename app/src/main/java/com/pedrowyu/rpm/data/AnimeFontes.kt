package com.pedrowyu.rpm.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Outras bases públicas de anime, sem chave, usadas quando o AniList não acha:
 * MyAnimeList (pela API Jikan) e Kitsu. Devolvem no mesmo formato do AniList.
 */
object AnimeFontes {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    private val cache = mutableMapOf<String, AniList.Obra?>()

    private fun get(url: String): JSONObject? = runCatching {
        client.newCall(Request.Builder().url(url).header("User-Agent", GameArt.UA).build()).execute().use {
            if (it.isSuccessful) JSONObject(it.body!!.string()) else null
        }
    }.getOrNull()

    /** Procura no MyAnimeList e depois no Kitsu; só aceita se o nome bater. */
    suspend fun anime(busca: String): AniList.Obra? = withContext(Dispatchers.IO) {
        val chave = busca.lowercase().trim()
        if (chave.length < 2) return@withContext null
        if (cache.containsKey(chave)) return@withContext cache[chave]
        val q = URLEncoder.encode(busca, "UTF-8")
        val achado = jikan(q, busca) ?: kitsu(q, busca)
        cache[chave] = achado
        achado
    }

    private fun jikan(q: String, busca: String): AniList.Obra? {
        val dados = get("https://api.jikan.moe/v4/anime?q=$q&limit=5")?.optJSONArray("data") ?: return null
        for (i in 0 until dados.length()) {
            val a = dados.getJSONObject(i)
            val nomes = buildList {
                listOf("title_english", "title", "title_japanese").forEach { k ->
                    a.optString(k).takeIf { it.isNotBlank() && it != "null" }?.let { add(it) }
                }
                a.optJSONArray("titles")?.let { t ->
                    for (k in 0 until t.length()) t.optJSONObject(k)?.optString("title")?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }.distinct()
            if (nomes.none { AniList.parecido(it, busca) }) continue
            val img = a.optJSONObject("images")?.optJSONObject("jpg")
            return AniList.Obra(
                titulo = nomes.first(),
                capa = img?.optString("large_image_url")?.ifBlank { null } ?: img?.optString("image_url")?.ifBlank { null },
                total = a.optInt("episodes").takeIf { it > 0 },
                url = a.optString("url").ifBlank { null },
                nomes = nomes,
            )
        }
        return null
    }

    private fun kitsu(q: String, busca: String): AniList.Obra? {
        val dados = get("https://kitsu.io/api/edge/anime?filter%5Btext%5D=$q&page%5Blimit%5D=5")?.optJSONArray("data") ?: return null
        for (i in 0 until dados.length()) {
            val item = dados.getJSONObject(i)
            val at = item.optJSONObject("attributes") ?: continue
            val nomes = buildList {
                at.optString("canonicalTitle").takeIf { it.isNotBlank() }?.let { add(it) }
                at.optJSONObject("titles")?.let { t -> t.keys().forEach { k -> t.optString(k).takeIf { it.isNotBlank() }?.let { add(it) } } }
                at.optJSONArray("abbreviatedTitles")?.let { t -> for (k in 0 until t.length()) t.optString(k).takeIf { it.isNotBlank() }?.let { add(it) } }
            }.distinct()
            if (nomes.none { AniList.parecido(it, busca) }) continue
            val poster = at.optJSONObject("posterImage")
            return AniList.Obra(
                titulo = nomes.first(),
                capa = poster?.optString("large")?.ifBlank { null } ?: poster?.optString("original")?.ifBlank { null },
                total = at.optInt("episodeCount").takeIf { it > 0 },
                url = "https://kitsu.io/anime/" + item.optString("id"),
                nomes = nomes,
            )
        }
        return null
    }
}
