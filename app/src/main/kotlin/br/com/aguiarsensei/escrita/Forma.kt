package br.com.aguiarsensei.escrita

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Compara a escrita com o gabarito de uma letra (Teclado 0.1.7), de três jeitos:
 *  - [nuvem]: a tinta como pontos soltos (aceita traço partido ou emendado);
 *  - traço a traço (o par de menor distância), punindo traço a mais ou a menos;
 *  - CONTATOS (ideia do professor): quais traços se tocam ou se cruzam, na escrita e no gabarito.
 *
 * [escolher] usa isso para decidir entre os palpites do reconhecedor. A palavra entra só como
 * empurrão pequeno: sozinha não troca o 1º palpite (antes trocava: 云→去, 们→门, 司→同).
 * Pesos medidos com o ML Kit de verdade; ver CLAUDE.md. Puro; testes em FormaTest.
 */
object Forma {
    private const val PONTOS = 40
    /** Custo de um traço sem par (a mais ou a menos). */
    private const val SEM_PAR = 0.35f
    /** Distância (fração do tamanho da letra) a partir da qual dois traços não se tocam. */
    private const val PERTO = 0.12f

    // Nota de um palpite (menor = melhor).
    private const val PESO_TROCAR = 1f       // sair do 1º palpite
    private const val PESO_POSICAO = 0.01f
    private const val PESO_NUVEM = 14.4f
    private const val PESO_TRACOS = 9.6f
    private const val PESO_CONTATO = 0.6f
    private const val PESO_CONTAGEM = 0.2f
    private const val PESO_PALAVRA = 0.5f    // menor que PESO_TROCAR: a palavra sozinha não troca

    /** Melhor par traço da escrita → traço do gabarito (índices ≥ tamanho do gabarito = sem par). */
    class Pares(val a: List<List<P>>, val b: List<List<P>>, val par: IntArray, val custo: Float) {
        /** Os traços do gabarito que correspondem a estes traços da escrita. */
        fun noGabarito(quais: IntRange): List<List<P>> = quais.map { par[it] }.filter { it < b.size }.map { b[it] }
    }

    fun parear(tracos: List<List<P>>, ref: List<List<P>>): Pares {
        val a = OrdemTracos.normalizar(tracos).map { OrdemTracos.reamostrar(it) }
        val b = OrdemTracos.normalizar(ref).map { OrdemTracos.reamostrar(it) }
        val n = max(a.size, b.size)
        val c = Array(n) { i -> FloatArray(n) { j -> if (i < a.size && j < b.size) distTraco(a[i], b[j]) else SEM_PAR } }
        val par = OrdemTracos.hungaro(c)
        var s = 0f
        for (i in 0 until n) s += c[i][par[i]]
        return Pares(a, b, par, s / n)
    }

    /** Diferença de contato (0 = igual ao gabarito) entre os traços i e k da escrita; null = algum sem par. */
    fun difContato(p: Pares, i: Int, k: Int): Float? {
        val x = p.par[i]; val y = p.par[k]
        if (x >= p.b.size || y >= p.b.size) return null
        return abs(contato(p.a[i], p.a[k]) - contato(p.b[x], p.b[y]))
    }

    /**
     * O melhor entre [palpites] (só letras sozinhas com gabarito; o 1º é o do reconhecedor).
     * [palavra]: 0 = não forma, 0,5 = começo de palavra, 1 = palavra com o que vem antes.
     */
    fun escolher(tracos: List<List<P>>, palpites: List<String>, palavra: (String) -> Float, gabarito: (String) -> List<List<P>>?): String? {
        val primeiro = palpites.firstOrNull() ?: return null
        val escrita = tracos.filter { it.isNotEmpty() }
        if (escrita.isEmpty() || escrita.size > Emenda.TRACOS_MAX || !umaLetra(primeiro) || gabarito(primeiro) == null) return primeiro
        val tinta = nuvem(escrita)
        var melhor = primeiro
        var menor = Float.MAX_VALUE
        palpites.forEachIndexed { i, c ->
            if (!umaLetra(c)) return@forEachIndexed
            val ref = gabarito(c) ?: return@forEachIndexed
            val p = parear(escrita, ref)
            var contatos = 0f
            for (u in escrita.indices) for (v in u + 1 until escrita.size) contatos += difContato(p, u, v) ?: 0f
            val nota = (if (i > 0) PESO_TROCAR else 0f) + PESO_POSICAO * i +
                PESO_NUVEM * distancia(tinta, nuvem(ref)) + PESO_TRACOS * p.custo +
                PESO_CONTATO * contatos / escrita.size + PESO_CONTAGEM * abs(ref.size - escrita.size) -
                PESO_PALAVRA * palavra(c)
            if (nota < menor - 1e-6f) { menor = nota; melhor = c }
        }
        return melhor
    }

