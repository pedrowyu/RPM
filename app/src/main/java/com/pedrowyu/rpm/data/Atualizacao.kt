package com.pedrowyu.rpm.data

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Versão nova e novidades pelas releases do GitHub (cada versão do RPM vira uma release com o RPM.apk). */
object Atualizacao {
    private const val REPO = "pedrowyu/RPM"
    private const val API = "https://api.github.com/repos/$REPO/releases"
    /** Link direto do APK da release mais recente (o GitHub redireciona para o arquivo). */
    const val APK = "https://github.com/$REPO/releases/latest/download/RPM.apk"

    /** [codigo] é o número da versão para comparar (4.1 → 40100; 4.1.2 → 40102). */
    data class Versao(val nome: String, val codigo: Long)
    data class Nota(val versao: String, val itens: List<String>, val itensEn: List<String>)

    private val client = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

    private fun numero(nome: String): Long {
        val p = nome.trim().removePrefix("v").split('.', '-', ' ').map { it.toIntOrNull() ?: 0 } + listOf(0, 0, 0)
        return p[0] * 10_000L + p[1] * 100L + p[2]
    }

    fun instalada(context: Context): Versao {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val nome = info.versionName ?: "?"
        return Versao(nome, numero(nome).takeIf { it > 0 } ?: PackageInfoCompat.getLongVersionCode(info))
    }

    private fun baixar(url: String): String? = runCatching {
        client.newCall(
            Request.Builder().url(url).header("Accept", "application/vnd.github+json").header("User-Agent", "RPM-Android").build()
        ).execute().use { if (it.isSuccessful) it.body?.string() else null }
    }.getOrNull()

    /** Só releases publicadas, estáveis e com o RPM.apk anexado. */
    private fun valida(o: JSONObject): Boolean {
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return false
        val assets = o.optJSONArray("assets") ?: return false
        return (0 until assets.length()).any { assets.getJSONObject(it).optString("name") == "RPM.apk" }
    }

    /** A release mais recente, se for mais nova que a instalada. */
    suspend fun novaVersao(context: Context): Versao? = withContext(Dispatchers.IO) {
        val o = baixar("$API/latest")?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@withContext null
        if (!valida(o)) return@withContext null
        val nome = o.optString("tag_name").removePrefix("v")
        Versao(nome, numero(nome)).takeIf { it.codigo > instalada(context).codigo }
    }

    /** Novidades de cada versão: as linhas "- …" do texto de cada release. */
    suspend fun novidades(): List<Nota> = withContext(Dispatchers.IO) {
        val arr = baixar("$API?per_page=30")?.let { runCatching { JSONArray(it) }.getOrNull() } ?: return@withContext emptyList()
        (0 until arr.length()).map { arr.getJSONObject(it) }.filter(::valida).map { o ->
            val itens = o.optString("body").lines()
                .map { it.trim() }
                .filter { it.startsWith("- ") || it.startsWith("* ") }
                .map { it.drop(2).trim() }
            Nota(o.optString("tag_name").removePrefix("v"), itens, emptyList())
        }
    }
}
