package br.com.aguiarsensei.visual

import br.com.aguiarsensei.escrita.EstiloTraco

/**
 * Como o traço da escrita à mão some depois de virar letra (Teclado 0.0.41).
 * ESMAECER: a tinta clareia até sumir. SUBIR_ESTRELAS (Tanabata, 0.0.44): o rio de luz se
 * apaga primeiro e as estrelas sobem ao céu, com a poeira estelar saindo de todo o traço.
 * Cada cosmético novo pode ter o seu (ex.: desfazer-se em pétalas): acrescentar aqui, em
 * [Tempos.sumir] e na camada "saindo" do PainelEscrita.
 * Sempre decorativo: o quadro fica livre para a próxima letra na hora.
 */
enum class JeitoDeSumir {
    ESMAECER,
    SUBIR_ESTRELAS,
    ;

    companion object {
        fun doEstilo(e: EstiloTraco): JeitoDeSumir = when (e) {
            EstiloTraco.TANABATA -> SUBIR_ESTRELAS
            else -> ESMAECER
        }
    }
}
