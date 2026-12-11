package br.com.aguiarsensei.palavras

/*
 * Aguiar Sensei — sugestões de palavras (português do Brasil e inglês), no aparelho.
 *
 * - Completa a palavra que está sendo digitada, pela frequência de uso
 *   (FrequencyWords, CC BY-SA 4.0; ver tools/gerar-palavras.mjs).
 * - Não exige acento: "nao" sugere "não", "voce" sugere "você", "licao" sugere "lição".
 * - Português e inglês juntos: as últimas palavras da frase decidem qual língua pesa
 *   mais (começou em inglês, sugere inglês primeiro).
 * - Mantém maiúscula: "Obr" → "Obrigado"; "OBR" → "OBRIGADO".
 * Nada sai do celular e nada é aprendido do que o aluno digita (privacidade).
 */

import android.content.Context
import java.text.Normalizer
import kotlin.math.ln

enum class LinguaPalavra { PT, EN }

class Dicionario(private val palavrasPorFrequencia: List<String>) {
    /** Chaves sem acento e minúsculas, ordenadas; cada uma aponta para (palavra, posição). */
    private val chaves: Array<String>
    private val palavras: Array<String>
    private val posicoes: IntArray
    private val conjunto: Set<String>

    init {
        val itens = palavrasPorFrequencia.mapIndexed { i, w -> Triple(chave(w), w, i) }.sortedBy { it.first }
        chaves = Array(itens.size) { itens[it].first }
        palavras = Array(itens.size) { itens[it].second }
        posicoes = IntArray(itens.size) { itens[it].third }
        conjunto = palavrasPorFrequencia.mapTo(HashSet()) { it.lowercase() }
    }

    val tamanho get() = palavras.size

    /** As [n] mais frequentes, na ordem de frequência. */
    fun maisFrequentes(n: Int): List<String> = palavrasPorFrequencia.take(n)

    fun contem(palavra: String) = palavra.lowercase() in conjunto

    /** Posição (0 = mais frequente) de uma palavra, ou null. */
    fun posicao(palavra: String): Int? {
        val k = chave(palavra)
        var i = inicio(k)
        while (i < chaves.size && chaves[i] == k) {
            if (palavras[i].equals(palavra, ignoreCase = true)) return posicoes[i]
            i++
        }
        return null
    }

    /** Palavras cuja chave começa com [prefixoChave], as mais frequentes primeiro (até [max]). */
    fun comPrefixo(prefixoChave: String, max: Int): List<Pair<String, Int>> {
        val achadas = mutableListOf<Pair<String, Int>>()
        var i = inicio(prefixoChave)
        while (i < chaves.size && chaves[i].startsWith(prefixoChave)) {
            achadas += palavras[i] to posicoes[i]
            i++
        }
        return achadas.sortedBy { it.second }.take(max)
    }

    private fun inicio(k: String): Int {
        var lo = 0; var hi = chaves.size
        while (lo < hi) {
            val m = (lo + hi) ushr 1
            if (chaves[m] < k) lo = m + 1 else hi = m
        }
        return lo
    }

    companion object {
        private val SEM_ACENTO = Regex("\\p{Mn}+")
        fun chave(s: String): String =
            SEM_ACENTO.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD), "")
    }
}

object Palavras {
    private var pt: Dicionario? = null
    private var en: Dicionario? = null

    @Synchronized
    fun preparar(context: Context) {
        if (pt == null) pt = ler(context, "aguiarsensei/palavras-pt.txt")
        if (en == null) en = ler(context, "aguiarsensei/palavras-en.txt")
    }

    private fun ler(context: Context, arq: String): Dicionario? = runCatching {
        context.assets.open(arq).bufferedReader().useLines { ls -> Dicionario(ls.filter { it.isNotBlank() && !it.startsWith("#") }.toList()) }
    }.getOrNull()

    /** Usado nos testes, sem Android. */
    @Synchronized
    fun usar(pt: Dicionario, en: Dicionario) {
        this.pt = pt; this.en = en; deslizar = null
    }

    private var deslizar: Map<String, Double>? = null

    /**
     * Palavras do "deslizar para digitar" (glide), com o peso de cada uma (0..1): as
     * DESLIZAR_PT mais usadas do português primeiro, depois as DESLIZAR_EN do inglês
     * (pesando menos). O português vem com acento: deslizar "nao" escreve "não".
     */
    @Synchronized
    fun paraDeslizar(): Map<String, Double> {
        deslizar?.let { return it }
        val p = pt ?: return emptyMap()
        val e = en ?: return emptyMap()
        val m = LinkedHashMap<String, Double>(DESLIZAR_PT + DESLIZAR_EN)
        val lp = p.maisFrequentes(DESLIZAR_PT)
        lp.forEachIndexed { i, w -> m[w] = 1.0 - 0.8 * i / lp.size }
        val le = e.maisFrequentes(DESLIZAR_EN)
        le.forEachIndexed { i, w -> if (w !in m) m[w] = 0.6 * (1.0 - 0.8 * i / le.size) }
        return m.also { deslizar = it }
    }

