package com.pedrowyu.rpm.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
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
    // Na página o ID pode vir puro, com \" ou com \x22 (dados dentro de texto JavaScript).
    private val ID_NA_PAGINA = Regex("""(?:"|\\"|\\x22)videoId(?:"|\\"|\\x22):(?:"|\\"|\\x22)([A-Za-z0-9_-]{11})""")
    private val ID_NO_LINK = Regex("(?:v=|youtu\\.be/|/shorts/)([A-Za-z0-9_-]{11})")

    private const val UA_PC =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val UA_CEL =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    data class Resultado(val id: String?, val diag: String)

    fun ehYouTube(pkg: String) = pkg.contains("youtube") && !pkg.contains("music")

    suspend fun achar(titulo: String, canal: String?, mediaId: String?, apiKey: String, mediaUri: String? = null): Resultado {
        // 1) ID direto da sessão de mídia
        for (m in listOfNotNull(mediaId, mediaUri)) {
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

        // 3) API interna do site (a mesma que o youtube.com usa), responde JSON limpo
        run {
            val r = runCatching { innertube(q) }
            r.getOrNull()?.let { cache[chave] = it; return Resultado(it, "id pela busca interna") }
            falhas += "interna(${r.exceptionOrNull()?.message?.take(40) ?: "sem vídeo"})"
        }

        // 4) Página de resultados, computador e celular
        for ((nome, host, ua) in listOf(
            Triple("site", "www.youtube.com", UA_PC),
            Triple("m.site", "m.youtube.com", UA_CEL),
        )) {
            val r = runCatching { pagina(host, ua, q) }
            r.getOrNull()?.let { cache[chave] = it; return Resultado(it, "id pela busca ($nome)") }
            falhas += "$nome(${r.exceptionOrNull()?.message?.take(40) ?: "sem vídeo"})"
        }
        // 5) Espelhos públicos do YouTube (Invidious e Piped)
        run {
            val r = runCatching { espelhos(q) }
            r.getOrNull()?.let { cache[chave] = it; return Resultado(it, "id por espelho") }
            falhas += "espelhos(${r.exceptionOrNull()?.message?.take(30) ?: "sem vídeo"})"
        }
        return Resultado(null, "id não achado: " + falhas.joinToString(" "))
    }

    private suspend fun innertube(q: String): String? = withContext(Dispatchers.IO) {
        val corpo = JSONObject()
            .put("context", JSONObject().put("client", JSONObject()
                .put("clientName", "WEB")
                .put("clientVersion", "2.20241120.01.00")
                .put("hl", "pt").put("gl", "BR")))
            .put("query", q)
            .put("params", "EgIQAQ==") // filtro: só vídeos
        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", UA_PC)
            .header("Origin", "https://www.youtube.com")
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", "2.20241120.01.00")
            .post(corpo.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code}" }
            ID_NA_PAGINA.find(r.body?.string().orEmpty())?.groupValues?.get(1)
        }
    }

    private suspend fun espelhos(q: String): String? = withContext(Dispatchers.IO) {
        val e = URLEncoder.encode(q, "UTF-8")
        runCatching {
            client.newCall(Request.Builder()
                .url("https://inv.nadeko.net/api/v1/search?q=$e&type=video&fields=videoId")
                .header("User-Agent", UA_PC).build()).execute().use { r ->
                if (r.isSuccessful) JSONArray(r.body!!.string()).optJSONObject(0)?.optString("videoId")?.ifBlank { null } else null
            }
        }.getOrNull()?.let { return@withContext it }
        runCatching {
            client.newCall(Request.Builder()
                .url("https://pipedapi.kavin.rocks/search?q=$e&filter=videos")
                .header("User-Agent", UA_PC).build()).execute().use { r ->
                if (!r.isSuccessful) return@use null
                val url = JSONObject(r.body!!.string()).optJSONArray("items")?.optJSONObject(0)?.optString("url")
                url?.let { ID_NO_LINK.find(it)?.groupValues?.get(1) }
            }
        }.getOrNull()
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
