# RPM — Rich Presence Mobile

Mostre jogos, músicas e vídeos no perfil do Discord pelo Android. Gratuito, Android 8 ou superior.

## RPM 4.0 — Activity Engine

- Detecção automática com prévia e diagnóstico.
- Deep Presence opcional: informações de reprodução disponíveis nas sessões de mídia do Android, incluindo título, artista, tempo e capa pública quando disponíveis.
- Catálogos públicos opcionais para complementar informações de mídias compatíveis.
- Game Bridge experimental para jogos que implementam a integração local. Veja [o protocolo](docs/game-bridge.md).
- Configuração individual por aplicativo para exibir somente o nome.
- Presets, status personalizados, relógio e modos dedicados de mídia já existentes.

O reconhecimento de experiências Roblox requer uma conta já vinculada e depende dos dados oferecidos pelo serviço. Nem todo aplicativo fornece metadados. O Game Bridge não adiciona integração automática a jogos que não o implementaram.

## Instalar

Baixe a versão estável em [Releases](https://github.com/pedrowyu/RPM/releases/latest) (arquivo `RPM.apk`). As atualizações são verificadas dentro do RPM. O modo sem login usa o aplicativo Discord instalado no Android. É necessário que o serviço esteja disponível na versão instalada.

## Desenvolvimento

Kotlin + Jetpack Compose. O GitHub Actions executa testes unitários, compila o APK, verifica o certificado contra a chave das versões estáveis e publica uma release com o `RPM.apk` quando a versão muda. Os APKs de desenvolvimento não são lançamentos estáveis.

O RPM é um projeto independente, sem afiliação com o Discord. Nunca compartilhe credenciais ou tokens de conta.
