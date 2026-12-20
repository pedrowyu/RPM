package com.pedrowyu.rpm.gateway

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Process
import com.discord.socialsdk.rpc.IDiscordRpcCallback
import com.discord.socialsdk.rpc.IDiscordRpcConnection
import com.discord.socialsdk.rpc.IDiscordRpcService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Status sem login: manda a atividade para o app do Discord instalado no celular, pelo serviço
 * que ele mesmo oferece. Aparece na conta logada no Discord, como o aplicativo do RPM, e o RPM
 * nunca vê token nenhum. As imagens vão por link direto (o Discord busca sozinho).
 */
class DiscordLocal(
    contexto: Context,
    private val applicationId: Long,
    private val scope: CoroutineScope,
    private val onStatus: (String, Boolean) -> Unit,
) : SaidaPresenca {
    private val context: Context = contexto.applicationContext
    @Volatile private var conexao: IDiscordRpcConnection? = null
    @Volatile private var ultima: RpcActivity? = null
    @Volatile private var fechado = false
    private var ligacao: ServiceConnection? = null
    private var tentativa: Job? = null

    private val retorno = object : IDiscordRpcCallback.Stub() {
        override fun onFrame(frame: String?) {
            // READY chega quando o Discord aceitou a conexão; erros vêm com "evt":"ERROR".
            val o = runCatching { JSONObject(frame ?: "") }.getOrNull() ?: return
            when (o.optString("evt")) {
                "READY" -> onStatus("Conectado pelo app do Discord", true)
                "ERROR" -> onStatus("Discord recusou: " + (o.optJSONObject("data")?.optString("message") ?: "erro"), false)
            }
        }

        override fun onClose(code: Int, message: String?) {
            conexao = null
            onStatus("App do Discord desconectou ($code)", false)
            reconectar()
        }
    }

    override fun connect() {
        fechado = false
        val alvo = acharServico()
        if (alvo == null) {
            onStatus("Instale e entre no app do Discord para usar sem login", false)
            reconectar(30_000)
            return
        }
        onStatus("Conectando ao app do Discord…", false)
        val c = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                // "connect" espera a resposta do Discord: fora da thread principal.
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val servico = IDiscordRpcService.Stub.asInterface(binder)
                        conexao = servico.connect(applicationId, "1", retorno)
                            ?: error("o Discord não abriu a conexão")
                        onStatus("Conectado pelo app do Discord", true)
                        ultima?.let { enviar(it) }
                    }.onFailure {
                        onStatus("Não deu para falar com o Discord: ${it.message}", false)
                        reconectar()
                    }
                }
            }

            // O Discord recusou (ex.: versão sem o serviço): avisa em vez de ficar "conectando".
            override fun onNullBinding(name: ComponentName?) {
                onStatus("O app do Discord recusou a conexão. Atualize o Discord pela Play Store", false)
                reconectar(30_000)
            }

            override fun onBindingDied(name: ComponentName?) {
                conexao = null
                onStatus("Conexão com o app do Discord caiu; reconectando…", false)
                reconectar()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                conexao = null
                onStatus("App do Discord fechou; reconectando…", false)
                reconectar()
            }
        }
        ligacao = c
        val ok = runCatching {
            // O serviço só aceita o pedido com o "nome do canal" (a ação) junto com o endereço.
            context.bindService(Intent(ACAO).setComponent(alvo), c, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
        if (!ok) {
            onStatus("O app do Discord não aceitou a conexão", false)
            reconectar(30_000)
            return
        }
        scope.launch {
            delay(8_000)
            if (!fechado && conexao == null) {
                onStatus("O app do Discord não respondeu. Abra o Discord uma vez e tente de novo", false)
                reconectar(10_000)
            }
        }
    }

    private fun reconectar(espera: Long = 5_000) {
        if (fechado) return
        tentativa?.cancel()
        tentativa = scope.launch {
            delay(espera)
            if (!fechado && conexao == null) {
                soltar()
                connect()
            }
        }
    }

    override fun setPresence(activity: RpcActivity?) {
        ultima = activity
        enviar(activity)
    }

    private fun enviar(a: RpcActivity?) {
        val c = conexao ?: return
        val frame = JSONObject()
            .put("cmd", "SET_ACTIVITY")
            .put("args", JSONObject().put("pid", Process.myPid()).put("activity", a?.let(::paraJson) ?: JSONObject.NULL))
            .put("nonce", UUID.randomUUID().toString())
        runCatching { c.sendFrame(frame.toString()) }.onFailure {
            conexao = null
            reconectar()
        }
    }

    private fun paraJson(a: RpcActivity): JSONObject {
        // Igual ao Lyner no modo sem login: nome no título do card e
        // instance=false; a capa vai por link https direto no large_image.
        // status_display_type: 0=name, 1=state, 2=details (card pequeno).
        // Padrão 1 (state) como antes; anime/filme pede 0 para mostrar o título.
        val o = JSONObject().put("type", a.type).put("name", a.name.take(128))
            .put("status_display_type", a.statusDisplayType ?: 1)
            .put("instance", false)
        a.details?.let { o.put("details", it.take(128)) }
        a.state?.let { o.put("state", it.take(128)) }
        if (a.startTimestamp != null || a.endTimestamp != null) {
            val t = JSONObject()
            a.startTimestamp?.let { t.put("start", it / 1000) }   // aqui o Discord quer segundos
            a.endTimestamp?.let { t.put("end", it / 1000) }
            o.put("timestamps", t)
        }
        val assets = JSONObject()
        a.largeImage?.let { assets.put("large_image", it) }
        a.largeText?.let { assets.put("large_text", it.take(128)) }
        a.smallImage?.let { assets.put("small_image", it) }
        a.smallText?.let { assets.put("small_text", it.take(128)) }
        if (assets.length() > 0) o.put("assets", assets)
        if (a.buttons.isNotEmpty()) {
            o.put("buttons", JSONArray().apply {
                a.buttons.take(2).forEach { (label, url) -> put(JSONObject().put("label", label.take(32)).put("url", url)) }
            })
        }
        return o
    }

    private fun soltar() {
        runCatching { conexao?.disconnect() }
        conexao = null
        ligacao?.let { runCatching { context.unbindService(it) } }
        ligacao = null
    }

    override fun close() {
        fechado = true
        tentativa?.cancel()
        runCatching { enviar(null) }
        soltar()
    }

    /** O serviço de status do app do Discord (estável, canary ou PTB). */
    private fun acharServico(): ComponentName? {
        val pm = context.packageManager
        for (pkg in listOf("com.discord", "com.discord.canary", "com.discord.ptb")) {
            val porAcao = runCatching {
                @Suppress("DEPRECATION")
                pm.queryIntentServices(Intent(ACAO).setPackage(pkg), PackageManager.MATCH_ALL)
                    .firstOrNull()?.serviceInfo?.let { ComponentName(it.packageName, it.name) }
            }.getOrNull()
            if (porAcao != null) return porAcao
            val porNome = runCatching {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.GET_SERVICES).services
                    ?.firstOrNull { it.exported && it.name.contains("rpc", ignoreCase = true) }
                    ?.let { ComponentName(pkg, it.name) }
            }.getOrNull()
            if (porNome != null) return porNome
        }
        return null
    }

    companion object {
        private const val ACAO = "com.discord.socialsdk.rpc.IDiscordRpcService"

        /** O app do Discord está instalado (e tem o serviço de status)? */
        fun disponivel(context: Context): Boolean = DiscordLocal(context, 0, kotlinx.coroutines.MainScope()) { _, _ -> }.acharServico() != null
    }
}
