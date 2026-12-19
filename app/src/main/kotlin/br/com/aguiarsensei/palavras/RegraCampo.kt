package br.com.aguiarsensei.palavras

/**
 * Onde mostrar sugestões e onde corrigir sozinho (Teclado 0.0.43; barra no site desde 0.1.2).
 * Regra pura (RegraCampoTest).
 *
 * Muitos apps (ex.: Instagram) marcam os campos com "sem sugestões" (TYPE_TEXT_FLAG_NO_SUGGESTIONS)
 * sem necessidade; o Gboard também ignora nesses casos. Então:
 * - app comum: a barra de sugestões aparece mesmo assim (com a correção como 1ª opção); a correção
 *   AUTOMÁTICA no espaço só se o campo não pediu "sem sugestões" ou aceita autocorreção
 *   (protege nome de usuário, código etc.);
 * - navegador (as respostas do site Aguiar Sensei): a barra aparece (o aluno escolhe a palavra),
 *   mas o teclado NUNCA troca a palavra sozinho — o que o aluno escreveu é o que vai.
 *   Exceção: resposta em INGLÊS (o site avisa a língua) fica sem barra, para a ortografia
 *   continuar sendo do aluno. Português é a língua dele (o curso não cobra a ortografia), e em
 *   japonês/chinês a barra é a própria conversão kana→kanji / pinyin→hanzi.
 * Senha e e-mail ficam de fora antes desta regra (SEM_SUGESTAO/SEM_CORRECAO).
 * 0.1.14:
 * - a exceção do inglês vale só no campo de resposta do site (o único com a tecla "enviar",
 *   enterKeyHint="send"); antes, depois de um exercício de inglês, calava a barra em QUALQUER
 *   site por até 2 h (a pesquisa do Google também pede "sem sugestões");
 * - a barra de endereço do navegador é onde se pesquisa no Google: mostra sugestões (sem nunca
 *   corrigir sozinha), menos enquanto o que se digita parece um endereço ([pareceEndereco]).
 */
object RegraCampo {
    val NAVEGADORES = listOf("chrome", "webapk", "browser", "firefox", "mozilla", "brave", "emmx", "opera", "duckduckgo", "vivaldi")

    fun ehNavegador(pacote: String?): Boolean = NAVEGADORES.any { pacote.orEmpty().contains(it) }

    /**
     * [linguaSite] = língua da resposta que o site pediu agora (pt/ja/zh/en), ou null.
     * [teclaEnviar] = o campo pede a tecla "enviar", como a resposta do site.
     */
    fun sugere(navegador: Boolean, semSugestoes: Boolean, linguaSite: String? = null, teclaEnviar: Boolean = true): Boolean =
        !(navegador && semSugestoes && teclaEnviar && linguaSite == "en")

    /** O pedaço que está sendo digitado parece endereço ("www", "g1.globo", "https://")? */
    fun pareceEndereco(antes: CharSequence): Boolean {
        val pedaco = antes.takeLastWhile { !it.isWhitespace() }
        return pedaco.any { it == '.' || it == '/' || it == ':' || it == '@' } || pedaco.startsWith("www", ignoreCase = true)
    }

    /** null = pode corrigir sozinho; senão, o motivo (vai só para o log de diagnóstico). */
    fun motivoSemCorrecao(navegador: Boolean, semSugestoes: Boolean, aceitaCorrecao: Boolean): String? = when {
        navegador && !aceitaCorrecao -> "navegador_sem_autocorrect"
        navegador && semSugestoes -> "campo_sem_sugestoes"
        semSugestoes && !aceitaCorrecao -> "app_sem_sugestoes_so_barra"
        else -> null
    }
}
