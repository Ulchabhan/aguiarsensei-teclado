package br.com.aguiarsensei.escrita

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Emenda (Teclado 0.1.6): o automático escreve depois de uma pausa; se o aluno parou NO MEIO do
 * caractere, saía só o pedaço (哥 = 可 + pausa + 可 virava "可可"; 好 virava "女子"). Quando ele
 * continua logo em seguida, o painel reconhece os traços de antes JUNTO com os novos, e aqui
 * decidimos, pela FORMA, se os dois pedaços são mesmo um caractere só.
 *
 * Quando os pedaços estão um por cima do outro (一 + 人 × 大), decidem os CONTATOS e a posição do
 * segundo pedaço em relação ao primeiro (ideia do professor): duas letras escritas no mesmo lugar
 * caem com o centro junto e se tocam onde a letra inteira não se toca.
 *
 * Quando estão lado a lado ou empilhados, decide o ESPAÇAMENTO: entre duas letras de uma frase há um
 * vão que a letra inteira não tem, e o conjunto fica comprido demais (日 + 生 empilhados × 星).
 *
 * A forma compara nuvens de pontos (não depende do número nem da ordem dos traços, então aceita
 * traço partido e emendado). Tudo puro e testado em EmendaTest.
 */
object Emenda {
    /** Pausa máxima entre o último traço de antes e o primeiro de agora. */
    const val PAUSA_MAX_MS = 2500L
    /** Distância média máxima até o gabarito (fração do tamanho do caractere). Medido: ver CLAUDE.md. */
    const val CUSTO_MAX = 0.10f
    /** Acima disto os pedaços estão um por cima do outro: pode ser outra letra escrita no mesmo lugar (一人 × 大). */
    const val SOBREPOSTO = 0.5f
    /** Até aqui um pedaço sozinho "tem a forma" da letra que o reconhecedor leu nele. */
    const val LETRA_MAX = 0.12f
    private const val LONGE = 1f
    private val DEITADOS = setOf("一", "ー", "-", "_", "—", "－")
    const val LETRAS_MAX = 4
    const val TRACOS_MAX = 50
    /** Nota máxima do [Medida.encaixe] para juntar pedaços sobrepostos. */
    const val ENCAIXE_MAX = 0.15f
    /** Nota máxima do [Medida.espaco] (vão e proporção) para juntar. */
    const val ESPACO_MAX = 0.36f

    enum class Veredito { NAO, TALVEZ, SIM }

    /** [custo] = forma da pior letra; [sobra] = quanto os pedaços se cobrem; [velha]/[nova] = forma de cada pedaço sozinho; [encaixe] = ver [encaixe]; [espaco] = ver [espaco]. */
    data class Medida(val custo: Float, val sobra: Float, val velha: Float, val nova: Float, val encaixe: Float, val espaco: Float)

    /**
     * [tracos] = os de antes ([nAntes] primeiros) + os de agora. O reconhecedor leu [velho] nos de
     * antes, [novo] nos de agora e [junto] em tudo. null = a pausa caiu entre duas letras (já estava certo).
     */
    fun medir(tracos: List<List<P>>, nAntes: Int, velho: String, novo: String, junto: String, gabarito: (String) -> List<List<P>>?): Medida? {
        val n = tracos.size
        if (nAntes !in 1 until n || n > TRACOS_MAX || tracos.any { it.isEmpty() }) return null
        val letras = letras(junto)
        if (letras.isEmpty() || letras.size > LETRAS_MAX) return null
        // Juntar tem de dar MENOS letras (可 + 可 = 哥); mesma conta de letras = já estava certo.
        if (letras.size >= letras(velho).size + letras(novo).size) return null
        val (custo, cortes) = repartir(tracos, letras.map { gabarito(it) ?: return null }) ?: return null
        if (nAntes in cortes) return null
        val fim = cortes.first { it > nAntes }
        val ini = cortes.lastOrNull { it < nAntes } ?: 0
        val a = tracos.subList(ini, nAntes)
        val b = tracos.subList(nAntes, fim)
        fun sozinha(t: List<List<P>>, c: String?): Float = when {
            c == null -> LONGE
            c in DEITADOS -> 0f // 一 e o ー que o reconhecedor às vezes lê no lugar dele
            else -> gabarito(c)?.let { Forma.distancia(t, it) } ?: LONGE
        }
        val ref = gabarito(letras[cortes.indexOf(fim)]) ?: return null
        val p = Forma.parear(a + b, ref)
        return Medida(custo, sobreposicao(a, b), sozinha(a, letras(velho).lastOrNull()), sozinha(b, letras(novo).firstOrNull()), encaixe(p, a.size), espaco(p, a.size))
    }

