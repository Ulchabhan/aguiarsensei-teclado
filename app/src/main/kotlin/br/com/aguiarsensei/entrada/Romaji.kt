package br.com.aguiarsensei.entrada

/*
 * Romaji → hiragana, como nos teclados japoneses: aceita Hepburn (shi, chi, tsu, fu, ja)
 * e Kunrei (si, ti, tu, hu, zya), consoante dobrada vira っ ("kitte" → きって),
 * "nn" ou "n'" vira ん, e "n" antes de consoante também ("konbanwa" → こんばんわ).
 * Pequenas: xa/la, xtu/ltu, xya… "-" vira ー.
 */
object Romaji {
    private val TABELA: Map<String, String> = buildMap {
        val vogais = "aiueo"
        fun linha(c: String, kana: String) {
            // kana: 5 caracteres na ordem a i u e o ("_" = não existe)
            for (i in 0 until 5) if (kana[i] != '_') put(c + vogais[i], kana[i].toString())
        }
        linha("", "あいうえお")
        linha("k", "かきくけこ"); linha("g", "がぎぐげご")
        linha("s", "さしすせそ"); linha("z", "ざじずぜぞ")
        linha("t", "たちつてと"); linha("d", "だぢづでど")
        linha("n", "なにぬねの"); linha("h", "はひふへほ")
        linha("b", "ばびぶべぼ"); linha("p", "ぱぴぷぺぽ")
        linha("m", "まみむめも"); linha("y", "や_ゆ_よ")
        linha("r", "らりるれろ"); linha("w", "わ__ゑを")
        linha("l", "ぁぃぅぇぉ"); linha("x", "ぁぃぅぇぉ")
        put("wi", "うぃ"); put("we", "うぇ"); put("ye", "いぇ")
        put("shi", "し"); put("chi", "ち"); put("tsu", "つ"); put("fu", "ふ"); put("ji", "じ")
        put("fa", "ふぁ"); put("fi", "ふぃ"); put("fe", "ふぇ"); put("fo", "ふぉ")
        put("va", "ゔぁ"); put("vi", "ゔぃ"); put("vu", "ゔ"); put("ve", "ゔぇ"); put("vo", "ゔぉ")
        put("ti", "ち"); put("tu", "つ"); put("si", "し"); put("hu", "ふ"); put("zi", "じ")
        put("thi", "てぃ"); put("dhi", "でぃ"); put("twu", "とぅ"); put("dwu", "どぅ")
        put("tsa", "つぁ"); put("tse", "つぇ"); put("tso", "つぉ")
        put("she", "しぇ"); put("che", "ちぇ"); put("je", "じぇ")
        put("ltu", "っ"); put("xtu", "っ"); put("ltsu", "っ"); put("xtsu", "っ")
        put("lya", "ゃ"); put("lyu", "ゅ"); put("lyo", "ょ"); put("xya", "ゃ"); put("xyu", "ゅ"); put("xyo", "ょ")
        put("lwa", "ゎ"); put("xwa", "ゎ")
        put("nn", "ん"); put("n'", "ん"); put("xn", "ん")
        // Combinações com ゃゅょ.
        val yoon = mapOf(
            "ky" to "き", "gy" to "ぎ", "sy" to "し", "zy" to "じ", "ty" to "ち", "dy" to "ぢ",
            "ny" to "に", "hy" to "ひ", "by" to "び", "py" to "ぴ", "my" to "み", "ry" to "り",
            "sh" to "し", "ch" to "ち", "j" to "じ", "jy" to "じ", "cy" to "ち",
        )
        for ((c, k) in yoon) {
            put(c + "a", k + "ゃ"); put(c + "u", k + "ゅ"); put(c + "o", k + "ょ")
        }
        put("-", "ー")
    }

    /** Começos que ainda podem virar uma sílaba (ex.: "k", "ky", "ts", "sh"). */
    private val PREFIXOS: Set<String> = buildSet {
        for (k in TABELA.keys) for (i in 1 until k.length) add(k.substring(0, i))
    }

    /** [s] é começo de sílaba que espera mais letras ("k", "ky", "ts", "n", "nn"). */
    fun ehPendente(s: String) = s in PREFIXOS || s == "nn"

    private fun consoante(c: Char) = c in 'a'..'z' && c !in "aeiouyn'"

    /**
     * Converte [romaji] (minúsculo) o máximo possível.
     * Devolve (kana convertida, resto que ainda pode virar sílaba).
     * Ex.: "kak" → ("か", "k"); "kitt" → ("きっ", "t"); "n" → ("", "n").
     */
    fun converter(romaji: String): Pair<String, String> {
        val out = StringBuilder()
        var i = 0
        while (i < romaji.length) {
            val resto = romaji.substring(i)
            // Consoante dobrada → っ (menos "nn", que é ん).
            if (resto.length >= 2 && resto[0] == resto[1] && consoante(resto[0])) {
                out.append('っ'); i++; continue
            }
            // "nn": ん. Se vem vogal/y depois, o 2º n começa a sílaba seguinte
            // ("konnichiha" → こんにちは); no fim, espera a próxima letra.
            if (resto.startsWith("nn")) {
                if (resto.length == 2) return out.toString() to resto
                out.append('ん'); i += if (resto[2] in "aiueoy") 1 else 2; continue
            }
            // "n" antes de consoante (não y) → ん.
            if (resto.length >= 2 && resto[0] == 'n' && consoante(resto[1])) {
                out.append('ん'); i++; continue
            }
            var achou = false
            for (len in minOf(4, resto.length) downTo 1) {
                val k = TABELA[resto.substring(0, len)] ?: continue
                out.append(k); i += len; achou = true; break
            }
            if (achou) continue
            if (resto.length <= 3 && resto in PREFIXOS) return out.toString() to resto
            // Letra que não forma sílaba: fica como está.
            out.append(resto[0]); i++
        }
        return out.toString() to ""
    }

    /** No fim da digitação (espaço, pontuação, troca de modo): "n" sozinho vira ん. */
    fun finalizar(resto: String): String = if (resto == "n" || resto == "nn") "ん" else resto

    fun paraKatakana(s: String): String = buildString {
        for (c in s) append(if (c in 'ぁ'..'ゖ') (c + 0x60) else c)
    }

    fun ehHiragana(c: Char) = c in 'ぁ'..'ゖ' || c == 'ー'
}
