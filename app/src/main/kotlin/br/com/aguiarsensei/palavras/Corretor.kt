package br.com.aguiarsensei.palavras

/*
 * Aguiar Sensei — correção automática e contexto da frase no português (Teclado 0.0.35).
 *
 * Como decide (tudo no celular; nada do que o aluno digita é guardado além da sessão):
 * - Palavras parecidas com a digitada por uma distância de edição com pesos de celular:
 *   tecla vizinha custa menos que tecla longe, letra repetida ou esquecida em dobro ("pasaro"),
 *   letras trocadas de lugar ("qeuro") e acento/cedilha não custam nada ("nao" → "não").
 * - Cada palavra candidata tem uma chance: frequência geral (posição na lista) misturada com a
 *   chance de vir depois da palavra anterior (pares do Tatoeba, [Pares]).
 * - Só corrige se a melhor candidata for bem mais provável do que o aluno ter querido escrever
 *   exatamente aquilo (nome, gíria) e bem melhor que a segunda colocada. Palavra que existe
 *   nunca é trocada; nome com maiúscula no meio da frase e abreviações ("vc", "pq") também não.
 * - ⌫ logo depois desfaz a correção, e aquela palavra não é corrigida de novo na sessão.
 */

import kotlin.math.abs
import kotlin.math.ln

/** Pares "palavra anterior → seguinte" com contagens (assets/aguiarsensei/pares-pt.txt). */
class Pares(linhas: Sequence<String>) {
    private class Seguintes(val palavras: Array<String>, val contagens: IntArray, val total: Int)
    private val mapa = HashMap<String, Seguintes>()

    init {
        for (l in linhas) {
            if (l.isBlank() || l.startsWith("#")) continue
            val tab = l.indexOf('\t')
            if (tab <= 0) continue
            val itens = l.substring(tab + 1).split(' ').mapNotNull { par ->
                val dp = par.lastIndexOf(':')
                if (dp <= 0) null else par.substring(0, dp) to (par.substring(dp + 1).toIntOrNull() ?: return@mapNotNull null)
            }
            if (itens.isEmpty()) continue
            mapa[l.substring(0, tab)] = Seguintes(
                Array(itens.size) { itens[it].first }, IntArray(itens.size) { itens[it].second }, itens.sumOf { it.second },
            )
        }
    }

    fun conhece(anterior: String) = anterior.lowercase() in mapa

    /** Chance de [palavra] vir logo depois de [anterior] (0 se o par nunca foi visto). */
    fun chance(anterior: String, palavra: String): Double {
        val s = mapa[anterior.lowercase()] ?: return 0.0
        val w = palavra.lowercase()
        for (i in s.palavras.indices) if (s.palavras[i] == w) return s.contagens[i].toDouble() / s.total
        return 0.0
    }

    /** Todas as seguintes de [anterior] com a chance de cada uma (0.0.42: busca uma vez só por correção). */
    fun chancesDepois(anterior: String): Map<String, Double> {
        val s = mapa[anterior.lowercase()] ?: return emptyMap()
        val m = HashMap<String, Double>(s.palavras.size * 2)
        for (i in s.palavras.indices) m[s.palavras[i]] = s.contagens[i].toDouble() / s.total
        return m
    }

    /** As [n] seguintes mais comuns de [anterior]. */
    fun seguintes(anterior: String, n: Int): List<String> =
        mapa[anterior.lowercase()]?.palavras?.take(n) ?: emptyList()

    companion object {
        const val INICIO = "<s>"
    }
}

/** Posição das teclas do teclado português (QWERTY com Ç), para saber quais são vizinhas. */
object Teclas {
    private val x = FloatArray(128) { -99f }
    private val y = FloatArray(128) { -99f }

    init {
        // Linhas como no qwerty-pt.xml: "a" fica sob o "q"; "z" começa depois do shift (1,5 tecla).
        listOf("qwertyuiop" to 0f, "asdfghjkl" to 0f, "zxcvbnm" to 1.5f).forEachIndexed { linha, (letras, desloc) ->
            letras.forEachIndexed { i, c -> x[c.code] = desloc + i; y[c.code] = linha.toFloat() }
        }
    }

    private val tabela = BooleanArray(128 * 128).also { t ->
        for (a in 0 until 128) for (b in 0 until 128) {
            val dx = x[a] - x[b]
            val dy = y[a] - y[b]
            t[a * 128 + b] = x[a] > -99f && x[b] > -99f && dx * dx + dy * dy <= 2.3f
        }
    }

    fun vizinhas(a: Char, b: Char): Boolean =
        a.code < 128 && b.code < 128 && tabela[a.code * 128 + b.code]
}

object Corretor {
    /** Custo máximo de edição aceito, pelo tamanho da palavra digitada. */
    fun limite(tamanho: Int): Float = when {
        tamanho <= 2 -> 0f // só acento ("e" não vira "é": as duas existem; "ja" vira "já")
        tamanho <= 4 -> 1.0f
        tamanho <= 7 -> 1.7f
        else -> 2.2f
    }

