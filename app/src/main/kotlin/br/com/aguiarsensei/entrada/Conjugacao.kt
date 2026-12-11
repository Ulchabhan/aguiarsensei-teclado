package br.com.aguiarsensei.entrada

import android.content.Context

/**
 * Conjugação no modo japonês: "たべました" → 食べました, "のんで" → 飲んで, "べんきょうします" → 勉強します,
 * "たかかった" → 高かった, "たべ" → 食べ (o aluno continua digitando o resto em kana).
 *
 * Funciona ao contrário (des-conjugar): para cada regra "final conjugado → final de dicionário" que
 * casa com o trecho, procura a forma de dicionário em verbos-ja.txt (com a CLASSE certa) e troca só
 * o começo pela escrita com kanji, mantendo o final que o aluno digitou.
 * Lista gerada por tools/gerar-verbos.mjs (JMdict, CC BY-SA 4.0). Regra pura, testada em ConjugacaoTest.
 */
object Conjugacao {
    /** leitura de dicionário → [(classe, palavras)] */
    private var verbos: Map<String, List<Pair<String, List<String>>>> = emptyMap()

    @Synchronized
    fun preparar(context: Context) {
        if (verbos.isNotEmpty()) return
        runCatching {
            context.assets.open("aguiarsensei/verbos-ja.txt").bufferedReader().useLines { usar(it) }
        }
    }

    /** Lê linhas "leitura<TAB>classe<TAB>palavra palavra…" (também usado nos testes). */
    @Synchronized
    fun usar(linhas: Sequence<String>) {
        val m = HashMap<String, MutableList<Pair<String, List<String>>>>()
        for (l in linhas) {
            if (l.isBlank() || l.startsWith("#")) continue
            val p = l.split('\t')
            if (p.size != 3) continue
            m.getOrPut(p[0]) { mutableListOf() } += p[1] to p[2].split(' ')
        }
        verbos = m
    }

    private class Regra(val conj: String, val dic: String, val classe: String)

    // Finais que vêm depois de cada "base" (as formas mais usadas pelos alunos).
    private val DEPOIS_I = listOf("", "ます", "ました", "ません", "ませんでした", "ましょう", "ませんか", "たい", "たかった", "たくない", "たくないです", "なさい", "ながら")
    private val DEPOIS_A = listOf("ない", "なかった", "なくて", "ないで", "ないです", "なければ", "れる", "れます", "れない", "せる", "せます")
    private val DEPOIS_E = listOf("", "ば", "る", "ます", "ない", "ません")
    private val DEPOIS_TE = listOf("", "いる", "います", "いた", "いました", "いません", "いない", "ください", "る", "ます", "た", "も", "は")
    private val DEPOIS_TA = listOf("", "ら", "り", "ことがある", "ことがあります")
    private val ICHIDAN = DEPOIS_I + listOf("る", "ない", "なかった", "なくて", "ないで", "ないです", "なければ", "られる", "られます", "られない",
        "させる", "させます", "れば", "よう", "ろ", "て", "た", "たら", "たり", "ている", "ています", "ていた", "ていました", "ていません",
        "てください", "てる", "てます", "ても")
    private val SURU = listOf("する", "します", "しました", "しません", "しませんでした", "しましょう", "しませんか", "したい", "したかった",
        "しない", "しなかった", "しなくて", "しないで", "しなければ", "して", "した", "したら", "したり", "している", "しています",
        "していた", "していました", "してください", "してる", "しよう", "される", "されます", "させる", "させます", "すれば", "しろ",
        "できる", "できます", "できない", "できません", "できました", "し", "しながら")
    private val KURU = listOf("くる", "きます", "きました", "きません", "きませんでした", "きましょう", "きたい", "こない", "こなかった",
        "こないで", "きて", "きた", "きたら", "きている", "きています", "きてください", "こよう", "こられる", "こられます", "こさせる",
        "くれば", "こい", "き")
    private val ADJ = listOf("い", "いです", "く", "くない", "くないです", "くありません", "かった", "かったです", "くなかった", "くて",
        "ければ", "さ", "そう", "そうです", "くなる", "くなります", "くなりました", "すぎる", "すぎます")

