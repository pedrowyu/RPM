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

/** Versão nova no site e as novidades de cada versão (site/versao.json e site/novidades.json). */
object Atualizacao {
    const val SITE = "https://rpmgg.pedrowylliank.workers.dev"
    const val APK = "$SITE/RPM.apk"

    data class Versao(val nome: String, val codigo: Long)
    data class Nota(val versao: String, val itens: List<String>, val itensEn: List<String>)

    private val client = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

    fun instalada(context: Context): Versao {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return Versao(info.versionName ?: "?", PackageInfoCompat.getLongVersionCode(info))
    }

    private fun baixar(caminho: String): String? = runCatching {
        client.newCall(Request.Builder().url("$SITE/$caminho").header("Cache-Control", "no-cache").build())
            .execute().use { if (it.isSuccessful) it.body?.string() else null }
    }.getOrNull()

    /** A versão do site, se for mais nova que a instalada. */
    suspend fun novaVersao(context: Context): Versao? = withContext(Dispatchers.IO) {
        val o = baixar("versao.json")?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@withContext null
        val site = Versao(o.optString("versao"), o.optLong("codigo", 0))
        site.takeIf { it.codigo > instalada(context).codigo }
    }

    suspend fun novidades(): List<Nota> = withContext(Dispatchers.IO) {
        val arr = baixar("novidades.json")?.let { runCatching { JSONArray(it) }.getOrNull() } ?: return@withContext emptyList()
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            fun lista(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty()
            Nota(o.optString("versao"), lista("itens"), lista("itens_en"))
        }
    }
}
