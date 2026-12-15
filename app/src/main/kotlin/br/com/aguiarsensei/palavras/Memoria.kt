package br.com.aguiarsensei.palavras

import android.content.Context
import java.io.File

/**
 * Palavras que o aluno mais usa (Teclado 0.1.3), SÓ NO CELULAR.
 *
 * Guarda palavras soltas e pares "palavra anterior → palavra" com uma contagem, nunca frases
 * nem a ordem do texto. Serve para:
 *  - subir nas sugestões as palavras que ele usa ("grana", o nome do neto, "Aguiar");
 *  - prever a próxima palavra pelo jeito dele ("bom" → "dia" se ele sempre escreve "bom dia");
 *  - não "corrigir" palavra que ele já usou várias vezes (gíria, nome próprio);
 *  - pesar no deslizar para digitar.
 * Não aprende em senha, e-mail, endereço web, número, modo anônimo nem em campo que pediu
 * "sem sugestões" (a regra de quando aprender fica no [ImeController]/[SugestoesPalavras]).
 * Nada vai para a internet nem para o backup do Android (arquivo em noBackupFilesDir).
 * Ajustes › "Aprender minhas palavras" desliga; "Apagar o que o teclado aprendeu" zera.
 *
 * A contagem e a conta das notas são puras (MemoriaTest); só [preparar]/[gravar] tocam em arquivo.
 */
object Memoria {
    /** Limite de palavras e de pares; passou, todas as contagens caem pela metade (o antigo esquece). */
    const val MAX_PALAVRAS = 3000
    const val MAX_PARES = 5000
    /** Palavra fora do dicionário só aparece/vale depois de usada este tanto (protege de erro de digitação). */
    const val MIN_FORA_DO_DICIONARIO = 2

    private const val ARQUIVO = "aguiar_memoria.txt"
    /** Grava fora da linha da tela, uma gravação de cada vez. */
    private val gravador = java.util.concurrent.Executors.newSingleThreadExecutor()

    /** chave sem acento e minúscula → (palavra como o aluno escreve, contagem). */
    private val palavras = HashMap<String, Pair<String, Int>>()
    /** "anterior\tpalavra" (minúsculas) → contagem. */
    private val pares = HashMap<String, Int>()
    @Volatile private var arquivo: File? = null
    private var mudancas = 0
    @Volatile var versao = 0
        private set

    @Synchronized
    fun preparar(context: Context) {
        if (arquivo != null) return
        if (!br.com.aguiarsensei.Armazenamento.liberado(context)) { val app = context.applicationContext; br.com.aguiarsensei.Armazenamento.quandoLiberado(app) { preparar(app) }; return }
        val f = File(context.applicationContext.noBackupFilesDir, ARQUIVO)
        arquivo = f
        runCatching { if (f.exists()) carregar(f.readLines()) }
    }

    /** Lê as linhas do arquivo ("p<TAB>palavra<TAB>n" e "2<TAB>anterior<TAB>palavra<TAB>n"). Também nos testes. */
    @Synchronized
    fun carregar(linhas: List<String>) {
        palavras.clear(); pares.clear()
        for (l in linhas) {
            val c = l.split('\t')
            when {
                c.size == 3 && c[0] == "p" -> c[2].toIntOrNull()?.let { palavras[Dicionario.chave(c[1])] = c[1] to it }
                c.size == 4 && c[0] == "2" -> c[3].toIntOrNull()?.let { pares["${c[1]}\t${c[2]}"] = it }
            }
        }
        versao++
    }

    @Synchronized
    fun linhas(): List<String> =
        palavras.values.map { (w, n) -> "p\t$w\t$n" } + pares.map { (k, n) -> "2\t$k\t$n" }

    /** Só letras (com acento, apóstrofo ou hífen no meio), de 2 a 30 caracteres. */
    fun serve(w: String): Boolean =
        w.length in 2..30 && w.first().isLetter() && w.last().isLetter() &&
            w.all { it.isLetter() || it == '\'' || it == '’' || it == '-' }

