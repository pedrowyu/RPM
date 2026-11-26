package com.pedrowyu.rpm.data

/**
 * Descobre qual é o anime a partir do que o player informa. Cada app preenche
 * os campos de um jeito, e alguns (como o Tomato) mandam só o nome do episódio.
 * Testa, em ordem: o anime que a pessoa escreveu, os outros textos do app e
 * pedaços do título; em cada um, AniList e depois MyAnimeList/Kitsu.
 */
object AnimeMatch {
    data class Resultado(
        val anime: AniList.Obra,
        val numero: Int?,   // número do episódio, se der para ler
        val diag: String,
        /** Nome mostrado no Discord: o que a pessoa escreveu, ou o título encontrado. */
        val nomeExibido: String = anime.titulo,
    )

    /** "Dragon Ball Super: Beerus" -> também tenta "Dragon Ball Super". */
    private fun variantes(nome: String): List<String> = listOf(
        nome,
        nome.substringBefore(":"),
        nome.substringBefore(" - "),
        nome.substringBefore(" ("),
    ).map { it.trim() }.filter { it.length >= 2 }.distinct()

    private val NUM = Regex("""(?i)\b(?:ep(?:is[oó]dio|isode)?\.?\s*|e(?=\d))0*(\d{1,4})\b""")
    private val NUM_INICIO = Regex("""^\s*0*(\d{1,4})[.)\-]\s""")
    private val SEPARADORES = Regex("""\s+[-–—|•:]\s+""")

    fun numero(vararg textos: String?): Int? =
        textos.filterNotNull().firstNotNullOfOrNull {
            (NUM.find(it) ?: NUM_INICIO.find(it))?.groupValues?.get(1)?.toIntOrNull()
        }

    private fun limpo(s: String) =
        s.replace(NUM, "").replace(NUM_INICIO, "").replace(Regex("""\s+"""), " ").trim(' ', '-', '–', '|', '•', ':', '.')

    suspend fun achar(titulo: String, textos: List<String>, manual: String?): Resultado? {
        val num = numero(titulo, *textos.toTypedArray())

        // O anime escrito pela pessoa vale primeiro. O AniList vem antes porque tem
        // as capas mais confiáveis; depois MyAnimeList/Kitsu.
        if (!manual.isNullOrBlank()) {
            val vs = variantes(manual)
            val obra = vs.firstNotNullOfOrNull { AniList.anime(it) }
                ?: vs.firstNotNullOfOrNull { AnimeFontes.anime(it) }
            return if (obra != null) {
                Resultado(obra, num, "anime escrito por você · capa: ${if (obra.capa != null) "achada" else "sem capa"}", manual)
            } else {
                // Mesmo sem achar a capa, mostra o nome que a pessoa escreveu.
                Resultado(AniList.Obra(manual, null, null, null, listOf(manual)), num, "anime escrito por você · capa não achada", manual)
            }
        }

        val partes = titulo.split(SEPARADORES).map { it.trim() }
        val candidatos = (textos + partes + titulo)
            .flatMap { listOf(it) + it.split(SEPARADORES) }
            .map(::limpo).filter { it.length >= 3 && it.any(Char::isLetter) }
            .distinct().take(8)

        for (c in candidatos) {
            AniList.anime(c)?.let { return Resultado(it, num, "AniList (\"$c\")") }
        }
        for (c in candidatos.take(4)) {
            AnimeFontes.anime(c)?.let { return Resultado(it, num, "MyAnimeList/Kitsu (\"$c\")") }
        }
        return null
    }
}
