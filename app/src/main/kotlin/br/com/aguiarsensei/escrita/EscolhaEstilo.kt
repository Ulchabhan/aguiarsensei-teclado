package br.com.aguiarsensei.escrita

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Escolha do estilo do traço dentro do próprio teclado (Teclado 0.0.40), sem abrir os ajustes.
 * Cada opção mostra o 人 desenhado no estilo, o nome e, na escolhida, "✓ em uso" + borda
 * grossa (nunca só cor). Tocar numa opção já vale e fecha; vale também nos ajustes e na tela toda.
 * [texto] é a cor das letras e da tinta da amostra; [borda] a borda clara dos estilos que a usam.
 */
@Composable
fun EscolhaEstilo(
    estilo: EstiloTraco,
    tracoDp: Float,
    texto: Color,
    borda: Color,
    escolher: (EstiloTraco) -> Unit,
    fechar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            // Toques no fundo do quadro não viram traço enquanto a escolha está aberta.
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Text(
                "Estilo do traço",
                color = texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Opcao(
                texto = texto,
                descricao = "Fechar a escolha de estilo",
                marcado = false,
                onClick = fechar,
            ) { androidx.compose.material3.Text("✕ Fechar", color = texto, fontSize = 16.sp, maxLines = 1) }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (e in EstiloTraco.entries) {
                val emUso = e == estilo
                Opcao(
                    texto = texto,
                    descricao = e.rotulo + (if (emUso) ", em uso" else "") + ". " + e.explicacao,
                    marcado = emUso,
                    onClick = { escolher(e) },
                ) {
                    Canvas(Modifier.size(34.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                        desenharTracos(amostraTracos(size.width, size.height), e, minOf(tracoDp, 5f).dp.toPx(), texto, borda)
                    }
                    Spacer(Modifier.width(6.dp))
                    Column {
                        androidx.compose.material3.Text(e.rotulo, color = texto, fontSize = 16.sp, maxLines = 1)
                        if (emUso) {
                            androidx.compose.material3.Text("✓ em uso", color = texto, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Opcao(
    texto: Color,
    descricao: String,
    marcado: Boolean,
    onClick: () -> Unit,
    conteudo: @Composable () -> Unit,
) {
    val forma = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .background(texto.copy(alpha = if (marcado) 0.14f else 0.06f), forma)
            .border(if (marcado) 3.dp else 1.dp, texto.copy(alpha = if (marcado) 0.9f else 0.3f), forma)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = descricao; selected = marcado }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { conteudo() }
}
