package com.pedrowyu.rpm.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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

/** Resultado de uma tentativa de login por e-mail e senha. */
/** Resposta do captcha resolvido, mandada de volta junto com o login. */
data class CaptchaResposta(val key: String, val rqtoken: String?, val sessionId: String?)

sealed interface LoginResult {
    data class Success(val token: String) : LoginResult
    /** Código de 2 etapas: quais tipos a conta aceita (app autenticador, SMS, backup). */
    data class NeedsMfa(
        val ticket: String,
        val instanceId: String?,
        val totp: Boolean,
        val sms: Boolean,
        val backup: Boolean,
    ) : LoginResult
    /** O Discord pediu captcha (hCaptcha). A pessoa resolve no app e o login é reenviado. */
    data class NeedsCaptcha(
        val sitekey: String,
        val rqdata: String?,
        val rqtoken: String?,
        val sessionId: String?,
    ) : LoginResult
    data class InvalidCredentials(val message: String) : LoginResult
    data class Error(val message: String) : LoginResult
}

object DiscordApi {
    class InvalidToken : Exception("Token inválido")

    // Pedidos com token vão como o site do Discord: alguns caminhos recusam (401)
    // pedidos de conta de usuário que não parecem vir de um navegador.
    private val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request()
            val auth = req.header("Authorization")
            chain.proceed(
                if (auth == null || req.url.host != "discord.com") req
                else req.newBuilder()
                    .header("Authorization", limparToken(auth))
                    .header("User-Agent", UA_ANDROID)
                    .header("X-Super-Properties", superAndroid)
                    .header("X-Discord-Locale", java.util.Locale.getDefault().toLanguageTag())
                    .header("X-Discord-Timezone", java.util.TimeZone.getDefault().id)
                    .build()
            )
        }
        .build()

    // Pedidos com token se identificam como o app oficial do Discord para Android (o mesmo que o
    // Lyner faz). Sem essa "identidade" de celular, o Discord desconfia e responde 401 nas capas
    // (external-assets), mesmo com o login certo e o status funcionando.
    // Atualizado em 19/12/2026 para o Discord Android estável da época (359.20).
    // Identidade velha (314.13) faz o Discord desconfiar e responder 401 no
    // external-assets, mesmo com a sessão válida. Revisar quando o app oficial
    // andar várias versões: o build é a versão sem ponto (359.20 -> 359020).
    private const val ANDROID_BUILD = 359020
    const val UA_ANDROID = "Discord-Android/$ANDROID_BUILD;RNA"
    private val superAndroid: String by lazy {
        // Gerados uma vez por abertura do app: trocar a cada pedido é o que um app de verdade nunca faz.
        val o = JSONObject()
            .put("os", "Android")
            .put("browser", "Discord Android")
            .put("device", android.os.Build.DEVICE)
            .put("system_locale", java.util.Locale.getDefault().toString())
            .put("client_version", "359.20 - Stable")
            .put("release_channel", "googleRelease")
            .put("device_vendor_id", java.util.UUID.randomUUID().toString())
            .put("client_uuid", java.util.UUID.randomUUID().toString())
            .put("client_launch_id", java.util.UUID.randomUUID().toString())
            .put("os_version", android.os.Build.VERSION.RELEASE)
            .put("os_sdk_version", android.os.Build.VERSION.SDK_INT.toString())
            .put("client_build_number", ANDROID_BUILD)
            .put("client_event_source", JSONObject.NULL)
            .put("design_id", 0)
        Base64.encodeToString(o.toString().toByteArray(), Base64.NO_WRAP)
    }

    /**
     * A mesma identidade Android do REST, para o gateway (IDENTIFY) não se
     * apresentar como outro cliente: identidade trocando entre REST e gateway
     * é um dos motivos de o Discord derrubar a sessão com 401.
     */
    fun identidadeAndroid(): JSONObject = JSONObject(
        String(Base64.decode(superAndroid, Base64.NO_WRAP), Charsets.UTF_8)
    )

    /** Tira aspas, espaços e quebras de linha que vêm junto quando o token é copiado. */
    fun limparToken(t: String): String = t.trim().trim('"', '\'', ' ', '\n', '\r')
    private val JSON = "application/json".toMediaType()



    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    // Sessão do login: o site do Discord mantém cookies e uma "impressão digital" do aparelho
    // entre a senha e o código de 2 etapas. Sem isso o Discord recusa o código.
    private val cookies = mutableMapOf<String, Cookie>()
    private val authClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(object : CookieJar {
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                synchronized(this@DiscordApi.cookies) { cookies.forEach { this@DiscordApi.cookies[it.name] = it } }
            }
            override fun loadForRequest(url: HttpUrl): List<Cookie> =
                synchronized(this@DiscordApi.cookies) { this@DiscordApi.cookies.values.filter { it.matches(url) } }
        })
        .build()
    private var fingerprint: String? = null
    private var buildNumber = 330000
    private var buildAchado = false

    /** Diferença entre o relógio do celular e o do Discord, em segundos (positivo = celular adiantado). */
    @Volatile var desvioRelogio: Long = 0
        private set

    /** Prepara a sessão como o site faz: cookies, impressão digital e versão atual do Discord. */
    private fun prepararSessao() {
        synchronized(cookies) { cookies.clear() }
        fingerprint = null
        if (!buildAchado) runCatching {
            val html = authClient.newCall(Request.Builder().url("https://discord.com/login").header("User-Agent", UA).build())
                .execute().use { it.body?.string().orEmpty() }
            // A versão (build) está num dos scripts da página.
            Regex("""/assets/[\w.\-]+\.js""").findAll(html).map { it.value }.toList().asReversed().take(6).forEach { js ->
                val src = authClient.newCall(Request.Builder().url("https://discord.com$js").header("User-Agent", UA).build())
                    .execute().use { it.body?.string().orEmpty() }
                Regex("""build_?[nN]umber["']?\s*[:,]\s*["']?(\d{6,})""").find(src)?.let {
                    buildNumber = it.groupValues[1].toInt(); buildAchado = true; return@runCatching
                }
            }
        }
        runCatching {
            authClient.newCall(
                Request.Builder().url("https://discord.com/api/v9/experiments")
                    .header("User-Agent", UA)
                    .header("X-Super-Properties", superProperties())
                    .build()
            ).execute().use { fingerprint = JSONObject(it.body!!.string()).str("fingerprint") }
        }
    }

    // X-Super-Properties: o Discord espera isto no login do site. Imita um Chrome no Windows.
    private fun superProperties(): String {
        val json = JSONObject()
            .put("os", "Windows")
            .put("browser", "Chrome")
            .put("device", "")
            .put("system_locale", "pt-BR")
            .put("browser_user_agent", UA)
            .put("browser_version", "131.0.0.0")
            .put("os_version", "10")
            .put("referrer", "")
            .put("referring_domain", "")
            .put("release_channel", "stable")
            .put("client_build_number", buildNumber)
            .put("client_event_source", JSONObject.NULL)
        return Base64.encodeToString(json.toString().toByteArray(), Base64.NO_WRAP)
    }

    private fun authRequest(path: String, body: JSONObject, captcha: CaptchaResposta? = null): Request =
        Request.Builder()
            .url("https://discord.com/api/v9/auth/$path")
            .header("User-Agent", UA)
            .header("X-Super-Properties", superProperties())
            .header("X-Discord-Locale", "pt-BR")
            .header("X-Discord-Timezone", java.util.TimeZone.getDefault().id)
            .header("X-Debug-Options", "bugReporterEnabled")
            .apply { fingerprint?.let { header("X-Fingerprint", it) } }
            .apply {
                captcha?.let { c ->
                    header("X-Captcha-Key", c.key)
                    c.rqtoken?.let { header("X-Captcha-Rqtoken", it) }
                    c.sessionId?.let { header("X-Captcha-Session-Id", it) }
                }
            }
            .header("Origin", "https://discord.com")
            .header("Referer", "https://discord.com/login")
            .post(body.toString().toRequestBody(JSON))
            .build()

    /** Login por e-mail/telefone e senha. */
    suspend fun login(login: String, password: String, captcha: CaptchaResposta? = null): LoginResult = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("login", login)
            .put("password", password)
            .put("undelete", false)
            .put("login_source", JSONObject.NULL)
            .put("gift_code_sha256", JSONObject.NULL)
        runCatching {
            // Depois do captcha a sessão tem que ser a mesma do pedido original.
            if (captcha == null) prepararSessao()
            authClient.newCall(authRequest("login", body, captcha)).execute().use { medirRelogio(it); parseLogin(it.code, it.body?.string().orEmpty()) }
        }.getOrElse { LoginResult.Error("Sem conexão. Confira sua internet.") }
    }

    /**
     * Segundo passo da verificação em duas etapas. [tipo] é "totp" (app autenticador),
     * "sms" ou "backup" (código de backup, que tem letras).
     */
    suspend fun loginMfa(mfa: LoginResult.NeedsMfa, code: String, tipo: String, captcha: CaptchaResposta? = null): LoginResult = withContext(Dispatchers.IO) {
        val limpo = code.replace(" ", "").replace("-", "").trim()
        val body = JSONObject()
            .put("ticket", mfa.ticket)
            .put("code", if (tipo == "backup") limpo.lowercase() else limpo)
            .put("login_source", JSONObject.NULL)
            .put("gift_code_sha256", JSONObject.NULL)
        mfa.instanceId?.let { body.put("login_instance_id", it) }
        runCatching {
            authClient.newCall(authRequest("mfa/$tipo", body, captcha)).execute().use { medirRelogio(it); parseLogin(it.code, it.body?.string().orEmpty()) }
        }.getOrElse { LoginResult.Error("Sem conexão. Confira sua internet.") }
    }

    /** Pede ao Discord para mandar o código por SMS. Devolve o telefone mascarado ou o erro. */
    suspend fun enviarSms(mfa: LoginResult.NeedsMfa): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            authClient.newCall(authRequest("mfa/sms/send", JSONObject().put("ticket", mfa.ticket))).execute().use {
                val json = runCatching { JSONObject(it.body?.string().orEmpty()) }.getOrNull()
                if (!it.isSuccessful) error(json?.str("message") ?: "HTTP ${it.code}")
                json?.str("phone") ?: "seu telefone"
            }
        }
    }

    private fun medirRelogio(r: okhttp3.Response) {
        r.headers.getDate("Date")?.let { servidor ->
            // A resposta leva um tempo para chegar; desconta metade da ida e volta.
            val meio = (r.receivedResponseAtMillis - r.sentRequestAtMillis) / 2
            desvioRelogio = (System.currentTimeMillis() - meio - servidor.time) / 1000
        }
    }

    private fun parseLogin(code: Int, raw: String): LoginResult {
        val json = runCatching { JSONObject(raw) }.getOrNull()
            ?: return LoginResult.Error("Resposta inesperada do Discord (HTTP $code).")

        json.str("token")?.let { return LoginResult.Success(it) }
        if (json.optBoolean("mfa", false)) {
            json.str("ticket")?.let {
                return LoginResult.NeedsMfa(
                    ticket = it,
                    instanceId = json.str("login_instance_id"),
                    totp = json.optBoolean("totp", true),
                    sms = json.optBoolean("sms", false),
                    backup = json.optBoolean("backup", true),
                )
            }
        }
        if (!json.isNull("captcha_key")) return LoginResult.NeedsCaptcha(
            // a9b5fb07… é a chave pública do hCaptcha do login do Discord.
            sitekey = json.str("captcha_sitekey") ?: "a9b5fb07-92ff-493f-86fe-352a2803b3df",
            rqdata = json.str("captcha_rqdata"),
            rqtoken = json.str("captcha_rqtoken"),
            sessionId = json.str("captcha_session_id"),
        )

        // Mostra a mensagem que o Discord deu (ex.: "Código inválido", "Ticket expirado").
        val detalhe = json.optJSONObject("errors")?.let { e ->
            e.keys().asSequence().mapNotNull { k ->
                e.optJSONObject(k)?.optJSONArray("_errors")?.optJSONObject(0)?.str("message")
            }.firstOrNull()
        }
        var message = detalhe ?: json.str("message") ?: "Não foi possível entrar (HTTP $code)."
        json.optInt("code").takeIf { it != 0 }?.let { message += " (erro $it)" }
        // Código de 2 etapas recusado com o relógio fora: o autenticador gera o código errado.
        if (kotlin.math.abs(desvioRelogio) >= 20 && json.toString().contains("60008")) {
            val lado = if (desvioRelogio > 0) "adiantado" else "atrasado"
            message += "\nO relógio do seu celular está ${kotlin.math.abs(desvioRelogio)} s $lado. " +
                "Ative data e hora automáticas para os códigos funcionarem."
        }
        return if (code == 400 || code == 401) LoginResult.InvalidCredentials(message) else LoginResult.Error(message)
    }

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

    /**
     * Hospeda a imagem publicamente para o proxy do Discord poder buscá-la.
     * Tenta o catbox e, se ele recusar, cai no 0x0.st.
     * O User-Agent de navegador é necessário: sem ele o catbox responde "Invalid uploader".
     */
    suspend fun uploadImage(bytes: ByteArray, fileName: String): String = withContext(Dispatchers.IO) {
        val falhas = mutableListOf<String>()
        uploadFreeimage(bytes).onSuccess { return@withContext it }.onFailure { falhas += it.message.orEmpty() }
        uploadCatbox(bytes, fileName).onSuccess { return@withContext it }.onFailure { falhas += it.message.orEmpty() }
        upload0x0(bytes, fileName).onSuccess { return@withContext it }.onFailure { falhas += it.message.orEmpty() }
        error(falhas.joinToString(" | ").take(140))
    }

    /** freeimage.host: hospedagem permanente com a chave pública da própria API deles. */
    private fun uploadFreeimage(bytes: ByteArray): Result<String> = runCatching {
        val body = okhttp3.FormBody.Builder()
            .add("key", "6d207e02198a847aa98d0a2a901485a5")
            .add("action", "upload")
            .add("format", "json")
            .add("source", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
            .build()
        val request = Request.Builder()
            .url("https://freeimage.host/api/1/upload")
            .header("User-Agent", UA)
            .post(body)
            .build()
        client.newCall(request).execute().use { r ->
            val raw = r.body?.string().orEmpty()
            val url = runCatching { JSONObject(raw).getJSONObject("image").getString("url") }.getOrNull()
            check(r.isSuccessful && url != null && url.startsWith("http")) { "freeimage ${r.code}" }
            url!!
        }
    }

    private fun uploadCatbox(bytes: ByteArray, fileName: String): Result<String> = runCatching {
        val body = okhttp3.MultipartBody.Builder().setType(okhttp3.MultipartBody.FORM)
            .addFormDataPart("reqtype", "fileupload")
            .addFormDataPart("userhash", "")
            .addFormDataPart("fileToUpload", fileName, bytes.toRequestBody("image/png".toMediaType()))
            .build()
        val request = Request.Builder()
            .url("https://catbox.moe/user/api.php")
            .header("User-Agent", UA)
            .header("Referer", "https://catbox.moe/")
            .header("Origin", "https://catbox.moe")
            .post(body)
            .build()
        client.newCall(request).execute().use { r ->
            val url = r.body?.string()?.trim().orEmpty()
            check(r.isSuccessful && url.startsWith("http")) { "catbox ${r.code}: ${url.take(60)}" }
            url
        }
    }

    private fun upload0x0(bytes: ByteArray, fileName: String): Result<String> = runCatching {
        val body = okhttp3.MultipartBody.Builder().setType(okhttp3.MultipartBody.FORM)
            .addFormDataPart("file", fileName, bytes.toRequestBody("image/png".toMediaType()))
            .build()
        val request = Request.Builder()
            .url("https://0x0.st")
            .header("User-Agent", "curl/8.5.0")
            .post(body)
            .build()
        client.newCall(request).execute().use { r ->
            val url = r.body?.string()?.trim().orEmpty()
            check(r.isSuccessful && url.startsWith("http")) { "0x0 ${r.code}: ${url.take(60)}" }
            url
        }
    }

    /**
     * Passa uma URL pública pelo proxy do Discord e devolve o "mp:external/..."
     * que pode virar large_image/small_image. Precisa de um application_id válido.
     */
    suspend fun externalAsset(token: String, appId: String, url: String): String = withContext(Dispatchers.IO) {
        // Sem login (app do Discord do celular): o próprio Discord busca a imagem pelo link.
        if (token == TokenStore.LOCAL) {
            // Igual ao Lyner: sem login não há proxy nem token; o link https da
            // capa vai direto no large_image e o app do Discord busca sozinho.
            require(url.startsWith("https://")) { "imagem precisa ser um link https" }
            return@withContext url
        }
        val body = JSONObject().put("urls", org.json.JSONArray().put(url))
        val request = Request.Builder()
            .url("https://discord.com/api/v9/applications/$appId/external-assets")
            .header("Authorization", token)
            .post(body.toString().toRequestBody(JSON))
            .build()
        client.newCall(request).execute().use { r ->
            val raw = r.body?.string().orEmpty()
            if (r.code == 401) {
                // Sem sondar /users/@me depois: pedido extra com a sessão já
                // recusada só piora a desconfiança do Discord. A presença vai
                // sem capa (quem chama trata) e a pessoa escolhe relogar ou
                // usar o modo sem login, que não depende de token nem de proxy.
                error("o Discord recusou a capa desta conta (401). Saia e entre de novo, ou use o modo sem login: Ajustes > Sair da conta > Usar sem login")
            }
            require(r.isSuccessful) { "proxy HTTP ${r.code}: ${raw.take(90)}" }
            val arr = org.json.JSONArray(raw)
            val path = arr.getJSONObject(0).getString("external_asset_path")
            "mp:$path"
        }
    }


    /** Nome do aplicativo próprio do RPM. Nenhum outro app da conta é usado. */
    const val APP_NAME = "RPM Rich Presence"

    /** (id, nome) dos aplicativos da conta. */
    suspend fun listApplications(token: String): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://discord.com/api/v9/applications?with_team_applications=true")
            .header("Authorization", token)
            .header("User-Agent", UA)
            .header("X-Super-Properties", superProperties())
            .build()
        client.newCall(request).execute().use { r ->
            if (!r.isSuccessful) return@withContext emptyList()
            val arr = org.json.JSONArray(r.body?.string().orEmpty())
            (0 until arr.length()).mapNotNull {
                val o = arr.optJSONObject(it) ?: return@mapNotNull null
                val id = o.optString("id").ifBlank { return@mapNotNull null }
                id to o.optString("name")
            }
        }
    }

    /** Cria um aplicativo na conta do usuário, só para hospedar as imagens. */
    suspend fun createApplication(token: String, name: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://discord.com/api/v9/applications")
            .header("Authorization", token)
            .header("User-Agent", UA)
            .header("X-Super-Properties", superProperties())
            .post(JSONObject().put("name", name).toString().toRequestBody(JSON))
            .build()
        client.newCall(request).execute().use { r ->
            val raw = r.body?.string().orEmpty()
            require(r.isSuccessful) { "criar app HTTP ${r.code}: ${raw.take(90)}" }
            JSONObject(raw).getString("id")
        }
    }

    /**
     * Devolve um application_id válido: o que já estiver salvo, senão um da conta,
     * senão cria um novo. É o que faz as imagens funcionarem sem configuração.
     */
    /**
     * Aplicativo oficial do RPM, compartilhado por todos os usuários (como o Kizzy faz).
     * O proxy de imagens aceita qualquer aplicativo existente e não altera nada nele.
     */
    const val DEFAULT_APP_ID = "1575222697527607569"

    /** ID salvo manualmente em Ajustes, senão o aplicativo oficial do RPM. */
    @Suppress("UNUSED_PARAMETER")
    suspend fun ensureAppId(token: String, saved: String): String = saved.ifBlank { DEFAULT_APP_ID }


    /**
     * Sobe a imagem como asset do aplicativo da conta e devolve o ID do asset,
     * que pode ir direto em large_image/small_image (é o jeito nativo do RPC).
     */
    suspend fun uploadAppAsset(token: String, appId: String, bytes: ByteArray): String = withContext(Dispatchers.IO) {
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val body = JSONObject()
            .put("name", "rpm_" + System.currentTimeMillis())
            .put("type", 1)
            .put("image", "data:image/png;base64,$b64")
        val request = Request.Builder()
            .url("https://discord.com/api/v9/oauth2/applications/$appId/assets")
            .header("Authorization", token)
            .header("User-Agent", UA)
            .header("X-Super-Properties", superProperties())
            .post(body.toString().toRequestBody(JSON))
            .build()
        client.newCall(request).execute().use { r ->
            val raw = r.body?.string().orEmpty()
            require(r.isSuccessful) { "asset HTTP ${r.code}: ${raw.take(90)}" }
            JSONObject(raw).getString("id")
        }
    }

    /** Apaga um asset antigo, para não encher o aplicativo de imagens. */
    suspend fun deleteAppAsset(token: String, appId: String, assetId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://discord.com/api/v9/oauth2/applications/$appId/assets/$assetId")
                .header("Authorization", token)
                .header("User-Agent", UA)
                .delete()
                .build()
            client.newCall(request).execute().close()
        }
        Unit
    }


    /**
     * Troca a foto do aplicativo pela imagem e devolve a URL pública no CDN do
     * Discord. Serve como hospedagem confiável, sem site de terceiro.
     */
    suspend fun appIconUrl(token: String, appId: String, bytes: ByteArray): String = withContext(Dispatchers.IO) {
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val request = Request.Builder()
            .url("https://discord.com/api/v9/applications/$appId")
            .header("Authorization", token)
            .header("User-Agent", UA)
            .header("X-Super-Properties", superProperties())
            .patch(JSONObject().put("icon", "data:image/png;base64,$b64").toString().toRequestBody(JSON))
            .build()
        client.newCall(request).execute().use { r ->
            val raw = r.body?.string().orEmpty()
            require(r.isSuccessful) { "icone HTTP ${r.code}: ${raw.take(80)}" }
            val hash = JSONObject(raw).optString("icon").ifBlank { error("sem hash de icone") }
            "https://cdn.discordapp.com/app-icons/$appId/$hash.png?size=512"
        }
    }

    /**
     * Devolve o valor pronto para large_image a partir de bytes de imagem.
     * Tenta, em ordem: asset do aplicativo, foto do aplicativo pelo proxy e,
     * por último, um host externo pelo proxy. Lança com o resumo se tudo falhar.
     */
    private val donoCache = mutableMapOf<String, Boolean>()

    /** A conta é dona do aplicativo? Só o dono consegue hospedar imagem por arquivo nele. */
    suspend fun souDono(token: String, appId: String): Boolean =
        donoCache.getOrPut(appId) { runCatching { listApplications(token).any { it.first == appId } }.getOrDefault(false) }

    suspend fun imageRef(token: String, appId: String, bytes: ByteArray): String {
        val falhas = mutableListOf<String>()

        // Sem login: hospeda a imagem e manda o link (o app do Discord busca sozinho).
        if (token == TokenStore.LOCAL) {
            return runCatching { uploadImage(bytes, "image.png") }
                .getOrElse { error("não deu para hospedar a imagem (${it.message?.take(90)}). Use um link") }
        }

        // Quem não é dono do aplicativo do RPM só tem o host externo (o resto dá 401).
        if (!souDono(token, appId)) {
            return runCatching { externalAsset(token, appId, uploadImage(bytes, "image.png")) }
                .getOrElse { error("não deu para hospedar a imagem (${it.message?.take(90)}). Tente de novo ou use um link") }
        }

        // 1) CDN do Discord + proxy: aparece na hora, como os links.
        runCatching { externalAsset(token, appId, appIconUrl(token, appId, bytes)) }
            .onSuccess { return it }
            .onFailure { falhas += "cdn(${it.message?.take(50)})" }

        // 2) Asset do aplicativo: funciona, mas o Discord demora a liberar (mostra "?").
        runCatching { uploadAppAsset(token, appId, bytes) }
            .onSuccess { return it }
            .onFailure { falhas += "asset(${it.message?.take(50)})" }

        // 3) Host externo + proxy.
        runCatching { externalAsset(token, appId, uploadImage(bytes, "image.png")) }
            .onSuccess { return it }
            .onFailure { falhas += "host(${it.message?.take(50)})" }

        error(falhas.joinToString(" "))
    }

    private fun JSONObject.str(key: String): String? =
        if (isNull(key)) null else optString(key).ifBlank { null }
}
