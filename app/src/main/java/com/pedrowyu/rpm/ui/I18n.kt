package com.pedrowyu.rpm.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * Idioma do app. Os textos são escritos em português no código; com o inglês ligado,
 * o [Text] do RPM troca cada um pela tradução daqui. Texto sem tradução fica em português.
 */
object I18n {
    /** "auto" (idioma do celular), "pt" ou "en". */
    var modo by mutableStateOf("auto")
        private set

    val ingles: Boolean
        get() = modo == "en" || (modo == "auto" && !Locale.getDefault().language.equals("pt", true))

    fun iniciar(context: Context) {
        modo = context.getSharedPreferences("rpm", Context.MODE_PRIVATE).getString("rpm_lang", "auto") ?: "auto"
    }

    fun escolher(context: Context, novo: String) {
        modo = novo
        context.getSharedPreferences("rpm", Context.MODE_PRIVATE).edit().putString("rpm_lang", novo).apply()
    }

    fun tr(pt: String): String {
        if (!ingles) return pt
        EN[pt]?.let { return it }
        for ((re, en) in REGRAS) {
            val m = re.matchEntire(pt) ?: continue
            return m.groupValues.drop(1).foldIndexed(en) { i, acc, g -> acc.replace("{${i + 1}}", g) }
        }
        return pt
    }

    // Textos com partes que mudam (nome do jogo, horário…).
    private val REGRAS = listOf(
        Regex("Conectado como (.+)") to "Connected as {1}",
        Regex("Sem conexão\\. Tentando de novo em (\\d+)s…") to "No connection. Retrying in {1}s…",
        Regex("(.+) decorrido") to "{1} elapsed",
        Regex("(\\d+) app\\(s\\) marcados: só eles aparecem no seu perfil\\.") to "{1} app(s) selected: only they show on your profile.",
        Regex("Agora: (\\d+) app\\(s\\) escolhidos\\.") to "Now: {1} app(s) selected.",
        Regex("Ativo: (.+)") to "Active: {1}",
        Regex("Mostrando: (.+)") to "Showing: {1}",
        Regex("No perfil: (.+)") to "On profile: {1}",
        Regex("Capa de (.+)") to "Cover of {1}",
        Regex("Capa: (.+)") to "Cover: {1}",
        Regex("capa · (.+)") to "cover · {1}",
        Regex("Ícone: (.+)") to "Icon: {1}",
        Regex("Jogando · (.+)") to "Playing · {1}",
        Regex("Salvo: (.+) · a capa atualiza em alguns segundos\\.") to "Saved: {1} · the cover updates in a few seconds.",
        Regex("Código enviado para (.+)") to "Code sent to {1}",
        Regex("Erro no captcha: (.+)") to "Captcha error: {1}",
        Regex("Não deu para enviar o SMS: (.+)") to "Couldn't send the SMS: {1}",
        Regex("Falhou em (.+?): (.+)") to "Failed at {1}: {2}",
        Regex("Versão (.+)") to "Version {1}",
        Regex("sem ícone para (.+)") to "no icon for {1}",
        Regex("Carregado: (.+)") to "Loaded: {1}",
        Regex("Salvo: (.+)") to "Saved: {1}",
        Regex("Nova versão (.+) disponível") to "New version {1} available",
        Regex("Novidades da versão (.+)") to "What's new in version {1}",
        Regex("Não deu para salvar: (.+)") to "Couldn't save: {1}",
        Regex("Não deu para restaurar: (.+)") to "Couldn't restore: {1}",
        Regex("(.+) restante") to "{1} left",
    )

