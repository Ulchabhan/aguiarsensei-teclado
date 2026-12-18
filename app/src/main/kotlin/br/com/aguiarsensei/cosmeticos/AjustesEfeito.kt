package br.com.aguiarsensei.cosmeticos

import android.content.Context
import br.com.aguiarsensei.escrita.EstiloTraco
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/** Como o valor aparece para o aluno. OPCAO = escolha entre [Parametro.opcoes] (o valor é o índice). */
enum class Formato { PORCENTO, VEZES, NUMERO, OPCAO }

/**
 * Um ajuste de um efeito mágico, que o aluno muda em "Escrita à mão e aparência". [padrao] é
 * sempre o lado discreto: o efeito começa calmo e quem quiser mais, aumenta.
 */
data class Parametro(
    val id: String,
    val rotulo: String,
    val explicacao: String,
    val min: Float,
    val max: Float,
    val passo: Float,
    val padrao: Float,
    val formato: Formato = Formato.PORCENTO,
    val opcoes: List<String> = emptyList(),
) {
    fun ajustar(v: Float): Float {
        val c = v.coerceIn(min, max)
        return if (passo > 0f) (min + ((c - min) / passo).roundToInt() * passo).coerceIn(min, max) else c
    }

    /** O valor em palavras (nunca só a posição do controle). */
    fun texto(v: Float): String = when (formato) {
        Formato.PORCENTO -> "${(v * 100).roundToInt()}%"
        Formato.VEZES -> "×" + String.format(java.util.Locale.ROOT, "%.1f", v).replace('.', ',')
        Formato.NUMERO -> v.roundToInt().toString()
        Formato.OPCAO -> opcoes.getOrElse(v.roundToInt()) { "" }
    }
}

/**
 * Ajustes de cada efeito mágico (Teclado 0.0.47), guardados só no celular. Os efeitos leem
 * [valor] na hora de desenhar; a tela de Ajustes muda com [mudar] e vale na hora.
 */
object AjustesEfeito {
    private const val PREFS = "aguiarsensei_efeitos"

    val TANABATA = listOf(
        Parametro("brilho", "Brilho do rio de luz", "A luz azul em volta do traço", 0f, 0.3f, 0.01f, 0.05f),
        Parametro("nebulosa", "Nebulosa", "A nuvem violeta que flui dentro da luz", 0f, 1f, 0.05f, 0.3f),
        Parametro("noite", "Céu noturno em volta", "A mancha de noite que deixa a luz aparecer no fundo claro", 0f, 2f, 0.05f, 1f),
        Parametro("estrelas", "Estrelas", "As estrelas que cintilam no céu do traço", 0f, 1f, 0.01f, 0.12f),
        Parametro("poeira", "Poeira estelar", "Os grãos de luz que saem da ponta do dedo", 0f, 0.5f, 0.01f, 0.04f),
    )
    val KITSUNE = listOf(
        Parametro("chama", "Altura das chamas", "Quanto o fogo sobe acima do traço", 0f, 2f, 0.05f, 0.8f),
        Parametro("tremor", "Tremor do fogo", "Quanto as chamas balançam", 0f, 2f, 0.05f, 0.8f),
        Parametro("brilho", "Brilho do fogo", "A força da luz azul", 0f, 2f, 0.05f, 0.9f),
        Parametro("nevoa", "Névoa escura em volta", "A sombra que deixa o fogo aparecer no fundo claro", 0f, 2f, 0.05f, 0.9f),
        Parametro("faiscas", "Faíscas na ponta do dedo", "As fagulhas que saem enquanto você escreve", 0f, 2f, 0.05f, 0.25f),
        Parametro("bolinhas", "Bolinhas de fogo", "Quantas bolinhas de fogo flutuam quando o traço vira letra", 0f, 7f, 1f, 3f, Formato.NUMERO),
    )
    val SENBAZURU = listOf(
        Parametro("papel", "Largura do papel", "A tira de papel em relação à espessura do traço", 1f, 2.4f, 0.1f, 1.5f, Formato.VEZES),
        Parametro("dobra", "Tamanho de cada dobra", "Dobras curtas ou longas na sanfona de papel", 0.8f, 3f, 0.1f, 1.6f, Formato.VEZES),
        Parametro("sombra", "Sombra das dobras", "O claro e escuro entre uma dobra e outra", 0f, 2f, 0.05f, 1f),
        Parametro("luz", "Luz deslizando nas dobras", "O brilho que passa devagar pelo papel", 0f, 2f, 0.05f, 0.6f),
        Parametro("fibras", "Fibras do washi", "A textura do papel japonês", 0f, 0.6f, 0.02f, 0.2f),
        Parametro("cores", "Cores do papel", "Cada traço de uma cor, ou todos iguais", 0f, 2f, 1f, 0f, Formato.OPCAO, listOf("Várias cores", "Vermelho", "Índigo")),
        Parametro("tsurus", "Tsurus", "Quantos tsurus de papel voam quando o traço vira letra", 0f, 7f, 1f, 3f, Formato.NUMERO),
        Parametro("selo", "Selo 千", "O carimbo vermelho que aparece quando o traço vira letra", 0f, 1f, 1f, 0f, Formato.OPCAO, listOf("Sim", "Não")),
        Parametro("som", "Som de papel", "Papel ao escrever e dobras ao virar letra (só com o som das teclas ligado)", 0f, 1f, 1f, 0f, Formato.OPCAO, listOf("Ligado", "Desligado")),
    )

