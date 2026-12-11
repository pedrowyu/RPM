package com.pedrowyu.rpm.gateway

/** Para onde o status vai: a conexão da conta (token) ou o app do Discord do celular (sem login). */
interface SaidaPresenca {
    fun connect()
    fun setPresence(activity: RpcActivity?)
    fun close()
}
