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
 * Senha, e-mail e endereço web ficam de fora antes desta regra (SEM_SUGESTAO/SEM_CORRECAO).
 */
object RegraCampo {
    val NAVEGADORES = listOf("chrome", "webapk", "browser", "firefox", "mozilla", "brave", "emmx", "opera", "duckduckgo", "vivaldi")

    fun ehNavegador(pacote: String?): Boolean = NAVEGADORES.any { pacote.orEmpty().contains(it) }

    /** [linguaSite] = língua da resposta que o site pediu agora (pt/ja/zh/en), ou null. */
    fun sugere(navegador: Boolean, semSugestoes: Boolean, linguaSite: String? = null): Boolean =
        !(navegador && semSugestoes && linguaSite == "en")

    /** null = pode corrigir sozinho; senão, o motivo (vai só para o log de diagnóstico). */
    fun motivoSemCorrecao(navegador: Boolean, semSugestoes: Boolean, aceitaCorrecao: Boolean): String? = when {
        navegador && !aceitaCorrecao -> "navegador_sem_autocorrect"
        navegador && semSugestoes -> "campo_sem_sugestoes"
        semSugestoes && !aceitaCorrecao -> "app_sem_sugestoes_so_barra"
        else -> null
    }
}
