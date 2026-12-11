package br.com.aguiarsensei.visual

/**
 * Como o traço da escrita à mão some depois de virar letra (Teclado 0.0.41).
 * Hoje só ESMAECER (a tinta clareia até sumir). No futuro cada tema terá o seu jeito
 * (ex.: desfazer-se em pétalas de rosa): é só acrescentar aqui e tratar em PainelEscrita,
 * na camada "saindo", que já recebe os traços e o progresso (opacidade de 1 a 0).
 * Sempre decorativo: o quadro fica livre para a próxima letra na hora.
 */
enum class JeitoDeSumir {
    ESMAECER,
    ;

    companion object {
        /** O jeito do tema em uso (por enquanto todos esmaecem). */
        fun doTema(@Suppress("UNUSED_PARAMETER") temaId: String?): JeitoDeSumir = ESMAECER
    }
}
