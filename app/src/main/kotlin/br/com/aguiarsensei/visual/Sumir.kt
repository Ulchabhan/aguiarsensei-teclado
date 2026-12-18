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
    /** Kitsune-bi (0.0.46): o fogo se recolhe em bolinhas (onibi) que sobem em ziguezague. */
    ONIBI,
    /** Senbazuru (0.0.47): o papel some enquanto os tsurus voam e o selo 千 carimba. */
    TSURUS,
    /** Orochi (0.0.51): uma onda de calor percorre o corpo (as escamas viram brasa e cinza) e saem serpentes de brasa. */
    CALOR,
    /** Taiji (0.1.8): a tinta se recolhe, as gotas correm em espiral e um pequeno taiji gira meia volta e some. */
    RECOLHER,
    /** Bússola (0.1.9): o bronze se fecha, faíscas correm ao centro e a colher do luopan gira e aponta o sul. */
    APONTAR,
    /** Lanternas (0.1.10): a luz do papel recolhe em lanternas que sobem balançando e o selo 福 carimba. */
    SUBIR_LANTERNAS,
    /** Portão do Dragão (0.1.11): a água escoa, a carpa salta o portão, vira dragão e o selo 龍 carimba. */
    SALTAR_PORTAO,
    /** Alice (0.1.12): a escrita some da ponta da cauda, o Gato de Cheshire aparece e some; o sorriso fica por último. */
    SORRISO,
    ;

    companion object {
        fun doEstilo(e: EstiloTraco): JeitoDeSumir = when (e) {
            EstiloTraco.TANABATA -> SUBIR_ESTRELAS
            EstiloTraco.KITSUNE -> ONIBI
            EstiloTraco.SENBAZURU -> TSURUS
            EstiloTraco.OROCHI -> CALOR
            EstiloTraco.TAIJI -> RECOLHER
            EstiloTraco.BUSSOLA -> APONTAR
            EstiloTraco.LANTERNAS -> SUBIR_LANTERNAS
            EstiloTraco.DRAGAO -> SALTAR_PORTAO
            EstiloTraco.ALICE -> SORRISO
            else -> ESMAECER
        }
    }
}
