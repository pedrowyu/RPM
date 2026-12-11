// Interface do serviço de Rich Presence do app do Discord para Android (parte do Social SDK dele).
// O pacote precisa ser exatamente este, porque é o nome que o app do Discord espera.
package com.discord.socialsdk.rpc;

interface IDiscordRpcCallback {
    void onFrame(String frame);
    void onClose(int code, String message);
}
