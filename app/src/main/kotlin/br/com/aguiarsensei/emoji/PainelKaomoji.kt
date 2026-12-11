package br.com.aguiarsensei.emoji

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.ime.keyboard3.LocalImeController
import androidx.compose.material3.LocalContentColor
import org.k3lp.lib.text.asK3String

/**
 * Aba "Kaomoji" do painel de emojis (Teclado 0.0.43): grupos com título (português + japonês)
 * e uma grade de botões de 48 dp; tocar escreve o kaomoji e o painel continua aberto.
 */
@Composable
fun PainelKaomoji(modifier: Modifier = Modifier) {
    val imeController = LocalImeController.current
    val cor = LocalContentColor.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(112.dp),
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(6.dp),
    ) {
        for (g in Kaomoji.GRUPOS) {
            item(key = "t:" + g.nome, span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier.padding(start = 6.dp, top = 10.dp, bottom = 4.dp).semantics { heading() },
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(g.nome, color = cor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("  " + g.japones, color = cor.copy(alpha = 0.7f), fontSize = 14.sp)
                }
            }
            for (k in g.itens) {
                item(key = g.nome + ":" + k, span = { GridItemSpan(if (Kaomoji.largo(k)) minOf(2, maxLineSpan) else 1) }) {
                    Box(
                        Modifier
                            .padding(3.dp)
                            .heightIn(min = 48.dp)
                            .background(cor.copy(alpha = 0.07f), RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) {
                                imeController.updateStateBlocking { emitText(k.asK3String()) }
                            }
                            .semantics { contentDescription = "${g.nome}: $k" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(k, color = cor, fontSize = 16.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
            }
        }
    }
}