    val OROCHI = listOf(
        Parametro("escama", "Tamanho das escamas", "Escamas pequenas e juntas ou grandes", 0.7f, 1.6f, 0.05f, 1f, Formato.VEZES),
        Parametro("brasa", "Brilho das brasas", "A luz de brasa em volta do corpo da serpente", 0f, 1f, 0.05f, 0.5f),
        Parametro("respira", "Brasas respirando", "Quanto a brasa pulsa da cauda para a cabeça", 0f, 1f, 0.05f, 0.5f),
        Parametro("faiscas", "Faíscas na ponta do dedo", "As fagulhas que saem enquanto você escreve", 0f, 1f, 0.05f, 0.25f),
        Parametro("serpentes", "Serpentes de brasa", "Quantas serpentes saem quando o traço vira letra (até as 8 cabeças)", 0f, 8f, 1f, 2f, Formato.NUMERO),
        Parametro("selo", "Selo 八", "O carimbo de laca que aparece quando o traço vira letra", 0f, 1f, 1f, 0f, Formato.OPCAO, listOf("Sim", "Não")),
        Parametro("som", "Sons do Orochi", "Brasas ao escrever e o som próprio das teclas (só com o som das teclas ligado)", 0f, 1f, 1f, 0f, Formato.OPCAO, listOf("Ligado", "Desligado")),
        Parametro("tema", "Tema do teclado Orochi", "Teclas de laca com letras em ouro (noite) ou papel kinari (dia)", 0f, 1f, 1f, 0f, Formato.OPCAO, listOf("Sim", "Não")),
        Parametro("fundo", "Fundo vivo atrás das teclas", "Brilho de seda, escamas e brasas que passam devagar; o Enviar soa como gongo", 0f, 1f, 1f, 0f, Formato.OPCAO, listOf("Sim", "Não")),
        Parametro("fonte", "Letras das teclas", "Mincho (pincel japonês) ou a letra de sempre do celular", 0f, 1f, 1f, 0f, Formato.OPCAO, listOf("Mincho", "Do celular")),
    )

    val TAIJI = listOf(
        Parametro("niji", "Borda da tinta", "Quanto a borda do nanquim fica irregular, como tinta no papel de arroz", 0f, 1f, 0.05f, 0.5f),
        Parametro("agua", "Água em volta", "A franja clara de água que a tinta deixa em volta do traço", 0f, 1f, 0.05f, 0.35f),
        Parametro("fibras", "Fibras do papel", "Quanto a tinta segue as fibras do papel", 0f, 1f, 0.05f, 0.4f),
        Parametro("qi", "Fios de qi", "Os dois fios (claro e escuro) que giram devagar em volta do traço", 0f, 1f, 0.05f, 0.5f),
        Parametro("gotas", "Gotas de tinta", "Quantas gotas correm em espiral quando o traço vira letra", 0f, 24f, 1f, 10f, Formato.NUMERO),
        Parametro("taiji", "Tamanho do taiji", "O símbolo do yin e yang que gira quando o traço vira letra", 0.5f, 1.6f, 0.05f, 1f, Formato.VEZES),
    )

