package dev.patrickgold.florisboard.ime.keyboard3

import kotlin.test.Test
import kotlin.test.assertEquals

class EdicaoRelativaTest {
    @Test fun letraNovaSoEscreveALetra() {
        assertEquals(0 to "d", EdicaoRelativa.calcular("abc", "abcd"))
    }

    @Test fun apagarNaoMexeNaLinhaDeCima() {
        // O ⌫ apaga só o "o"; a quebra de linha e a linha de cima ficam intocadas.
        assertEquals(1 to "", EdicaoRelativa.calcular("olá\nmundo", "olá\nmund"))
        assertEquals(1 to "", EdicaoRelativa.calcular("olá\n", "olá"))
    }

    @Test fun emojiApagaInteiroSemQuebrar() {
        assertEquals(2 to "", EdicaoRelativa.calcular("a😀", "a"))
        // Dois emojis com o mesmo começo (surrogate alto): não corta no meio.
        assertEquals(2 to "😁", EdicaoRelativa.calcular("a😀", "a😁"))
    }

    @Test fun trocaNoFimSoOFim() {
        // Romaji/acentos: "ka" vira "か" — só o fim muda.
        assertEquals(2 to "か", EdicaoRelativa.calcular("すきka", "すきか"))
        assertEquals(0 to "", EdicaoRelativa.calcular("", ""))
    }
}
