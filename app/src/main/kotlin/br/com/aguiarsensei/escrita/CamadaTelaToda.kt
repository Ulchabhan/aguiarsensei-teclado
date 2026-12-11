package br.com.aguiarsensei.escrita

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf

/**
 * Escrita na TELA TODA (Teclado 0.0.30): uma camada transparente acima do teclado, do tamanho
 * da área do app, onde o aluno escreve com o dedo VENDO a questão do site por baixo.
 *
 * - O conteúdo é do [PainelEscrita] (mesmos traços, mesmo reconhecimento); ele o publica aqui
 *   enquanto a tela toda está ligada, e `ImeRootWindow` o desenha acima do app.
 * - `ImeWindowController.onComputeInsets` torna a tela inteira tocável só enquanto [ativa];
 *   a área do app NÃO encolhe (os insets de conteúdo continuam no topo do teclado).
 * - Sai com um toque rápido no quadro vazio ou no botão "✕ Sair" — só ATÉ A PRÓXIMA QUESTÃO
 *   ([pausada]): a preferência "tela toda" continua (Teclado 0.0.31); o próximo campo de
 *   texto (ImeController.handleStartInputView) volta a abrir na tela toda.
 */
object CamadaTelaToda {
    val conteudo = mutableStateOf<(@Composable BoxScope.() -> Unit)?>(null)
    val ativa: Boolean get() = conteudo.value != null

    /** O aluno saiu da tela toda neste campo; volta no próximo. */
    val pausada = mutableStateOf(false)

    /** Toque que sai: dedo quase parado e rápido, com o quadro vazio (um ponto 丶 de verdade anda mais). */
    const val TOQUE_MAX_MS = 200L
    const val TOQUE_MAX_DP = 6f

    /** Regra pura (CamadaTelaTodaTest): esse gesto é o toque de sair? */
    fun ehToqueDeSair(quadroVazio: Boolean, duracaoMs: Long, deslocamentoDp: Float): Boolean =
        quadroVazio && duracaoMs < TOQUE_MAX_MS && deslocamentoDp < TOQUE_MAX_DP
}