    private fun umaLetra(s: String) = s.isNotEmpty() && s.codePointCount(0, s.length) == 1

    /** Distância média entre a escrita e o gabarito (0 = igual). */
    fun distancia(tracos: List<List<P>>, ref: List<List<P>>): Float = distancia(nuvem(tracos), nuvem(ref))

    /** Pontos igualmente espaçados pela tinta, com a letra encaixada numa caixa de lado 1 (sem deformar). */
    fun nuvem(tracos: List<List<P>>): FloatArray {
        val norm = OrdemTracos.normalizar(tracos)
        val total = norm.sumOf { t -> (1 until t.size).sumOf { hypot(t[it].x - t[it - 1].x, t[it].y - t[it - 1].y).toDouble() } }.toFloat()
        val passo = (total / PONTOS).takeIf { it > 0f } ?: 1f
        val r = ArrayList<Float>(PONTOS * 3)
        for (t in norm) {
            r += t[0].x; r += t[0].y
            var falta = passo
            for (k in 1 until t.size) {
                val a = t[k - 1]; val b = t[k]
                val d = hypot(b.x - a.x, b.y - a.y)
                var u = falta
                while (d > 0f && u <= d) {
                    r += a.x + (b.x - a.x) * u / d; r += a.y + (b.y - a.y) * u / d
                    u += passo
                }
                falta = u - d
            }
        }
        return r.toFloatArray()
    }

    fun distancia(a: FloatArray, b: FloatArray): Float = (ida(a, b) + ida(b, a)) / 2f

    private fun ida(a: FloatArray, b: FloatArray): Float {
        var soma = 0f
        for (i in a.indices step 2) {
            var m = Float.MAX_VALUE
            for (j in b.indices step 2) {
                val dx = a[i] - b[j]; val dy = a[i + 1] - b[j + 1]
                val d = dx * dx + dy * dy
                if (d < m) m = d
            }
            soma += kotlin.math.sqrt(m)
        }
        return soma / (a.size / 2)
    }

    /** Distância de dois traços reamostrados, no melhor sentido. */
    private fun distTraco(s: List<P>, t: List<P>): Float {
        var ida = 0f; var volta = 0f
        val n = s.size
        for (i in 0 until n) {
            ida += hypot(s[i].x - t[i].x, s[i].y - t[i].y)
            volta += hypot(s[i].x - t[n - 1 - i].x, s[i].y - t[n - 1 - i].y)
        }
        return min(ida, volta) / n
    }

    /** A menor distância entre dois grupos de traços (0 = encostam ou se cruzam). */
    fun vao(a: List<List<P>>, b: List<List<P>>): Float = a.minOf { s -> b.minOf { t -> entreTracos(s, t) } }

    /** 1 = os traços se cruzam ou se encostam; 0 = longe; no meio, quase encostam. */
    private fun contato(s: List<P>, t: List<P>): Float = (1f - entreTracos(s, t) / PERTO).coerceAtLeast(0f)

    private fun entreTracos(s: List<P>, t: List<P>): Float {
        var m = Float.MAX_VALUE
        for (i in 1 until s.size) for (j in 1 until t.size) m = min(m, entreSegmentos(s[i - 1], s[i], t[j - 1], t[j]))
        return m
    }

    private fun lado(p: P, q: P, r: P) = (q.x - p.x) * (r.y - p.y) - (q.y - p.y) * (r.x - p.x)

    private fun entreSegmentos(a: P, b: P, c: P, d: P): Float {
        if (lado(a, b, c) * lado(a, b, d) < 0 && lado(c, d, a) * lado(c, d, b) < 0) return 0f
        return min(min(ateSegmento(a, b, c), ateSegmento(a, b, d)), min(ateSegmento(c, d, a), ateSegmento(c, d, b)))
    }

    private fun ateSegmento(p: P, q: P, r: P): Float {
        val dx = q.x - p.x; val dy = q.y - p.y
        val l = (dx * dx + dy * dy).takeIf { it > 0f } ?: 1e-9f
        val u = (((r.x - p.x) * dx + (r.y - p.y) * dy) / l).coerceIn(0f, 1f)
        return hypot(r.x - p.x - u * dx, r.y - p.y - u * dy)
    }
}