    const val DESLIZAR_PT = 25000
    const val DESLIZAR_EN = 8000

    /** Pedaço de palavra logo antes do cursor (letras, apóstrofo ou hífen internos). */
    fun palavraAtual(textoAntes: CharSequence): String {
        var i = textoAntes.length
        while (i > 0) {
            val c = textoAntes[i - 1]
            if (Character.isLetter(c) || ((c == '\'' || c == '’' || c == '-') && i > 1 && Character.isLetter(textoAntes[i - 2]))) i-- else break
        }
        // Não começa com apóstrofo/hífen.
        while (i < textoAntes.length && !Character.isLetter(textoAntes[i])) i++
        return textoAntes.substring(i)
    }

    /** Até 6 palavras antes da atual, para saber a língua da frase. */
    fun palavrasAnteriores(textoAntes: CharSequence): List<String> {
        val atual = palavraAtual(textoAntes)
        val resto = textoAntes.substring(0, textoAntes.length - atual.length)
        // Só a frase atual: para no último ponto final, de exclamação ou interrogação.
        val frase = resto.substring(resto.indexOfLast { it == '.' || it == '!' || it == '?' || it == '\n' } + 1)
        return Regex("[\\p{L}'’]+").findAll(frase).map { it.value }.toList().takeLast(6)
    }

    /** Peso de cada língua pelo contexto (palavras que só existem numa das listas comuns). */
    fun pesos(anteriores: List<String>): Map<LinguaPalavra, Double> {
        val p = pt; val e = en
        var votosPt = 0; var votosEn = 0
        if (p != null && e != null) for (w in anteriores) {
            val rp = p.posicao(w)?.takeIf { it < 20000 }
            val re = e.posicao(w)?.takeIf { it < 20000 }
            when {
                rp != null && re == null -> votosPt++
                re != null && rp == null -> votosEn++
                rp != null && re != null -> if (rp < re) votosPt++ else if (re < rp) votosEn++
            }
        }
        return when {
            votosEn > votosPt -> mapOf(LinguaPalavra.PT to 0.25, LinguaPalavra.EN to 1.0)
            votosPt > votosEn -> mapOf(LinguaPalavra.PT to 1.0, LinguaPalavra.EN to 0.25)
            else -> mapOf(LinguaPalavra.PT to 1.0, LinguaPalavra.EN to 0.6) // sem pista: português primeiro
        }
    }

    /**
     * Até [max] sugestões para a palavra que está sendo digitada. Vazia se não há
     * palavra (o aluno acabou de dar espaço) ou se ela tem 1 letra só e já é palavra.
     */
    fun sugerir(textoAntes: CharSequence, max: Int = 3): List<String> {
        val digitada = palavraAtual(textoAntes)
        if (digitada.isEmpty()) return emptyList()
        val p = pt ?: return emptyList()
        val e = en ?: return emptyList()
        val k = Dicionario.chave(digitada)
        val peso = pesos(palavrasAnteriores(textoAntes))

        // Se o que foi digitado já é uma palavra comum ("Tudo", "bem"), só vale sugerir
        // continuações também comuns — nada de "Tudor" ou "bemol".
        val jaPalavra = listOfNotNull(p.posicao(digitada), e.posicao(digitada)).minOrNull()
        val limite = if (jaPalavra == null) Int.MAX_VALUE else jaPalavra * 5 + 2000

        data class Opcao(val palavra: String, val nota: Double)
        val opcoes = mutableListOf<Opcao>()
        for ((lingua, dic) in listOf(LinguaPalavra.PT to p, LinguaPalavra.EN to e)) {
            for ((w, pos) in dic.comPrefixo(k, 12)) {
                if (pos > limite) continue
                var nota = ln(peso.getValue(lingua)) - ln(pos + 2.0)
                // A palavra inteira já digitada (só faltava o acento) vem antes das continuações.
                if (Dicionario.chave(w) == k) nota += 3.0
                opcoes += Opcao(w, nota)
            }
        }
        return opcoes
            .sortedByDescending { it.nota }
            .map { combinarMaiusculas(digitada, it.palavra) }
            .distinct()
            .filter { it != digitada } // sugerir exatamente o que já está escrito não ajuda
            .take(max)
    }

    /** Copia o jeito de maiúscula do que foi digitado: "Obr" → "Obrigado", "OBR" → "OBRIGADO". */
    fun combinarMaiusculas(digitada: String, sugestao: String): String = when {
        digitada.length > 1 && digitada.all { !it.isLetter() || it.isUpperCase() } -> sugestao.uppercase()
        digitada.first().isUpperCase() -> sugestao.replaceFirstChar { it.uppercase() }
        else -> sugestao
    }
}
