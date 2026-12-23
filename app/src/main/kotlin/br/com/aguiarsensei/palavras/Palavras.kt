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
 * - Aprende (0.1.3) as palavras e os pares que o aluno usa, só no celular (Memoria.kt).
 * Nada sai do celular (privacidade).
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
    /** Que letras cada chave tem (1 bit por letra; 0.0.42): filtro rápido do corretor. */
    private val mascaras: IntArray
    private val conjunto: Set<String>

    init {
        val itens = palavrasPorFrequencia.mapIndexed { i, w -> Triple(chave(w), w, i) }.sortedBy { it.first }
        chaves = Array(itens.size) { itens[it].first }
        palavras = Array(itens.size) { itens[it].second }
        posicoes = IntArray(itens.size) { itens[it].third }
        mascaras = IntArray(itens.size) { mascara(chaves[it]) }
        conjunto = palavrasPorFrequencia.mapTo(HashSet()) { it.lowercase() }
    }

    val tamanho get() = palavras.size

    /** As [n] mais frequentes, na ordem de frequência. */
    fun maisFrequentes(n: Int): List<String> = palavrasPorFrequencia.take(n)

    fun contem(palavra: String) = palavra.lowercase() in conjunto

    /** Como a lista escreve [palavra] ("brasil" → "Brasil"), com os mesmos acentos, ou null. */
    fun formaDe(palavra: String): String? {
        val k = chave(palavra)
        var i = inicio(k)
        while (i < chaves.size && chaves[i] == k) {
            if (palavras[i].equals(palavra, ignoreCase = true)) return palavras[i]
            i++
        }
        return null
    }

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
        // Guarda só as [max] melhores enquanto anda: a primeira letra de uma palavra tem milhares delas.
        val melhores = IntArray(max)
        var n = 0
        var i = inicio(prefixoChave)
        while (i < chaves.size && chaves[i].startsWith(prefixoChave)) {
            val pos = posicoes[i]
            if (n < max || pos < posicoes[melhores[n - 1]]) {
                var j = if (n < max) n++ else n - 1
                while (j > 0 && posicoes[melhores[j - 1]] > pos) { melhores[j] = melhores[j - 1]; j-- }
                melhores[j] = i
            }
            i++
        }
        return List(n) { palavras[melhores[it]] to posicoes[melhores[it]] }
    }

    /** A palavra mais comum com a chave [k] (mesmas letras sem acento) e a posição dela. */
    fun melhorComChave(k: String): Pair<String, Int>? {
        var i = inicio(k)
        var melhor: Pair<String, Int>? = null
        while (i < chaves.size && chaves[i] == k) {
            if (melhor == null || posicoes[i] < melhor.second) melhor = palavras[i] to posicoes[i]
            i++
        }
        return melhor
    }

    /** Índices internos das palavras cuja chave tem [n] letras (para a correção). */
    fun indicesComTamanho(n: Int): IntArray = porTamanho[n] ?: VAZIO
    fun chaveEm(i: Int) = chaves[i]
    fun palavraEm(i: Int) = palavras[i]
    fun posicaoEm(i: Int) = posicoes[i]
    fun mascaraEm(i: Int) = mascaras[i]
    private val porTamanho: Map<Int, IntArray> by lazy {
        chaves.indices.groupBy { chaves[it].length }.mapValues { it.value.toIntArray() }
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
        private val VAZIO = IntArray(0)
        private val SEM_ACENTO = Regex("\\p{Mn}+")
        /** Bit por letra a–z; outros sinais caem nos bits 26–30. */
        fun mascara(k: String): Int {
            var m = 0
            for (c in k) m = m or (1 shl (if (c in 'a'..'z') c - 'a' else 26 + c.code % 5))
            return m
        }

        fun chave(s: String): String {
            val m = s.lowercase()
            // Sem nenhum acento (a maioria): nada a tirar. Carregar as listas passa por aqui 100 mil vezes.
            if (m.all { it.code < 128 }) return m
            return SEM_ACENTO.replace(Normalizer.normalize(m, Normalizer.Form.NFD), "")
        }
    }
}

