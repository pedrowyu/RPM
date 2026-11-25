package com.pedrowyu.rpm.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Acha o vídeo do YouTube pelo título e pelo canal, sem a API oficial:
 * busca na página de resultados e pega o primeiro ID de vídeo. Com o ID,
 * a thumbnail é um link público (i.ytimg.com), que o Discord exibe na hora.
 */
object YouTubeThumb {
    private val client = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()
    private val cache = mutableMapOf<String, String?>()
    private val ID = Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"")

    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    /** ID do vídeo (11 caracteres), ou null se não achar. */
    suspend fun videoId(titulo: String, canal: String?): String? {
        val chave = "$titulo|$canal"
        if (cache.containsKey(chave)) return cache[chave]
        val id = withContext(Dispatchers.IO) {
            runCatching {
                val q = URLEncoder.encode(listOfNotNull(titulo, canal).joinToString(" "), "UTF-8")
                val req = Request.Builder()
                    .url("https://www.youtube.com/results?search_query=$q&hl=pt-BR")
                    .header("User-Agent", UA)
                    .header("Accept-Language", "pt-BR,pt;q=0.9")
                    .header("Cookie", "CONSENT=YES+1; SOCS=CAI")
                    .build()
                client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@use null
                    ID.find(r.body?.string().orEmpty())?.groupValues?.get(1)
                }
            }.getOrNull()
        }
        cache[chave] = id
        return id
    }

    fun thumb(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
    fun watch(id: String) = "https://www.youtube.com/watch?v=$id"

    fun ehYouTube(pkg: String) = pkg.contains("youtube") && !pkg.contains("music")
}
