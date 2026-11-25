package com.pedrowyu.rpm.data

import android.content.Context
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

    /** Uma capa já resolvida: a versão grande (Discord, 1000x1000) e a pequena (lista do app). */
    data class Capa(val discord: String, val lista: String, val fonte: String)

    private fun wsrv(url: String, lado: Int, modo: String): String {
        val base = url.removePrefix("https://").removePrefix("http://")
        val ajuste = if (modo == "cover") "&fit=cover&a=attention" else "&fit=contain&cbg=0B0A0C"
        return "https://wsrv.nl/?url=" + URLEncoder.encode(base, "UTF-8") + "&w=$lado&h=$lado$ajuste&output=png"
    }

    /** Capa vinda de imagem em pé (caixa do jogo): preenche o quadrado. */
    private fun retrato(url: String, fonte: String) = Capa(wsrv(url, 1000, "cover"), wsrv(url, 160, "cover"), fonte)

    /** Capa vinda de imagem deitada: encaixa inteira, sem cortar. */
    private fun paisagem(url: String, fonte: String) = Capa(wsrv(url, 1000, "contain"), wsrv(url, 160, "contain"), fonte)

    /** Imagem em pé (capa de anime/mangá) preenchendo o quadrado 1000x1000. */
    fun preencher(url: String) = wsrv(url, 1000, "cover")

    /** Link colado pela pessoa: encaixa sem cortar. */
    fun personalizada(url: String) = paisagem(url, "sua imagem")

    private val playCache = mutableMapOf<String, String?>()
    private val OG_IMAGE = Regex("""<meta[^>]+property="og:image"[^>]+content="(https://play-lh\.googleusercontent\.com/[^"=]+)""")

    /** Ícone oficial do app na Play Store (quadrado). */
    suspend fun playIcon(pkg: String): String? {
        if (playCache.containsKey(pkg)) return playCache[pkg]
        val base = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("https://play.google.com/store/apps/details?id=$pkg&hl=pt_BR")
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                    .build()
                client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@use null
                    OG_IMAGE.find(r.body?.string().orEmpty())?.groupValues?.get(1)
                }
            }.getOrNull()
        }
        playCache[pkg] = base
        return base
    }

    /**
     * A melhor capa para um preset, sempre quadrada:
     * 1) ícone oficial do catálogo de jogos do Discord (o mesmo do RPC original);
     * 2) ícone do app na Play Store, para jogos de celular;
     * 3) capa em pé da Steam (ou a deitada, encaixada);
     * 4) capa da página do jogo na Wikipedia.
     */
    suspend fun capa(context: Context, p: Preset): Capa? {
        p.imageUrl?.let { return paisagem(it, "imagem fixa") }

        val nomes = listOfNotNull(p.search, p.name, p.name.removePrefix("Marvel's ").takeIf { it != p.name }).distinct()
        DiscordCatalog.icone(context, nomes, 1024)?.let { grande ->
            return Capa(grande, grande.replace("size=1024", "size=160"), "ícone oficial (Discord)")
        }

        p.packageName?.let { pkg ->
            playIcon(pkg)?.let { base -> return Capa("$base=s1000", "$base=s160", "ícone da Play Store") }
        }

        if (p.steam) steamAppId(p.searchName)?.let { id ->
            val box = steamBox(id)
            return if (existe(box)) retrato(box, "capa da Steam") else paisagem(steamHeader(id), "capa da Steam")
        }

        return wikipedia(p.searchName, p.wiki)?.let { retrato(it, "capa da Wikipedia") }
    }
}