object Palavras {
    private var pt: Dicionario? = null
    private var en: Dicionario? = null
    private var pares: Pares? = null
    private var acentos: Acentos? = null
    private var trocas: Trocas? = null
    private var crase: Crase? = null
    /** 0.1.17: pares e trocas pela frase do inglês. */
    private var paresEn: Pares? = null
    private var trocasEn: Acentos? = null
    /** Códigos (hashCode) de palavras grosseiras: não são sugeridas, mas também não viram outra palavra. */
    private var grosseiras: Set<Int> = emptySet()
    fun naoCorrigir(minuscula: String) = minuscula.hashCode() in grosseiras

    @Synchronized
    fun preparar(context: Context) {
        val t0 = android.os.SystemClock.elapsedRealtime()
        val faltava = pt == null
        if (pt == null) pt = ler(context, "aguiarsensei/palavras-pt.txt")
        if (en == null) en = ler(context, "aguiarsensei/palavras-en.txt")
        Memoria.preparar(context)
        if (pares == null) pares = runCatching {
            context.assets.open("aguiarsensei/pares-pt.txt").bufferedReader().useLines { Pares(it) }
        }.onFailure { android.util.Log.e(LOG, "pares: falhou (${it.javaClass.simpleName})") }.getOrNull()
        if (acentos == null) acentos = runCatching {
            context.assets.open("aguiarsensei/acentos-pt.txt").bufferedReader().useLines { Acentos(it) }
        }.onFailure { android.util.Log.e(LOG, "acentos: falhou (${it.javaClass.simpleName})") }.getOrNull()
        if (trocas == null) trocas = runCatching {
            context.assets.open("aguiarsensei/trocas-pt.txt").bufferedReader().useLines { Trocas(it) }
        }.onFailure { android.util.Log.e(LOG, "trocas: falhou (${it.javaClass.simpleName})") }.getOrNull()
        if (paresEn == null) paresEn = runCatching {
            context.assets.open("aguiarsensei/pares-en.txt").bufferedReader().useLines { Pares(it) }
        }.onFailure { android.util.Log.e(LOG, "pares-en: falhou (${it.javaClass.simpleName})") }.getOrNull()
        if (trocasEn == null) trocasEn = runCatching {
            context.assets.open("aguiarsensei/trocas-en.txt").bufferedReader().useLines { Acentos(it) }
        }.onFailure { android.util.Log.e(LOG, "trocas-en: falhou (${it.javaClass.simpleName})") }.getOrNull()
        if (crase == null) crase = runCatching {
            context.assets.open("aguiarsensei/crase-pt.txt").bufferedReader().useLines { Crase(it) }
        }.onFailure { android.util.Log.e(LOG, "crase: falhou (${it.javaClass.simpleName})") }.getOrNull()
        if (grosseiras.isEmpty()) runCatching {
            context.assets.open("aguiarsensei/nao-corrigir-pt.txt").bufferedReader().useLines { ls -> grosseiras = ls.mapNotNull { it.toIntOrNull() }.toSet() }
        }
        // Diagnóstico (0.0.43): só contagens e tempo, nunca texto.
        if (faltava) android.util.Log.i(LOG, "listas: pt=${pt?.tamanho ?: -1} en=${en?.tamanho ?: -1} pares=${pares != null} em ${android.os.SystemClock.elapsedRealtime() - t0} ms")
    }

    const val LOG = "AguiarPalavras"

    private fun ler(context: Context, arq: String): Dicionario? = runCatching {
        context.assets.open(arq).bufferedReader().useLines { ls -> Dicionario(ls.filter { it.isNotBlank() && !it.startsWith("#") }.toList()) }
    }.onFailure { android.util.Log.e(LOG, "$arq: falhou (${it.javaClass.simpleName})") }.getOrNull()

