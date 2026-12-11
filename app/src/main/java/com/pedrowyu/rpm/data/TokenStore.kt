package com.pedrowyu.rpm.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Guarda um segredo (token do Discord, sessão do Roblox) cifrado com uma chave AES do Android Keystore (a chave nunca sai do aparelho). */
class TokenStore(context: Context, arquivo: String = "auth") {
    companion object {
        /** Guardado no lugar do token no modo sem login (status pelo app do Discord do celular). */
        const val LOCAL = "rpm-local"
    }

    private val prefs = context.getSharedPreferences(arquivo, Context.MODE_PRIVATE)

    fun save(token: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val encrypted = cipher.doFinal(token.toByteArray())
        prefs.edit()
            .putString("iv", b64(cipher.iv))
            .putString("token", b64(encrypted))
            .apply()
    }

    fun get(): String? = runCatching {
        val iv = prefs.getString("iv", null) ?: return null
        val data = prefs.getString("token", null) ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, unb64(iv)))
        }
        String(cipher.doFinal(unb64(data)))
    }.getOrNull()

    fun clear() = prefs.edit().clear().apply()

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
        }.generateKey()
    }

    private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)

    private companion object {
        const val ALIAS = "rpc_token_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
