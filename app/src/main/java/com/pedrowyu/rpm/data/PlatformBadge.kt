package com.pedrowyu.rpm.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import java.io.ByteArrayOutputStream

/**
 * Emblema próprio de cada plataforma, desenhado aqui.
 * Não usa logos de marca: é um selo colorido com a sigla da plataforma.
 */
object PlatformBadge {

    private data class Estilo(val sigla: String, val cor: Int)

    private val estilos = mapOf(
        "Nintendo Switch" to Estilo("NS", Color.parseColor("#E34234")),
        "Xbox" to Estilo("XB", Color.parseColor("#3FA34D")),
        "PlayStation" to Estilo("PS", Color.parseColor("#2E6FD9")),
        "PC" to Estilo("PC", Color.parseColor("#ECC241")),
        "Mobile" to Estilo("MB", Color.parseColor("#9B59D0")),
    )

    fun temEstilo(plataforma: String) = plataforma in estilos

    fun png(plataforma: String, tamanho: Int = 256): ByteArray? {
        val e = estilos[plataforma] ?: return null
        val bmp = Bitmap.createBitmap(tamanho, tamanho, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val fundo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = e.cor }
        val raio = tamanho * 0.28f
        canvas.drawRoundRect(RectF(0f, 0f, tamanho.toFloat(), tamanho.toFloat()), raio, raio, fundo)

        val texto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = tamanho * 0.42f
        }
        val meioY = tamanho / 2f - (texto.descent() + texto.ascent()) / 2f
        canvas.drawText(e.sigla, tamanho / 2f, meioY, texto)

        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }
}
