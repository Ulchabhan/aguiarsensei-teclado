package br.com.aguiarsensei.escrita

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Emenda (Teclado 0.1.6): o automático escreve depois de uma pausa; se o aluno parou NO MEIO do
 * caractere, saía só o pedaço (哥 = 可 + pausa + 可 virava "可可"; 好 virava "女子"). Quando ele
 * continua logo em seguida, o painel reconhece os traços de antes JUNTO com os novos, e aqui
 * decidimos, pela FORMA, se os dois pedaços são mesmo um caractere só.
 *
 * Também dá a [forma] usada como freio do desempate pela palavra: "大哥" não pode mais
 * transformar em 哥 um 可 bem escrito.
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
    /** Quanto um palpite pode ser pior que o 1º, na forma, e ainda subir por formar palavra. */
    const val FOLGA_PALAVRA = 0.02f
    /** Até aqui um pedaço sozinho "tem a forma" da letra que o reconhecedor leu nele. */
    const val LETRA_MAX = 0.12f
    private const val LONGE = 1f
    private val DEITADOS = setOf("一", "ー", "-", "_", "—", "－")
    const val LETRAS_MAX = 4
    const val TRACOS_MAX = 50
    private const val PONTOS = 40

    enum class Veredito { NAO, TALVEZ, SIM }

    /** [custo] = forma da pior letra; [sobra] = quanto os pedaços se cobrem; [velha]/[nova] = forma de cada pedaço sozinho. */
    data class Medida(val custo: Float, val sobra: Float, val velha: Float, val nova: Float)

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
            else -> gabarito(c)?.let { forma(t, it) } ?: LONGE
        }
        return Medida(custo, sobreposicao(a, b), sozinha(a, letras(velho).lastOrNull()), sozinha(b, letras(novo).firstOrNull()))
    }

    /**
     * SIM: um caractere atravessa a pausa e tem a forma certa. TALVEZ: idem, mas os pedaços estão um
     * por cima do outro e cada um, sozinho, também é uma letra bem formada — só oferecer.
     */
    fun julgar(m: Medida?): Veredito = when {
        m == null || m.custo > CUSTO_MAX -> Veredito.NAO
        m.sobra > SOBREPOSTO && m.velha <= LETRA_MAX && m.nova <= LETRA_MAX -> Veredito.TALVEZ
        else -> Veredito.SIM
    }

    /** Distância média entre a escrita e o gabarito (0 = igual). */
    fun forma(tracos: List<List<P>>, ref: List<List<P>>): Float = distancia(nuvem(tracos), nuvem(ref))

    /** Dos [palpites] (o 1º sempre fica), só os que a forma da escrita permite. Sem gabarito: fica. */
    fun permitidos(tracos: List<List<P>>, palpites: List<String>, gabarito: (String) -> List<List<P>>?): List<String> {
        val primeiro = palpites.firstOrNull() ?: return palpites
        if (letras(primeiro).size != 1) return listOf(primeiro) // várias letras: vale a leitura do reconhecedor
        val escrita = tracos.filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }?.let { nuvem(it) } ?: return palpites
        val base = gabarito(primeiro)?.let { distancia(escrita, nuvem(it)) }
        return palpites.filterIndexed { i, c ->
            if (i == 0) return@filterIndexed true
            if (letras(c).size != 1) return@filterIndexed false
            val g = gabarito(c)
            base == null || g == null || distancia(escrita, nuvem(g)) <= base + FOLGA_PALAVRA
        }
    }

    fun letras(s: String): List<String> = s.codePoints().toArray().map { String(Character.toChars(it)) }

    private class Corte(val soma: Float, val pior: Float, val cortes: List<Int>)

    /** A forma da pior letra e onde cada uma termina (a última em tracos.size), na divisão em sequência de melhor forma; null = não encaixa. */
    private fun repartir(tracos: List<List<P>>, refs: List<List<List<P>>>): Pair<Float, List<Int>>? {
        val n = tracos.size
        var melhor = arrayOfNulls<Corte>(n + 1)
        melhor[0] = Corte(0f, 0f, emptyList())
        for (ref in refs) {
            val alvo = nuvem(ref)
            val novo = arrayOfNulls<Corte>(n + 1)
            for (i in 0 until n) {
                val b = melhor[i] ?: continue
                val de = i + max(1, (ref.size + 1) / 2)
                val ate = min(n, i + (ref.size * 1.35f).toInt() + 1)
                for (j in de..ate) {
                    val c = distancia(nuvem(tracos.subList(i, j)), alvo)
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

    /** Pontos igualmente espaçados pela tinta, com a caixa do desenho em −0,5..0,5 (sem deformar). */
    private fun nuvem(tracos: List<List<P>>): FloatArray {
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

    private fun distancia(a: FloatArray, b: FloatArray): Float = (ida(a, b) + ida(b, a)) / 2f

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
}

/** Traços do quadro sem o tempo, para a conta da forma. */
fun List<List<Ponto>>.semTempo(): List<List<P>> = map { t -> t.map { P(it.x, it.y) } }
