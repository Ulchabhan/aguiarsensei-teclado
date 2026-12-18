package br.com.aguiarsensei.cosmeticos

import android.content.Context
import br.com.aguiarsensei.escrita.EstiloTraco
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Cosméticos desbloqueáveis (Teclado 0.0.44). Igual às molduras do site: só ALGUNS artefatos
 * dão um, e ele se libera quando o artefato fica COMPLETO no site. O acabamento do artefato
 * (bronze, prata, ouro) enriquece o efeito. A lista de quais artefatos dão cosmético fica
 * também no site (src/lib/artifacts/tecladoCosmeticos.ts) — as duas precisam bater.
 */
enum class Degrau(val rotulo: String, val explicacao: String) {
    TRACO("🖋 Traço", "Muda o traço da escrita à mão e o jeito de ele sumir"),
    FEITICO("🔮 Feitiço", "Traço, som próprio ao escrever e um selo quando vira letra"),
    TECLADO("👑 Teclado inteiro", "Tudo isso e mais o tema do teclado, sons das teclas e o Enter"),
}

enum class Acabamento(val rotulo: String) {
    BRONZE("bronze"), PRATA("prata ✧"), OURO("ouro ✦");

    companion object {
        fun de(n: Int) = entries[n.coerceIn(0, 2)]
    }
}

/**
 * Um cosmético. [id] = id do artefato no site. [artefato] = nome do artefato como o aluno o vê
 * no site (para "complete o artefato …"). [estilo] = estilo de traço que ele libera, quando já
 * está pronto no app (os outros aparecem como "a caminho").
 */
data class Cosmetico(
    val id: String,
    val lingua: String,
    val nome: String,
    val artefato: String,
    val degrau: Degrau,
    val estilo: EstiloTraco? = null,
) {
    val pronto get() = estilo != null
}

object Cosmeticos {
    val CATALOGO = listOf(
        Cosmetico("ja-kitsune-men", "ja", "Kitsune-bi 狐火", "Kitsune-men, a máscara de raposa", Degrau.TRACO, EstiloTraco.KITSUNE),
        Cosmetico("ja-tanabata", "ja", "Tanabata 天の川", "Tanabata, o festival das estrelas", Degrau.TRACO, EstiloTraco.TANABATA),
        Cosmetico("ja-senbazuru", "ja", "Senbazuru 千羽鶴", "Senbazuru, os mil tsurus", Degrau.FEITICO, EstiloTraco.SENBAZURU),
        Cosmetico("ja-orochi", "ja", "Orochi 八岐大蛇", "Yamata no Orochi, a serpente de oito cabeças", Degrau.TECLADO, EstiloTraco.OROCHI),
        Cosmetico("zh-taiji", "zh", "Taiji 太极", "O símbolo do yin e yang", Degrau.TRACO, EstiloTraco.TAIJI),
        Cosmetico("zh-compass", "zh", "Bússola 司南", "A bússola chinesa", Degrau.TRACO, EstiloTraco.BUSSOLA),
        Cosmetico("zh-lanterns", "zh", "Lanternas 灯笼", "As lanternas do Festival das Lanternas", Degrau.FEITICO, EstiloTraco.LANTERNAS),
        Cosmetico("zh-dragon-gate", "zh", "Portão do Dragão 龙门", "A carpa que salta o Portão do Dragão", Degrau.TECLADO, EstiloTraco.DRAGAO),
        Cosmetico("en-alice", "en", "Alice", "Alice no País das Maravilhas", Degrau.TRACO),
        Cosmetico("en-sherlock", "en", "Sherlock", "Sherlock Holmes, o detetive", Degrau.TRACO),
        Cosmetico("en-stonehenge", "en", "Stonehenge", "Stonehenge, o círculo de pedras", Degrau.FEITICO),
        Cosmetico("en-excalibur", "en", "Excalibur", "Excalibur, a espada do Rei Arthur", Degrau.TECLADO),
    )

    private val porId = CATALOGO.associateBy { it.id }
    fun porId(id: String?) = id?.let { porId[it] }
    fun doEstilo(e: EstiloTraco) = CATALOGO.firstOrNull { it.estilo == e }
}

/**
 * O que o aluno já desbloqueou (id do artefato → acabamento 0..2), vindo do site e guardado no
 * celular (vale sem internet). Só ids do catálogo entram. O site é consultado ao abrir um campo
 * (no máximo a cada [INTERVALO_MS]) e ao abrir a escolha de estilo ([INTERVALO_CURTO_MS]).
 */
object Desbloqueios {
    private const val PREFS = "aguiarsensei_cosmeticos"
    private const val CHAVE = "desbloqueados"
    private const val CHAVE_QUANDO = "consultado_em"
    const val INTERVALO_MS = 6 * 60 * 60 * 1000L
    const val INTERVALO_CURTO_MS = 60 * 1000L

    private val _mapa = MutableStateFlow<Map<String, Int>>(emptyMap())
    val mapa: StateFlow<Map<String, Int>> = _mapa
    @Volatile private var lido = false

    private fun prefs(ctx: Context) = br.com.aguiarsensei.Armazenamento.prefs(ctx, PREFS)

    fun carregar(ctx: Context) {
        if (lido) return
        if (!br.com.aguiarsensei.Armazenamento.liberado(ctx)) { val app = ctx.applicationContext; br.com.aguiarsensei.Armazenamento.quandoLiberado(app) { carregar(app) }; return }
        _mapa.value = ler(prefs(ctx).getString(CHAVE, null))
        lido = true
    }

    /** Resposta do site → mapa limpo (regra pura, CosmeticosTest). */
    fun ler(json: String?): Map<String, Int> {
        if (json.isNullOrBlank()) return emptyMap()
        val o = runCatching { Json.parseToJsonElement(json) as? JsonObject }.getOrNull() ?: return emptyMap()
        val obj = o["artefatos"] as? JsonObject ?: o
        val saida = HashMap<String, Int>()
        for ((k, v) in obj) {
            if (Cosmeticos.porId(k) == null) continue
            val n = runCatching { v.jsonPrimitive.intOrNull }.getOrNull() ?: continue
            if (n in 0..2) saida[k] = n
        }
        return saida
    }

    fun gravar(ctx: Context, json: String) {
        val m = ler(json)
        _mapa.value = m
        prefs(ctx).edit().putString(CHAVE, m.entries.joinToString(",", "{", "}") { "\"${it.key}\":${it.value}" })
            .putLong(CHAVE_QUANDO, System.currentTimeMillis()).apply()
    }

    fun esquecer(ctx: Context) {
        _mapa.value = emptyMap()
        prefs(ctx).edit().clear().apply()
    }

    fun deveConsultar(ctx: Context, intervalo: Long, agora: Long = System.currentTimeMillis()): Boolean =
        agora - prefs(ctx).getLong(CHAVE_QUANDO, 0L) >= intervalo

    fun acabamento(id: String): Int? = _mapa.value[id]

    /** Estilos comuns sempre valem; os de cosmético só desbloqueados. */
    fun liberado(e: EstiloTraco, mapa: Map<String, Int> = _mapa.value): Boolean =
        e.cosmetico == null || mapa.containsKey(e.cosmetico)

    /** O estilo que vale de fato (um cosmético que deixou de valer volta para o Simples). */
    fun emUso(e: EstiloTraco, mapa: Map<String, Int> = _mapa.value): EstiloTraco =
        if (liberado(e, mapa)) e else EstiloTraco.SIMPLES
}
