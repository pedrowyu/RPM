package com.pedrowyu.rpm.sdk

/** Funções da ponte em C++ (rpm_sdk.cpp). Chamar só pela thread do [SdkOficial]. */
object SdkNative {
    init {
        System.loadLibrary("discord_partner_sdk")
        System.loadLibrary("rpmsdk")
    }

    @JvmStatic external fun iniciar(appId: Long)
    @JvmStatic external fun entrar()
    @JvmStatic external fun conectar(access: ByteArray)
    @JvmStatic external fun rodar()
    @JvmStatic external fun atividade(
        nome: ByteArray, tipo: Int, detalhes: ByteArray, estado: ByteArray,
        imagem: ByteArray, textoImagem: ByteArray, inicioMs: Long, botao: ByteArray, botaoUrl: ByteArray,
    )
    @JvmStatic external fun limpar()

    /** Chamado pelo C++ quando algo acontece no SDK. */
    @JvmStatic fun onEvento(tipo: String, a: String, b: String) = SdkOficial.evento(tipo, a, b)
}
