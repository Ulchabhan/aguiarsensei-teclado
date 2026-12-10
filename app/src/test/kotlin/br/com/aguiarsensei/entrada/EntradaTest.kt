package br.com.aguiarsensei.entrada

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EntradaTest {
    companion object {
        init {
            KanaKanji.usar(File("src/main/assets/aguiarsensei/kana-kanji.txt").readLines().asSequence())
        }
    }

    /** Simula o aluno digitando tecla por tecla no modo japonês. */
    private fun digitar(teclas: String, inicio: String = ""): String {
        val sb = StringBuilder(inicio)
        for (c in teclas) {
            val t = Entrada.teclaJapones(sb, c.toString())
            if (t == null) sb.append(c) else {
                sb.setLength(sb.length - t.apagar)
                sb.append(t.escrever)
            }
        }
        return sb.toString()
    }

    @Test fun silabasBasicas() {
        assertEquals("わたし", digitar("watashi"))
        assertEquals("わたし", digitar("watasi"))
        assertEquals("ちゃ", digitar("cha"))
        assertEquals("じゃ", digitar("ja"))
        assertEquals("つ", digitar("tsu"))
        assertEquals("ふじ", digitar("fuji"))
        assertEquals("ありがとう", digitar("arigatou"))
    }

    @Test fun pequenoTsuEN() {
        assertEquals("きって", digitar("kitte"))
        assertEquals("こんばんは", digitar("konbanha"))
        assertEquals("こんにちは", digitar("konnichiha"))
        assertEquals("こんにゃく", digitar("konnyaku"))
        assertEquals("ほん。", digitar("hon."))
        assertEquals("ほん ", digitar("hon "))
        assertEquals("ほん、", digitar("hon,"))
        assertEquals("きんえん。", digitar("kin'en."))
        assertEquals("らーめん！", digitar("ra-men!"))
    }

    @Test fun pendenteFicaVisivel() {
        assertEquals("かk", digitar("kak"))
        assertEquals("n", digitar("n"))
    }

    @Test fun maiusculaDoAutoShiftViraKana() {
        assertEquals("わたし", digitar("Watashi"))
    }

    @Test fun palavraLatinaAntesNaoMistura() {
        assertEquals("hello あ", digitar("a", "hello "))
        assertNull(Entrada.teclaJapones("abc", "5"))
    }

    @Test fun katakana() {
        assertEquals("テレビ", Romaji.paraKatakana("てれび"))
    }

    @Test fun sugestoesKanji() {
        Entrada.usarModo(Modo.JA)
        val s = Entrada.sugerir("私はねこ")
        assertEquals("猫", s.first(), s.toString())
        assertTrue("ネコ" in s, s.toString())
        assertEquals("学校", Entrada.sugerir("がっこう").first())
        assertEquals("ねこ", Entrada.trechoParaTrocar("私はねこ", "猫"))
        assertEquals("学校", Entrada.sugerir("私はがっこ").first())
        assertEquals("テレビ", Entrada.sugerir("てれび").let { l -> l.first { it == "テレビ" } })
        assertEquals("てれび", Entrada.trechoParaTrocar("てれび", "テレビ"))
        assertEquals("日本", Entrada.sugerir("にほn").first())
        assertEquals("にほn", Entrada.trechoParaTrocar("にほn", "日本"))
        Entrada.usarModo(Modo.PT)
    }
}
