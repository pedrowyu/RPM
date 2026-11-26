package com.pedrowyu.rpm.sdk

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import com.pedrowyu.rpm.data.TokenStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Teste do SDK oficial do Discord (Social SDK): login oficial (OAuth, sem token da conta)
 * e Rich Presence pelo caminho permitido. Todas as chamadas vão para uma thread só.
 */
object SdkOficial {
    const val APP_ID = 1575222697527607569L

    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var store: TokenStore? = null

    private val _status = MutableStateFlow("desligado")
    val status: StateFlow<String> = _status
    private val _log = MutableStateFlow(listOf<String>())
    val log: StateFlow<List<String>> = _log
    private val _logado = MutableStateFlow(false)
    val logado: StateFlow<Boolean> = _logado

    private fun anota(s: String) { _log.value = (listOf(s) + _log.value).take(12) }

    private fun naThread(bloco: () -> Unit) {
        handler?.post { runCatching(bloco).onFailure { anota("falha: ${it.message}") } }
    }

    fun ligar(context: Context) {
        if (thread != null) return
        store = TokenStore(context.applicationContext, "sdk_oficial")
        val t = HandlerThread("discord-sdk").also { it.start() }
        thread = t
        handler = Handler(t.looper)
        naThread {
            SdkNative.iniciar(APP_ID)
            anota("SDK iniciado")
            // Já tinha entrado antes? Reconecta com o token guardado.
            store?.get()?.substringBefore('|')?.takeIf { it.isNotBlank() }?.let {
                anota("reconectando com o login salvo")
                SdkNative.conectar(it.toByteArray())
            }
        }
        // O SDK só entrega as respostas quando RunCallbacks é chamado.
        val loop = object : Runnable {
            override fun run() {
                runCatching { SdkNative.rodar() }
                handler?.postDelayed(this, 50)
            }
        }
        handler?.post(loop)
    }

    fun entrar() = naThread { anota("abrindo autorização do Discord…"); SdkNative.entrar() }

    fun sair() {
        store?.clear()
        _logado.value = false
        naThread { SdkNative.limpar() }
        anota("login oficial apagado (feche e abra o app para desconectar de vez)")
    }

    fun mostrar(
        nome: String, tipo: Int, detalhes: String, estado: String,
        imagem: String, textoImagem: String, botao: String, botaoUrl: String,
    ) = naThread {
        SdkNative.atividade(
            nome.toByteArray(), tipo, detalhes.toByteArray(), estado.toByteArray(),
            imagem.toByteArray(), textoImagem.toByteArray(), System.currentTimeMillis(),
            botao.toByteArray(), botaoUrl.toByteArray(),
        )
    }

    fun limpar() = naThread { SdkNative.limpar(); anota("status limpo") }

    internal fun evento(tipo: String, a: String, b: String) {
        when (tipo) {
            "status" -> {
                _status.value = a + if (b.isNotBlank()) " · $b" else ""
                if (a == "Ready") _logado.value = true
                anota("status: ${_status.value}")
            }
            "token" -> { store?.save("$a|$b"); anota("login oficial ok") }
            "presenca" -> anota(if (a == "ok") "status enviado ✓" else "status recusado: $b")
            "erro" -> anota("erro ($a): $b")
            else -> anota("$tipo $a $b")
        }
    }
}