    /**
     * Conta a palavra [w] (e o par com [anterior], se houver). [peso] 2 quando o aluno escolheu
     * de propósito (tocou na sugestão ou manteve "“palavra”").
     */
    @Synchronized
    fun aprender(w: String, anterior: String?, peso: Int = 1) {
        if (!serve(w)) return
        val k = Dicionario.chave(w)
        val atual = palavras[k]
        // Guarda a forma com maiúscula só se o aluno sempre escreve assim (nome próprio); senão, minúscula.
        val forma = when {
            atual == null -> if (w.first().isUpperCase() && anterior != null && anterior != Pares.INICIO) w else w.lowercase()
            atual.first != w && atual.first != w.lowercase() -> w.lowercase()
            else -> atual.first
        }
        palavras[k] = forma to ((atual?.second ?: 0) + peso)
        if (anterior != null && anterior != Pares.INICIO && serve(anterior)) {
            val kp = "${anterior.lowercase()}\t${w.lowercase()}"
            pares[kp] = (pares[kp] ?: 0) + peso
        }
        if (palavras.size > MAX_PALAVRAS) esquecerMetade(palavras)
        if (pares.size > MAX_PARES) esquecerMetadePares()
        mudancas++
        if (mudancas >= 10 && arquivo != null) gravador.execute { gravarSePreciso() }
        versao++
    }

    private fun esquecerMetade(m: HashMap<String, Pair<String, Int>>) {
        val it = m.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            val n = e.value.second / 2
            if (n == 0) it.remove() else e.setValue(e.value.first to n)
        }
    }

    private fun esquecerMetadePares() {
        val it = pares.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            val n = e.value / 2
            if (n == 0) it.remove() else e.setValue(n)
        }
    }

    /** Quantas vezes o aluno usou a palavra (pela chave sem acento). */
    @Synchronized
    fun vezes(w: String): Int = palavras[Dicionario.chave(w)]?.second ?: 0

    /** O aluno já escreveu exatamente esta forma (acento incluído) várias vezes: não é erro dele. */
    @Synchronized
    fun usouAssim(w: String): Boolean {
        val e = palavras[Dicionario.chave(w)] ?: return false
        return e.second >= MIN_FORA_DO_DICIONARIO && e.first.equals(w, ignoreCase = true)
    }

    @Synchronized
    fun vezesPar(anterior: String?, w: String): Int =
        if (anterior == null) 0 else pares["${anterior.lowercase()}\t${w.lowercase()}"] ?: 0

    /** Palavras do aluno que começam com a chave [k] (sem acento), com a contagem. */
    @Synchronized
    fun comPrefixo(k: String, max: Int): List<Pair<String, Int>> =
        palavras.entries.asSequence().filter { it.key.startsWith(k) }.map { it.value }
            .sortedByDescending { it.second }.take(max).toList()

    /** As palavras que o aluno costuma escrever depois de [anterior], mais usadas primeiro. */
    @Synchronized
    fun seguintes(anterior: String, max: Int): List<String> {
        val pre = anterior.lowercase() + "\t"
        return pares.entries.asSequence().filter { it.key.startsWith(pre) && it.value >= MIN_FORA_DO_DICIONARIO }
            .sortedByDescending { it.value }.take(max)
            .map { e -> e.key.substring(pre.length).let { w -> palavras[Dicionario.chave(w)]?.first ?: w } }.toList()
    }

    /** Palavras para o deslizar (as usadas pelo menos [MIN_FORA_DO_DICIONARIO] vezes). */
    @Synchronized
    fun paraDeslizar(): List<Pair<String, Int>> =
        palavras.values.filter { it.second >= MIN_FORA_DO_DICIONARIO }

    /** Grava de vez em quando (a cada 10 palavras) ou quando pedido. Chamar fora da linha da tela. */
    fun gravarSePreciso(forcar: Boolean = false) {
        val f = arquivo ?: return
        val conteudo = synchronized(this) {
            if (mudancas == 0 || (!forcar && mudancas < 10)) return
            mudancas = 0
            linhas()
        }
        runCatching {
            val tmp = File(f.parentFile, "$ARQUIVO.tmp")
            tmp.writeText(conteudo.joinToString("\n"))
            tmp.renameTo(f)
        }
    }

    /** Apaga tudo o que foi aprendido (memória e arquivo). */
    fun apagar() {
        synchronized(this) { palavras.clear(); pares.clear(); mudancas = 0; versao++ }
        runCatching { arquivo?.delete() }
    }

    @Synchronized
    fun total(): Int = palavras.size
}
