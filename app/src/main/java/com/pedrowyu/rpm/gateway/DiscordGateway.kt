package com.pedrowyu.rpm.gateway

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import com.pedrowyu.rpm.data.DiscordApi
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.random.Random

/**
 * Conexão com o gateway do Discord só para presença.
 * Cuida de heartbeat, IDENTIFY, RESUME, reconexão com backoff e reenvio da presença.
 */
class DiscordGateway(
    private val token: String,
    private val scope: CoroutineScope,
    private val onStatus: (text: String, online: Boolean) -> Unit,
    private val onFatal: (String) -> Unit,
) : SaidaPresenca {
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var socket: WebSocket? = null
    private var generation = 0
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var attempts = 0

    @Volatile private var ackReceived = true
    @Volatile private var ready = false
    @Volatile private var stopped = false
    @Volatile private var seq: Int? = null
    @Volatile private var sessionId: String? = null
    @Volatile private var resumeUrl: String? = null
    @Volatile private var presence: JSONObject = presencePayload(null)

    override fun connect() {
        stopped = false
        open(resume = false)
    }

    override fun setPresence(activity: RpcActivity?) {
        presence = presencePayload(activity)
        if (ready) send(3, presence)
    }

    override fun close() {
        stopped = true
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        socket?.close(1000, "bye")
        socket = null
    }

    @Synchronized
    private fun open(resume: Boolean) {
        heartbeatJob?.cancel()
        socket?.cancel()
        ready = false
        val gen = ++generation
        val base = resumeUrl.takeIf { resume } ?: DEFAULT_URL
        onStatus(if (resume) "Reconectando…" else "Conectando…", false)

        val request = Request.Builder().url("$base/?v=10&encoding=json")
            .header("User-Agent", DiscordApi.UA_ANDROID)
            .build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (gen == generation) runCatching { handle(JSONObject(text), resume) }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                if (gen == generation) onDisconnected(code)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (gen == generation) onDisconnected(null)
            }
        })
    }

    private fun handle(msg: JSONObject, resume: Boolean) {
        if (!msg.isNull("s")) seq = msg.getInt("s")

        when (msg.getInt("op")) {
            OP_HELLO -> {
                val interval = msg.getJSONObject("d").getLong("heartbeat_interval")
                startHeartbeat(interval)
                if (resume && sessionId != null) sendResume() else sendIdentify()
            }
            OP_HEARTBEAT_ACK -> ackReceived = true
            OP_HEARTBEAT -> sendHeartbeat()
            OP_RECONNECT -> reconnect(resume = true)
            OP_INVALID_SESSION -> {
                val canResume = msg.optBoolean("d", false)
                if (!canResume) { sessionId = null; seq = null }
                reconnect(resume = canResume, delayMs = Random.nextLong(1_000, 5_000))
            }
            OP_DISPATCH -> when (msg.optString("t")) {
                "READY" -> {
                    val d = msg.getJSONObject("d")
                    sessionId = d.getString("session_id")
                    resumeUrl = d.optString("resume_gateway_url").ifBlank { null }
                    val user = d.optJSONObject("user")?.optString("username") ?: "?"
                    onReady("Conectado como $user")
                }
                "RESUMED" -> onReady("Conexão retomada")
            }
        }
    }

    private fun onReady(text: String) {
        ready = true
        attempts = 0
        onStatus(text, true)
        send(3, presence)
    }

    private fun startHeartbeat(interval: Long) {
        heartbeatJob?.cancel()
        ackReceived = true
        heartbeatJob = scope.launch {
            delay((interval * Random.nextDouble()).toLong())
            while (isActive) {
                if (!ackReceived) {           // conexão "zumbi": reconecta
                    reconnect(resume = true)
                    return@launch
                }
                ackReceived = false
                sendHeartbeat()
                delay(interval)
            }
        }
    }

    private fun onDisconnected(code: Int?) {
        ready = false
        heartbeatJob?.cancel()
        if (stopped) return

        if (code != null && code in FATAL_CODES) {
            stopped = true
            onFatal(if (code == 4004) "Token inválido. Faça login de novo." else "Discord recusou a conexão ($code).")
            return
        }
        if (code != null && code in NO_RESUME_CODES) { sessionId = null; seq = null }

        attempts++
        val backoff = min(60_000L, 1_000L shl min(attempts, 6))
        onStatus("Sem conexão. Tentando de novo em ${backoff / 1000}s…", false)
        reconnect(resume = sessionId != null, delayMs = backoff)
    }

    private fun reconnect(resume: Boolean, delayMs: Long = 0) {
        if (stopped) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            open(resume)
        }
    }

    private fun send(op: Int, d: Any?) {
        socket?.send(JSONObject().put("op", op).put("d", d ?: JSONObject.NULL).toString())
    }

    private fun sendHeartbeat() = send(OP_HEARTBEAT, seq)

    private fun sendIdentify() = send(
        OP_IDENTIFY,
        JSONObject()
            .put("token", token)
            // Mesma identidade do REST (versão/build/UUIDs): trocar de cliente
            // entre gateway e external-assets derruba a sessão com 401.
            .put("properties", DiscordApi.identidadeAndroid())
            .put("compress", false)
            .put("presence", presence)
    )

    private fun sendResume() = send(
        OP_RESUME,
        JSONObject()
            .put("token", token)
            .put("session_id", sessionId)
            .put("seq", seq ?: JSONObject.NULL)
    )

    private companion object {
        const val DEFAULT_URL = "wss://gateway.discord.gg"
        const val OP_DISPATCH = 0
        const val OP_HEARTBEAT = 1
        const val OP_IDENTIFY = 2
        const val OP_RESUME = 6
        const val OP_RECONNECT = 7
        const val OP_INVALID_SESSION = 9
        const val OP_HELLO = 10
        const val OP_HEARTBEAT_ACK = 11

        val FATAL_CODES = setOf(4004, 4010, 4011, 4012, 4013, 4014)
        val NO_RESUME_CODES = setOf(4007, 4009)
    }
}
