package br.com.aguiarsensei.escrita

import android.content.Context

/**
 * Desempate pela PALAVRA na escrita à mão (Teclado 0.1.2). O ML Kit reconhece um caractere de
 * cada vez; quando o aluno escreve 少 meio torto e depois し, ele pode dar 小 e depois ル ("小ル").
 * Aqui olhamos o caractere anterior (e os outros palpites dele) junto com os palpites do atual e
 * escolhemos o par que forma palavra do dicionário: 少 + し = 少し. Se for preciso, o anterior é
 * trocado na hora (o painel avisa).
 *
 * Dicionários: japonês = kana-kanji.txt (curso primeiro + JMdict comum); chinês = pinyin.txt
 * (curso HSK + rime). Só palavras de 2 a 5 caracteres. Tudo no aparelho; nada sai dele.
 * A regra de escolha é pura ([escolher], ContextoPalavraTest).
 */
object ContextoPalavra {
    /** Palavras ordenadas, por língua (busca binária para palavra inteira e para começo de palavra). */
    @Volatile private var palavras: Map<Lingua, Array<String>> = emptyMap()

    /** Quantos palpites de cada lado entram na conta (o 1º do ML Kit quase sempre está certo). */
    const val PALPITES = 5

    fun pronto(lingua: Lingua) = palavras[lingua] != null

    @Synchronized
    fun preparar(context: Context, lingua: Lingua) {
        if (palavras[lingua] != null) return
        val lista = ArrayList<String>()
        runCatching {
            when (lingua) {
                Lingua.JA -> context.assets.open("aguiarsensei/kana-kanji.txt").bufferedReader().useLines { linhas ->
                    linhas.filter { it.isNotBlank() && !it.startsWith("#") }.forEach { l ->
                        val tab = l.indexOf('\t')
                        if (tab > 0) l.substring(tab + 1).split(' ').forEach { w -> if (serve(w)) lista += w }
                    }
                }
                Lingua.ZH -> {
                    br.com.aguiarsensei.entrada.Pinyin.preparar(context)
                    br.com.aguiarsensei.entrada.Pinyin.paraCada { _, ws ->
                        // As 4 primeiras de cada leitura bastam (as outras são raras) e poupam memória.
                        ws.take(4).forEach { w -> if (serve(w)) lista += w }
                    }
                }
            }
        }
        usar(lingua, lista)
    }

    /** Também usado nos testes. */
    @Synchronized
    fun usar(lingua: Lingua, lista: Collection<String>) {
        palavras = palavras + (lingua to lista.distinct().sorted().toTypedArray())
    }

    private fun serve(w: String): Boolean {
        val n = w.codePointCount(0, w.length)
        return n in 2..5 && w.codePoints().anyMatch { ehHan(it) }
    }

    private fun ehHan(cp: Int) = Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN

    /** 2 = palavra inteira; 1 = começo de palavra; 0 = nada. */
    fun conhece(lingua: Lingua, s: String): Int {
        val a = palavras[lingua] ?: return 0
        var lo = 0; var hi = a.size
        while (lo < hi) {
            val m = (lo + hi) ushr 1
            if (a[m] < s) lo = m + 1 else hi = m
        }
        if (lo < a.size && a[lo] == s) return 2
        return if (lo < a.size && a[lo].startsWith(s)) 1 else 0
    }

    /** O par escolhido: [anterior] = troca do caractere anterior (null = fica como está). */
    data class Escolha(val anterior: String?, val atual: String)

    /**
     * Escolhe o caractere atual entre [candidatos] e, se ajudar a formar palavra, troca o
     * anterior ([ultimo], escrito pelo painel) por um dos [palpitesDoUltimo]. [antes] = o texto
     * antes do cursor (termina em [ultimo] quando ele ainda está lá). Puro.
     *
     * Nota de cada par = palavra inteira (3) ou começo de palavra (1,5) nas janelas de 2 a 4
     * caracteres que terminam no atual, menos o custo de não usar o 1º palpite (0,4 por posição
     * no atual, 0,6 por posição no anterior). Empate fica com o que o ML Kit já tinha escolhido.
     */
    fun escolher(
        antes: String,
        ultimo: String?,
        palpitesDoUltimo: List<String>,
        candidatos: List<String>,
        conhece: (String) -> Int,
    ): Escolha? {
        val atuais = candidatos.take(PALPITES)
        if (atuais.isEmpty()) return null
        val podeTrocar = ultimo != null && antes.endsWith(ultimo)
        val base = if (podeTrocar) antes.dropLast(ultimo!!.length) else antes
        val anteriores: List<String?> =
            if (podeTrocar) listOf(ultimo) + palpitesDoUltimo.take(PALPITES).filter { it != ultimo && it.isNotBlank() } else listOf(null)
        var melhor = Escolha(null, atuais.first())
        var melhorNota = Double.NEGATIVE_INFINITY
        anteriores.forEachIndexed { j, p ->
            val texto = base + (p ?: "")
            atuais.forEachIndexed { i, c ->
                val nota = combina(texto, c, conhece) - 0.4 * i - 0.6 * j
                if (nota > melhorNota + 1e-9) {
                    melhorNota = nota
                    melhor = Escolha(if (j == 0) null else p, c)
                }
            }
        }
        return melhor
    }

    /** Melhor janela (2 a 4 caracteres) que termina em [c]. */
    private fun combina(texto: String, c: String, conhece: (String) -> Int): Double {
        val cps = texto.codePoints().toArray()
        var nota = 0.0
        for (n in 1..3) { // n caracteres do texto + o atual
            if (cps.size < n) break
            val ini = cps.size - n
            // Janela não atravessa espaço nem pontuação.
            if ((ini until cps.size).any { !Character.isLetter(cps[it]) }) break
            val w = String(cps, ini, n) + c
            when (conhece(w)) {
                2 -> nota = maxOf(nota, 3.0)
                1 -> nota = maxOf(nota, 1.5)
            }
        }
        return nota
    }
}
