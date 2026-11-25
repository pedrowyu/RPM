package com.pedrowyu.rpm.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Descobre a capa de um jogo pelo nome.
 * 1) Steam: capa oficial (cobre a maioria dos jogos de PC, Xbox e PlayStation).
 * 2) Wikipedia: capa da página do jogo (Nintendo, celular e o que não está na Steam).
 */
object GameArt {
    const val UA = "RPM/1.0 (Rich Presence Mobile; https://github.com/pedrowyu/Projeto-RPM)"

    private val client = OkHttpClient()
    private val steamCache = mutableMapOf<String, String?>()
    private val wikiCache = mutableMapOf<String, String?>()

    private fun normaliza(s: String) =
        s.lowercase().replace(Regex("[^a-z0-9 ]"), "").replace(Regex(" +"), " ").trim()

    /** ID do jogo na Steam, só se o nome bater exatamente ou como começo. */
    suspend fun steamAppId(nome: String): String? {
        if (steamCache.containsKey(nome)) return steamCache[nome]
        val id = withContext(Dispatchers.IO) {
            runCatching {
                val q = URLEncoder.encode(nome, "UTF-8")
                val req = Request.Builder().url("https://steamcommunity.com/actions/SearchApps/$q")
                    .header("User-Agent", "Mozilla/5.0").build()
                client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@use null
                    val arr = JSONArray(r.body?.string().orEmpty())
                    val alvo = normaliza(nome)
                    var escolhido: String? = null
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val n = normaliza(item.optString("name"))
                        if (n == alvo) { escolhido = item.getString("appid"); break }
                        if (escolhido == null && n.startsWith(alvo)) escolhido = item.getString("appid")
                    }
                    escolhido
                }
            }.getOrNull()
        }
        steamCache[nome] = id
        return id
    }

    /** Capa da página do jogo na Wikipedia (inclui capas de jogos, que não são imagens livres). */
    suspend fun wikipedia(nome: String, busca: String? = null): String? {
        val chave = busca ?: nome
        if (wikiCache.containsKey(chave)) return wikiCache[chave]
        val tentativas = listOfNotNull(busca, "$nome video game", "$nome game", nome).distinct()
        var achado: String? = null
        for (t in tentativas) {
            achado = wikiBusca(t)
            if (achado != null) break
        }
        wikiCache[chave] = achado
        return achado
    }

    private suspend fun wikiBusca(termo: String): String? {
        val url = withContext(Dispatchers.IO) {
            runCatching {
                val q = URLEncoder.encode(termo, "UTF-8")
                val req = Request.Builder()
                    .url(
                        "https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2" +
                            "&generator=search&gsrsearch=$q&gsrlimit=1&prop=pageimages&piprop=thumbnail" +
                            "&pithumbsize=600&pilicense=any"
                    )
                    .header("User-Agent", UA)
                    .build()
                client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@use null
                    val pages = JSONObject(r.body?.string().orEmpty())
                        .optJSONObject("query")?.optJSONArray("pages") ?: return@use null
                    pages.optJSONObject(0)?.optJSONObject("thumbnail")?.optString("source")?.ifBlank { null }
                }
            }.getOrNull()
        }
        return url
    }

    /**
     * Encaixa qualquer imagem num quadrado 1000x1000 sem cortar (sobra vira fundo
     * escuro), para o Discord não "dar zoom" em imagem deitada. Usa o wsrv.nl,
     * um redimensionador público; como é só um link, funciona para todo usuário.
     * crop = (x, y, largura, altura) para recortar antes, opcional.
     */
    fun quadrado(url: String, crop: IntArray? = null): String {
        val base = url.removePrefix("https://").removePrefix("http://")
        val corte = crop?.let { "&cx=${it[0]}&cy=${it[1]}&cw=${it[2]}&ch=${it[3]}" } ?: ""
        return "https://wsrv.nl/?url=" + URLEncoder.encode(base, "UTF-8") + corte +
            "&w=1000&h=1000&fit=contain&cbg=0B0A0C&output=png"
    }

    /** Versão pequena para a lista do app (o wsrv busca do servidor, evita bloqueios de site). */
    fun miniatura(url: String): String {
        val base = url.removePrefix("https://").removePrefix("http://")
        return "https://wsrv.nl/?url=" + URLEncoder.encode(base, "UTF-8") + "&w=320&h=180&fit=cover&output=webp"
    }

    fun steamHeader(appId: String) = "https://cdn.cloudflare.steamstatic.com/steam/apps/$appId/header.jpg"

    /** Capa vertical (estilo caixa), que fica melhor no quadrado do Discord. */
    fun steamBox(appId: String) = "https://cdn.cloudflare.steamstatic.com/steam/apps/$appId/library_600x900.jpg"

    /** Confere se a imagem existe (nem todo jogo tem a capa vertical). */
    suspend fun existe(url: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(url).head().header("User-Agent", UA).build()
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    /** Capa para mostrar na lista do app. */
    suspend fun listCover(p: Preset): String? {
        p.imageUrl?.let { return it }
        if (p.steam) steamAppId(p.searchName)?.let { return steamHeader(it) }
        return wikipedia(p.searchName, p.wiki)
    }

    /** Capa para o perfil do Discord: prefere a vertical (fica bonita no quadrado). */
    suspend fun discordCover(p: Preset): String? {
        p.imageUrl?.let { return quadrado(it) }
        if (p.steam) steamAppId(p.searchName)?.let { id ->
            val box = steamBox(id)
            return quadrado(if (existe(box)) box else steamHeader(id))
        }
        return wikipedia(p.searchName, p.wiki)?.let { quadrado(it) }
    }
}