    private val EN = mapOf(
        "Mostrar atividade detalhada" to "Show detailed activity",
        "Somente nome do app" to "App name only",
        "Prévia da atividade" to "Activity preview",
        "Prévia local do último status enviado; não confirma a exibição no Discord." to "Local preview of the last status sent; does not confirm display in Discord.",
        "Recebe mapa, modo e progresso de jogos que integram o RPM. Selecione os jogos abaixo." to "Receives map, mode and progress from games that integrate RPM. Select games below.",
        "Escolha pelo menos um jogo." to "Select at least one game.",
        "Buscar capas e metadados" to "Look up artwork and metadata",
        "Opcional: envia títulos de mídias compatíveis ao AniList, TVmaze, iTunes ou Deezer para buscar capas." to "Optional: sends compatible media titles to AniList, TVmaze, iTunes or Deezer to find artwork.",
        "Mostra a mídia do app aberto e o jogo do Roblox vinculado. Sem dados, mostra só o nome do app." to "Shows media from the open app and the linked Roblox game. Without data, only the app name is shown.",
        "Não lê conversas nem mostra IDs de servidores privados. Você escolhe os apps abaixo." to "Does not read conversations or show private server IDs. Choose apps below.",
        "Permitir acesso à mídia" to "Allow media access",
        "Detalhes dependem dos dados que o aplicativo disponibiliza. Alguns apps podem aparecer sem capa." to "Details depend on the data the app provides. Some apps may show without artwork.",
        // geral
        "Ajustes" to "Settings", "Voltar" to "Back", "Salvar" to "Save", "Cancelar" to "Cancel",
        "Confirmar" to "Confirm", "Continuar" to "Continue", "Apagar" to "Delete", "Limpar" to "Clear",
        "Mostrar" to "Show", "Ocultar" to "Hide", "Atualizar" to "Refresh", "Pronto" to "Done",
        "Mais" to "More", "Ligado" to "On", "Desligado" to "Off", "Desligar" to "Turn off", "Parar" to "Stop",
        "Prévia" to "Preview", "Carregando…" to "Loading…", "Sobre" to "About", "Conta" to "Account",
        "Funções" to "Features", "Imagens" to "Images", "Textos" to "Texts", "Tipo" to "Type",
        "Bem-vindo" to "Welcome", "início" to "home", "Idioma" to "Language", "Automático" to "Automatic",
        "Em funcionamento" to "Running", "Feito no celular" to "Made on mobile",
        "Faça login primeiro" to "Log in first", "Conectando…" to "Connecting…", "Reconectando…" to "Reconnecting…",
        "Token inválido. Faça login de novo." to "Invalid token. Log in again.",
        "Sem token. Entre de novo." to "No token. Log in again.",

        // boas-vindas e login
        "Rich Presence Mobile" to "Rich Presence Mobile",
        "Custom RPC do seu jeito" to "Custom RPC your way",
        "Nome, textos, tipo e tempo no seu perfil" to "Name, texts, type and time on your profile",
        "Reconhece o app aberto · em breve" to "Recognizes the open app",
        "Sempre ligado" to "Always on", "Continua ativo com o app fechado" to "Keeps running with the app closed",
        "Entrar com Discord" to "Sign in with Discord", "Entrar com e-mail e senha" to "Sign in with email and password",
        "Tenho um token" to "I have a token", "Seu token fica só neste aparelho" to "Your token stays only on this device",
        "Entrar no Discord" to "Sign in to Discord", "Entrar pelo Discord" to "Sign in with Discord",
        "Entre com a sua conta do Discord. O RPM manda direto pro Discord e guarda só o token, criptografado neste aparelho." to
            "Sign in with your Discord account. RPM sends it straight to Discord and only keeps the token, encrypted on this device.",
        "E-mail ou telefone" to "Email or phone", "Senha" to "Password", "Entrar" to "Sign in", "Entrando…" to "Signing in…",
        "Usar token" to "Use token", "Entrar por token" to "Sign in with token", "Entrar com token" to "Sign in with token",
        "Seu e-mail e senha não são salvos, só o token fica no aparelho." to "Your email and password aren't saved, only the token stays on the device.",
        "Verificação" to "Verification", "Código de verificação" to "Verification code",
        "Autenticador" to "Authenticator", "SMS" to "SMS", "Backup" to "Backup",
        "Enviar SMS" to "Send SMS", "Reenviar SMS" to "Resend SMS",
        "Digite o código de 6 dígitos que aparece AGORA no seu app autenticador (Google Authenticator, Authy…). Ele muda a cada 30 segundos." to
            "Enter the 6-digit code shown RIGHT NOW in your authenticator app (Google Authenticator, Authy…). It changes every 30 seconds.",
        "Digite um dos seus códigos de backup do Discord (8 caracteres, com letras e números)." to
            "Enter one of your Discord backup codes (8 characters, letters and numbers).",
        "Toque em \"Enviar SMS\" e digite o código de 6 dígitos que chegar no seu celular." to
            "Tap \"Send SMS\" and enter the 6-digit code you get on your phone.",
        "O Discord pediu uma confirmação de robô (captcha). Toque em Entrar para resolver de novo, ou entre com o token." to
            "Discord asked for a robot check (captcha). Tap Sign in to solve it again, or sign in with the token.",
        "Verificação de robô" to "Robot check",
        "O Discord quer confirmar que você não é um robô. Resolva o desafio abaixo e o login continua sozinho." to
            "Discord wants to confirm you're not a robot. Solve the challenge below and sign-in continues on its own.",
        "discord.com · site oficial" to "discord.com · official site",
        "Versão PC" to "Desktop version", "Versão celular" to "Mobile version",
        "Tela preta ou travada? Toque em \"Versão PC\" acima." to "Black or stuck screen? Tap \"Desktop version\" above.",
        "Token" to "Token",
        "Cole o token da sua conta do Discord. Ele fica guardado criptografado só neste aparelho." to
            "Paste your Discord account token. It's stored encrypted only on this device.",
        "Nunca envie seu token para ninguém. Quem tem o token tem acesso total à sua conta." to
            "Never send your token to anyone. Whoever has it has full access to your account.",

        // início
        "Custom RPC" to "Custom RPC", "Você cria do zero" to "Build it from scratch",
        "Detecção automática" to "Auto detection", "Captura o app aberto" to "Picks up the open app",
        "Presets RPM" to "RPM Presets", "Jogos prontos com capa" to "Ready-made games with covers",
        "Vídeos" to "Videos", "YouTube, animes, séries" to "YouTube, anime, shows",
        "Músicas" to "Music", "O que você está ouvindo" to "What you're listening to",
        "Roblox" to "Roblox", "Mostre seu jogo" to "Show your game",
        "Sair da conta" to "Log out", "Você" to "You",

        // custom
        "Nome da atividade" to "Activity name", "Detalhes (linha 1)" to "Details (line 1)", "Estado (linha 2)" to "State (line 2)",
        "Imagem grande" to "Large image", "Imagem pequena" to "Small image", "Link da imagem" to "Image link",
        "Arquivo" to "File", "Usar link" to "Use link", "Colar link" to "Paste link", "Imagem pronta ✓" to "Image ready ✓",
        "Tempo decorrido" to "Elapsed time", "Mostra há quanto tempo está ativo" to "Shows how long it has been active",
        "Ativar presença" to "Turn on presence",
        "Jogando" to "Playing", "Ouvindo" to "Listening", "Assistindo" to "Watching", "Competindo" to "Competing",
        "JOGANDO" to "PLAYING", "OUVINDO" to "LISTENING TO", "ASSISTINDO" to "WATCHING", "COMPETINDO EM" to "COMPETING IN",
        "envio do arquivo" to "file upload", "proxy do Discord" to "Discord proxy", "via RPM" to "via RPM",
        "Preparando capa…" to "Preparing cover…",

        "Tempo" to "Time", "Sem tempo" to "No time", "Contar a partir de agora" to "Count from now",
        "Já começou faz um tempo" to "Started a while ago", "Tempo restante (contagem regressiva)" to "Time left (countdown)",
        "Barra de progresso" to "Progress bar", "Começou há (h:mm:ss)" to "Started ago (h:mm:ss)",
        "Termina em (h:mm:ss)" to "Ends in (h:mm:ss)", "Onde está" to "Current position", "Duração total" to "Total length",
        "Use horas:minutos:segundos, tipo 1:30:00 ou 45:00. Só um número conta como minutos." to
            "Use hours:minutes:seconds, like 1:30:00 or 45:00. A single number counts as minutes.",
        "Botões" to "Buttons",
        "Até 2 botões com link. Eles aparecem para quem vê o seu perfil, não para você mesmo." to
            "Up to 2 buttons with links. They show for people viewing your profile, not for you.",
        "Botão 1: texto" to "Button 1: text", "Botão 1: link" to "Button 1: link",
        "Botão 2: texto" to "Button 2: text", "Botão 2: link" to "Button 2: link",

        // 2.3: custom reorganizado
        "Meus status" to "My statuses", "Nenhum salvo ainda" to "None saved yet",
        "Monte um status e toque em \"Salvar este status\". Depois é só tocar nele para carregar." to
            "Build a status and tap \"Save this status\". Then just tap it to load.",
        "Salvar este status" to "Save this status", "Salvar status" to "Save status",
        "Nome (ex.: Estudando)" to "Name (e.g. Studying)",
        "Grande e pequena prontas" to "Large and small ready", "Imagem grande pronta" to "Large image ready",
        "Imagem pequena pronta" to "Small image ready", "Sem imagem" to "No image", "Remover imagem" to "Remove image",
        "Plataforma" to "Platform", "Nenhuma" to "None",
        "Com PlayStation ou Xbox, o Discord mostra \"Jogando no …\" com a logo do console." to
            "With PlayStation or Xbox, Discord shows \"Playing on …\" with the console logo.",
        "JOGANDO NO PLAYSTATION" to "PLAYING ON PLAYSTATION", "JOGANDO NO XBOX" to "PLAYING ON XBOX",
        "Sem botões" to "No buttons",
        "0:12 decorrido" to "0:12 elapsed", "1:00:00 decorrido" to "1:00:00 elapsed", "29:48 restante" to "29:48 left",
        "Evite que o status caia" to "Keep your status from dropping", "Liberar bateria" to "Allow battery use",
        "O Android desliga apps em segundo plano para economizar bateria. Libere o RPM para o status não sumir com a tela apagada ou o app fechado." to
            "Android stops background apps to save battery. Allow RPM so your status doesn't vanish with the screen off or the app closed.",
        "Xiaomi, Redmi e POCO: em Ajustes > Apps > RPM, ative também \"Início automático\" e deixe a bateria em \"Sem restrições\"." to
            "Xiaomi, Redmi and POCO: in Settings > Apps > RPM, also turn on \"Autostart\" and set battery to \"No restrictions\".",
        "Ao sair do app" to "When leaving the app",
        "Abrir o Discord para ver seu perfil ou voltar ao RPM nunca tira o status." to
            "Opening Discord to check your profile or going back to RPM never removes the status.",
        "O status some na hora" to "Status disappears right away", "Mantém por 5 minutos" to "Keep for 5 minutes",
        "Mantém por 10 minutos" to "Keep for 10 minutes", "Mantém por 30 minutos" to "Keep for 30 minutes",
        "Mantém até abrir outro app da lista" to "Keep until another listed app opens",
        "Diagnóstico" to "Diagnostics",
        "Aparecer como" to "Show as", "O app de verdade" to "The real app",
        "Mostra o nome e o ícone do app escolhido no status, mesmo tocando em outro app. A capa da música continua." to
            "Shows the chosen app's name and icon on your status, even when playing in another app. The song cover stays.",
        "Filme ou série que estou vendo" to "Movie or show I'm watching", "Série" to "Show", "Filme" to "Movie",
        "Para apps que não mandam o nome do que está passando (como o Seekee). Escreva o nome e, se for série, a temporada e o episódio: aparece a capa e o nome do episódio." to
            "For apps that don't send what's playing (like Seekee). Type the name and, for a show, the season and episode: the cover and episode name show up.",
        "Nome da série" to "Show name", "Nome do filme" to "Movie name", "Temporada" to "Season", "Episódio" to "Episode",
        "+1 episódio" to "+1 episode", "Nada salvo." to "Nothing saved.",
        "Usar sem login (app do Discord)" to "Use without login (Discord app)",
        "Sem login, o status sai pelo app do Discord instalado neste celular, na conta logada nele." to
            "Without login, your status goes through the Discord app on this phone, on the account signed in there.",
        "Modo sem login" to "No-login mode",
        "O status sai pelo app do Discord deste celular, na conta logada nele. Deixe o Discord instalado e logado. Para usar uma conta com login (com o selo do PlayStation/Xbox), toque em Sair da conta e entre com o Discord." to
            "Your status goes through the Discord app on this phone, on the account signed in there. Keep Discord installed and signed in. To use a signed-in account (with the PlayStation/Xbox badge), tap Log out and sign in with Discord.",
        "Conectado pelo app do Discord" to "Connected through the Discord app", "Conectando ao app do Discord…" to "Connecting to the Discord app…",
        "Instale e entre no app do Discord para usar sem login" to "Install and sign in to the Discord app to use without login",
        // presets: busca e favoritos
        "Buscar jogo" to "Search game", "Favoritos" to "Favorites", "Nenhum jogo encontrado." to "No game found.",
        // atualizações e backup
        "Atualizações" to "Updates", "Novidades" to "What's new", "Verificar" to "Check", "Verificando…" to "Checking…",
        "Você está na versão mais nova." to "You're on the latest version.", "Baixar" to "Download",
        "Baixe e instale por cima. Suas configurações continuam." to "Download and install over it. Your settings stay.",
        "Legal!" to "Nice!", "Backup" to "Backup", "Exportar" to "Export", "Importar" to "Import",
        "Leve seus status salvos, favoritos e ajustes para outro celular. O login não vai junto." to
            "Take your saved statuses, favorites and settings to another phone. Your login doesn't go along.",
        "Backup salvo." to "Backup saved.", "Backup restaurado." to "Backup restored.",
        "Não deu para carregar as novidades. Confira sua internet." to "Couldn't load the news. Check your internet.",

        // presets
        "Toque para ativar. Toque na capa para trocar a imagem. PlayStation e Xbox aparecem com a logo do próprio Discord." to
            "Tap to turn on. Tap the cover to change the image. PlayStation and Xbox show Discord's own logo.",
        "Cole o link de uma imagem (termina em .png ou .jpg). Deixe vazio para voltar à capa automática." to
            "Paste an image link (ending in .png or .jpg). Leave it empty to go back to the automatic cover.",
        "Mobile" to "Mobile",

        // mídia
        "Mostra no seu perfil a música que você está ouvindo, com capa e barra de progresso." to
            "Shows the song you're listening to on your profile, with cover and progress bar.",
        "Mostra no seu perfil o vídeo que você está assistindo, com capa e tempo." to
            "Shows the video you're watching on your profile, with cover and time.",
        "Funciona com qualquer app que mostre controles de mídia: Spotify, YouTube, YouTube Music, Netflix, navegador e outros." to
            "Works with any app that shows media controls: Spotify, YouTube, YouTube Music, Netflix, browsers and more.",
        "Ligar música no perfil" to "Show music on profile", "Ligar vídeo no perfil" to "Show video on profile",
        "Tocando agora" to "Now playing", "Nada tocando. Abra seu app de música ou vídeo e dê play." to "Nothing playing. Open your music or video app and press play.",
        "Permissão necessária" to "Permission needed", "Abrir configuração" to "Open settings",
        "O Android só entrega o que está tocando para apps com acesso a notificações. Toque abaixo, ache o RPM na lista e ative." to
            "Android only shares what's playing with apps that have notification access. Tap below, find RPM in the list and turn it on.",
        "O que aparece no seu status" to "What shows on your status",
        "Música" to "Song", "Artista" to "Artist", "App" to "App",
        "Ouvindo [app] · a música e o artista aparecem embaixo." to "Listening to [app] · the song and artist show below.",
        "Ouvindo [artista] · a música e o app aparecem embaixo." to "Listening to [artist] · the song and app show below.",
        "Ouvindo [música] · o artista e o app aparecem embaixo." to "Listening to [song] · the artist and app show below.",
        "Muda na hora, mesmo com a música tocando." to "Changes right away, even while the song is playing.",
        "Ícone oficial do app" to "Official app icon",
        "Ligado: o Discord mostra o ícone do YouTube/Spotify ao lado do nome, mas costuma ignorar a capa (aparece \"?\")." to
            "On: Discord shows the YouTube/Spotify icon next to the name, but usually ignores the cover (shows \"?\").",
        "Desligado: a capa/thumbnail aparece. O ícone pequeno do app ao lado do nome some." to
            "Off: the cover/thumbnail shows. The small app icon next to the name goes away.",
        "Anime que estou vendo" to "Anime I'm watching", "Nome do anime (opcional)" to "Anime name (optional)",
        "Alguns apps (como o Tomato) mandam só o nome do episódio. Escreva o anime aqui (ex.: Black Clover) para aparecer \"Assistindo Black Clover\" com a capa. Vale até você trocar ou apagar." to
            "Some apps (like Tomato) only send the episode name. Type the anime here (e.g. Black Clover) to show \"Watching Black Clover\" with the cover. It stays until you change or delete it.",
        "Nenhum anime salvo." to "No anime saved.",
        "API do YouTube (opcional)" to "YouTube API (optional)", "Chave da API" to "API key",
        "Adicionar chave" to "Add key", "Trocar chave" to "Change key",
        "Sem chave, o RPM acha o vídeo buscando pelo título. Com uma chave da YouTube Data API v3 (grátis no Google Cloud), a busca fica mais precisa. Cada chave tem um limite diário de buscas." to
            "Without a key, RPM finds the video by searching its title. With a YouTube Data API v3 key (free on Google Cloud), search is more accurate. Each key has a daily search limit.",
        "o app mandou: " to "the app sent: ",

        // detecção automática
        "O RPM muda sua presença sozinho conforme o app que você abre." to "RPM changes your presence on its own based on the app you open.",
        "Ligar detecção" to "Turn on detection", "Detecção desligada" to "Detection off",
        "A detecção mostra o nome do app aberto. Alguns apps aparecem sem ícone por enquanto." to
            "Detection shows the name of the open app. Some apps show without an icon for now.",
        "Para ver qual app está aberto, o Android pede a permissão de Acesso de uso. Toque abaixo, encontre o RPM na lista e ative." to
            "To see which app is open, Android needs Usage access permission. Tap below, find RPM in the list and turn it on.",
        "Quais apps" to "Which apps", "Agora: qualquer app que você abrir." to "Now: any app you open.",
        "Escolher apps" to "Choose apps", "Escolher apps do aparelho" to "Choose apps on this device",
        "Buscar app" to "Search apps", "Limpar seleção" to "Clear selection",
        "Nenhum marcado: o RPM mostra qualquer app que você abrir." to "None selected: RPM shows any app you open.",

        // roblox
        "Conecte sua conta Roblox para o RPM mostrar em qual jogo você está, com a capa do jogo e botões para entrar no mesmo servidor ou ver a página." to
            "Connect your Roblox account so RPM shows which game you're in, with its cover and buttons to join the same server or see its page.",
        "Conectar conta Roblox" to "Connect Roblox account", "Desconectar conta Roblox" to "Disconnect Roblox account",
        "Entrar no Roblox" to "Sign in to Roblox", "Colar sessão manualmente" to "Paste session manually",
        "Sessão" to "Session", "Sessão do Roblox" to "Roblox session",
        "A sessão fica criptografada só neste aparelho." to "The session is stored encrypted only on this device.",
        "Cole o valor do cookie .ROBLOSECURITY da sua conta. Ele fica criptografado só neste aparelho." to
            "Paste your account's .ROBLOSECURITY cookie value. It's stored encrypted only on this device.",
        "Nunca passe esse valor para ninguém: ele dá acesso total à sua conta Roblox." to
            "Never give this value to anyone: it gives full access to your Roblox account.",
        "Ativar Roblox no perfil" to "Show Roblox on profile",
        "Mostrar o jogo que estou jogando" to "Show the game I'm playing",
        "Aparece o jogo, a capa, quem criou e os botões Entrar no jogo e Página do jogo." to
            "Shows the game, its cover, who made it and the Join game and Game page buttons.",
        "Aparece só \"Jogando Roblox\"." to "Only shows \"Playing Roblox\".",
        "Procurando seu jogo…" to "Looking for your game…",
        "Atualiza a cada 15 segundos. Os botões só aparecem para quem vê o seu perfil, não para você mesmo." to
            "Updates every 15 seconds. Buttons only show for people viewing your profile, not for you.",

        // ajustes
        "As imagens passam pelo aplicativo oficial do RPM. Não precisa configurar nada." to
            "Images go through RPM's official app. Nothing to set up.",
        "Avançado: usar outro aplicativo seu. Deixe vazio para usar o do RPM. Não use o ID de um bot: imagens por arquivo trocam a foto do aplicativo usado." to
            "Advanced: use another app of yours. Leave empty to use RPM's. Don't use a bot's ID: file images change that app's picture.",
        "Application ID (opcional)" to "Application ID (optional)",
        "RPM · Rich Presence Mobile" to "RPM · Rich Presence Mobile",
        "O RPM usa a sua conta para mostrar a presença, assim como o Kizzy. Isso vai contra os Termos do Discord e existe um risco pequeno de punição. Use por sua conta e risco." to
            "RPM uses your account to show your presence, just like Kizzy. This goes against Discord's Terms and there's a small risk of action. Use at your own risk.",
    )
}
