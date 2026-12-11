package br.com.aguiarsensei.emoji

/** Última aba aberta no painel de emojis (vale até o teclado ser fechado de vez). */
object AbaEmoji {
    @Volatile var kaomoji = false
}

data class GrupoKaomoji(val nome: String, val japones: String, val itens: List<String>)

/**
 * Kaomoji (顔文字, "rostos de letras") e emoticons clássicos do painel de emojis (Teclado 0.0.43).
 * Cada grupo tem o nome em português e a palavra japonesa (bom para os alunos de japonês).
 * Só texto: nada é baixado nem enviado.
 */
object Kaomoji {
    val GRUPOS: List<GrupoKaomoji> = listOf(
        GrupoKaomoji("Feliz", "嬉しい", listOf(
            "(＾▽＾)", "(◕‿◕)", "(´▽`)", "ヽ(・∀・)ﾉ", "(≧▽≦)", "(｡◕‿◕｡)", "٩(◕‿◕)۶",
            "(*^‿^*)", "(๑˃ᴗ˂)ﻭ", "＼(^o^)／", "(^_^)", "(o^▽^o)",
        )),
        GrupoKaomoji("Amor", "愛", listOf(
            "(♡˙︶˙♡)", "(´ε｀ )♡", "(｡♥‿♥｡)", "(◍•ᴗ•◍)♡", "( ˘ ³˘)♥", "(*♡∀♡)",
            "♡(ˆ⌣ˆԅ)", "(っ˘з(˘⌣˘ )",
        )),
        GrupoKaomoji("Triste", "悲しい", listOf(
            "(╥﹏╥)", "(T_T)", "(；ω；)", "(´；ω；`)", "(ಥ﹏ಥ)", "(｡•́︿•̀｡)", "(ノ_<。)", "(っ˘̩╭╮˘̩)っ",
        )),
        GrupoKaomoji("Surpresa", "驚き", listOf(
            "(⊙_⊙)", "(°ロ°)", "Σ(°△°|||)", "(ﾟДﾟ;)", "(o_O)", "(◎_◎;)", "w(°ｏ°)w",
        )),
        GrupoKaomoji("Bravo", "怒り", listOf(
            "(╬ Ò﹏Ó)", "(｀Д´)", "ヽ(`⌒´)ﾉ", "(＃`Д´)", "(¬_¬)", "(≖_≖)",
        )),
        GrupoKaomoji("Vergonha", "恥ずかしい", listOf(
            "(⁄ ⁄>⁄ ▽ ⁄<⁄ ⁄)", "(//ω//)", "(*/ω＼*)", "(〃▽〃)", "(๑•́ ₃ •̀๑)",
        )),
        GrupoKaomoji("Dúvida", "考え中", listOf(
            "(・_・?)", "(￣～￣;)", "┐(￣ヘ￣)┌", "¯\\_(ツ)_/¯", "(・・;)", "(￢_￢;)",
        )),
        GrupoKaomoji("Oi, tchau e obrigado", "挨拶", listOf(
            "(￣▽￣)ノ", "ヾ(・ω・*)", "(^_^)/", "(*・ω・)ﾉ", "m(_ _)m", "( ´ ▽ ` )ﾉ", "ヾ(＾∇＾)",
        )),
        GrupoKaomoji("Força nos estudos", "頑張って", listOf(
            "٩(ˊᗜˋ*)و", "(ง •̀_•́)ง", "ᕦ(ò_óˇ)ᕤ", "(๑•̀ㅂ•́)و✧", "φ(．．)", "(￣^￣)ゞ", "✍(◔◡◔)",
        )),
        GrupoKaomoji("Comida", "食べ物", listOf(
            "(っ˘ڡ˘ς)", "(๑´ڡ`๑)", "( ˘▽˘)っ♨", "(＾～＾)",
        )),
        GrupoKaomoji("Bichos", "動物", listOf(
            "(=^･ω･^=)", "ฅ^•ﻌ•^ฅ", "(U・ᴥ・U)", "ʕ•ᴥ•ʔ", "(・⊝・)", "~>°)～～～", "<コ:彡",
        )),
        GrupoKaomoji("Mesa virada", "ちゃぶ台返し", listOf(
            "(╯°□°）╯︵ ┻━┻", "┬─┬ノ( º _ ºノ)", "(ノಠ益ಠ)ノ彡┻━┻",
        )),
        GrupoKaomoji("Clássicos", "顔文字", listOf(
            ":-)", ":-D", ";-)", ":-(", ":-P", ":'(", ":-O", "<3", "XD", "^_^", "-_-", "o_O", "=)",
        )),
    )

    /** Kaomoji compridos ocupam duas casas na grade (não cortam). */
    fun largo(k: String) = k.codePointCount(0, k.length) > 9
}
