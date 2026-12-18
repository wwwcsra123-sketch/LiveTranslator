package live.translate

// Only match complete ASR tokens; never fuzzy-replace inside a word.
data class Term(
    val ja: String,
    val es: String,
    val reading: String = "",
    val alias: String = "",
    val context: String = "",
) {
    fun matches(token: String, recent: String) =
        token.isNotBlank() &&
            token in listOf(ja, alias, reading) &&
            (context.isBlank() || recent.contains(context))
}

class Boundary {
    private val hanging = Regex("(けど|ので|から|なら|たり|ながら|って|て|は|を|に|と|が|も|えー|あの)$")
    private val end = Regex("(ます|でした|です|ません|だよ|だね|だろう|ない|かった|ました|ですね|ですか|よね|でしょう)$")

    fun close(text: String, pause: Long, duration: Long, stable: Boolean): Boolean {
        if (text.isBlank()) return false
        val wait =
            when {
                hanging.containsMatchIn(text) -> 1250
                end.containsMatchIn(text) && stable -> 360
                else -> 780
            }
        return pause >= wait || duration >= 7500 && stable && end.containsMatchIn(text)
    }
}

class Stats {
    private val samples = LongArray(100)
    private var n = 0

    fun add(t: Long) {
        samples[n++ % 100] = t
    }

    fun p95(): String =
        if (n == 0) "—"
        else samples.take(minOf(n, 100)).sorted()[(minOf(n, 100) * 95 - 1) / 100].toString()
}
