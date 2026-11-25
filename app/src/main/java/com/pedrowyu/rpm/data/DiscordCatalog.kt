package com.pedrowyu.rpm.data

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.text.Normalizer
import java.util.concurrent.TimeUnit

/**
 * Catálogo público de jogos que o Discord reconhece (o mesmo que ele usa para
 * detectar jogos no PC). Cada jogo tem o ícone quadrado oficial, igual ao que
 * aparece no RPC dos jogos de verdade. Baixa uma vez e guarda por 7 dias.
 */
object DiscordCatalog {
    private const val URL = "https://discord.com/api/v9/applications/detectable"
    private const val VALIDADE = 7L * 24 * 60 * 60 * 1000

    private val client = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()
    private val trava = Mutex()
    private var mapa: Map<String, Pair<String, String>>? = null   // nome normalizado -> (id, ícone)

    fun normaliza(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
            .lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex(" +"), " ").trim()

    /** URL do ícone oficial (quadrado) para o primeiro nome que existir no catálogo. */
    suspend fun icone(context: Context, nomes: List<String>, tamanho: Int = 1024): String? {
        val m = carregar(context) ?: return null
        for (n in nomes) {
            m[normaliza(n)]?.let { (id, hash) ->
                return "https://cdn.discordapp.com/app-icons/$id/$hash.png?size=$tamanho"
            }
        }
        return null
    }

    private suspend fun carregar(context: Context): Map<String, Pair<String, String>>? = trava.withLock {
        mapa?.let { return it }
        withContext(Dispatchers.IO) {
            val arq = File(context.filesDir, "detectable.tsv")
            if (!arq.exists() || System.currentTimeMillis() - arq.lastModified() > VALIDADE) {
                runCatching { baixar(arq) }
            }
            if (!arq.exists()) return@withContext null
            val resultado = HashMap<String, Pair<String, String>>()
            arq.forEachLine { linha ->
                val p = linha.split('\t')
                if (p.size == 3 && !resultado.containsKey(p[0])) resultado[p[0]] = p[1] to p[2]
            }
            resultado.also { mapa = it }
        }
    }

    /** Lê o JSON em fluxo (são vários MB) e guarda só nome, id e ícone. */
    private fun baixar(destino: File) {
        val tmp = File(destino.path + ".tmp")
        client.newCall(Request.Builder().url(URL).header("User-Agent", "Mozilla/5.0 RPM").build()).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code}" }
            tmp.bufferedWriter().use { out ->
                JsonReader(r.body!!.charStream()).use { j ->
                    j.beginArray()
                    while (j.hasNext()) {
                        var id: String? = null
                        var nome: String? = null
                        var icone: String? = null
                        val apelidos = mutableListOf<String>()
                        j.beginObject()
                        while (j.hasNext()) {
                            when (j.nextName()) {
                                "id" -> id = j.nextString()
                                "name" -> nome = j.nextString()
                                "icon_hash" -> if (j.peek() == JsonToken.NULL) j.nextNull() else icone = j.nextString()
                                "aliases" -> if (j.peek() == JsonToken.BEGIN_ARRAY) {
                                    j.beginArray()
                                    while (j.hasNext()) {
                                        if (j.peek() == JsonToken.STRING) apelidos += j.nextString() else j.skipValue()
                                    }
                                    j.endArray()
                                } else j.skipValue()
                                else -> j.skipValue()
                            }
                        }
                        j.endObject()
                        if (id != null && nome != null && icone != null) {
                            (listOf(nome) + apelidos).forEach { n ->
                                val k = normaliza(n)
                                if (k.isNotEmpty()) out.write("$k\t$id\t$icone\n")
                            }
                        }
                    }
                    j.endArray()
                }
            }
        }
        tmp.renameTo(destino)
    }
}
