package br.com.aguiarsensei.aviso

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Avisos escritos DENTRO do teclado. O Toast do Android é bloqueado quando o app não tem
 * permissão de notificação ("Suppressing toast … by user request"), e um teclado não deve
 * pedir essa permissão só para isso. A faixa aparece por cima do topo do teclado, não recebe
 * toque (os toques passam para as teclas) e some sozinha.
 */
object Aviso {
    data class Mensagem(val texto: String, val longo: Boolean, val id: Long)

    private val _atual = MutableStateFlow<Mensagem?>(null)
    val atual: StateFlow<Mensagem?> = _atual

    fun mostrar(texto: String, longo: Boolean = false) {
        _atual.value = Mensagem(texto, longo, System.nanoTime())
    }

    internal fun sumir(id: Long) {
        if (_atual.value?.id == id) _atual.value = null
    }
}

@Composable
fun FaixaAviso(modifier: Modifier = Modifier) {
    val msg by Aviso.atual.collectAsState()
    LaunchedEffect(msg?.id) {
        val m = msg ?: return@LaunchedEffect
        delay(if (m.longo) 4500 else 2500)
        Aviso.sumir(m.id)
    }
    AnimatedVisibility(visible = msg != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        val texto = msg?.texto.orEmpty()
        Box(
            Modifier
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .background(Color(0xE6202020), RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(texto, color = Color.White, fontSize = 17.sp, textAlign = TextAlign.Center)
        }
    }
}