    /** Usado nos testes, sem Android. */
    @Synchronized
    fun usar(pt: Dicionario, en: Dicionario, pares: Pares? = null, acentos: Acentos? = null, trocas: Trocas? = null, grosseiras: Set<Int> = emptySet(), crase: Crase? = null,
        paresEn: Pares? = null, trocasEn: Acentos? = null,
    ) {
        this.grosseiras = grosseiras; this.crase = crase; this.paresEn = paresEn; this.trocasEn = trocasEn
        this.pt = pt; this.en = en; this.pares = pares; this.acentos = acentos; this.trocas = trocas; deslizar = null; cache = null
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
        // Palavras do aluno (0.1.3) que não estão nas listas: entram com peso médio (o contexto
        // do aluno, em notaContexto, faz o resto). Entram na próxima vez que o teclado abrir.
        for ((w, n) in Memoria.paraDeslizar()) if (w !in m && w.lowercase() !in m) m[w] = (0.3 + 0.1 * n).coerceAtMost(0.8)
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
        val p = pt ?: return emptyList()
        val e = en ?: return emptyList()
        val peso = pesos(palavrasAnteriores(textoAntes))
        val (anterior, comeco) = contexto(textoAntes)
        if (digitada.isEmpty()) return proximas(anterior, comeco, peso, max)
        val k = Dicionario.chave(digitada)
        val ctx = pares?.takeIf { anterior != null && it.conhece(anterior) }
        val ctxEn = paresEn?.takeIf { anterior != null && it.conhece(anterior) }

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
                // Contexto: palavra que costuma vir depois da anterior sobe ("muito ob" → "obrigado").
                if (ctx != null && lingua == LinguaPalavra.PT) nota += 2.0 * ln(1.0 + 40.0 * ctx.chance(anterior!!, w))
                if (ctxEn != null && lingua == LinguaPalavra.EN) nota += 2.0 * ln(1.0 + 40.0 * ctxEn.chance(anterior!!, w))
                opcoes += Opcao(w, nota + bonusDoAluno(anterior, w))
            }
        }
        // Palavras do próprio aluno (0.1.3): as que ele usa e talvez nem estejam no dicionário.
        val jaTem = opcoes.mapTo(HashSet()) { it.palavra.lowercase() }
        for ((w, n) in Memoria.comPrefixo(k, 6)) {
            if (w.lowercase() in jaTem) continue
            val pos = listOfNotNull(p.posicao(w), e.posicao(w)).minOrNull()
            if (pos == null && n < Memoria.MIN_FORA_DO_DICIONARIO) continue // pode ser erro de digitação
            if (pos != null && pos > limite) continue
            var nota = ln(peso.getValue(LinguaPalavra.PT)) - ln((pos ?: 5000) + 2.0)
            if (Dicionario.chave(w) == k) nota += 3.0
            opcoes += Opcao(w, nota + bonusDoAluno(anterior, w))
        }
        val completas = opcoes
            .sortedByDescending { it.nota }
            .map { combinarMaiusculas(digitada, it.palavra) }
            .distinct()
            .filter { it != digitada } // sugerir exatamente o que já está escrito não ajuda
        // Erro de digitação: a correção vem primeiro e a palavra como foi digitada, entre aspas,
        // logo depois (tocar nela mantém e ensina o teclado a não corrigir de novo).
        val (corrBruta, cands) = analisar(digitada, anterior, comeco, peso)
        // O aluno já escreve assim (gíria, nome): não é erro.
        // 0.1.13: erro clássico ou acento pedido pela frase ("você esta" → "está") também vem primeiro.
        val corr = contracao(digitada) ?: (if (ingles(peso)) daIngles(digitada, anterior, null) else null)
            ?: corrBruta?.takeUnless { Memoria.usouAssim(digitada) } ?: daFrase(digitada, anterior, comeco, peso, null)
        if (corr != null) {
            return (listOf(corr, ASPAS_ABRE + digitada + ASPAS_FECHA) + completas.filter { !it.equals(corr, ignoreCase = true) }).take(max)
        }
        if (completas.size >= max) return completas.take(max)
        // Palavra que já existe só recebe parecidas comuns do português (nada de "hope" para "hoje").
        val parecidas = cands.filter { it.custo > 0f && (jaPalavra == null || (p.posicao(it.palavra) ?: Int.MAX_VALUE) < 8000) }.map { combinarMaiusculas(digitada, it.palavra) }
        return (completas + parecidas).distinct().filter { it != digitada }.take(max)
    }

    const val ASPAS_ABRE = "“"
    const val ASPAS_FECHA = "”"

    /** Palavra anterior (ou [Pares.INICIO] no começo da frase) e se a palavra atual abre a frase. */
    fun contexto(textoAntes: CharSequence): Pair<String?, Boolean> {
        val atual = palavraAtual(textoAntes)
        val resto = textoAntes.substring(0, textoAntes.length - atual.length).trimEnd(' ')
        if (resto.isEmpty() || resto.last() in ".!?\n") return Pares.INICIO to true
        if (!resto.last().isLetter()) return null to false // depois de vírgula etc.: sem par
        return palavraAtual(resto).lowercase() to false
    }

    /** Previsão da próxima palavra (logo depois do espaço), pelos pares do português (ou do inglês, 0.1.17). */
    private fun proximas(anterior: String?, comeco: Boolean, peso: Map<LinguaPalavra, Double>, max: Int): List<String> {
        if (anterior == null) return emptyList()
        // Primeiro o jeito do aluno ("bom" → "dia" se ele sempre escreve assim), depois o português comum.
        val doAluno = if (anterior != Pares.INICIO) Memoria.seguintes(anterior, max) else emptyList()
        val ing = ingles(peso)
        val comuns = (if (ing) paresEn else pares)?.seguintes(anterior, max + doAluno.size).orEmpty()
        return (doAluno + comuns).distinctBy { it.lowercase() }.take(max)
            .map { (if (ing) en else pt)?.formaDe(it)?.takeIf { f -> f[0].isUpperCase() } ?: it }
            .map { if (comeco) it.replaceFirstChar(Char::uppercase) else it }
    }

    /**
     * Quanto as palavras do aluno somam à nota de [w] (0.1.3): mais usada e, sobretudo, mais usada
     * depois de [anterior]. Também usado no deslizar.
     */
    fun bonusDoAluno(anterior: String?, w: String): Double =
        1.2 * ln(1.0 + Memoria.vezes(w)) + 1.5 * ln(1.0 + Memoria.vezesPar(anterior, w))

    /** Nota de contexto de [w] para o deslizar: par comum do português + jeito do aluno. */
    fun notaContexto(textoAntes: CharSequence, w: String): Double {
        val (anterior, _) = contexto(textoAntes.toString() + " ")
        val ps = pares
        val comum = if (ps != null && anterior != null) 1.5 * ln(1.0 + 40.0 * ps.chance(anterior, w)) else 0.0
        return comum + bonusDoAluno(anterior, w)
    }

    /**
     * Aprende a palavra que acabou antes do cursor (o aluno deu espaço ou pontuação, ou tocou numa
     * sugestão). [escolhida] = a palavra que vai ficar, se diferente (correção ou sugestão).
     */
    fun aprender(textoAntes: CharSequence, escolhida: String? = null, peso: Int = 1) {
        val digitada = palavraAtual(textoAntes)
        val w = escolhida ?: digitada
        if (w.isEmpty()) return
        val (anterior, _) = contexto(textoAntes)
        Memoria.aprender(w, anterior, peso)
    }

    @Volatile private var cache: Pair<String, Pair<String?, List<Corretor.Candidato>>>? = null
    fun esquecerCache() { cache = null }

    /** Correção (ou null) e candidatas parecidas; guarda o último resultado (o espaço reaproveita). */
    private fun analisar(
        digitada: String, anterior: String?, comeco: Boolean, peso: Map<LinguaPalavra, Double>, toques: FloatArray? = null,
    ): Pair<String?, List<Corretor.Candidato>> {
        val p = pt ?: return null to emptyList()
        val e = en ?: return null to emptyList()
        val chave = "$digitada|$anterior|$comeco|${peso.values}|${toques?.contentHashCode()}"
        cache?.let { if (it.first == chave) return it.second }
        val pp = peso.getValue(LinguaPalavra.PT); val pe = peso.getValue(LinguaPalavra.EN)
        // Palavra certa só precisa das bem parecidas (para a faixa); a busca larga é para erro.
        val cands = Corretor.candidatos(digitada, anterior, p, e, pares, pp, pe, limiteMax = if (p.contem(digitada)) 1f else 3f, toques = toques, paresEn = paresEn)
        val corr = if ('-' in digitada) comHifen(digitada, p) else Corretor.correcao(digitada, anterior, comeco, p, e, pares, pp, pe, cands)
        return (corr to cands).also { cache = chave to it }
    }

    /** Palavra com hífen: "terca-feira" → "terça-feira", "ajuda-lo" → "ajudá-lo". */
    private fun comHifen(digitada: String, p: Dicionario): String? {
        if (digitada.drop(1).any { it.isUpperCase() } || Corretor.mantida(digitada) || p.contem(digitada)) return null
        p.melhorComChave(Dicionario.chave(digitada))?.let { return combinarMaiusculas(digitada, it.first) }
        return Enclise.acentuar(digitada, p)
    }

    /** A frase está em outra língua, ou a palavra é para ficar como está? */
    private fun intocavel(w: String, comeco: Boolean, peso: Map<LinguaPalavra, Double>): Boolean =
        peso.getValue(LinguaPalavra.EN) > peso.getValue(LinguaPalavra.PT) ||
            w.drop(1).any { it.isUpperCase() } || (w[0].isUpperCase() && !comeco) || Corretor.mantida(w)

    /**
     * 0.1.13: correção de UMA palavra que depende da língua e não da distância: erro clássico
     * ("geito" → "jeito") ou acento pedido pela frase ("você esta" → "está").
     */
    private fun daFrase(digitada: String, anterior: String?, comeco: Boolean, peso: Map<LinguaPalavra, Double>, direita: String?): String? {
        if (digitada.isEmpty() || '-' in digitada || intocavel(digitada, comeco, peso) || Corretor.abreviacao(digitada)) return null
        if (!Memoria.usouAssim(digitada)) trocas?.de(digitada)?.takeIf { it != digitada }?.let { return combinarMaiusculas(digitada, it) }
        return acentos?.decidir(digitada.lowercase(), anterior, direita)?.let { combinarMaiusculas(digitada, it) }
    }

    /** Expressão de 2 ou 3 palavras que acaba no cursor ("sao paulo", "segunda feira"): (digitada, certa). */
    private fun expressao(textoAntes: CharSequence): Pair<String, String>? {
        val ts = trocas ?: return null
        var inicio = textoAntes.length
        for (n in 1..Trocas.MAX) {
            val w = palavraAtual(textoAntes.subSequence(0, inicio))
            if (w.isEmpty() || Corretor.mantida(w)) return null
            inicio -= w.length
            if (n > 1) {
                val trecho = textoAntes.substring(inicio)
                val certo = ts.de(trecho)
                if (certo != null && trecho.drop(1).none { it.isUpperCase() && trecho.uppercase() == trecho }) {
                    val final = if (trecho[0].isUpperCase()) certo.replaceFirstChar { it.uppercase() } else certo
                    return if (final == trecho) null else trecho to final
                }
            }
            if (inicio == 0 || textoAntes[inicio - 1] != ' ') return null
            inicio--
        }
        return null
    }

    /**
     * Correção automática antes do cursor, ao digitar espaço ou pontuação ([separador]):
     * (digitado, corrigido) ou null para deixar como está. Pode abranger a palavra anterior, quando só
     * agora a frase deixa claro o acento dela ("ela e" + "bonita" → "ela é bonita").
     */
    fun corrigir(textoAntes: CharSequence, separador: Char = ' ', toques: FloatArray? = null): Pair<String, String>? {
        val digitada = palavraAtual(textoAntes)
        if (digitada.isEmpty()) return null
        expressao(textoAntes)?.let { return it }
        val anteriores = palavrasAnteriores(textoAntes)
        val peso = pesos(anteriores)
        // 0.1.17: "dont" → "don't" em qualquer frase (nunca é palavra do português).
        contracao(digitada)?.let { return digitada to it }
        // 0.1.16: "eles tem" → "eles têm".
        if (!intocavel(digitada, false, peso)) Concordancia.plural(digitada, anteriores)?.takeIf { it != digitada }?.let { return digitada to it }
        val (anterior, comeco) = contexto(textoAntes)
        val direita = if (separador == ' ') null else Acentos.FIM
        val ing = ingles(peso)
        // "i" sozinho vira "I" no inglês e também sem pista da língua (começo da frase); não numa frase em português.
        if (peso.getValue(LinguaPalavra.EN) >= 0.6) {
            if (digitada == "i") return digitada to "I"
            if (digitada.startsWith("i'")) en?.formaDe(digitada)?.takeIf { it.startsWith("I'") }?.let { return digitada to it } // "i'm" → "I'm"
        }
        val corr = (if (ing) daIngles(digitada, anterior, direita) else null)
            ?: daFrase(digitada, anterior, comeco, peso, direita)
            ?: if (digitada.length < 2 || Memoria.usouAssim(digitada)) null // o aluno já escreve assim: não é erro
            else analisar(digitada, anterior, comeco, peso, toques?.takeIf { it.size == 2 * Dicionario.chave(digitada).length }).first
        // A palavra de antes: agora se sabe o que vem depois dela.
        val antes = textoAntes.subSequence(0, textoAntes.length - digitada.length)
        if (antes.length >= 2 && antes.last() == ' ' && antes[antes.length - 2].isLetter()) {
            val previo = antes.subSequence(0, antes.length - 1)
            val p = palavraAtual(previo)
            val (esq, comecoP) = contexto(previo)
            val nova = corr ?: digitada
            if ('-' !in p && !intocavel(p, comecoP, peso) && !Corretor.abreviacao(p)) {
                val certa = acentos?.decidir(p.lowercase(), esq, nova.lowercase()) ?: crase?.decidir(p.lowercase(), esq, nova)
                if (certa != null) return "$p $digitada" to "${combinarMaiusculas(p, certa)} $nova"
            }
            // 0.1.17: no inglês, "its a" → "it's a", "your welcome" → "you're welcome".
            if (ing && '-' !in p && p.drop(1).none { it.isUpperCase() } && !Corretor.mantida(p)) {
                val certa = trocasEn?.decidir(p.lowercase(), esq, nova.lowercase())
                if (certa != null) return "$p $digitada" to "${comI(combinarMaiusculas(p, certa))} $nova"
            }
        }
        return corr?.let { digitada to it }
    }

    private fun ingles(peso: Map<LinguaPalavra, Double>) = peso.getValue(LinguaPalavra.EN) > peso.getValue(LinguaPalavra.PT)

    /** "i'd" → "I'd": o pronome é sempre maiúsculo. */
    private fun comI(w: String) = if (w.startsWith("i'")) "I" + w.substring(1) else w

    /**
     * Contração sem apóstrofo ("dont" → "don't"), se não é palavra comum do português nem jeito do aluno
     * (a lista do português tem "im" e "ive" lá pela posição 24 mil, restos das legendas).
     */
    private fun contracao(digitada: String): String? =
        if (Memoria.usouAssim(digitada) || (pt?.posicao(digitada) ?: Int.MAX_VALUE) < 20000 || Corretor.mantida(digitada)) null
        else Ingles.contracao(digitada)

    /**
     * 0.1.17: correção de UMA palavra numa frase em inglês que não depende da distância: "i" → "I",
     * troca pela frase ("its" + fim → "it's"), nome próprio da lista ("london" → "London").
     */
    private fun daIngles(digitada: String, anterior: String?, direita: String?): String? {
        if (digitada == "i") return "I"
        if (digitada.drop(1).any { it.isUpperCase() } || Corretor.mantida(digitada) || Memoria.usouAssim(digitada)) return null
        val minus = digitada.lowercase()
        trocasEn?.decidir(minus, anterior, direita)?.let { return comI(combinarMaiusculas(digitada, it)) }
        if (digitada[0].isLowerCase()) en?.formaDe(minus)?.takeIf { it[0].isUpperCase() && it != digitada }?.let { return it }
        return null
    }

    /** Copia o jeito de maiúscula do que foi digitado: "Obr" → "Obrigado", "OBR" → "OBRIGADO". */
    fun combinarMaiusculas(digitada: String, sugestao: String): String = when {
        digitada.length > 1 && digitada.all { !it.isLetter() || it.isUpperCase() } -> sugestao.uppercase()
        digitada.first().isUpperCase() -> sugestao.replaceFirstChar { it.uppercase() }
        else -> sugestao
    }
}
