package br.com.aguiarsensei.deslizar

import java.text.Normalizer

import kotlin.math.hypot
import kotlin.math.ln

/**
 * Deslizar para digitar (Teclado 0.0.32) — o motor é nosso: a reescrita "k3" do FlorisBoard
 * não tem glide (o antigo está comentado). Lógica pura, sem Android (DeslizarTest).
 *
 * Método (no espírito do SHARK², Kristensson & Zhai 2004, simplificado):
 * - cada palavra tem um "caminho ideal": o centro das teclas das letras, na ordem (letras
 *   repetidas seguidas contam uma vez; acento cai na letra base: "não" passa por n-a-o);
 * - candidatas: palavras cuja 1ª letra está entre as teclas mais perto do início do gesto e a
 *   última entre as mais perto do fim (índice por par de letras — poucas palavras por gesto);
 * - nota = distância média entre o gesto e o caminho ideal (ambos reamostrados em N pontos,
 *   em larguras de tecla) + peso da frequência da palavra.
 * Nada do que o aluno desliza sai do celular nem é guardado.
 */
class Deslizar(
    /** Centro de cada letra (a–z) em px. */
    private val teclas: Map<Char, Pair<Float, Float>>,
    /** Largura típica de uma tecla em px (a distância é medida nessa unidade). */
    private val larguraTecla: Float,
    /** Palavras com o peso (0..1) de frequência, ex. Palavras.paraDeslizar(). */
    palavras: Map<String, Double>,
) {
    /** ideal = x0, y0, x1, y1, … (N pontos) num FloatArray: 30 mil palavras cabem em ~8 MB. */
    private class Candidata(val palavra: String, val peso: Double, val ideal: FloatArray, val comprimento: Float)

    /** Índice por (1ª letra, última letra). */
    private val porPontas = HashMap<String, MutableList<Candidata>>()

    init {
        for ((w, peso) in palavras) {
            val letras = letrasBase(w) ?: continue
            val pts = ArrayList<Pair<Float, Float>>(letras.length)
            var ok = true
            for (c in letras) {
                val p = teclas[c]
                if (p == null) { ok = false; break }
                if (pts.isEmpty() || pts.last() != p) pts += p
            }
            if (!ok) continue
            val r = reamostrar(pts, N)
            val ideal = FloatArray(2 * N) { i -> if (i % 2 == 0) r[i / 2].first else r[i / 2].second }
            porPontas.getOrPut("${letras.first()}${letras.last()}") { ArrayList() } +=
                Candidata(w, peso, ideal, comprimento(pts))
        }
    }

    val totalPalavras: Int get() = porPontas.values.sumOf { it.size }

    /**
     * As melhores palavras para o gesto (pontos em px, na ordem), da mais provável para a menos.
     * Gesto curto demais (menos de ~1 tecla) devolve vazio: aí é toque, não deslizar.
     */
    fun sugerir(gesto: List<Pair<Float, Float>>, max: Int = 5): List<String> = sugerirComNota(gesto, max).map { it.first }

    /** Como [sugerir], com a nota de cada palavra (para somar o contexto depois; 0.1.3). */
    fun sugerirComNota(gesto: List<Pair<Float, Float>>, max: Int = 5): List<Pair<String, Double>> {
        if (gesto.size < 2 || comprimento(gesto) < larguraTecla * 0.9f) return emptyList()
        val g = reamostrar(gesto, N)
        val inicio = maisPerto(g.first(), PONTAS)
        val fim = maisPerto(g.last(), PONTAS)
        val compG = comprimento(gesto)
        val notas = ArrayList<Pair<Candidata, Double>>()
        for (a in inicio) for (b in fim) {
            val lista = porPontas["$a$b"] ?: continue
            for (c in lista) {
                // Caminho muito mais curto/longo que o gesto: nem compara (rápido e evita absurdos).
                val razao = compG / c.comprimento.coerceAtLeast(larguraTecla * 0.5f)
                if (razao < 0.55f || razao > 2.2f) continue
                var soma = 0f
                for (i in 0 until N) soma += hypot(g[i].first - c.ideal[2 * i], g[i].second - c.ideal[2 * i + 1])
                val dist = soma / N / larguraTecla // em larguras de tecla
                val nota = -(dist * dist) / (2 * SIGMA * SIGMA) + PESO_FREQ * ln(c.peso.coerceAtLeast(1e-4))
                notas += c to nota
            }
        }
        return notas.sortedByDescending { it.second }.map { it.first.palavra to it.second }.distinctBy { it.first }.take(max)
    }

    private fun maisPerto(p: Pair<Float, Float>, n: Int): List<Char> =
        teclas.entries.sortedBy { hypot(it.value.first - p.first, it.value.second - p.second) }.take(n).map { it.key }

    companion object {
        const val N = 32
        private const val PONTAS = 3
        private const val SIGMA = 0.45
        private const val PESO_FREQ = 1.2

        private val SEM_ACENTO = Regex("\\p{Mn}+")

        /** "Não" → "nao"; null se tiver algo que não é letra a–z (hífen, apóstrofo, número). */
        fun letrasBase(w: String): String? {
            val b = SEM_ACENTO.replace(Normalizer.normalize(w.lowercase(), Normalizer.Form.NFD), "")
            if (b.length < 2 || b.any { it !in 'a'..'z' }) return null
            return b
        }

        fun comprimento(p: List<Pair<Float, Float>>): Float {
            var s = 0f
            for (i in 1 until p.size) s += hypot(p[i].first - p[i - 1].first, p[i].second - p[i - 1].second)
            return s
        }

        /** N pontos igualmente espaçados ao longo do caminho (1 ponto só = N cópias). */
        fun reamostrar(p: List<Pair<Float, Float>>, n: Int): List<Pair<Float, Float>> {
            if (p.size == 1) return List(n) { p[0] }
            val total = comprimento(p)
            if (total == 0f) return List(n) { p[0] }
            val passo = total / (n - 1)
            val saida = ArrayList<Pair<Float, Float>>(n)
            saida += p[0]
            var acum = 0f
            var i = 1
            var ant = p[0]
            while (i < p.size && saida.size < n) {
                val atual = p[i]
                val d = hypot(atual.first - ant.first, atual.second - ant.second)
                if (acum + d >= passo && d > 0f) {
                    val t = (passo - acum) / d
                    val novo = (ant.first + t * (atual.first - ant.first)) to (ant.second + t * (atual.second - ant.second))
                    saida += novo
                    ant = novo
                    acum = 0f
                } else {
                    acum += d
                    ant = atual
                    i++
                }
            }
            while (saida.size < n) saida += p.last()
            return saida
        }

    }
}
