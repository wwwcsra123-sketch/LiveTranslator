package live.translate

import org.junit.Assert.*
import org.junit.Test

class LanguageTest {
    @Test
    fun prolonged() {
        val b = Boundary()
        assertTrue(b.close("と思います", 0, 7900, true))
        assertFalse(b.close("行くなら", 400, 7900, true))
        assertTrue(b.close("行くなら", 1300, 7900, false))
    }

    @Test
    fun noGuess() {
        val t = Term("太郎", "Taro", reading = "たろう", alias = "タロウ")
        assertTrue(t.matches("タロウ", ""))
        assertTrue(t.matches("たろう", ""))
        assertFalse(t.matches("太郎君", ""))
        assertFalse(t.matches("", ""))
    }

    @Test
    fun pause() {
        val b = Boundary()
        assertFalse(b.close("雨なので", 800, 3000, true))
        assertTrue(b.close("雨です", 400, 3000, true))
        assertFalse(b.close("雨です", 400, 3000, false))
        assertFalse(b.close("", 4000, 5000, true))
    }

    @Test
    fun term() {
        val t = Term("橋", "puente", context = "川")
        assertFalse(t.matches("橋本", "川"))
        assertFalse(t.matches("橋", ""))
        assertTrue(t.matches("橋", "川"))
    }

    @Test
    fun window() {
        val s = Stats()
        repeat(200) { s.add(it.toLong()) }
        assertEquals("194", s.p95())
    }
}
