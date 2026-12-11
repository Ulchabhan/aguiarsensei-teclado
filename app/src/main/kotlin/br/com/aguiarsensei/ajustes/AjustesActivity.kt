package br.com.aguiarsensei.ajustes

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.escrita.Ponto
import br.com.aguiarsensei.escrita.PrefsEscrita
import br.com.aguiarsensei.visual.Movimento
import br.com.aguiarsensei.visual.TipoSom
import kotlinx.coroutines.launch
import dev.patrickgold.jetpref.datastore.model.collectAsState
import br.com.aguiarsensei.escrita.desenharTracos

/**
 * "Escrita à mão e aparência" (Teclado 0.0.31; deslizar para digitar na 0.0.33): onde o aluno escolhe o tema (igual ao site,
 * claro, escuro ou igual ao celular), o estilo e a espessura do traço, a escrita automática,
 * se a escrita abre sempre na tela toda e as dicas de ordem. Tudo vale na hora no teclado.
 * Abre pelos Ajustes do app e pelo botão "⚙ Ajustes" do quadro de escrita.
 */
class AjustesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PrefsEscrita.carregar(this)
        TemaTeclado.carregar(this)
        setContent {
            val escuro = isSystemInDarkTheme()
            val cores = if (escuro) darkColorScheme(primary = Color(0xFFFF8A80), onPrimary = Color(0xFF3B0000))
            else lightColorScheme(primary = Color(0xFFC0282A), onPrimary = Color.White)
            MaterialTheme(colorScheme = cores) {
                Surface(Modifier.fillMaxSize()) { Tela { finish() } }
            }
        }
    }

    companion object {
        fun abrir(ctx: Context) {
            ctx.startActivity(Intent(ctx, AjustesActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/** 人 de exemplo para as amostras: um traço lento e um rápido (o pincel mostra a diferença). */
private fun amostra(w: Float, h: Float): List<List<Ponto>> {
    fun traco(pts: List<Pair<Float, Float>>, msPorPonto: Long) =
        pts.mapIndexed { i, (x, y) -> Ponto(x * w, y * h, i * msPorPonto) }
    val esq = (0..12).map { i -> val k = i / 12f; (0.52f - 0.34f * k * k) to (0.12f + 0.78f * k) }
    val dir = (0..12).map { i -> val k = i / 12f; (0.50f + 0.36f * k) to (0.42f + 0.48f * k * (2 - k)) }
    return listOf(traco(esq, 14), traco(dir, 30))
}

@Composable
private fun Tela(fechar: () -> Unit) {
    val ctx = LocalContext.current
    val tema by TemaTeclado.escolha.collectAsState()
    val estilo by PrefsEscrita.estilo.collectAsState()
    val traco by PrefsEscrita.tracoDp.collectAsState()
    val auto by PrefsEscrita.autoMs.collectAsState()
    val telaToda by PrefsEscrita.telaToda.collectAsState()
    val dicas by PrefsEscrita.dicas.collectAsState()
    val deslizar by PrefsEscrita.deslizar.collectAsState()
    val corrigir by PrefsEscrita.corrigir.collectAsState()
    // Som e vibração: as preferências do próprio FlorisBoard (que o teclado já respeita).
    val floris by dev.patrickgold.florisboard.app.FlorisPreferenceStore
    val som by floris.inputFeedback.audioEnabled.collectAsState()
    val vibrar by floris.inputFeedback.hapticEnabled.collectAsState()
    val tipoSom by PrefsEscrita.tipoSom.collectAsState()
    val escopo = androidx.compose.runtime.rememberCoroutineScope()
    val movimento by PrefsEscrita.movimentoEscolhido.collectAsState()
    val movimentoReal by PrefsEscrita.movimento.collectAsState()

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Escrita à mão e aparência", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
        Text("Tudo vale na hora no teclado e fica guardado neste celular.", fontSize = 17.sp)

        Titulo("Tema do teclado")
        Opcoes(EscolhaTema.entries, tema, { it.rotulo }, { it.explicacao }) { TemaTeclado.escolher(ctx, it) }

        Titulo("Animações do teclado")
        Opcoes(Movimento.entries, movimento, { it.rotulo }, { it.explicacao }) { PrefsEscrita.mudarMovimento(ctx, it) }
        if (movimentoReal != movimento) {
            Text("As animações do Android estão desligadas, então o teclado também fica parado.", fontSize = 16.sp)
        }

        Titulo("Estilo do traço")
        Opcoes(EstiloTraco.entries, estilo, { it.rotulo }, { it.explicacao }, desenho = { e ->
            Amostra(e, traco)
        }) { PrefsEscrita.mudarEstilo(ctx, it) }

        Titulo("Espessura do traço")
        Opcoes(PrefsEscrita.OPCOES_TRACO.map { it.first }, traco, { PrefsEscrita.rotuloTraco(it).replaceFirstChar(Char::uppercase) }, { null }, desenho = { dp ->
            Amostra(estilo, dp)
        }) { PrefsEscrita.mudarTraco(ctx, it) }

        Titulo("Escrever sozinho")
        Text("Depois de uma pausa, o teclado escreve o melhor palpite sem precisar tocar em “Usar”.", fontSize = 16.sp)
        Opcoes(PrefsEscrita.OPCOES_AUTO.map { it.first }, auto, {
            if (it == 0L) "Não (eu toco em “Usar”)" else "Sim, depois de ${PrefsEscrita.rotuloAuto(it)}"
        }, { null }) { PrefsEscrita.mudarAuto(ctx, it) }

        Titulo("Tela toda")
        Interruptor(
            "Abrir a escrita sempre na tela toda",
            "Você escreve em qualquer lugar da tela, vendo a questão por baixo. Um toque sai só até a próxima questão.",
            telaToda,
        ) { PrefsEscrita.mudarTelaToda(ctx, it) }

        Titulo("Teclado de letras")
        Interruptor(
            "Deslizar para digitar (português)",
            "Passe o dedo pelas letras sem soltar; ao soltar, sai a palavra. As outras opções aparecem na faixa de cima.",
            deslizar,
        ) { PrefsEscrita.mudarDeslizar(ctx, it) }
        Interruptor(
            "Correção automática (português)",
            "Ao dar espaço, troca a palavra com erro de digitação pela certa (\"qeuro\" vira \"quero\", \"nao\" vira \"não\"). Errou a correção? Toque em ⌫ logo depois e volta o que você escreveu. Não corrige campos que pedem para não corrigir, como as respostas dos exercícios do site.",
            corrigir,
        ) { PrefsEscrita.mudarCorrigir(ctx, it) }

        Titulo("Som e vibração")
        Interruptor(
            "Som das teclas",
            "Desligue para o teclado ficar em silêncio, mesmo com o som do celular ligado.",
            som,
        ) { v -> escopo.launch { floris.inputFeedback.audioEnabled.set(v) } }
        if (som) {
            Opcoes(TipoSom.entries, tipoSom, { it.rotulo }, { it.explicacao }) {
                PrefsEscrita.mudarTipoSom(ctx, it)
                // Amostra na hora, para o aluno ouvir o que escolheu.
                if (it == TipoSom.PAPEL) escopo.launch {
                    kotlinx.coroutines.delay(250)
                    br.com.aguiarsensei.visual.SonsTeclado.tocar(br.com.aguiarsensei.visual.SomTecla.LETRA, 0.6f)
                    kotlinx.coroutines.delay(220)
                    br.com.aguiarsensei.visual.SonsTeclado.tocar(br.com.aguiarsensei.visual.SomTecla.CARIMBO, 0.6f)
                }
            }
        }
        Interruptor(
            "Vibrar ao tocar",
            "Uma vibração curta a cada tecla.",
            vibrar,
        ) { v -> escopo.launch { floris.inputFeedback.hapticEnabled.set(v) } }

        Titulo("Dicas")
        Interruptor(
            "Dicas de ordem dos traços",
            "Mostra, no canto, a ordem certa quando um traço sai fora de ordem ou ao contrário.",
            dicas,
        ) { PrefsEscrita.mudarDicas(ctx, it) }

        Spacer(Modifier.heightIn(min = 8.dp))
        OutlinedButton(onClick = fechar, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text("Voltar", fontSize = 18.sp)
        }
    }
}

@Composable
private fun Titulo(t: String) {
    Text(
        t, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 12.dp).semantics { heading() },
    )
}

@Composable
private fun <T> Opcoes(
    itens: List<T>,
    atual: T,
    rotulo: (T) -> String,
    explicacao: (T) -> String?,
    desenho: (@Composable (T) -> Unit)? = null,
    escolher: (T) -> Unit,
) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (item in itens) {
            val sel = item == atual
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .border(
                        if (sel) 2.dp else 1.dp,
                        if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(12.dp),
                    )
                    .selectable(selected = sel, role = Role.RadioButton) { escolher(item) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = sel, onClick = null)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    // O estado também em palavras (nunca só pela bolinha/cor).
                    Text(rotulo(item) + if (sel) " — escolhido" else "", fontSize = 18.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                    explicacao(item)?.let { Text(it, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                desenho?.invoke(item)
            }
        }
    }
}

@Composable
private fun Amostra(estilo: EstiloTraco, tracoDp: Float) {
    val tinta = MaterialTheme.colorScheme.onSurface
    val clara = MaterialTheme.colorScheme.surface
    Canvas(
        Modifier
            .size(64.dp)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        desenharTracos(amostra(size.width, size.height), estilo, tracoDp.dp.toPx(), tinta, clara)
    }
}

@Composable
private fun Interruptor(titulo: String, explicacao: String, ligado: Boolean, mudar: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .toggleable(ligado, role = Role.Switch, onValueChange = mudar)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 18.sp)
            Text(explicacao, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Text(if (ligado) "Sim" else "Não", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(8.dp))
        Switch(checked = ligado, onCheckedChange = null)
    }
}
