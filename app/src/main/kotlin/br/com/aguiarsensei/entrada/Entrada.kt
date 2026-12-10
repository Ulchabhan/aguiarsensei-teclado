package br.com.aguiarsensei.entrada

/*
 * Aguiar Sensei — modos de digitação do teclado normal.
 *   PT: português/inglês com sugestões de palavras (br.com.aguiarsensei.palavras).
 *   JA: romaji vira hiragana enquanto digita; a barra oferece kanji (dicionário
 *       kana-kanji.txt: vocabulário do curso primeiro) e a versão em katakana.
 *   KANA: teclado de kana "flick" (PainelKana.kt) no lugar das letras; mesmas sugestões do JA.
 *   PY: pinyin com tons, sem virar hanzi (PinyinTons.kt): ni3 → nǐ.
 *   ZH: pinyin sem tom; a barra oferece os hanzi (Pinyin.kt); espaço escolhe o 1º.
 * O botão "PT"/"あ"/"中" na barra de sugestões troca o modo; a escolha fica guardada.
 */

import android.content.Context
import br.com.aguiarsensei.palavras.Palavras
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Modo(val rotulo: String, val nome: String, val espaco: String) {
    PT("PT", "Português e inglês", "Português"),
    JA("あ", "Japonês (romaji vira kana)", "日本語 · romaji"),
    KANA("かな", "Japonês (teclado de kana, deslizar)", "空白 · espaço"),
    ZH("中", "Chinês (pinyin)", "中文 · pinyin"),
    PY("pīn", "Pinyin com tons (ni3 → nǐ)", "pīnyīn · tons"),
    ;

    /** Modos em que a barra mostra atalhos de iniciante quando não há sugestão. */
    val temAtalhos get() = this == JA || this == ZH || this == PY
}

/** Troca de texto antes do cursor: apaga [apagar] caracteres e escreve [escrever]. */
data class Troca(val apagar: Int, val escrever: String)

object Entrada {
    private const val PREFS = "aguiarsensei_entrada"
    private val _modo = MutableStateFlow(Modo.PT)
    val modo: StateFlow<Modo> = _modo

    fun carregar(context: Context) {
        val s = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("modo", null)
        _modo.value = Modo.entries.firstOrNull { it.name == s } ?: Modo.PT
    }

    fun trocar(context: Context, novo: Modo) {
        _modo.value = novo
        val ed = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("modo", novo.name)
        if (novo == Modo.JA || novo == Modo.KANA) ed.putString("ultimo_japones", novo.name)
        ed.apply()
    }

    /** O último jeito de digitar japonês que o aluno usou (あ romaji ou かな), para a troca automática. */
    fun ultimoJapones(context: Context): Modo? {
        val s = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("ultimo_japones", null)
        return Modo.entries.firstOrNull { it.name == s }
    }

    /** Só para testes. */
    fun usarModo(m: Modo) { _modo.value = m }

    // ── Japonês ──────────────────────────────────────────────────────────

    private val PONTUACAO_JA = mapOf('.' to "。", ',' to "、", '?' to "？", '!' to "！")

    /**
     * Romaji ainda não convertido no fim do texto ("k", "ky", "n", "nn"…): o maior final (até 3 letras)
     * que ainda pode virar sílaba. Palavras em letras latinas escritas antes ("hello") não entram.
     */
    fun romajiPendente(antes: CharSequence): String {
        for (n in minOf(3, antes.length) downTo 1) {
            val s = antes.substring(antes.length - n)
            if (Romaji.ehPendente(s)) return s
        }
        return ""
    }

    /**
     * O que fazer quando o aluno toca [tecla] no modo japonês (null = deixar o teclado agir).
     * Letras: junta com o romaji pendente e converte. Pontuação/espaço/enter: fecha o "n" pendente
     * e usa a pontuação japonesa (。、？！).
     */
    fun teclaJapones(antes: CharSequence, tecla: String): Troca? {
        if (tecla.length != 1) return null
        val c = tecla[0]
        val pendente = romajiPendente(antes)
        if (c in 'a'..'z' || c in 'A'..'Z' || c == '-' || (c == '\'' && pendente.endsWith("n"))) {
            val (kana, resto) = Romaji.converter(pendente + c.lowercaseChar())
            return Troca(pendente.length, kana + resto)
        }
        val pont = PONTUACAO_JA[c]
        if (pont != null || c == ' ' || c == '\n') {
            if (pendente.isEmpty() && pont == null) return null
            return Troca(pendente.length, Romaji.finalizar(pendente) + (pont ?: c.toString()))
        }
        return null
    }

    /** Fim do texto em hiragana (o que pode virar kanji/katakana), até 12 caracteres. */
    fun trechoKana(antes: CharSequence): String {
        var i = antes.length
        while (i > 0 && antes.length - i < 12 && Romaji.ehHiragana(antes[i - 1])) i--
        return antes.substring(i)
    }

