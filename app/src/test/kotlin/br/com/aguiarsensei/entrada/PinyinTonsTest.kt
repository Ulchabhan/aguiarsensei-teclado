package br.com.aguiarsensei.entrada

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PinyinTonsTest {
    /** Simula digitar [teclas] no modo pīn, letra por letra. */
    private fun digitar(teclas: String): String {
        val sb = StringBuilder()
        for (c in teclas) {
            val t = PinyinTons.tecla(sb, c.toString())
            if (t == null) sb.append(c) else {
                sb.setLength(sb.length - t.apagar)
                sb.append(t.escrever)
            }
        }
        return sb.toString()
    }

    @Test
    fun regraDaVogal() {
        assertEquals("nǐhǎo", digitar("ni3hao3"))
        assertEquals("xuésheng", digitar("xue2sheng5"))
        assertEquals("guì", digitar("gui4"))
        assertEquals("liú", digitar("liu2"))
        assertEquals("dōu", digitar("dou1"))
        assertEquals("xiè", digitar("xie4"))
        assertEquals("zhōngwén", digitar("zhong1wen2"))
        assertEquals("māma", digitar("ma1ma0"))
    }

    @Test
    fun uComTrema() {
        assertEquals("nǚ", digitar("nv3"))
        assertEquals("lǜ", digitar("lv4"))
        assertEquals("lüè", digitar("lve4"))
    }

    @Test
    fun maiusculaEFrase() {
        assertEquals("Nǐ hǎo!", digitar("Ni3 hao3!"))
        assertEquals("Běijīng", digitar("Bei3jing1"))
    }

    @Test
    fun silabaPeloFinal() {
        // Sem tom na primeira sílaba: só a última ganha o tom.
        assertEquals("xuesheng", PinyinTons.silabaNoFim("xuesheng").let { "xue$it" })
        assertEquals("shēng", PinyinTons.comTom(PinyinTons.silabaNoFim("xuesheng"), 1))
        assertEquals("ǎ", PinyinTons.comTom("a", 3))
    }

    @Test
    fun numeroSemSilabaFicaNumero() {
        assertNull(PinyinTons.tecla("ano 202", "6"))
        assertNull(PinyinTons.tecla("", "3"))
        assertEquals("tem 3", digitar("tem 3"))
        assertEquals("hm5", digitar("hm5")) // sílaba sem vogal: o número fica
    }
}
