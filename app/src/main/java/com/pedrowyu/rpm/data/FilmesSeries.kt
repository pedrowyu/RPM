package com.pedrowyu.rpm.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Filmes e séries para apps que não mandam o nome do que está passando (ex.: Seekee).
 * Séries pelo TVmaze (capa e nome do episódio) e filmes pelo catálogo do iTunes.
 * Os dois são públicos e não pedem chave.
 */
object FilmesSeries {
    data class Resultado(val titulo: String, val capa: String?, val detalhe: String?, val link: String?, val diag: String)

    private val client = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build()
    private val cache = mutableMapOf<String, Resultado?>()

    private fun get(url: String): String? = runCatching {
        client.newCall(Request.Builder().url(url).header("User-Agent", GameArt.UA).build()).execute().use {
            if (it.isSuccessful) it.body?.string() else null
        }
    }.getOrNull()

    private fun enc(s: String) = URLEncoder.encode(s.trim(), "UTF-8")

    suspend fun buscar(nome: String, serie: Boolean, temporada: Int?, episodio: Int?, strict: Boolean = false): Resultado? = withContext(Dispatchers.IO) {
        val chave = "$nome|$serie|$temporada|$episodio|$strict"
        if (cache.containsKey(chave)) return@withContext cache[chave]
        val r = if (strict) {
            if (serie) serie(nome, temporada, episodio, true) else filme(nome, true)
        } else if (serie) serie(nome, temporada, episodio) ?: filme(nome) else filme(nome) ?: serie(nome, temporada, episodio)
        cache[chave] = r
        r
    }

    private fun serie(nome: String, t: Int?, e: Int?, strict: Boolean = false): Resultado? {
        val show = get("https://api.tvmaze.com/singlesearch/shows?q=${enc(nome)}")?.let { runCatching { JSONObject(it) }.getOrNull() }
            ?: return null
        val titulo = show.optString("name").ifBlank { nome }
        if (strict && !ActivityEngine.sameTitle(show.optString("name"), nome)) return null
        val img = show.optJSONObject("image")?.let { it.optString("original").ifBlank { it.optString("medium") } }?.ifBlank { null }
        val id = show.optInt("id")
        var detalhe = if (t != null && e != null) "T$t:E$e" else null
        if (t != null && e != null && id > 0) {
            get("https://api.tvmaze.com/shows/$id/episodebynumber?season=$t&number=$e")
                ?.let { runCatching { JSONObject(it).optString("name") }.getOrNull() }
                ?.ifBlank { null }
                ?.let { detalhe = "T$t:E$e · $it" }
        }
        return Resultado(titulo, img, detalhe, show.optString("url").ifBlank { null }, "série no TVmaze")
    }

    private fun filme(nome: String, strict: Boolean = false): Resultado? {
        val arr = get("https://itunes.apple.com/search?term=${enc(nome)}&media=movie&entity=movie&limit=5&country=BR")
            ?.let { runCatching { JSONObject(it).optJSONArray("results") }.getOrNull() } ?: JSONArray()
        val itens = (0 until arr.length()).map { arr.getJSONObject(it) }
        val f = (if (strict) itens.firstOrNull { ActivityEngine.sameTitle(it.optString("trackName"), nome) }
            else itens.firstOrNull { AniList.parecido(it.optString("trackName"), nome) } ?: itens.firstOrNull()) ?: return null
        val capa = f.optString("artworkUrl100").ifBlank { null }?.replace("100x100bb", "600x600bb")
        val ano = f.optString("releaseDate").take(4).ifBlank { null }
        return Resultado(f.optString("trackName").ifBlank { nome }, capa, listOfNotNull("Filme", ano).joinToString(" · "),
            f.optString("trackViewUrl").ifBlank { null }, "filme no iTunes")
    }
}
