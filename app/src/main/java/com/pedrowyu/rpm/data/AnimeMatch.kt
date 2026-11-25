package com.pedrowyu.rpm.data

/**
 * Descobre, a partir do que o player informa, qual é o anime e qual é o episódio.
 * Cada app preenche os campos de um jeito ("Anime - Ep 5" no título, anime no
 * artista, etc.), então testamos os candidatos no AniList e ficamos com o que bate.
 */
object AnimeMatch {
    data class Resultado(
        val anime: AniList.Obra,
        val episodio: String?,   // nome/título do episódio, se houver
        val numero: Int?,        // número do episódio, se der para ler
        val diag: String,
    )

    private val NUM = Regex("""(?i)\b(?:ep(?:is[oó]dio|isode)?\.?\s*|e(?=\d))0*(\d{1,4})\b""")
    private val NUM_INICIO = Regex("""^\s*0*(\d{1,4})[.)\-]\s""")
    private val SEPARADORES = Regex("""\s+[-–—|•:]\s+""")

    fun numero(vararg textos: String?): Int? =
        textos.filterNotNull().firstNotNullOfOrNull {
            (NUM.find(it) ?: NUM_INICIO.find(it))?.groupValues?.get(1)?.toIntOrNull()
        }

    suspend fun achar(titulo: String, artista: String?, album: String?): Resultado? {
        // Candidatos ao nome do anime, do mais provável ao menos provável.
        val partesTitulo = titulo.split(SEPARADORES).map { it.trim() }.filter { it.length >= 2 }
        val limpo = { s: String ->
            s.replace(NUM, "").replace(NUM_INICIO, "").replace(Regex("""\s+"""), " ").trim(' ', '-', '–', '|', '•', ':', '.')
        }
        val candidatos = (listOfNotNull(artista, album) + partesTitulo + titulo)
            .map(limpo).filter { it.length >= 2 }.distinct()

        for (c in candidatos.take(5)) {
            val obra = AniList.anime(c) ?: continue
            // O episódio é o que sobrou do título depois de tirar o nome do anime.
            val ep = partesTitulo.firstOrNull { p -> obra.nomes.none { AniList.parecido(it, p) } }
                ?: titulo.takeIf { t -> obra.nomes.none { AniList.parecido(it, t) } }
            return Resultado(obra, ep, numero(titulo, ep, artista, album), "anime pelo AniList (\"$c\")")
        }
        return null
    }
}
