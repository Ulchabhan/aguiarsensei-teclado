package br.com.aguiarsensei.site

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.BuildConfig
import kotlinx.coroutines.launch

/**
 * Tela "Conectar ao site": o aluno digita o código de 8 números que aparece no site
 * (Perfil → Teclado no celular). Também abre por link do próprio site neste celular
 * (aguiarteclado://conectar?codigo=12345678) — o código vem preenchido, mas a conexão
 * só acontece quando o aluno toca em "Conectar".
 */
class ConectarSiteActivity : ComponentActivity() {
    private var codigoDoLink by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lerLink(intent)
        setContent {
            val escuro = isSystemInDarkTheme()
            // Vermelho do selo Aguiar Sensei (o mesmo do ícone), no lugar do roxo padrão.
            val cores = if (escuro) darkColorScheme(primary = Color(0xFFFF8A80), onPrimary = Color(0xFF3B0000))
            else lightColorScheme(primary = Color(0xFFC0282A), onPrimary = Color.White)
            MaterialTheme(colorScheme = cores) {
                Surface(Modifier.fillMaxSize()) { Tela(codigoDoLink) { finish() } }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        lerLink(intent)
    }

    private fun lerLink(intent: Intent?) {
        val c = intent?.data?.getQueryParameter("codigo")?.filter { it.isDigit() }?.take(8)
        if (!c.isNullOrEmpty()) codigoDoLink = c
    }
}

@Composable
private fun Tela(codigoInicial: String, fechar: () -> Unit) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    var conectado by remember { mutableStateOf(Site.conectado(ctx)) }
    var nome by remember { mutableStateOf(Site.nome(ctx)) }
    var codigo by remember(codigoInicial) { mutableStateOf(codigoInicial) }
    var ocupado by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    var aviso by remember {
        mutableStateOf(
            if (Site.removidoPeloSite(ctx)) "Este celular foi desconectado pelo site. Gere um código novo para conectar de novo." else null,
        )
    }
    var servidor by remember { mutableStateOf(Site.servidor(ctx)) }
    val grande = 20.sp

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Conectar ao site Aguiar Sensei", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(
            "Conectado, o teclado troca sozinho para a língua da resposta nos exercícios do site: " +
                "Português, japonês (あ) ou chinês (中). O que você digita continua só no celular.",
            fontSize = 18.sp,
        )

        if (conectado) {
            Text(
                if (nome.isNotBlank()) "Situação: conectado à conta de $nome." else "Situação: conectado.",
                fontSize = grande, fontWeight = FontWeight.SemiBold,
            )
            Text("Se você trocar o modo à mão, o teclado respeita até o próximo exercício.", fontSize = 16.sp)
            OutlinedButton(
                onClick = {
                    ocupado = true
                    escopo.launch {
                        Site.desconectar(ctx)
                        conectado = false; nome = ""; ocupado = false
                        aviso = "Desconectado. O teclado não troca mais de língua sozinho."
                    }
                },
                enabled = !ocupado,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text("Desconectar este celular", fontSize = 18.sp) }
        } else {
            Text("Situação: não conectado.", fontSize = grande, fontWeight = FontWeight.SemiBold)
            Text(
                "1. No site, entre na sua conta e abra Perfil → Teclado no celular.\n" +
                    "2. Toque em Gerar código.\n" +
                    "3. Digite aqui os 8 números e toque em Conectar.",
                fontSize = 18.sp,
            )
            OutlinedTextField(
                value = codigo,
                onValueChange = { v -> codigo = v.filter { it.isDigit() }.take(8); erro = null },
                label = { Text("Código de 8 números", fontSize = 16.sp) },
                textStyle = MaterialTheme.typography.headlineMedium,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    ocupado = true; erro = null; aviso = null
                    escopo.launch {
                        try {
                            aviso = Site.parear(ctx, codigo)
                            Site.limparAvisoRemovido(ctx)
                            conectado = true; nome = Site.nome(ctx); codigo = ""
                        } catch (e: Exception) {
                            erro = e.message ?: "Não deu certo. Tente de novo."
                        } finally {
                            ocupado = false
                        }
                    }
                },
                enabled = codigo.length == 8 && !ocupado,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(if (ocupado) "Conectando…" else "Conectar", fontSize = 18.sp) }
        }

        erro?.let {
            Text(
                "⚠ $it", fontSize = 18.sp, color = Color(0xFFC62828),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        aviso?.let {
            Text("✓ $it", fontSize = 18.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }

        if (BuildConfig.DEBUG) {
            Text("Versão de teste — endereço do site:", fontSize = 14.sp)
            OutlinedTextField(
                value = servidor,
                onValueChange = { servidor = it; Site.mudarServidor(ctx, it) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        OutlinedButton(onClick = fechar, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text("Voltar", fontSize = 18.sp)
        }
    }
}
