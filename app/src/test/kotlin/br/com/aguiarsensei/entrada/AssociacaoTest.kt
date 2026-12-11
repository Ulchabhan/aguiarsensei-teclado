package br.com.aguiarsensei.entrada

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test

class AssociacaoTest {
    private fun montar(curso: String = "学生习校们老师") = Associacao.montar(curso) { f ->
        f(900, listOf("学生", "学术"))
        f(800, listOf("学习"))
        f(700, listOf("学校", "学者"))
        f(600, listOf("学生们"))
        f(500, listOf("生活", "生日"))
        f(400, listOf("学", "abc", "学a"))
    }

    @Test fun sugereAsPalavrasQueComecamComOUltimo() {
        montar()
        val s = Associacao.sugerir("我想学")
        assertEquals(listOf("学生", "学习", "学校"), s.take(3)) // do curso primeiro
        assertTrue("学术" in s && "学者" in s)
        assertTrue("学" !in s && "学a" !in s)
    }

    @Test fun doisUltimosVemAntes() {
        montar()
        assertEquals("学生们", Associacao.sugerir("学生").first())
        assertTrue("生活" in Associacao.sugerir("学生"))
    }

    @Test fun semIdeogramaNoFimNaoSugere() {
        montar()
        assertTrue(Associacao.sugerir("学 ").isEmpty())
        assertTrue(Associacao.sugerir("").isEmpty())
    }

    @Test fun restoEscreveSoOQueFalta() {
        assertEquals("生", Associacao.resto("我学", "学生"))
        assertEquals("们", Associacao.resto("学生", "学生们"))
        assertEquals("活", Associacao.resto("学生", "生活"))
    }

    @Test fun rapido() {
        Associacao.montar("") { f -> for (i in 0 until 20000) f(i, listOf("学" + (0x4E00 + i % 3000).toChar())) }
        Associacao.sugerir("学")
        val t = System.nanoTime()
        repeat(100) { Associacao.sugerir("我们学") }
        val ms = (System.nanoTime() - t) / 1e6 / 100
        assertTrue(ms < 5, "$ms ms")
    }
}
