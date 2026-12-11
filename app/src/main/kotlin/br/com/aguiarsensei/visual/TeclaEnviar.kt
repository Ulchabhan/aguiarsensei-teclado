package br.com.aguiarsensei.visual

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.aguiarsensei.escrita.PrefsEscrita
import dev.patrickgold.florisboard.ime.editor.ImeOptions
import dev.patrickgold.florisboard.ime.keyboard3.LocalImeController

/** Palavra da tecla Enter para cada ação do campo; null = quebra de linha (fica o ícone ↵). Regra pura. */
fun palavraDoEnter(acao: ImeOptions.Action?): String? = when (acao) {
    ImeOptions.Action.SEND -> "Enviar"
    ImeOptions.Action.DONE -> "OK"
    ImeOptions.Action.GO -> "Ir"
    ImeOptions.Action.NEXT -> "Seguir"
    ImeOptions.Action.PREVIOUS -> "Voltar"
    ImeOptions.Action.SEARCH -> "Buscar"
    else -> null
}

/**
 * Conteúdo da tecla Enter nos temas Washi/Sumi (Teclado 0.0.34, prancha 01): a ação escrita em
 * palavra (público mais velho: estado em palavras, não só ícone). Em "Enviar" vai junto o selo
 * 送 ("enviar" em japonês e chinês), que dá um carimbo de 260 ms ao soltar a tecla. Campo de
 * várias linhas continua com o ícone de sempre ([padrao]).
 */
@Composable
fun ConteudoEnter(pressionada: Boolean, padrao: @Composable () -> Unit) {
    val ime = LocalImeController.current
    val estado by ime.activeState.collectAsState()
    val acao by remember {
        derivedStateOf {
            val info = estado.editor.info
            if (info.imeOptions.flagNoEnterAction || info.inputAttributes.flagTextMultiLine) null
            else info.imeOptions.action
        }
    }
    val palavra = palavraDoEnter(acao)
    if (palavra == null) {
        padrao()
        return
    }
    val cor = LocalContentColor.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (acao == ImeOptions.Action.SEND) {
            SeloEnviar(pressionada)
            Spacer(Modifier.width(5.dp))
        }
        Text(palavra, color = cor, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun SeloEnviar(pressionada: Boolean) {
    val cor = LocalContentColor.current
    val movimento by PrefsEscrita.movimento.collectAsState()
    // 0 = parado; 1 = início do carimbo (selo maior e girado), anima até 0 ao soltar a tecla.
    val carimbo = remember { Animatable(0f) }
    val antes = remember { BooleanArray(1) } // estava apertada na composição anterior?
    LaunchedEffect(pressionada) {
        val soltou = antes[0] && !pressionada
        antes[0] = pressionada
        val ms = Tempos.carimbo(movimento)
        if (soltou && ms > 0) {
            carimbo.snapTo(1f)
            carimbo.animateTo(0f, tween(ms, easing = Tempos.SUAVE))
        } else {
            carimbo.snapTo(0f)
        }
    }
    Box(
        Modifier
            .size(20.dp)
            .graphicsLayer {
                val k = carimbo.value
                val escala = 1f + 0.22f * k
                scaleX = escala; scaleY = escala
                rotationZ = -4f * (1f - k) // assenta girado −4°, como o hanko da prancha
            }
            .border(1.5.dp, cor, RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text("送", color = cor, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
