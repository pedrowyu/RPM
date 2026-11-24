package com.pedrowyu.rpm.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class DiscordUser(
    val id: String,
    val username: String,
    val globalName: String?,
    val avatar: String?,
) {
    val displayName: String get() = globalName ?: username

    val avatarUrl: String
        get() = if (avatar != null) {
            val ext = if (avatar.startsWith("a_")) "gif" else "png"
            "https://cdn.discordapp.com/avatars/$id/$avatar.$ext?size=256"
        } else {
            "https://cdn.discordapp.com/embed/avatars/${((id.toLongOrNull() ?: 0L) shr 22) % 6}.png"
        }
}

object DiscordApi {
    class InvalidToken : Exception("Token inválido")

    private val client = OkHttpClient()

    /** Busca o perfil da conta logada (nome e avatar para a tela inicial). */
    suspend fun me(token: String): DiscordUser = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://discord.com/api/v10/users/@me")
            .header("Authorization", token)
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 401) throw InvalidToken()
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val json = JSONObject(response.body!!.string())
            DiscordUser(
                id = json.getString("id"),
                username = json.getString("username"),
                globalName = json.str("global_name"),
                avatar = json.str("avatar"),
            )
        }
    }

    private fun JSONObject.str(key: String): String? =
        if (isNull(key)) null else optString(key).ifBlank { null }
}
