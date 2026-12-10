package br.com.aguiarsensei.escrita

/*
 * Aguiar Sensei — verificador JUSTO da ordem e da direção dos traços.
 *
 * Princípio: "na dúvida, a favor do aluno". Só damos dica quando a escrita é
 * claramente explicada por outra ordem (ou pelo traço feito ao contrário). Nunca
 * avisamos quando:
 *  - o número de traços difere do gabarito em mais de um a mais, ou a menos (traço
 *    emendado) — aceitamos o jeito do aluno. Com UM traço a mais, unimos os pedaços
 *    (ver [verificar]): partir o traço não é erro, começá-lo fora de hora é;
 *  - a forma está longe do gabarito (escrita apressada: não dá para saber a ordem);
 *  - a ordem do aluno é uma variante aceita (ordens-aceitas.txt, conferida em duas fontes).
 *
 * Gabaritos: tracos-zh.txt (Make Me a Hanzi, Arphic PL) e tracos-ja.txt (KanjiVG,
 * CC BY-SA 3.0), gerados por tools/gerar-tracos.mjs.
 * Calibrado nas 112 amostras do professor (2026-12-10): 72 aprovadas, 8 dicas em
 * erros reais (这 com 辶 primeiro, 2 ぬ e 2 め com o laço primeiro, conferidos pelos
 * horários dos traços; 3 書 com a vertical do 聿 cedo demais — KanjiVG e animCJK
 * concordam). Erros sintéticos: troca de ordem 72/72, traço invertido 70/72.
 * Com a união de traço partido (0.0.14): + 15 dicas em ね/れ/わ (horizontal curta antes da
 * vertical — KanjiVG e animCJK põem a vertical em 1º) e 2 em 飲; 去, 我, ぬ e 話 partidos
 * passam sem dica.
 */

import android.content.Context
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Ponto normalizado (caixa 0..1, y para baixo). */
data class P(val x: Float, val y: Float)

sealed interface Dica {
    /** traços do aluno (1, 2, …) que pertencem a outra posição: aluno -> gabarito. */
    data class Ordem(val fora: List<Pair<Int, Int>>) : Dica
    /** traço do GABARITO (1, 2, …) que o aluno fez no sentido contrário. */
    data class Invertido(val traco: Int) : Dica
}

object OrdemTracos {
    const val N = 8
    const val FORMA_MAX = 0.30f    // custo médio acima disto: forma longe demais, não opinamos
    const val MARGEM_ORDEM = 0.06f // a ordem certa precisa explicar a escrita claramente pior
    const val INV_MARGEM = 0.12f   // o sentido contrário precisa encaixar claramente melhor
    const val INV_MIN = 0.25f      // traços curtos (pontos) não têm direção clara
    const val INV_LACO = 0.15f     // traços que voltam ao começo (laços) também não
    const val FORMA_JUNTA = 0.20f  // com um traço unido, a forma precisa encaixar melhor

    private val gabaritos = mutableMapOf<Lingua, Map<String, List<List<P>>>>()
    private var aceitas: Map<String, List<List<Int>>>? = null

    @Synchronized
    fun preparar(context: Context, lingua: Lingua) {
        if (gabaritos[lingua] == null) {
            val arq = if (lingua == Lingua.ZH) "aguiarsensei/tracos-zh.txt" else "aguiarsensei/tracos-ja.txt"
            gabaritos[lingua] = runCatching {
                context.assets.open(arq).bufferedReader().useLines { ls -> lerGabaritos(ls) }
            }.getOrDefault(emptyMap())
        }
        if (aceitas == null) {
            aceitas = runCatching {
                context.assets.open("aguiarsensei/ordens-aceitas.txt").bufferedReader().useLines { ls -> lerAceitas(ls) }
            }.getOrDefault(emptyMap())
        }
    }

    @Synchronized
    fun gabarito(lingua: Lingua, c: String): List<List<P>>? = gabaritos[lingua]?.get(c)

    /** Dicas para o caractere [c] escrito com [tracos]; lista vazia = nada a dizer. */
    fun dicas(lingua: Lingua, c: String, tracos: List<List<Ponto>>): List<Dica> = julgar(lingua, c, tracos).orEmpty()

    /**
     * Como [dicas], mas separa "não deu para julgar" (null: sem gabarito, contagem de traços
     * diferente, forma longe) de "julgado" (lista vazia = aprovado). Usado no histórico.
     */
    fun julgar(lingua: Lingua, c: String, tracos: List<List<Ponto>>): List<Dica>? {
        val ref = gabarito(lingua, c) ?: return null
        val alts = synchronized(this) { aceitas?.get("${lingua.name}:$c") ?: aceitas?.get(c) }.orEmpty()
        return verificarOuNulo(tracos.map { t -> t.map { P(it.x, it.y) } }, ref, alts)
    }