    val BUSSOLA = listOf(
        Parametro("relevo", "Relevo do bronze", "Quanto a faixa de bronze parece alta, com luz e sombra", 0f, 1f, 0.05f, 0.5f),
        Parametro("reflexo", "Reflexo que corre", "O brilho que passa devagar pelo sulco de metal", 0f, 1f, 0.05f, 0.5f),
        Parametro("patina", "Pátina verde", "O verde do bronze antigo nas bordas", 0f, 1f, 0.05f, 0.3f),
        Parametro("trigramas", "Trigramas ao lado", "Os oito trigramas que acendem ao lado do traço", 0f, 1f, 0.05f, 0.5f),
        Parametro("faiscas", "Faíscas ao virar letra", "Quantas faíscas de metal correm até o centro da letra", 0f, 24f, 1f, 8f, Formato.NUMERO),
        Parametro("luopan", "Tamanho do luopan", "A bússola que aparece quando o traço vira letra", 0.5f, 1.6f, 0.05f, 1f, Formato.VEZES),
    )

    val LANTERNAS = listOf(
        Parametro("brilho", "Luz de dentro", "Quanto o papel parece aceso por dentro, e o halo em volta no fundo escuro", 0f, 1f, 0.05f, 0.5f),
        Parametro("chama", "Chama que tremula", "A luz que oscila como vela, e a chama na ponta do dedo", 0f, 1f, 0.05f, 0.5f),
        Parametro("varetas", "Varetas de bambu", "As listras das varetas vistas através do papel", 0f, 1f, 0.05f, 0.5f),
        Parametro("lanternas", "Lanternas ao virar letra", "Quantas lanternas sobem quando o traço vira letra", 0f, 12f, 1f, 5f, Formato.NUMERO),
        Parametro("selo", "Tamanho do selo 福", "O carimbo que aparece ao lado da letra", 0.5f, 1.6f, 0.05f, 1f, Formato.VEZES),
        Parametro("som", "Som de vela e sino", "Vela ao escrever, sino quando as lanternas sobem e o carimbo (só com o som das teclas ligado)", 0f, 1f, 1f, 0f, Formato.OPCAO, listOf("Ligado", "Desligado")),
    )

    val DRAGAO = listOf(
        Parametro("correnteza", "Correnteza", "A força das linhas de água que correm dentro do traço", 0f, 1f, 0.05f, 0.5f),
        Parametro("espuma", "Espuma", "A espuma clara na borda da água", 0f, 1f, 0.05f, 0.5f),
        Parametro("brilhos", "Brilhos de metal", "Os pontinhos de ouro, prata ou bronze na água", 0f, 1f, 0.05f, 0.5f),
        Parametro("dragao", "Tamanho do dragão", "A carpa, o portão e o dragão que aparecem quando o traço vira letra", 0.6f, 1.3f, 0.1f, 1f, Formato.VEZES),
        Parametro("selo", "Selo 龍", "O carimbo vermelho que aparece quando o traço vira letra", 0f, 1f, 1f, 0f, Formato.OPCAO, listOf("Sim", "Não")),
        Parametro("som", "Sons do dragão", "Água ao escrever, o sino do portão e o som próprio das teclas (só com o som das teclas ligado)", 0f, 1f, 1f, 0f, Formato.OPCAO, listOf("Ligado", "Desligado")),
        Parametro("tema", "Tema do teclado Portão do Dragão", "Teclas com moldura de ouro: laca negra (noite) ou marfim (dia)", 0f, 1f, 1f, 0f, Formato.OPCAO, listOf("Sim", "Não")),
        Parametro("fundo", "Fundo vivo atrás das teclas", "Carpas que passam devagar na água e brasas de ouro", 0f, 1f, 1f, 0f, Formato.OPCAO, listOf("Sim", "Não")),
        Parametro("fonte", "Letras das teclas", "Letra do Portão (pincel) ou a letra de sempre do celular", 0f, 1f, 1f, 0f, Formato.OPCAO, listOf("Do Portão", "Do celular")),
    )

