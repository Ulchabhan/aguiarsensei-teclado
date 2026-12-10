package br.com.aguiarsensei.entrada

/*
 * Aguiar Sensei — modo "pīn": escrever PINYIN COM TONS (não vira hanzi).
 * Digita-se a sílaba e o número do tom no fim: ni3hao3 → nǐhǎo, xue2sheng5 → xuésheng.
 *   1 ā  2 á  3 ǎ  4 à  5 ou 0 = tom neutro (sem marca).
 * A marca vai na vogal certa: a ou e se houver; em "ou", no o; senão na última vogal
 * (gui4 → guì, liu2 → liú). "v" vira ü na hora (nv3 → nǚ). Maiúscula é mantida (Ni3 → Nǐ).
 * A sílaba é o MAIOR final do trecho de letras que é sílaba válida do mandarim
 * ("xuesheng1" → só "sheng" recebe o tom). Puro, testado em PinyinTonsTest.
 */

object PinyinTons {
    private val MARCAS = mapOf(
        'a' to "āáǎà", 'e' to "ēéěè", 'i' to "īíǐì", 'o' to "ōóǒò", 'u' to "ūúǔù", 'ü' to "ǖǘǚǜ",
    )
    private const val VOGAIS = "aeiouü"

    /** As ~410 sílabas do mandarim (com ü escrito como ü). */
    val SILABAS: Set<String> = (
        "a ai an ang ao ba bai ban bang bao bei ben beng bi bian biao bie bin bing bo bu " +
            "ca cai can cang cao ce cen ceng cha chai chan chang chao che chen cheng chi chong chou chu chua chuai " +
            "chuan chuang chui chun chuo ci cong cou cu cuan cui cun cuo da dai dan dang dao de dei den deng di dia " +
            "dian diao die ding diu dong dou du duan dui dun duo e ei en eng er fa fan fang fei fen feng fo fou fu " +
            "ga gai gan gang gao ge gei gen geng gong gou gu gua guai guan guang gui gun guo ha hai han hang hao he " +
            "hei hen heng hm hng hong hou hu hua huai huan huang hui hun huo ji jia jian jiang jiao jie jin jing jiong " +
            "jiu ju juan jue jun ka kai kan kang kao ke kei ken keng kong kou ku kua kuai kuan kuang kui kun kuo la " +
            "lai lan lang lao le lei leng li lia lian liang liao lie lin ling liu lo long lou lu luan lun luo lü lüe " +
            "m ma mai man mang mao me mei men meng mi mian miao mie min ming miu mo mou mu n na nai nan nang nao ne " +
            "nei nen neng ng ni nian niang niao nie nin ning niu nong nou nu nuan nuo nü nüe o ou pa pai pan pang " +
            "pao pei pen peng pi pian piao pie pin ping po pou pu qi qia qian qiang qiao qie qin qing qiong qiu qu " +
            "quan que qun ran rang rao re ren reng ri rong rou ru rua ruan rui run ruo sa sai san sang sao se sen " +
            "seng sha shai shan shang shao she shei shen sheng shi shou shu shua shuai shuan shuang shui shun shuo si " +
            "song sou su suan sui sun suo ta tai tan tang tao te teng ti tian tiao tie ting tong tou tu tuan tui tun " +
            "tuo wa wai wan wang wei wen weng wo wu xi xia xian xiang xiao xie xin xing xiong xiu xu xuan xue xun ya " +
            "yan yang yao ye yi yin ying yo yong you yu yuan yue yun za zai zan zang zao ze zei zen zeng zha zhai " +
            "zhan zhang zhao zhe zhei zhen zheng zhi zhong zhou zhu zhua zhuai zhuan zhuang zhui zhun zhuo zi zong " +
            "zou zu zuan zui zun zuo"
        ).split(' ').toSet()

    private fun ehLetra(c: Char) = c.lowercaseChar() in 'a'..'z' || c.lowercaseChar() == 'ü'

    /** Sílaba sem tom no fim do texto (o maior final válido do trecho de letras), ou "". */
    fun silabaNoFim(antes: CharSequence): String {
        var i = antes.length
        while (i > 0 && antes.length - i < 8 && ehLetra(antes[i - 1])) i--
        val trecho = antes.substring(i)
        for (n in trecho.length downTo 1) {
            val s = trecho.substring(trecho.length - n)
            if (s.lowercase().replace('v', 'ü') in SILABAS) return s
        }
        return ""
    }

    /** Põe o tom [tom] (1–4; 5/0 = neutro) na sílaba [s], mantendo maiúsculas. */
    fun comTom(s: String, tom: Int): String {
        val t = s.map { if (it == 'v') 'ü' else if (it == 'V') 'Ü' else it }.toCharArray()
        if (tom !in 1..4) return String(t)
        val minus = String(t).lowercase()
        val pos = when {
            'a' in minus -> minus.indexOf('a')
            'e' in minus -> minus.indexOf('e')
            "ou" in minus -> minus.indexOf("ou")
            else -> minus.indexOfLast { it in VOGAIS }
        }
        if (pos < 0) return String(t) // m, n, ng, hm: sem vogal para marcar
        val marcado = MARCAS.getValue(minus[pos])[tom - 1]
        t[pos] = if (t[pos].isUpperCase()) marcado.uppercaseChar() else marcado
        return String(t)
    }

    /**
     * Tecla no modo pīn (null = o teclado age normalmente).
     * Número 0–5 logo depois de uma sílaba → a sílaba ganha o tom. "v" → ü.
     */
    fun tecla(antes: CharSequence, tecla: String): Troca? {
        if (tecla.length != 1) return null
        val c = tecla[0]
        if (c == 'v') return Troca(0, "ü")
        if (c == 'V') return Troca(0, "Ü")
        if (c !in '0'..'5') return null
        val s = silabaNoFim(antes)
        // Sem sílaba, ou só "m"/"n"/"ng" (sem vogal): o número fica como número.
        if (s.isEmpty() || s.lowercase().none { it in VOGAIS || it == 'v' }) return null
        return Troca(s.length, comTom(s, c - '0'))
    }
}
