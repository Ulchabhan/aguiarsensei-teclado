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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import br.com.aguiarsensei.cosmeticos.Acabamento
import br.com.aguiarsensei.cosmeticos.Cosmeticos
import br.com.aguiarsensei.cosmeticos.Desbloqueios
import br.com.aguiarsensei.cosmeticos.Magia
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
 *
 * Teclado 0.0.44: embaixo, a "✨ Coleção mágica" — os cosméticos dos artefatos do site. Os
 * desbloqueados se escolhem como os outros (com o degrau e o acabamento escritos); os bloqueados
 * aparecem apagados com "🔒 Complete no site: <artefato>". Abrir a escolha pergunta ao site
 * (no máximo 1 vez por minuto) se algo novo foi desbloqueado.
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
    val ctx = LocalContext.current
    val desbloqueados by Desbloqueios.mapa.collectAsState()
    LaunchedEffect(Unit) { br.com.aguiarsensei.site.Site.atualizarCosmeticos(ctx, Desbloqueios.INTERVALO_CURTO_MS) }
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
            for (e in EstiloTraco.entries.filter { it.cosmetico == null }) {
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
        Colecao(estilo, tracoDp, texto, borda, desbloqueados, escolher)
    }
}

@Composable
private fun Colecao(
    estilo: EstiloTraco,
    tracoDp: Float,
    texto: Color,
    borda: Color,
    desbloqueados: Map<String, Int>,
    escolher: (EstiloTraco) -> Unit,
) {
    androidx.compose.material3.Text(
        "✨ Coleção mágica",
        color = texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 6.dp),
    )
    androidx.compose.material3.Text(
        "Complete artefatos no site para liberar traços e teclados mágicos.",
        color = texto, fontSize = 14.sp,
    )
    for (c in Cosmeticos.CATALOGO.filter { it.pronto }) {
        val e = c.estilo ?: continue
        val acab = desbloqueados[c.id]
        val livre = acab != null
        val emUso = livre && e == estilo
        val linha2 = if (livre) "${c.degrau.rotulo} · acabamento ${Acabamento.de(acab!!).rotulo}" else "🔒 Complete no site: ${c.artefato}"
        Opcao(
            texto = texto,
            descricao = c.nome + (if (emUso) ", em uso" else "") + ". " + linha2 + ". " + e.explicacao,
            marcado = emUso,
            onClick = {
                if (livre) escolher(e)
                else br.com.aguiarsensei.aviso.Aviso.mostrar("${c.nome}: complete o artefato “${c.artefato}” no site para liberar.", longo = true)
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Canvas(
                Modifier.size(44.dp).graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    alpha = if (livre) 1f else 0.4f
                },
            ) {
                desenharTracos(
                    amostraTracos(size.width, size.height), e, minOf(tracoDp, 5f).dp.toPx(), texto, borda,
                    magia = Magia(0f, acab ?: 0, animar = false),
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                androidx.compose.material3.Text(c.nome, color = texto, fontSize = 16.sp, maxLines = 1)
                androidx.compose.material3.Text(linha2, color = texto, fontSize = 13.sp)
                if (emUso) {
                    androidx.compose.material3.Text("✓ em uso", color = texto, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
    val faltam = Cosmeticos.CATALOGO.count { !it.pronto }
    if (faltam > 0) {
        androidx.compose.material3.Text(
            "Mais $faltam a caminho, cada um de um artefato do site.",
            color = texto.copy(alpha = 0.8f), fontSize = 14.sp,
        )
    }
}

@Composable
private fun Opcao(
    texto: Color,
    descricao: String,
    marcado: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    conteudo: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val forma = RoundedCornerShape(14.dp)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .background(texto.copy(alpha = if (marcado) 0.14f else 0.06f), forma)
            .border(if (marcado) 3.dp else 1.dp, texto.copy(alpha = if (marcado) 0.9f else 0.3f), forma)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = descricao; selected = marcado }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { conteudo() }
}
