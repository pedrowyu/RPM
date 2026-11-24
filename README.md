# 📱 RPM — Rich Presence Mobile

Leve o Rich Presence do PC para o celular. O RPM mostra no seu perfil do Discord o app, jogo ou música que você está usando no Android, do jeito que você quiser.

> Projeto em desenvolvimento. Esta é a primeira versão (custom RPC manual).

## ✨ Recursos

| Recurso | Status |
|---|---|
| Login pelo site do Discord ou por token | ✅ |
| Custom RPC: nome, detalhes, estado e tipo (Jogando, Ouvindo, Assistindo, Competindo) | ✅ |
| Tempo decorrido | ✅ |
| Funciona em segundo plano, com reconexão automática | ✅ |
| Token guardado criptografado no aparelho | ✅ |
| Detecção automática do app aberto | 🔜 |
| Roblox mostrando o jogo atual | 🔜 |
| Música e vídeo (Spotify, YouTube Music…) com capa e tempo | 🔜 |
| Imagens personalizadas no card | 🔜 |
| Presets salvos e atalho nas configurações rápidas | 🔜 |

## 📥 Instalar

1. Abra a aba **Actions** do repositório e entre na execução mais recente de **Gerar APK** (com ✅ verde).
2. Lá embaixo, em **Artifacts**, baixe o **RPM-apk**.
3. Extraia o `.zip` e instale o `.apk`. O Android vai pedir para permitir instalar de fontes desconhecidas.

Requer Android 8.0 ou mais novo.

## 🛠️ Para desenvolvedores

Kotlin + Jetpack Compose, OkHttp para o WebSocket do gateway e Foreground Service.

| Arquivo | O que faz |
|---|---|
| `gateway/DiscordGateway.kt` | Conexão com o gateway: heartbeat, IDENTIFY/RESUME, presença (opcode 3) e reconexão com backoff |
| `gateway/Presence.kt` | Modelo `RpcActivity` e JSON da presença |
| `service/PresenceService.kt` | Serviço em primeiro plano que mantém a conexão |
| `data/TokenStore.kt` | Token cifrado com AES-GCM via Android Keystore |
| `ui/LoginScreen.kt` | Login por WebView ou token manual |
| `ui/PresenceScreen.kt` | Editor do RPC com prévia |

Cada push compila o APK automaticamente pelo GitHub Actions (`.github/workflows/build.yml`).

## ⚠️ Aviso

O RPM conecta a sua conta de usuário ao Discord por um app de terceiros, assim como o Kizzy. Isso vai contra os Termos de Serviço do Discord e existe risco, mesmo que pequeno, de punição na conta. Use por sua conta e risco.

**Nunca compartilhe seu token.** Ele dá acesso total à sua conta. O RPM guarda o token só no seu aparelho e não envia para nenhum servidor além do próprio Discord.

O RPM não tem nenhuma ligação com o Discord.