    /** Godan: [a, i, e, o, te, ta] de cada final. */
    private val LINHAS = mapOf(
        "v5k" to ("く" to listOf("か", "き", "け", "こ", "いて", "いた")),
        "v5k-s" to ("く" to listOf("か", "き", "け", "こ", "って", "った")),
        "v5g" to ("ぐ" to listOf("が", "ぎ", "げ", "ご", "いで", "いだ")),
        "v5s" to ("す" to listOf("さ", "し", "せ", "そ", "して", "した")),
        "v5t" to ("つ" to listOf("た", "ち", "て", "と", "って", "った")),
        "v5n" to ("ぬ" to listOf("な", "に", "ね", "の", "んで", "んだ")),
        "v5b" to ("ぶ" to listOf("ば", "び", "べ", "ぼ", "んで", "んだ")),
        "v5m" to ("む" to listOf("ま", "み", "め", "も", "んで", "んだ")),
        "v5r" to ("る" to listOf("ら", "り", "れ", "ろ", "って", "った")),
        "v5r-i" to ("る" to listOf("ら", "り", "れ", "ろ", "って", "った")),
        "v5aru" to ("る" to listOf("ら", "い", "れ", "ろ", "って", "った")),
        "v5u" to ("う" to listOf("わ", "い", "え", "お", "って", "った")),
    )

    private val regras: List<Regra> = buildList {
        for (s in ICHIDAN) add(Regra(s, "る", "v1"))
        for ((classe, par) in LINHAS) {
            val (u, f) = par
            val (a, i, e, o, te) = f
            val ta = f[5]
            add(Regra(u, u, classe))
            for (s in DEPOIS_A) add(Regra(a + s, u, classe))
            for (s in DEPOIS_I) add(Regra(i + s, u, classe))
            for (s in DEPOIS_E) add(Regra(e + s, u, classe))
            add(Regra(o + "う", u, classe))
            for (s in DEPOIS_TE) add(Regra(te + s, u, classe))
            for (s in DEPOIS_TA) add(Regra(ta + s, u, classe))
            add(Regra(te.dropLast(1), u, classe)) // "のん" → 飲ん, "いっ" → 行っ (no meio da digitação)
        }
        for (s in SURU) {
            add(Regra(s, "", "vs"))
            add(Regra(s, "する", "vss"))
        }
        for (s in KURU) add(Regra(s, "くる", "vk"))
        for (s in ADJ) add(Regra(s, "い", "adj-i"))
    }.distinctBy { Triple(it.conj, it.dic, it.classe) }.sortedByDescending { it.conj.length } // final mais específico primeiro (きて: 来て antes de 着て)

    /** Escrita conjugada a partir da palavra de dicionário [w] (ex.: 食べる + regra ました/る → 食べました). */
    private fun escrever(w: String, r: Regra): String? = when {
        r.classe == "vk" -> when {
            w.endsWith("くる") -> w.dropLast(2) + r.conj // 持ってくる → 持ってこない
            w.endsWith("る") -> w.dropLast(1) + r.conj.drop(1) // 来る → 来ない (こ/き/く somem no 来)
            else -> null
        }
        r.dic.isEmpty() -> w + r.conj
        w.endsWith(r.dic) -> w.dropLast(r.dic.length) + r.conj
        else -> null
    }

    /**
     * Formas com kanji para o trecho [kana] INTEIRO (ex.: "たべました" → [食べました]).
     * Não devolve a forma de dicionário (essa já vem do kana-kanji.txt).
     */
    fun formas(kana: String, max: Int = 4): List<String> {
        if (kana.length < 2 || verbos.isEmpty()) return emptyList()
        val saida = LinkedHashSet<String>()
        for (r in regras) {
            if (!kana.endsWith(r.conj)) continue
            val raiz = kana.dropLast(r.conj.length)
            if (raiz.isEmpty() && r.dic.length < 2) continue
            val dic = raiz + r.dic
            if (dic == kana) continue
            val entradas = verbos[dic] ?: continue
            for ((classe, ws) in entradas) {
                if (classe != r.classe) continue
                for (w in ws) escrever(w, r)?.let { if (!it.all(Romaji::ehHiragana)) saida += it }
            }
            if (saida.size >= max) break
        }
        return saida.take(max)
    }
}
