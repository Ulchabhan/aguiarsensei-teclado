package br.com.aguiarsensei.deslizar

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** ⌫ logo depois de deslizar apaga a palavra inteira (Teclado 0.0.50). */
class ApagarDeslizadaTest {
    @Test fun apagaAPalavraEOEspacoPostoAntes() {
        DeslizarNoTeclado.recemDeslizada = " casa"
        assertEquals(5, DeslizarNoTeclado.apagarDeUmaVez("minha casa", ""))
        // só uma vez: o próximo ⌫ é normal
        assertNull(DeslizarNoTeclado.apagarDeUmaVez("minha", ""))
    }

    @Test fun semDeslizeOuComTextoDiferenteEhNormal() {
        DeslizarNoTeclado.recemDeslizada = null
        assertNull(DeslizarNoTeclado.apagarDeUmaVez("minha casa", ""))
        DeslizarNoTeclado.recemDeslizada = " casa"
        assertNull(DeslizarNoTeclado.apagarDeUmaVez("minha casas", "")) // o cursor saiu do lugar
        DeslizarNoTeclado.recemDeslizada = "você"
        assertNull(DeslizarNoTeclado.apagarDeUmaVez("você", "você")) // havia seleção
        DeslizarNoTeclado.recemDeslizada = "você"
        assertEquals(4, DeslizarNoTeclado.apagarDeUmaVez("você", ""))
    }
}