    /**
     * Os dois pedaços (os [na] primeiros traços e o resto) estão um para o outro como no gabarito? (menor = sim) Soma: traços fora do
     * lugar + contatos diferentes + deslocamento do segundo pedaço − distância entre os centros
     * (centros juntos = provavelmente outra letra escrita no mesmo lugar).
     */
    private fun encaixe(p: Forma.Pares, na: Int): Float {
        val n = p.a.size
        var dif = 0f; var pares = 0
        for (i in 0 until na) for (k in na until n) Forma.difContato(p, i, k)?.let { dif += it; pares++ }
        val refA = p.noGabarito(0 until na); val refB = p.noGabarito(na until n)
        val ca = centro(p.a.subList(0, na)); val cb = centro(p.a.subList(na, n))
        val desloc = if (refA.isEmpty() || refB.isEmpty()) 1f else {
            val ra = centro(refA); val rb = centro(refB)
            min(1f, hypot((cb.x - ca.x) - (rb.x - ra.x), (cb.y - ca.y) - (rb.y - ra.y)))
        }
        val lado = max(tamanho(p.a.subList(0, na)), tamanho(p.a.subList(na, n))).coerceAtLeast(1e-3f)
        return p.custo + (if (pares > 0) dif / pares else 0f) + desloc - 0.4f * hypot(cb.x - ca.x, cb.y - ca.y) / lado
    }

    /**
     * O vão entre os dois pedaços e a proporção do conjunto são os da letra inteira? (menor = sim)
     * Soma: traços fora do lugar + vão a mais que no gabarito + altura/largura diferente da do gabarito.
     */
    private fun espaco(p: Forma.Pares, na: Int): Float {
        val refA = p.noGabarito(0 until na); val refB = p.noGabarito(na until p.a.size)
        val vao = if (refA.isEmpty() || refB.isEmpty()) 1f else
            Forma.vao(p.a.subList(0, na), p.a.subList(na, p.a.size)) - Forma.vao(refA, refB)
        return p.custo + 0.5f * vao + 0.3f * abs(proporcao(p.a) - proporcao(p.b))
    }

    /** Logaritmo de largura/altura (0 = quadrado). */
    private fun proporcao(t: List<List<P>>): Float {
        val q = t.flatten()
        return ln(max(0.05f, q.maxOf { it.x } - q.minOf { it.x }) / max(0.05f, q.maxOf { it.y } - q.minOf { it.y }))
    }

    private fun centro(t: List<List<P>>): P {
        val q = t.flatten()
        return P((q.minOf { it.x } + q.maxOf { it.x }) / 2f, (q.minOf { it.y } + q.maxOf { it.y }) / 2f)
    }

    private fun tamanho(t: List<List<P>>): Float {
        val q = t.flatten()
        return max(q.maxOf { it.x } - q.minOf { it.x }, q.maxOf { it.y } - q.minOf { it.y })
    }

    /**
     * SIM: um caractere atravessa a pausa e tem a forma certa. TALVEZ (só oferecer): idem, mas o
     * espaçamento é de duas letras de uma frase, ou os pedaços estão um por cima do outro, cada um
     * também é uma letra bem formada e o encaixe não convence.
     */
    fun julgar(m: Medida?): Veredito = when {
        m == null || m.custo > CUSTO_MAX -> Veredito.NAO
        m.espaco > ESPACO_MAX -> Veredito.TALVEZ
        m.sobra > SOBREPOSTO && m.velha <= LETRA_MAX && m.nova <= LETRA_MAX && m.encaixe > ENCAIXE_MAX -> Veredito.TALVEZ
        else -> Veredito.SIM
    }

    fun letras(s: String): List<String> = s.codePoints().toArray().map { String(Character.toChars(it)) }

    private class Corte(val soma: Float, val pior: Float, val cortes: List<Int>)

    /** A forma da pior letra e onde cada uma termina (a última em tracos.size), na divisão em sequência de melhor forma; null = não encaixa. */
    private fun repartir(tracos: List<List<P>>, refs: List<List<List<P>>>): Pair<Float, List<Int>>? {
        val n = tracos.size
        var melhor = arrayOfNulls<Corte>(n + 1)
        melhor[0] = Corte(0f, 0f, emptyList())
        for (ref in refs) {
            val alvo = Forma.nuvem(ref)
            val novo = arrayOfNulls<Corte>(n + 1)
            for (i in 0 until n) {
                val b = melhor[i] ?: continue
                val de = i + max(1, (ref.size + 1) / 2)
                val ate = min(n, i + (ref.size * 1.35f).toInt() + 1)
                for (j in de..ate) {
                    val c = Forma.distancia(Forma.nuvem(tracos.subList(i, j)), alvo)
                    if (c > CUSTO_MAX) continue
                    if (novo[j] == null || b.soma + c < novo[j]!!.soma) novo[j] = Corte(b.soma + c, max(b.pior, c), b.cortes + j)
                }
            }
            melhor = novo
        }
        return melhor[n]?.let { it.pior to it.cortes }
    }

    /** Quanto os dois pedaços se cobrem nos DOIS eixos (0 = lado a lado ou empilhados; 1 = um dentro do outro). */
    private fun sobreposicao(a: List<List<P>>, b: List<List<P>>): Float {
        fun eixo(v: (P) -> Float): Float {
            val xa = a.flatten().map(v); val xb = b.flatten().map(v)
            val comum = min(xa.max(), xb.max()) - max(xa.min(), xb.min())
            return comum / max(1f, min(xa.max() - xa.min(), xb.max() - xb.min()))
        }
        return min(eixo { it.x }, eixo { it.y })
    }

}

/** Traços do quadro sem o tempo, para a conta da forma. */
fun List<List<Ponto>>.semTempo(): List<List<P>> = map { t -> t.map { P(it.x, it.y) } }
