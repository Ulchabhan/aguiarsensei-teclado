package br.com.aguiarsensei.ajustes

import br.com.aguiarsensei.escrita.PrefsEscrita
import dev.patrickgold.florisboard.ime.theme.PreferredThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AjustesTest {
    @Test fun temaSegueOSiteSoQuandoEscolhido() {
        assertEquals(PreferredThemeMode.ALWAYS_NIGHT, TemaTeclado.modoPara(EscolhaTema.SITE, "escuro"))
        assertEquals(PreferredThemeMode.ALWAYS_DAY, TemaTeclado.modoPara(EscolhaTema.SITE, "claro"))
        // Antes de o site dizer, segue o celular.
        assertEquals(PreferredThemeMode.FOLLOW_SYSTEM, TemaTeclado.modoPara(EscolhaTema.SITE, null))
        // Escolha fixa do aluno vence o site.
        assertEquals(PreferredThemeMode.ALWAYS_DAY, TemaTeclado.modoPara(EscolhaTema.DIA, "escuro"))
        assertEquals(PreferredThemeMode.ALWAYS_NIGHT, TemaTeclado.modoPara(EscolhaTema.NOITE, "claro"))
        assertEquals(PreferredThemeMode.FOLLOW_SYSTEM, TemaTeclado.modoPara(EscolhaTema.CELULAR, "escuro"))
    }

    @Test fun botaoDoTecladoTrocaParaOTemaOposto() {
        assertEquals(EscolhaTema.DIA, TemaTeclado.alternar(noiteAgora = true))
        assertEquals(EscolhaTema.NOITE, TemaTeclado.alternar(noiteAgora = false))
        // A escolha do botão é fixa: o site não desfaz o que o aluno acabou de pedir.
        assertEquals(PreferredThemeMode.ALWAYS_DAY, TemaTeclado.modoPara(TemaTeclado.alternar(true), "escuro"))
    }

    @Test fun pincelEngrossaDevagarEAfinaRapido() {
        val devagar = PrefsEscrita.larguraPincel(10f, velocidade = 0.05f, densidade = 3f)
        val rapido = PrefsEscrita.larguraPincel(10f, velocidade = 6f, densidade = 3f)
        assertTrue(devagar > 13f && devagar <= 15f)
        assertEquals(4.5f, rapido, 0.01f)
    }

    @Test fun autoPassaPelasOpcoesEmCiclo() {
        assertEquals(600L, PrefsEscrita.proximoAuto(0L))
        assertEquals(0L, PrefsEscrita.proximoAuto(1500L))
        assertEquals("1 s", PrefsEscrita.rotuloAuto(1000L))
    }
}
