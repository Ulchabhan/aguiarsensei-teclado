package br.com.aguiarsensei.site

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import br.com.aguiarsensei.entrada.Entrada
import br.com.aguiarsensei.entrada.Modo
import dev.patrickgold.florisboard.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
 * parear (o código), consultar (sem corpo), sair, "cosmeticos" (sem corpo: quais artefatos
 * completos dão traço/teclado mágico, 0.0.44) e "ordem" (só UM kanji/hanzi cuja
 * ordem dos traços saiu errada 2 das últimas 3 vezes — vai para a página Revisar;
 * decidido pelo professor em 2026-12-10). O token fica nas preferências
 * privadas do app (fora do backup).
 */
object Site {
    private const val PREFS = "aguiarsensei_site"
    // Com "www": o domínio sem www redireciona (307), e no redirecionamento o Android
    // descarta o token e não repete o POST.
    private const val PADRAO = "https://www.aguiarsensei.com.br"
    /** Língua da resposta que o site pediu agora (pt/ja/zh/en), só na memória; null = nenhuma válida. */
    @Volatile var linguaResposta: String? = null
        private set
    /** Intervalo mínimo entre perguntas ao site (as de dentro dele esperam, não se perdem). */
    private const val INTERVALO_MS = 2_500L
    /** A 2ª pergunta, depois que o site teve tempo de gravar a língua da etapa nova. */
    private const val CONFIRMAR_MS = 2_500L

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var ultimaConsulta = 0L
    @Volatile private var consultas: Job? = null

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
        prefs(ctx).edit().remove("token").remove("nome").remove("ultimo_aplicado").remove(FILA).apply()
        br.com.aguiarsensei.cosmeticos.Desbloqueios.esquecer(ctx)
        if (token != null) runCatching { chamar(ctx, "POST", JSONObject().put("op", "sair"), token) }
    }

    /**
     * Chamado quando um campo de texto abre (FlorisImeService.onStartInputView). Se está conectado e o
     * campo é de um navegador, pergunta ao site a língua do exercício DUAS vezes: logo (ou assim que
     * passar o intervalo mínimo desde a última pergunta — antes a pergunta era descartada) e de novo
     * 2,5 s depois. A segunda pega a troca de etapa em que o site grava a língua nova no mesmo instante
     * em que devolve o foco ao campo (a 1ª pergunta chegava antes da gravação). Campo novo cancela as
     * perguntas pendentes do anterior. Repetir não troca à toa: só vale aviso NOVO (TrocaAutomatica).
     */
    fun aoAbrirCampo(ctx: Context, pacote: String?) {
        val app = ctx.applicationContext
        esvaziarFila(app) // o que ficou sem enviar por falta de rede
        tinhaTexto = false
        perguntar(app, pacote, minimoMs = 0L)
        atualizarCosmeticos(app, br.com.aguiarsensei.cosmeticos.Desbloqueios.INTERVALO_MS)
    }

    @Volatile private var buscandoCosmeticos = false

    /**
     * Pergunta ao site quais cosméticos o aluno já desbloqueou (artefatos completos + acabamento).
     * No máximo uma vez por [intervalo]; sem conexão fica o que já estava guardado.
     */
    fun atualizarCosmeticos(ctx: Context, intervalo: Long) {
        val app = ctx.applicationContext
        val token = prefs(app).getString("token", null) ?: return
        val d = br.com.aguiarsensei.cosmeticos.Desbloqueios
        if (buscandoCosmeticos || !d.deveConsultar(app, intervalo)) return
        buscandoCosmeticos = true
        escopo.launch {
            try {
                val r = runCatching { chamar(app, "POST", JSONObject().put("op", "cosmeticos"), token) }.getOrNull() ?: return@launch
                when (r.status) {
                    200 -> {
                        val txt = r.json?.toString() ?: return@launch
                        d.gravar(app, txt)
                        // Só eventos e contagens no log.
                        android.util.Log.i("AguiarSite", "cosmeticos: ${d.mapa.value.size} desbloqueados")
                    }
                    401 -> {
                        prefs(app).edit().remove("token").remove("ultimo_aplicado").remove(FILA).putBoolean("removido_pelo_site", true).apply()
                        d.esquecer(app)
                    }
                }
            } finally {
                buscandoCosmeticos = false
            }
        }
    }

    /**
     * Teclado 0.0.38: o site mantém o MESMO campo aberto de um exercício para o outro e só apaga a
     * resposta (setAnswer('')), então o teclado não recebe "campo novo". Chamado a cada mudança do
     * texto/cursor: quando o campo, que tinha texto, fica vazio, é exercício novo — pergunta a língua
     * (depois de ~1 s: o site grava a língua 600 ms após a troca) e confirma 2,5 s depois.
     */
    fun aoMudarTexto(ctx: Context, pacote: String?, vazio: Boolean) {
        if (TrocaAutomatica.campoEsvaziou(tinhaTexto, vazio)) android.util.Log.i("AguiarSite", "campo esvaziou: exercício novo, perguntando a língua")
        if (TrocaAutomatica.campoEsvaziou(tinhaTexto, vazio)) perguntar(ctx.applicationContext, pacote, minimoMs = PRIMEIRA_APOS_LIMPAR_MS)
        tinhaTexto = !vazio
    }

    @Volatile private var tinhaTexto = false
    private const val PRIMEIRA_APOS_LIMPAR_MS = 1_000L

    private fun perguntar(app: Context, pacote: String?, minimoMs: Long) {
        if (!TrocaAutomatica.ehNavegador(pacote)) return
        val token = prefs(app).getString("token", null) ?: return
        consultas?.cancel()
        consultas = escopo.launch {
            delay(maxOf(minimoMs, TrocaAutomatica.espera(System.currentTimeMillis(), ultimaConsulta, INTERVALO_MS)))
            if (!consultar(app, token)) return@launch
            delay(CONFIRMAR_MS)
            consultar(app, token)
        }
    }

    /** Uma pergunta ao site. Devolve false se o teclado foi desconectado (não adianta repetir). */
    private fun consultar(app: Context, token: String): Boolean {
        ultimaConsulta = System.currentTimeMillis()
        val r = runCatching { chamar(app, "GET", null, token) }.getOrNull() ?: return true
        if (r.status == 401) {
            // Desconectado pelo site: esquece o token (a tela "Conectar ao site" mostra isso).
            prefs(app).edit().remove("token").remove("ultimo_aplicado").remove(FILA).putBoolean("removido_pelo_site", true).apply()
            return false
        }
        val j = r.json ?: return true
        if (r.status != 200) return true
        // Tema do site (claro/escuro): vale mesmo sem troca de língua.
        if (!j.isNull("tema")) br.com.aguiarsensei.ajustes.TemaTeclado.doSite(app, j.optString("tema"))
        val lingua = if (j.isNull("lingua")) null else j.optString("lingua")
        val ate = if (j.isNull("ate")) null else j.optLong("ate")
        // Usa o relógio do SERVIDOR para a validade (o do celular pode estar errado).
        val agoraSrv = j.optLong("agora", System.currentTimeMillis())
        linguaResposta = if (lingua != null && ate != null && agoraSrv - ate <= TrocaAutomatica.VALIDADE_MS) lingua else null
        val p = prefs(app)
        val ultimoJa = Entrada.ultimoJapones(app)
        val d = TrocaAutomatica.decidir(lingua, ate, agoraSrv, p.getString("ultimo_aplicado", null), ultimoJa)
        // Só eventos e o código da língua (nada do que o aluno digita).
        android.util.Log.i("AguiarSite", "site disse: ${lingua ?: "nada"}; ${if (d == null) "sem troca" else "troca para " + d.modo}")
        if (d == null) return true
        p.edit().putString("ultimo_aplicado", d.chave).apply()
        Handler(Looper.getMainLooper()).post { aplicar(app, d) }
        return true
    }

    private fun aplicar(ctx: Context, d: TrocaAutomatica.Decisao) {
        // Também a língua da escrita à mão (quadro ✍), para ja/zh — o painel aberto muda na hora.
        val quadro = when (d.modo) {
            Modo.ZH, Modo.PY -> br.com.aguiarsensei.escrita.Lingua.ZH
            Modo.JA, Modo.KANA -> br.com.aguiarsensei.escrita.Lingua.JA
            else -> null
        }
        if (quadro != null) br.com.aguiarsensei.entrada.Jeito.mudarLinguaEscrita(ctx, quadro)
        val mudouModo = Entrada.modo.value != d.modo
        if (mudouModo) Entrada.trocar(ctx, d.modo)

        // Quadro ✍ ou teclado: o último jeito que o aluno usou nessa língua (português nunca é no quadro).
        val ime = runCatching { dev.patrickgold.florisboard.FlorisApplication.getHack().imeController }.getOrNull() ?: return
        val naEscrita = ime.snapshotState().flags.imeUiMode == dev.patrickgold.florisboard.ime.ImeUiMode.HANDWRITING
        val querEscrita = br.com.aguiarsensei.entrada.Jeito.abrirNaEscrita(ctx)
        if (naEscrita != querEscrita) {
            val alvo = if (querEscrita) dev.patrickgold.florisboard.ime.ImeUiMode.HANDWRITING else dev.patrickgold.florisboard.ime.ImeUiMode.TEXT
            ime.updateStateBlocking { state = state.copy(flags = state.flags.withImeUiMode(alvo)) }
        }
        if (mudouModo || naEscrita != querEscrita) {
            br.com.aguiarsensei.aviso.Aviso.mostrar(TrocaAutomatica.aviso(d.lingua, d.modo, querEscrita))
        }
    }

    // ── Ordem dos traços → página Revisar do site ────────────────────────────
    private const val FILA = "fila_ordem"
    private val travaFila = Any()
    @Volatile private var enviando = false

    private fun lerFila(ctx: Context): List<String> =
        prefs(ctx).getString(FILA, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    private fun gravarFila(ctx: Context, fila: List<String>) {
        prefs(ctx).edit().apply { if (fila.isEmpty()) remove(FILA) else putString(FILA, fila.joinToString("\n")) }.apply()
    }

    /**
     * Caractere que o HistoricoOrdem acabou de marcar para revisar. Só vai se o teclado
     * estiver conectado e for kanji/hanzi; vai SÓ o caractere e a língua. Devolve true se
     * entrou na fila (para o aviso dizer "foi para a página Revisar").
     */
    fun enviarOrdem(ctx: Context, lingua: String, caractere: String): Boolean {
        val app = ctx.applicationContext
        if (!conectado(app)) return false
        val item = FilaOrdem.item(lingua, caractere) ?: return false
        synchronized(travaFila) { gravarFila(app, FilaOrdem.adicionar(lerFila(app), item)) }
        esvaziarFila(app)
        return true
    }

    /** Manda o que estiver na fila. O que falhar por rede fica para a próxima vez. */
    private fun esvaziarFila(app: Context) {
        if (enviando) return
        val token = prefs(app).getString("token", null) ?: return
        if (lerFila(app).isEmpty()) return
        enviando = true
        escopo.launch {
            try {
                for (item in lerFila(app)) {
                    val (lg, c) = FilaOrdem.separar(item) ?: run { tirar(app, item); null } ?: continue
                    val corpo = JSONObject().put("op", "ordem").put("lingua", lg).put("caractere", c)
                    val r = runCatching { chamar(app, "POST", corpo, token) }.getOrNull() ?: break // sem rede
                    when {
                        r.status == 401 -> {
                            prefs(app).edit().remove("token").remove("ultimo_aplicado").remove(FILA)
                                .putBoolean("removido_pelo_site", true).apply()
                            break
                        }
                        r.status == 200 || r.status == 400 -> tirar(app, item) // 400 = nunca vai passar
                        else -> break // 429/500: tenta depois
                    }
                }
            } finally {
                enviando = false
            }
        }
    }

    private fun tirar(app: Context, item: String) =
        synchronized(travaFila) { gravarFila(app, lerFila(app).filter { it != item }) }

    fun removidoPeloSite(ctx: Context): Boolean = prefs(ctx).getBoolean("removido_pelo_site", false)
    fun limparAvisoRemovido(ctx: Context) = prefs(ctx).edit().remove("removido_pelo_site").apply()
}