    /** Finais do trecho em kana, do maior para o menor ("はねこ", "ねこ", "こ"). */
    private fun finais(kana: String) = (0 until kana.length).map { kana.substring(it) }

    /**
     * Partículas grudam no trecho ("私はねこ" → "はねこ"), então os kanji vêm do MAIOR final
     * que está no dicionário ("ねこ" → 猫). A katakana é do trecho inteiro (palavras estrangeiras).
     * Se um final mais longo só existe como começo de palavra ("がっこ" → 学校), a previsão vem antes.
     */
    /** "にほn": o n pendente conta como ん para sugerir (日本 aparece sem precisar do 2º n). */
    private fun comNFechado(antes: CharSequence): CharSequence {
        val p = romajiPendente(antes)
        return if (p == "n" || p == "nn") antes.substring(0, antes.length - p.length) + "ん" else antes
    }

    fun sugerirJapones(antes0: CharSequence, max: Int = 8): List<String> {
        val antes = comNFechado(antes0)
        val kana = trechoKana(antes)
        if (kana.isEmpty()) return emptyList()
        val fs = finais(kana)
        // Final de 1 sílaba só conta se o trecho inteiro é essa sílaba (き → 木), senão vira ruído.
        val segExato = fs.firstOrNull { (it.length >= 2 || it == kana) && KanaKanji.exatas(it).isNotEmpty() }
        val segPrev = fs.firstOrNull { it.length >= 2 && KanaKanji.comecandoCom(it, 1).isNotEmpty() }
        val exatas = segExato?.let { KanaKanji.exatas(it) } ?: emptyList()
        val previstas = segPrev?.let { KanaKanji.comecandoCom(it, 4) } ?: emptyList()
        val kataSeg = segExato?.let { Romaji.paraKatakana(it) }
        val kata = if (kataSeg != null && segExato != kana) listOf(kataSeg, Romaji.paraKatakana(kana)) else listOf(Romaji.paraKatakana(kana))
        val lista = if (segPrev != null && segPrev.length > (segExato?.length ?: 0)) {
            previstas.take(2) + exatas.take(1) + kata + previstas.drop(2) + exatas.drop(1)
        } else {
            exatas.take(2) + kata + exatas.drop(2) + previstas
        }
        return lista.distinct().take(max)
    }

    /** Qual final do trecho em kana a sugestão [texto] substitui (o mesmo cálculo de [sugerirJapones]). */
    fun trechoJapones(antes0: CharSequence, texto: String): String {
        val p = romajiPendente(antes0)
        val antes = comNFechado(antes0)
        val kana = trechoKana(antes)
        var achado = kana
        for (f in finais(kana)) {
            if (texto == Romaji.paraKatakana(f) || ((f.length >= 2 || f == kana) && texto in KanaKanji.exatas(f)) ||
                (f.length >= 2 && texto in KanaKanji.comecandoCom(f, 4))
            ) { achado = f; break }
        }
        // O ん "virtual" ocupa, no texto de verdade, o n ou nn pendente.
        return if (antes !== antes0 && achado.endsWith("ん")) achado.dropLast(1) + p else achado
    }

    // ── Comum aos modos ──────────────────────────────────────────────────

    fun sugerir(antes: CharSequence): List<String> = when (_modo.value) {
        Modo.PT -> Palavras.sugerir(antes)
        Modo.JA, Modo.KANA -> sugerirJapones(antes)
        Modo.ZH -> Pinyin.sugerir(antes)
        Modo.PY -> emptyList()
    }

    /**
     * O que fazer quando a sugestão [texto] é tocada: em português troca a palavra e põe espaço;
     * em japonês troca só o final em kana; em chinês troca o pinyin (o que sobrar continua em letras).
     */
    fun escolher(antes: CharSequence, texto: String): Troca = when (_modo.value) {
        Modo.PT -> Palavras.palavraAtual(antes).let { Troca(it.codePointCount(0, it.length), "$texto ") }
        Modo.JA, Modo.KANA -> trechoJapones(antes, texto).let { Troca(it.codePointCount(0, it.length), texto) }
        Modo.ZH -> Pinyin.escolher(antes, texto)
        Modo.PY -> Troca(0, texto)
    }

    /** Tecla digitada: null = o teclado age normalmente. */
    fun tecla(antes: CharSequence, tecla: String): Troca? = when (_modo.value) {
        Modo.PT, Modo.KANA -> null
        Modo.JA -> teclaJapones(antes, tecla)
        Modo.ZH -> Pinyin.tecla(antes, tecla)
        Modo.PY -> PinyinTons.tecla(antes, tecla)
    }

    fun preparar(context: Context) {
        Palavras.preparar(context)
        KanaKanji.preparar(context)
        Pinyin.preparar(context)
    }
}
