package com.pedrowyu.rpm.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * AniList: base pública de animes e mangás (GraphQL, sem chave).
 * Dá a capa oficial, o nome certo do anime e, para mangás, o que a pessoa
 * está lendo quando o leitor (Mihon e forks) sincroniza com o AniList.
 */
object AniList {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    private val JSON = "application/json".toMediaType()

    data class Obra(
        val titulo: String,
        val capa: String?,
        val total: Int?,          // episódios ou capítulos
        val url: String?,
        val nomes: List<String>,  // todos os títulos conhecidos, para conferir o acerto
    )

    data class Leitura(val obra: Obra, val progresso: Int, val atualizado: Long)

    private suspend fun consultar(query: String, vars: JSONObject): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val corpo = JSONObject().put("query", query).put("variables", vars).toString()
            val req = Request.Builder().url("https://graphql.anilist.co")
                .header("Accept", "application/json")
                .post(corpo.toRequestBody(JSON)).build()
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) null else JSONObject(r.body!!.string()).optJSONObject("data")
            }
        }.getOrNull()
    }

    private fun obra(m: JSONObject): Obra {
        val t = m.optJSONObject("title")
        val nomes = buildList {
            listOf("english", "romaji", "userPreferred", "native").forEach { k ->
                t?.optString(k)?.takeIf { it.isNotBlank() && it != "null" }?.let { add(it) }
            }
            m.optJSONArray("synonyms")?.let { a -> for (i in 0 until a.length()) a.optString(i).takeIf { it.isNotBlank() }?.let { add(it) } }
        }.distinct()
        val capa = m.optJSONObject("coverImage")?.let { c ->
            c.optString("extraLarge").ifBlank { c.optString("large") }.ifBlank { null }
        }
        val total = listOf("episodes", "chapters").firstNotNullOfOrNull { k ->
            if (m.has(k) && !m.isNull(k)) m.optInt(k).takeIf { it > 0 } else null
        }
        return Obra(
            titulo = nomes.firstOrNull() ?: "Anime",
            capa = capa,
            total = total,
            url = m.optString("siteUrl").ifBlank { null },
            nomes = nomes,
        )
    }

    private const val CAMPOS = "title{english romaji userPreferred native} synonyms coverImage{extraLarge large} siteUrl"

    private val cacheAnime = mutableMapOf<String, Obra?>()

    /** Procura um anime pelo nome. Só aceita se o nome realmente bater com algum título. */
    suspend fun anime(busca: String): Obra? {
        val chave = busca.lowercase().trim()
        if (chave.length < 2) return null
        if (cacheAnime.containsKey(chave)) return cacheAnime[chave]
        val q = "query(\$s:String){Page(perPage:5){media(search:\$s,type:ANIME){$CAMPOS episodes}}}"
        val lista = consultar(q, JSONObject().put("s", busca))
            ?.optJSONObject("Page")?.optJSONArray("media")
        var achado: Obra? = null
        if (lista != null) for (i in 0 until lista.length()) {
            val o = obra(lista.getJSONObject(i))
            if (o.nomes.any { parecido(it, busca) }) { achado = o; break }
        }
        cacheAnime[chave] = achado
        return achado
    }

    /** Mangá lido mais recentemente pela pessoa (lista "Lendo", pela atualização mais nova). */
    suspend fun mangaAtual(usuario: String): Leitura? {
        val q = "query(\$u:String){MediaListCollection(userName:\$u,type:MANGA,status_in:[CURRENT,REPEATING],sort:UPDATED_TIME_DESC)" +
            "{lists{entries{progress updatedAt media{$CAMPOS chapters}}}}}"
        val listas = consultar(q, JSONObject().put("u", usuario))
            ?.optJSONObject("MediaListCollection")?.optJSONArray("lists") ?: return null
        var melhor: Leitura? = null
        for (i in 0 until listas.length()) {
            val entradas = listas.getJSONObject(i).optJSONArray("entries") ?: continue
            for (k in 0 until entradas.length()) {
                val e = entradas.getJSONObject(k)
                val l = Leitura(obra(e.getJSONObject("media")), e.optInt("progress"), e.optLong("updatedAt"))
                if (melhor == null || l.atualizado > melhor.atualizado) melhor = l
            }
        }
        return melhor
    }

    /** Confere se o usuário existe (para a tela de Mangás). */
    suspend fun existe(usuario: String): Boolean =
        consultar("query(\$u:String){User(name:\$u){id}}", JSONObject().put("u", usuario))
            ?.optJSONObject("User") != null

    private fun norm(s: String) = DiscordCatalog.normaliza(s)

    /** Um contém o outro, ou a maioria das palavras coincide. */
    fun parecido(a: String, b: String): Boolean {
        val x = norm(a); val y = norm(b)
        if (x.isEmpty() || y.isEmpty()) return false
        if (x == y || (x.length >= 4 && y.contains(x)) || (y.length >= 4 && x.contains(y))) return true
        val tx = x.split(' ').filter { it.length > 1 }.toSet()
        val ty = y.split(' ').filter { it.length > 1 }.toSet()
        if (tx.isEmpty() || ty.isEmpty()) return false
        val comum = tx.intersect(ty).size.toDouble()
        return comum / minOf(tx.size, ty.size) >= 0.7
    }
}