    fun lerGabaritos(linhas: Sequence<String>): Map<String, List<List<P>>> = linhas
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .mapNotNull { l ->
            val tab = l.indexOf('\t').takeIf { it > 0 } ?: return@mapNotNull null
            val tracos = l.substring(tab + 1).split('|').map { t ->
                (0 until t.length / 4).map { k ->
                    P(t.substring(k * 4, k * 4 + 2).toInt() / 99f, t.substring(k * 4 + 2, k * 4 + 4).toInt() / 99f)
                }
            }
            l.substring(0, tab) to tracos
        }.toMap()

    /** Linhas "字<TAB>1 2 3 4 6 5 …" ou "JA:字<TAB>…": ordens alternativas aceitas. */
    fun lerAceitas(linhas: Sequence<String>): Map<String, List<List<Int>>> = linhas
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .mapNotNull { l ->
            val partes = l.split('\t')
            if (partes.size < 2) return@mapNotNull null
            partes[0].trim() to partes[1].trim().split(Regex("\\s+")).map { it.toInt() - 1 }
        }
        .groupBy({ it.first }, { it.second })

    /**
     * Núcleo puro (testável). [aluno] em qualquer escala; [ref] normalizado.
     * [alternativas]: ordens aceitas, cada uma listando o traço do gabarito (0-based)
     * que corresponde a cada traço do aluno.
     *
     * Um traço A MAIS (o aluno levantou a caneta no meio de um traço): testamos unir
     * cada par de traços (i, j), na ordem em que foram escritos, e ficamos com a união
     * que melhor reproduz o gabarito. O traço unido conta na posição de i (quando o
     * aluno o COMEÇOU). Partir o traço nunca é erro; começar um traço antes da hora é
     * (ex.: ね/れ/わ com a horizontal curta antes da vertical). Por prudência a união
     * precisa encaixar bem (custo ≤ [FORMA_JUNTA]) e a direção do traço unido não é julgada.
     */
    fun verificar(aluno: List<List<P>>, ref: List<List<P>>, alternativas: List<List<Int>> = emptyList()): List<Dica> =
        verificarOuNulo(aluno, ref, alternativas).orEmpty()

    /** null = não dá para opinar; lista vazia = aprovado. */
    fun verificarOuNulo(aluno: List<List<P>>, ref: List<List<P>>, alternativas: List<List<Int>> = emptyList()): List<Dica>? {
        if (aluno.size == ref.size + 1 && ref.isNotEmpty()) return verificarComJuncao(aluno, ref, alternativas)
        return avaliar(aluno, ref, alternativas, semDirecao = -1)?.second
    }

    private fun verificarComJuncao(aluno: List<List<P>>, ref: List<List<P>>, alternativas: List<List<Int>>): List<Dica>? {
        if (aluno.any { it.isEmpty() }) return null
        var melhor: Triple<Int, Int, Pair<Float, List<Dica>>>? = null
        for (i in aluno.indices) for (j in i + 1 until aluno.size) {
            val unido = aluno.filterIndexed { k, _ -> k != j }.mapIndexed { k, t -> if (k == i) aluno[i] + aluno[j] else t }
            val r = avaliar(unido, ref, alternativas, semDirecao = i) ?: continue
            if (melhor == null || r.first < melhor.third.first) melhor = Triple(i, j, r)
        }
        val (_, j, r) = melhor ?: return null
        if (r.first > FORMA_JUNTA) return null
        // Volta a numeração para os traços como o aluno os escreveu (o j some da lista unida).
        fun original(n1: Int): Int = (n1 - 1).let { k -> if (k < j) k else k + 1 } + 1
        return r.second.map { d -> if (d is Dica.Ordem) Dica.Ordem(d.fora.map { original(it.first) to it.second }) else d }
    }