    private const val INF = 99f
    /** Quanto cada unidade de erro de digitação tira da chance (ln): 4,5 ≈ 1 erro = 90× menos provável. */
    private const val PESO_ERRO = 4.5
    private val buffers = ThreadLocal.withInitial { Array(3) { FloatArray(24) } }

    /**
     * Distância de edição com pesos de celular entre duas chaves (minúsculas, sem acento).
     * Para assim que passa de [limite] (devolve um valor acima dele).
     */
    fun custo(a: String, b: String, limite: Float): Float {
        val n = a.length
        val m = b.length
        if (abs(n - m) > limite + 0.01f) return INF
        val buf = buffers.get()!!
        if (buf[0].size < m + 1) for (i in 0..2) buf[i] = FloatArray(m + 9)
        var antes2 = buf[0]
        var antes = buf[1]
        var atual = buf[2]
        for (j in 0..m) antes[j] = if (j == 0) 0f else antes[j - 1] + faltou(b, j - 1)
        for (i in 1..n) {
            val ca = a[i - 1]
            atual[0] = antes[0] + sobrou(a, i - 1)
            var menor = atual[0]
            for (j in 1..m) {
                val cb = b[j - 1]
                val troca = if (ca == cb) 0f else if (Teclas.vizinhas(ca, cb)) 0.6f else 1f
                var v = antes[j - 1] + troca
                val s = antes[j] + sobrou(a, i - 1)
                if (s < v) v = s
                val f = atual[j - 1] + faltou(b, j - 1)
                if (f < v) v = f
                if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == cb && ca != cb) {
                    val t = antes2[j - 2] + 0.7f
                    if (t < v) v = t
                }
                atual[j] = v
                if (v < menor) menor = v
            }
            if (menor > limite + 0.01f) return INF
            val r = antes2; antes2 = antes; antes = atual; atual = r
        }
        return antes[m]
    }

    /** Letra digitada a mais: dobrada sem querer ("caasa") ou tecla vizinha da anterior custam menos. */
    private fun sobrou(a: String, i: Int): Float = when {
        i > 0 && a[i - 1] == a[i] -> 0.5f
        i > 0 && Teclas.vizinhas(a[i - 1], a[i]) -> 0.8f
        else -> 1f
    }

    /** Letra que faltou: a segunda de uma dupla ("pasaro" → "pássaro") custa menos. */
    private fun faltou(b: String, j: Int): Float = if (j > 0 && b[j - 1] == b[j]) 0.5f else 1f

    data class Candidato(val palavra: String, val custo: Float, val nota: Double)

    /**
     * Chance de o aluno querer escrever exatamente uma palavra que não está na lista (nome, gíria):
     * menor quanto mais longa — "tecnicametne" quase nunca é de propósito, "Ivo" pode ser.
     */
    fun notaDaDigitada(tamanho: Int): Double = ln(unigrama(60000)) - 0.6 * (tamanho - 4).coerceAtLeast(0)

    /** Frequência geral pela posição (lei de Zipf: 1/posição, normalizada para ~70 mil palavras). */
    fun unigrama(pos: Int): Double = 1.0 / ((pos + 2) * 11.5)

    /** Abreviações comuns de mensagem que não devem ser corrigidas. */
    private val ABREVIACOES = setOf(
        "vc", "vcs", "pq", "tb", "tbm", "blz", "msg", "obg", "vlw", "qdo", "qnd", "hj", "oq", "td", "tds",
        "cmg", "ctz", "sdds", "bjs", "bj", "abs", "mto", "mt", "mts", "pfv", "pls", "dps", "agr", "fds", "kd",
        "ok", "okay", "rs", "rsrs", "kk", "kkk", "kkkk", "haha", "hahaha", "aff", "eh", "neh", "ne", "tá", "ta", "pra", "pro",
    )

    /** Palavras que o aluno manteve (desfez a correção ou tocou na palavra entre aspas): só nesta sessão. */
    private val mantidas = HashSet<String>()

    @Synchronized fun manter(palavra: String) { mantidas += palavra.lowercase(); Palavras.esquecerCache() }
    @Synchronized private fun mantida(palavra: String) = palavra.lowercase() in mantidas

    /**
     * Candidatas a correção para [digitada], da melhor para a pior. [anterior] é a palavra antes
     * (ou [Pares.INICIO] no começo da frase); [pesoPt]/[pesoEn] vêm da língua da frase.
     */
    /**
     * Quantas letras podem estar numa palavra e não na outra dentro do [limite] (0.0.42).
     * Todo erro que muda o conjunto de letras custa ≥ 0,6 (troca) e muda ≤ 2 letras; dobrar,
     * esquecer a dupla e inverter não mudam. Então com d letras diferentes o custo é
     * ≥ 0,6·⌈d/2⌉ — passou do limite, nem calcula a distância. Mesmo resultado, bem mais rápido.
     */
    fun letrasDiferentesMax(limite: Float): Int {
        var d = 0
        while (0.6f * ((d + 2) / 2) <= limite + 0.01f) d++
        return d
    }

    fun candidatos(
        digitada: String, anterior: String?, pt: Dicionario, en: Dicionario, pares: Pares?,
        pesoPt: Double, pesoEn: Double, max: Int = 5,
    ): List<Candidato> {
        val k = Dicionario.chave(digitada)
        val lim = limite(k.length)
        val usarPares = anterior != null && pares != null && pares.conhece(anterior)
        val depois = if (usarPares) pares!!.chancesDepois(anterior!!) else emptyMap()
        val mk = Dicionario.mascara(k)
        val difMax = letrasDiferentesMax(lim)
        val achadas = HashMap<String, Candidato>()
        // Frase em português (ou sem pista): não troca por palavra inglesa.
        val dics = if (pesoEn > pesoPt) listOf(Triple(pt, pesoPt, true), Triple(en, pesoEn, false)) else listOf(Triple(pt, pesoPt, true))
        for ((dic, peso, ehPt) in dics) {
            val maxPos = if (ehPt) Int.MAX_VALUE else 15000 // do inglês, só as comuns
            for (tam in (k.length - lim.toInt()).coerceAtLeast(1)..(k.length + lim.toInt())) {
                for (i in dic.indicesComTamanho(tam)) {
                    val pos = dic.posicaoEm(i)
                    if (pos > maxPos) continue
                    val ck = dic.chaveEm(i)
                    // Primeira letra errada é rara: só se for tecla vizinha.
                    if (ck[0] != k[0] && !Teclas.vizinhas(ck[0], k[0])) continue
                    if (Integer.bitCount(mk xor dic.mascaraEm(i)) > difMax) continue
                    val c = custo(k, ck, lim)
                    if (c > lim + 0.01f) continue
                    val w = dic.palavraEm(i)
                    val chaveW = w.lowercase()
                    val bi = if (usarPares && ehPt) depois[chaveW] ?: 0.0 else 0.0
                    val chance = if (usarPares) 0.5 * bi + 0.5 * unigrama(pos) else unigrama(pos)
                    // Acento a mais/a menos não conta, mas entre formas com a mesma chave ganha a mais comum.
                    val nota = ln(chance) + ln(peso) - PESO_ERRO * c - (if (ck[0] != k[0]) 0.5 else 0.0)
                    val atual = achadas[chaveW]
                    if (atual == null || atual.nota < nota) achadas[chaveW] = Candidato(w, c, nota)
                }
            }
        }
        return achadas.values.sortedByDescending { it.nota }.take(max)
    }

    /**
     * A correção que seria feita para [digitada] ao dar espaço/pontuação, ou null para deixar como
     * está. [comecoDaFrase] = é a primeira palavra da frase (maiúscula ali não é nome próprio).
     */
    fun correcao(
        digitada: String, anterior: String?, comecoDaFrase: Boolean, pt: Dicionario, en: Dicionario,
        pares: Pares?, pesoPt: Double, pesoEn: Double, calculadas: List<Candidato>? = null,
    ): String? {
        if (digitada.length < 2 || !digitada.all { it.isLetter() }) return null
        val resto = digitada.substring(1)
        if (resto.any { it.isUpperCase() }) return null // SIGLA ou mIsTuRa: deixa
        if (digitada[0].isUpperCase() && !comecoDaFrase) return null // nome próprio
        val minus = digitada.lowercase()
        if (pt.contem(minus) || minus in ABREVIACOES || mantida(minus)) return null
        // A lista do inglês (legendas) tem "nao", "ja"…: numa frase em português, se a forma com
        // acento é bem mais comum, é erro de acento e não palavra inglesa.
        if (en.contem(minus)) {
            val formaPt = pt.melhorComChave(Dicionario.chave(minus))
            val posEn = en.posicao(minus) ?: Int.MAX_VALUE
            if (formaPt == null || pesoPt < pesoEn || formaPt.second * 4 > posEn) return null
        }
        val cs = calculadas ?: candidatos(digitada, anterior, pt, en, pares, pesoPt, pesoEn, max = 2)
        val melhor = cs.firstOrNull() ?: return null
        if (melhor.custo > 0f) {
            // Começo de palavra comum ("obri" de "obrigado"): o aluno pode ter parado de propósito.
            if (pt.comPrefixo(Dicionario.chave(minus), 1).any { it.second < 20000 && it.first.length > minus.length }) return null
            if (melhor.nota < notaDaDigitada(digitada.length)) return null // não é muito mais provável que o digitado
            val segunda = cs.getOrNull(1)
            if (segunda != null && melhor.nota - segunda.nota < 1.0) return null // dúvida: não arrisca
        }
        return Palavras.combinarMaiusculas(digitada, melhor.palavra)
    }
}
