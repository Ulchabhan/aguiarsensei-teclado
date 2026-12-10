package br.com.aguiarsensei.site

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import br.com.aguiarsensei.entrada.Entrada
import br.com.aguiarsensei.entrada.Modo
import dev.patrickgold.florisboard.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Ligação do teclado com a conta do aluno no site (aguiarsensei.com.br).
 *
 * O teclado NÃO faz login: o aluno gera um código de 8 números no site
 * (Perfil → Teclado no celular) e digita aqui; o site devolve um "token do aparelho".
 * Depois disso, ao abrir um campo de texto num navegador, o teclado pergunta ao site
 * só "em que língua é o exercício agora?" e troca o modo sozinho.
 *
 * PRIVACIDADE: nada do que é digitado sai do celular. As únicas chamadas são
 * parear (o código), consultar (sem corpo) e sair. O token fica nas preferências
 * privadas do app (fora do backup).
 */
object Site {
    private const val PREFS = "aguiarsensei_site"
    // Com "www": o domínio sem www redireciona (307), e no redirecionamento o Android
    // descarta o token e não repete o POST.
    private const val PADRAO = "https://www.aguiarsensei.com.br"
    private const val INTERVALO_MS = 5_000L

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var ultimaConsulta = 0L

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun conectado(ctx: Context) = prefs(ctx).getString("token", null) != null
    fun nome(ctx: Context): String = prefs(ctx).getString("nome", null).orEmpty()

    /** Endereço do site. Na versão de teste dá para apontar para o computador (ex.: http://10.0.2.2:3000). */
    fun servidor(ctx: Context): String {
        val p = if (BuildConfig.DEBUG) prefs(ctx).getString("servidor", null) else null
        return (p?.takeIf { it.isNotBlank() } ?: PADRAO).trimEnd('/')
    }

    fun mudarServidor(ctx: Context, url: String) {
        if (BuildConfig.DEBUG) prefs(ctx).edit().putString("servidor", url.trim()).apply()
    }

    fun nomeDoAparelho(): String {
        val fab = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val mod = Build.MODEL.orEmpty()
        return if (mod.startsWith(fab, ignoreCase = true)) mod else "$fab $mod".trim()
    }

    private class Resposta(val status: Int, val json: JSONObject?)

    private fun chamar(ctx: Context, metodo: String, corpo: JSONObject?, token: String?): Resposta {
        val con = URL("${servidor(ctx)}/api/teclado").openConnection() as HttpURLConnection
        try {
            con.requestMethod = metodo
            con.connectTimeout = 8_000
            con.readTimeout = 8_000
            con.useCaches = false
            if (token != null) con.setRequestProperty("Authorization", "Teclado $token")
            if (corpo != null) {
                con.doOutput = true
                con.setRequestProperty("Content-Type", "application/json")
                con.outputStream.use { it.write(corpo.toString().toByteArray()) }
            }
            val status = con.responseCode
            val txt = (if (status < 400) con.inputStream else con.errorStream)?.bufferedReader()?.use { it.readText() }
            val json = txt?.let { runCatching { JSONObject(it) }.getOrNull() }
            return Resposta(status, json)
        } finally {
            con.disconnect()
        }
    }

    /** Troca o código por um token. Devolve a mensagem de sucesso ou lança erro com texto para o aluno. */
    suspend fun parear(ctx: Context, codigo: String): String = withContext(Dispatchers.IO) {
        val corpo = JSONObject().put("op", "parear").put("codigo", codigo).put("aparelho", nomeDoAparelho())
        val r = try {
            chamar(ctx, "POST", corpo, null)
        } catch (e: Exception) {
            throw IllegalStateException("Sem conexão com o site. Confira a internet e tente de novo.")
        }
        val token = r.json?.optString("token").orEmpty()
        if (r.status != 200 || token.isEmpty()) {
            throw IllegalStateException(r.json?.optString("error")?.takeIf { it.isNotBlank() } ?: "Não deu certo (${r.status}).")
        }
        val nome = r.json?.optString("nome").orEmpty()
        prefs(ctx).edit().putString("token", token).putString("nome", nome).remove("ultimo_aplicado").apply()
        if (nome.isNotBlank()) "Conectado à conta de $nome." else "Conectado à sua conta."
    }

    /** Esquece o token aqui e avisa o site (se der) para tirar o aparelho da lista. */
    suspend fun desconectar(ctx: Context) = withContext(Dispatchers.IO) {
        val token = prefs(ctx).getString("token", null)
        prefs(ctx).edit().remove("token").remove("nome").remove("ultimo_aplicado").apply()
        if (token != null) runCatching { chamar(ctx, "POST", JSONObject().put("op", "sair"), token) }
    }

    /**
     * Chamado quando um campo de texto abre (FlorisImeService.onStartInputView).
     * Só pergunta ao site se: está conectado, o campo é de um navegador e passaram 5 s desde a última vez.
     */
    fun aoAbrirCampo(ctx: Context, pacote: String?) {
        val app = ctx.applicationContext
        if (!TrocaAutomatica.ehNavegador(pacote)) return
        val token = prefs(app).getString("token", null) ?: return
        val agora = System.currentTimeMillis()
        if (agora - ultimaConsulta < INTERVALO_MS) return
        ultimaConsulta = agora
        escopo.launch {
            val r = runCatching { chamar(app, "GET", null, token) }.getOrNull() ?: return@launch
            if (r.status == 401) {
                // Desconectado pelo site: esquece o token (a tela "Conectar ao site" mostra isso).
                prefs(app).edit().remove("token").remove("ultimo_aplicado").putBoolean("removido_pelo_site", true).apply()
                return@launch
            }
            val j = r.json ?: return@launch
            if (r.status != 200) return@launch
            val lingua = if (j.isNull("lingua")) null else j.optString("lingua")
            val ate = if (j.isNull("ate")) null else j.optLong("ate")
            // Usa o relógio do SERVIDOR para a validade (o do celular pode estar errado).
            val agoraSrv = j.optLong("agora", System.currentTimeMillis())
            val p = prefs(app)
            val ultimoJa = Entrada.ultimoJapones(app)
            val d = TrocaAutomatica.decidir(lingua, ate, agoraSrv, p.getString("ultimo_aplicado", null), ultimoJa)
                ?: return@launch
            p.edit().putString("ultimo_aplicado", d.chave).apply()
            Handler(Looper.getMainLooper()).post { aplicar(app, d) }
        }
    }

    private fun aplicar(ctx: Context, d: TrocaAutomatica.Decisao) {
        // Também a língua da escrita à mão (quadro ✍), para ja/zh.
        val escrita = when (d.modo) { Modo.ZH, Modo.PY -> "ZH"; Modo.JA, Modo.KANA -> "JA"; else -> null }
        if (escrita != null) {
            ctx.getSharedPreferences("aguiarsensei", Context.MODE_PRIVATE).edit().putString("escrita_lingua", escrita).apply()
        }
        if (Entrada.modo.value == d.modo) return
        Entrada.trocar(ctx, d.modo)
        Toast.makeText(ctx, TrocaAutomatica.aviso(d.lingua, d.modo), Toast.LENGTH_SHORT).show()
    }

    fun removidoPeloSite(ctx: Context): Boolean = prefs(ctx).getBoolean("removido_pelo_site", false)
    fun limparAvisoRemovido(ctx: Context) = prefs(ctx).edit().remove("removido_pelo_site").apply()
}