    /** Custo médio da melhor correspondência e as dicas; null = não dá para opinar. */
    private fun avaliar(aluno: List<List<P>>, ref: List<List<P>>, alternativas: List<List<Int>>, semDirecao: Int): Pair<Float, List<Dica>>? {
        val n = ref.size
        if (aluno.size != n || n == 0 || aluno.any { it.isEmpty() }) return null
        val a = normalizar(aluno).map { reamostrar(it) }
        val r = normalizar(ref).map { reamostrar(it) }
        val fwd = Array(n) { i -> FloatArray(n) { j -> dist(a[i], r[j]) } }
        val rev = Array(n) { i -> val ar = a[i].reversed(); FloatArray(n) { j -> dist(ar, r[j]) } }
        val custo = Array(n) { i -> FloatArray(n) { j -> min(fwd[i][j], rev[i][j]) } }
        val achada = hungaro(custo)
        val otimo = (0 until n).sumOf { custo[it][achada[it]].toDouble() }.toFloat() / n
        if (otimo > FORMA_MAX) return null

        // A ordem "certa" é a do gabarito ou qualquer variante aceita; vale a que melhor explica.
        val candidatas = listOf(List(n) { it }) + alternativas.filter { alt -> alt.size == n && alt.sorted() == List(n) { it } }
        val melhorCerta = candidatas.minBy { p -> (0 until n).sumOf { custo[it][p[it]].toDouble() } }
        val custoCerto = (0 until n).sumOf { custo[it][melhorCerta[it]].toDouble() }.toFloat() / n

        val dicas = mutableListOf<Dica>()
        val corresp: List<Int>
        if (custoCerto - otimo > MARGEM_ORDEM && achada.toList() != melhorCerta) {
            dicas += Dica.Ordem((0 until n).filter { achada[it] != melhorCerta[it] }.map { (it + 1) to (achada[it] + 1) })
            corresp = achada.toList()
        } else {
            corresp = melhorCerta
        }
        for (i in 0 until n) {
            if (i == semDirecao) continue
            val j = corresp[i]
            if (comprimento(r[j]) < INV_MIN) continue
            if (hypot(r[j].first().x - r[j].last().x, r[j].first().y - r[j].last().y) < INV_LACO) continue
            if (fwd[i][j] - rev[i][j] > INV_MARGEM) dicas += Dica.Invertido(j + 1)
        }
        return otimo to dicas
    }

    // ── geometria ──────────────────────────────────────────────────────────────

    fun normalizar(tracos: List<List<P>>): List<List<P>> {
        val todos = tracos.flatten()
        val x0 = todos.minOf { it.x }; val x1 = todos.maxOf { it.x }
        val y0 = todos.minOf { it.y }; val y1 = todos.maxOf { it.y }
        val s = max(x1 - x0, y1 - y0).takeIf { it > 0f } ?: 1f
        val cx = (x0 + x1) / 2f; val cy = (y0 + y1) / 2f
        return tracos.map { t -> t.map { P((it.x - cx) / s + 0.5f, (it.y - cy) / s + 0.5f) } }
    }

    fun reamostrar(pts: List<P>, n: Int = N): List<P> {
        if (pts.size == 1) return List(n) { pts[0] }
        val ac = FloatArray(pts.size)
        for (i in 1 until pts.size) ac[i] = ac[i - 1] + hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
        val total = ac.last().takeIf { it > 0f } ?: 1f
        var j = 0
        return List(n) { k ->
            val alvo = total * k / (n - 1)
            while (j < pts.size - 2 && ac[j + 1] < alvo) j++
            val seg = (ac[j + 1] - ac[j]).takeIf { it > 0f } ?: 1f
            val t = ((alvo - ac[j]) / seg).coerceIn(0f, 1f)
            P(pts[j].x + (pts[j + 1].x - pts[j].x) * t, pts[j].y + (pts[j + 1].y - pts[j].y) * t)
        }
    }

    private fun dist(a: List<P>, b: List<P>): Float =
        a.indices.sumOf { hypot(a[it].x - b[it].x, a[it].y - b[it].y).toDouble() }.toFloat() / a.size

    private fun comprimento(t: List<P>): Float =
        (1 until t.size).sumOf { hypot(t[it].x - t[it - 1].x, t[it].y - t[it - 1].y).toDouble() }.toFloat()

    /** Atribuição de custo mínimo (método húngaro). Devolve, para cada linha, a coluna. */
    fun hungaro(c: Array<FloatArray>): IntArray {
        val n = c.size
        val u = DoubleArray(n + 1); val v = DoubleArray(n + 1)
        val p = IntArray(n + 1); val way = IntArray(n + 1)
        for (i in 1..n) {
            p[0] = i
            var j0 = 0
            val minv = DoubleArray(n + 1) { Double.MAX_VALUE }
            val usado = BooleanArray(n + 1)
            do {
                usado[j0] = true
                val i0 = p[j0]
                var d = Double.MAX_VALUE
                var j1 = 0
                for (j in 1..n) if (!usado[j]) {
                    val cur = c[i0 - 1][j - 1] - u[i0] - v[j]
                    if (cur < minv[j]) { minv[j] = cur; way[j] = j0 }
                    if (minv[j] < d) { d = minv[j]; j1 = j }
                }
                for (j in 0..n) if (usado[j]) { u[p[j]] += d; v[j] -= d } else minv[j] -= d
                j0 = j1
            } while (p[j0] != 0)
            do { val j1 = way[j0]; p[j0] = p[j1]; j0 = j1 } while (j0 != 0)
        }
        val a = IntArray(n)
        for (j in 1..n) a[p[j] - 1] = j - 1
        return a
    }

}
