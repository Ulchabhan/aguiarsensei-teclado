package br.com.aguiarsensei.palavras

/*
 * Aguiar Sensei — onde o dedo tocou em cada letra da palavra atual (Aguiarsensei_teclado 0.1.16).
 * O corretor usa isso para saber qual tecla o aluno quis: em "cada" tocado na beirada do "d", perto
 * do "s", a troca por "casa" fica bem mais barata do que se o dedo estivesse no meio do "d".
 *
 * Privacidade: só a palavra que está sendo escrita, só na memória; apaga no espaço/pontuação e
 * nunca vai para log, disco ou rede.
 */
object Toques {
    private const val MAX = 48
    private val letras = CharArray(MAX)
    /** Ponto do toque na grade de [Teclas] (1 = largura/altura de uma tecla); NaN = sem toque. */
    private val gx = FloatArray(MAX)
    private val gy = FloatArray(MAX)
    private var n = 0

    /**
     * Letra [c] digitada com o dedo a ([dx], [dy]) do centro da tecla, em teclas (-0,5..0,5 dentro dela).
     * NaN quando não foi toque (popup de acento, teclado físico).
     */
    @Synchronized fun registrar(c: Char, dx: Float, dy: Float) {
        if (n == MAX) { System.arraycopy(letras, 1, letras, 0, MAX - 1); System.arraycopy(gx, 1, gx, 0, MAX - 1); System.arraycopy(gy, 1, gy, 0, MAX - 1); n-- }
        val l = c.lowercaseChar()
        val x = Teclas.x(l)
        letras[n] = l
        gx[n] = if (x.isNaN() || dx.isNaN()) Float.NaN else x + dx
        gy[n] = if (x.isNaN() || dy.isNaN()) Float.NaN else Teclas.y(l) + dy
        n++
    }

    /** ⌫: some o último toque. */
    @Synchronized fun apagarUltimo() { if (n > 0) n-- }

    @Synchronized fun limpar() { n = 0 }

    /**
     * Pontos (x0, y0, x1, y1…) das letras de [palavra], se os últimos toques são exatamente as letras
     * dela (sem acento, minúsculas); senão null (palavra veio de sugestão, deslize, colagem, cursor movido).
     */
    @Synchronized fun daPalavra(palavra: String): FloatArray? {
        val k = Dicionario.chave(palavra)
        if (k.isEmpty() || k.length > n) return null
        val ini = n - k.length
        for (i in k.indices) if (Dicionario.chave(letras[ini + i].toString())[0] != k[i]) return null
        var algum = false
        val r = FloatArray(k.length * 2)
        for (i in k.indices) { r[2 * i] = gx[ini + i]; r[2 * i + 1] = gy[ini + i]; if (!gx[ini + i].isNaN()) algum = true }
        return if (algum) r else null
    }
}