    val ALICE = listOf(
        Parametro("listras", "Listras da cauda", "Quanto as listras escuras aparecem; 0% deixa a cauda lisa", 0f, 1f, 0.05f, 0.5f),
        Parametro("pelo", "Pelo na borda", "0% deixa a borda lisa, mais limpa", 0f, 1f, 0.05f, 0.5f),
        Parametro("buril", "Linhas de gravura", "As linhas finas que dão volume, como nos livros antigos", 0f, 1f, 0.05f, 0.5f),
        Parametro("some", "Some e volta", "As listras que desaparecem e reaparecem ao longo do traço; 0% deixa parado", 0f, 1f, 0.05f, 0.5f),
        Parametro("gato", "Tamanho do gato", "O Gato de Cheshire que aparece quando o traço vira letra; 0 desliga o gato", 0f, 1.1f, 0.05f, 0.85f, Formato.VEZES),
        Parametro("fica", "Quanto o sorriso demora", "O tempo em que o sorriso fica sozinho no quadro", 0f, 1f, 0.05f, 0.5f),
    )

    fun parametros(e: EstiloTraco): List<Parametro> = when (e) {
        EstiloTraco.TANABATA -> TANABATA
        EstiloTraco.KITSUNE -> KITSUNE
        EstiloTraco.SENBAZURU -> SENBAZURU
        EstiloTraco.OROCHI -> OROCHI
        EstiloTraco.TAIJI -> TAIJI
        EstiloTraco.BUSSOLA -> BUSSOLA
        EstiloTraco.LANTERNAS -> LANTERNAS
        EstiloTraco.DRAGAO -> DRAGAO
        EstiloTraco.ALICE -> ALICE
        else -> emptyList()
    }

    private val _valores = MutableStateFlow<Map<String, Float>>(emptyMap())
    val valores: StateFlow<Map<String, Float>> = _valores
    @Volatile private var carregado = false

    private fun chave(e: EstiloTraco, id: String) = e.name + "." + id

    fun carregar(ctx: Context) {
        if (carregado) return
        if (!br.com.aguiarsensei.Armazenamento.liberado(ctx)) { val app = ctx.applicationContext; br.com.aguiarsensei.Armazenamento.quandoLiberado(app) { carregar(app) }; return }
        val p = br.com.aguiarsensei.Armazenamento.prefs(ctx, PREFS)
        _valores.value = p.all.mapNotNull { (k, v) -> (v as? Float)?.let { k to it } }.toMap()
        carregado = true
    }

    /** O valor em uso (o do aluno, ou o padrão), sempre dentro da faixa. */
    fun valor(e: EstiloTraco, id: String): Float = valor(e, id, _valores.value)

    fun valor(e: EstiloTraco, id: String, mapa: Map<String, Float>): Float {
        val p = parametros(e).firstOrNull { it.id == id } ?: return 0f
        return mapa[chave(e, id)]?.let { p.ajustar(it) } ?: p.padrao
    }

    /** Liga/desliga das opções Sim/Não (índice 0 = sim). */
    fun sim(e: EstiloTraco, id: String) = valor(e, id) < 0.5f

    fun mudar(ctx: Context, e: EstiloTraco, id: String, v: Float) {
        val p = parametros(e).firstOrNull { it.id == id } ?: return
        val novo = p.ajustar(v)
        _valores.value = _valores.value + (chave(e, id) to novo)
        br.com.aguiarsensei.Armazenamento.prefs(ctx, PREFS).edit().putFloat(chave(e, id), novo).apply()
    }

    fun personalizado(e: EstiloTraco): Boolean = parametros(e).any { _valores.value.containsKey(chave(e, it.id)) }

    fun restaurar(ctx: Context, e: EstiloTraco) {
        val ks = parametros(e).map { chave(e, it.id) }
        _valores.value = _valores.value - ks.toSet()
        val ed = br.com.aguiarsensei.Armazenamento.prefs(ctx, PREFS).edit()
        ks.forEach { ed.remove(it) }
        ed.apply()
    }
}
