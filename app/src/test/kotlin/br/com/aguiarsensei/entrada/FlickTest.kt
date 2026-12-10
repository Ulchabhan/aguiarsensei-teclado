package br.com.aguiarsensei.entrada

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FlickTest {
    @Test
    fun direcoes() {
        assertEquals(Direcao.CENTRO, Flick.direcao(5f, -5f, 20f))
        assertEquals(Direcao.ESQUERDA, Flick.direcao(-40f, 10f, 20f))
        assertEquals(Direcao.CIMA, Flick.direcao(10f, -40f, 20f))
        assertEquals(Direcao.DIREITA, Flick.direcao(40f, -30f, 20f))
        assertEquals(Direcao.BAIXO, Flick.direcao(-5f, 30f, 20f))
    }

    @Test
    fun teclas() {
        val a = Flick.LINHAS[0][0]
        assertEquals("あ", a.centro)
        assertEquals("い", a.em(Direcao.ESQUERDA))
        assertEquals("う", a.em(Direcao.CIMA))
        assertEquals("え", a.em(Direcao.DIREITA))
        assertEquals("お", a.em(Direcao.BAIXO))
        assertEquals(listOf("わ", "を", "ん", "ー"), Flick.WA.ciclo)
        assertEquals("", Flick.WA.em(Direcao.BAIXO))
    }

    @Test
    fun rodaPequenoEAcentos() {
        assertEquals('っ', Flick.variante('つ'))
        assertEquals('づ', Flick.variante('っ'))
        assertEquals('つ', Flick.variante('づ'))
        assertEquals('ば', Flick.variante('は'))
        assertEquals('ぱ', Flick.variante('ば'))
        assertEquals('は', Flick.variante('ぱ'))
        assertEquals('が', Flick.variante('か'))
        assertEquals('ゃ', Flick.variante('や'))
        assertEquals('ぁ', Flick.variante('あ'))
        assertEquals('ゔ', Flick.variante('ぅ'))
        assertEquals('ッ', Flick.variante('ツ'))
        assertEquals('ヴ', Flick.variante('ゥ'))
        assertNull(Flick.variante('ん'))
        assertNull(Flick.variante('a'))
    }
}
