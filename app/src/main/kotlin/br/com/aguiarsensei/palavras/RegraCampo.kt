package br.com.aguiarsensei.palavras

/**
 * Onde mostrar sugestões e onde corrigir sozinho (Teclado 0.0.43). Regra pura (RegraCampoTest).
 *
 * Muitos apps (ex.: Instagram) marcam os campos com "sem sugestões" (TYPE_TEXT_FLAG_NO_SUGGESTIONS)
 * sem necessidade; o Gboard também ignora nesses casos. Então:
 * - app comum: a barra de sugestões aparece mesmo assim (com a correção como 1ª opção); a correção
 *   AUTOMÁTICA no espaço só se o campo não pediu "sem sugestões" ou aceita autocorreção
 *   (protege nome de usuário, código etc.);
 * - navegador (as respostas do site Aguiar Sensei): obedece — o site pede sem corretor de propósito,
 *   o erro do aluno tem de aparecer.
 * Senha, e-mail e endereço web ficam de fora antes desta regra (SEM_SUGESTAO/SEM_CORRECAO).
 */
object RegraCampo {
    val NAVEGADORES = listOf("chrome", "webapk", "browser", "firefox", "mozilla", "brave", "emmx", "opera", "duckduckgo", "vivaldi")

    fun ehNavegador(pacote: String?): Boolean = NAVEGADORES.any { pacote.orEmpty().contains(it) }

    fun sugere(navegador: Boolean, semSugestoes: Boolean): Boolean = !(navegador && semSugestoes)

    /** null = pode corrigir sozinho; senão, o motivo (vai só para o log de diagnóstico). */
    fun motivoSemCorrecao(navegador: Boolean, semSugestoes: Boolean, aceitaCorrecao: Boolean): String? = when {
        navegador && !aceitaCorrecao -> "navegador_sem_autocorrect"
        navegador && semSugestoes -> "campo_sem_sugestoes"
        semSugestoes && !aceitaCorrecao -> "app_sem_sugestoes_so_barra"
        else -> null
    }
}
