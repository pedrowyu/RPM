package com.pedrowyu.rpm.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Capa de álbum por link, para quando o app de música manda só a imagem
 * (que só o dono do aplicativo do RPM consegue hospedar). Usa as buscas
 * públicas do iTunes e do Deezer, que não pedem chave.
 */
object MusicArt {
    private val client = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build()
    private val cache = mutableMapOf<String, String?>()

    private fun get(url: String): JSONObject? = runCatching {
        client.newCall(Request.Builder().url(url).header("User-Agent", GameArt.UA).build()).execute().use {
            if (it.isSuccessful) JSONObject(it.body!!.string()) else null
        }
    }.getOrNull()

    suspend fun capa(titulo: String, artista: String?): String? = withContext(Dispatchers.IO) {
        val chave = "$titulo|$artista"
        if (cache.containsKey(chave)) return@withContext cache[chave]
        // "LKZ na Voz, Slow GM" -> usa o primeiro artista na busca
        val art = artista?.split(",", "&", " feat", " ft.")?.firstOrNull()?.trim()
        val termo = URLEncoder.encode(listOfNotNull(art, titulo).joinToString(" "), "UTF-8")

        val itunes = get("https://itunes.apple.com/search?term=$termo&entity=song&limit=5&country=BR")
            ?.optJSONArray("results")?.let { r ->
                (0 until r.length()).map { r.getJSONObject(it) }
                    .firstOrNull { AniList.parecido(it.optString("trackName"), titulo) }
                    ?.optString("artworkUrl100")?.ifBlank { null }
                    ?.replace("100x100bb", "1000x1000bb")
            }
        val achado = itunes ?: get("https://api.deezer.com/search?q=$termo&limit=5")
            ?.optJSONArray("data")?.let { r ->
                (0 until r.length()).map { r.getJSONObject(it) }
                    .firstOrNull { AniList.parecido(it.optString("title"), titulo) }
                    ?.optJSONObject("album")?.optString("cover_xl")?.ifBlank { null }
            }
        cache[chave] = achado
        achado
    }
}
