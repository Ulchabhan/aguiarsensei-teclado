package dev.patrickgold.florisboard.ime.keyboard3

/**
 * Aguiar Sensei 0.1.4: quanto apagar antes do cursor e o que escrever para ir de [antiga] a
 * [nova] (o trecho antes do cursor, antes e depois da tecla). Só o fim que mudou: o começo
 * igual fica intocado no app. Puro (EdicaoRelativaTest).
 */
object EdicaoRelativa {
    fun calcular(antiga: String, nova: String): Pair<Int, String> {
        var p = 0
        val max = minOf(antiga.length, nova.length)
        while (p < max && antiga[p] == nova[p]) p++
        // Não corta um emoji (par de surrogates) no meio.
        if (p > 0 && Character.isHighSurrogate(antiga[p - 1])) p--
        return (antiga.length - p) to nova.substring(p)
    }
}
