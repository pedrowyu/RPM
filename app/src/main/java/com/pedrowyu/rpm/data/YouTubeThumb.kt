package com.pedrowyu.rpm.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Descobre qual vídeo do YouTube está tocando e monta a thumbnail.
 * Fontes, em ordem:
 *  1) o ID que o próprio app do YouTube passa na sessão de mídia;
 *  2) a YouTube Data API v3, se a pessoa colocou uma chave em Ajustes;
 *  3) a página de resultados do YouTube (computador e celular), sem API.
 */
object YouTubeThumb {
    private val client = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build()
    private val cache = mutableMapOf<String, String?>()
    private val ID = Regex("^[A-Za-z0-9_-]{11}$")
    private val ID_NA_PAGINA = Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"")
    private val ID_NO_LINK = Regex("(?:v=|youtu\\.be/|/shorts/)([A-Za-z0-9_-]{11})")

    private const val UA_PC =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val UA_CEL =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    data class Resultado(val id: String?, val diag: String)

    fun ehYouTube(pkg: String) = pkg.contains("youtube") && !pkg.contains("music")

    suspend fun achar(titulo: String, canal: String?, mediaId: String?, apiKey: String): Resultado {
        // 1) ID direto da sessão de mídia
        mediaId?.let { m ->
            if (ID.matches(m)) return Resultado(m, "id pela sessão")
            ID_NO_LINK.find(m)?.let { return Resultado(it.groupValues[1], "id pelo link da sessão") }
        }

        val chave = "$titulo|$canal"
        cache[chave]?.let { return Resultado(it, "id (cache)") }

        val q = listOfNotNull(titulo, canal).joinToString(" ")
        val falhas = mutableListOf<String>()

        // 2) API oficial (opcional)
        if (apiKey.isNotBlank()) {
            val r = runCatching { api(q, apiKey) }
            r.getOrNull()?.let { cache[chave] = it; return Resultado(it, "id pela API") }
            falhas += "api(${r.exceptionOrNull()?.message?.take(40) ?: "vazio"})"
        }

        // 3) Página de resultados, computador e celular
        for ((nome, host, ua) in listOf(
            Triple("site", "www.youtube.com", UA_PC),
            Triple("m.site", "m.youtube.com", UA_CEL),
        )) {
            val r = runCatching { pagina(host, ua, q) }
            r.getOrNull()?.let { cache[chave] = it; return Resultado(it, "id pela busca ($nome)") }
            falhas += "$nome(${r.exceptionOrNull()?.message?.take(40) ?: "sem vídeo"})"
        }
        return Resultado(null, "id não achado: " + falhas.joinToString(" "))
    }

    private suspend fun api(q: String, key: String): String? = withContext(Dispatchers.IO) {
        val url = "https://www.googleapis.com/youtube/v3/search?part=id&type=video&maxResults=1&q=" +
            URLEncoder.encode(q, "UTF-8") + "&key=" + URLEncoder.encode(key, "UTF-8")
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code}" }
            JSONObject(r.body!!.string()).optJSONArray("items")?.optJSONObject(0)
                ?.optJSONObject("id")?.optString("videoId")?.ifBlank { null }
        }
    }

    private suspend fun pagina(host: String, ua: String, q: String): String? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://$host/results?search_query=" + URLEncoder.encode(q, "UTF-8") + "&hl=pt-BR&gl=BR")
            .header("User-Agent", ua)
            .header("Accept-Language", "pt-BR,pt;q=0.9")
            .header("Cookie", "CONSENT=YES+1; SOCS=CAI")
            .build()
        client.newCall(req).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code}" }
            ID_NA_PAGINA.find(r.body?.string().orEmpty())?.groupValues?.get(1)
        }
    }

    /**
     * Thumbnail quadrada 1000x1000 sem cortar. Usa a versão em alta (maxres) quando
     * existe; senão a hq, recortando as faixas pretas que ela já traz.
     */
    suspend fun thumbQuadrada(id: String): String {
        val maxres = "https://i.ytimg.com/vi/$id/maxresdefault.jpg"
        return if (GameArt.existe(maxres)) GameArt.quadrado(maxres)
        else GameArt.quadrado("https://i.ytimg.com/vi/$id/hqdefault.jpg", intArrayOf(0, 45, 480, 270))
    }

    fun watch(id: String) = "https://www.youtube.com/watch?v=$id"
}
