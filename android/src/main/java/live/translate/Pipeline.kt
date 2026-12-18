package live.translate

import android.media.*
import android.media.projection.MediaProjection
import android.os.*
import com.google.android.gms.tasks.Tasks
import com.k2fsa.sherpa.onnx.*
import java.util.concurrent.*
import kotlin.concurrent.thread

fun now() = SystemClock.elapsedRealtime()

private class Block {
    val pcm = ShortArray(320)
    var at = 0L
    var size = 0
}

private data class Line(
    val id: Long,
    val rev: Int,
    val words: String,
    val done: Boolean,
    val onset: Long,
    val end: Long,
    val uncertain: Boolean,
)

class Pipeline(val service: Capture, val projection: MediaProjection, val uid: Int) {
    private val free = ArrayBlockingQueue<Block>(400).apply { repeat(400) { add(Block()) } }
    private val pending = ArrayBlockingQueue<Block>(400)
    private val lines = ArrayBlockingQueue<Line>(16)
    @Volatile var running = true
    @Volatile var lost = 0L
    @Volatile var signal = now()
    @Volatile var pressure = false
    @Volatile var latency = ""
    @Volatile var inference = 0L
    @Volatile private var latest: Line? = null
    private val workers = mutableListOf<Thread>()
    private val monitor =
        object : Runnable {
            override fun run() {
                if (!running) return
                val info = android.app.ActivityManager.MemoryInfo()
                service
                    .getSystemService(android.app.ActivityManager::class.java)
                    .getMemoryInfo(info)
                val power = service.getSystemService(PowerManager::class.java)
                pressure =
                    info.lowMemory || power.currentThermalStatus >= 3 || power.isPowerSaveMode
                service.mainExecutor.execute {
                    if (running && (lost > 0 || pending.size > 75 || lines.size > 2))
                        service.warn(metrics())
                }
                Handler(Looper.getMainLooper()).postDelayed(this, 3000)
            }
        }

    fun start() {
        monitor.run()
        fun worker(name: String, body: () -> Unit) {
            workers +=
                thread(name = name) {
                    try {
                        body()
                    } catch (e: Exception) {
                        if (running)
                            service.error(this, "$name: ${e.message ?: e.javaClass.simpleName}")
                    }
                }
        }
        worker("Audio") { capture() }
        worker("ReazonSpeech") { recognize() }
        worker("Traducción") { translate() }
    }

    fun stop() {
        running = false
        workers.forEach { it.interrupt() }
    }

    fun metrics(): String {
        val lag = pending.size * 20
        val state =
            when {
                lost > 0 -> "Pérdida: $lost ms"
                lag > 1000 || lines.size > 2 -> "Retraso elevado"
                now() - signal > 4000 ->
                    "Sin señal: silencio, sin reproducción o captura restringida"
                else -> "Escuchando"
            }
        return "$state · cola $lag ms / ${lines.size} textos · ASR $inference ms/s\n$latency"
    }

    private fun capture() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val config =
            AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
        if (uid >= 0) config.addMatchingUid(uid)
        val record =
            AudioRecord.Builder()
                .setAudioPlaybackCaptureConfig(config.build())
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(16000)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(16000, AudioRecord.getMinBufferSize(16000, 16, 2) * 4))
                .build()
        try {
            record.startRecording()
            check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                "No se inició la captura"
            }
            val excess = Block()
            while (running) {
                val b = free.poll() ?: excess
                b.size = record.read(b.pcm, 0, 320, AudioRecord.READ_BLOCKING)
                b.at = now()
                check(b.size > 0) { "Lectura ${b.size}. Revisa permisos y vuelve a iniciar." }
                if (b === excess) {
                    lost += b.size / 16
                    continue
                }
                pending.add(b)
            }
        } finally {
            try {
                record.stop()
            } finally {
                record.release()
            }
        }
    }

    private fun recognize() {
        val vad =
            Vad(
                null,
                VadModelConfig(
                    sileroVadModelConfig =
                        SileroVadModelConfig(Models.vadPath, 0.42f, 0.13f, 0.1f, 512, 19f)
                ),
            )
        val rule = Boundary()
        val window = FloatArray(16 * 16000)
        val frame = FloatArray(320)
        val ring = FloatArray(6400)
        var lastStable = false
        var head = 0
        var length = 0
        var onset = 0L
        var end = 0L
        var next = 0L
        var last = ""
        var shown = ""
        var id = 0L
        var rev = 0
        var cost = 0L
        var frames = 0
        fun send(text: String, done: Boolean, uncertain: Boolean) {
            val l = Line(id, ++rev, text, done, onset, end, uncertain)
            latest = l
            lines.removeIf { !it.done }
            if (done) lines.put(l) else lines.offer(l)
        }
        try {
            while (running) {
                val b = pending.take()
                val t = b.at
                for (i in frame.indices) {
                    val v = if (i < b.size) b.pcm[i] / 32768f else 0f
                    frame[i] = v
                    if (kotlin.math.abs(v) > 0.0001f) signal = t
                }
                free.add(b)
                vad.acceptWaveform(frame)
                while (!vad.empty()) vad.pop()
                val speech = vad.isSpeechDetected()
                if (speech) {
                    if (onset == 0L) {
                        onset = t - 120
                        next = t + 400
                        ring.copyInto(window, 0, head)
                        ring.copyInto(window, ring.size - head, 0, head)
                        length = ring.size
                    }
                    end = t
                }
                frame.copyInto(ring, head)
                head = (head + 320) % ring.size
                if (onset == 0L) continue
                frame.copyInto(window, length)
                length += 320
                val pause = t - end
                val duration = t - onset
                val hard = length >= window.size - 320
                val slow = pressure || pending.size > 30 || lines.size > 1 || inference > 820
                val close =
                    pause >= 1280 ||
                        hard ||
                        pause >= 350 && rule.close(last, pause, duration, lastStable)
                if (!close && (t < next || slow && pause < 500 && duration < 8500)) continue
                val start = now()
                val r = Models.asr
                val result =
                    synchronized(r) {
                        val stream = r.createStream()
                        try {
                            stream.acceptWaveform(window.copyOf(length), 16000)
                            r.decode(stream)
                            r.getResult(stream)
                        } finally {
                            stream.release()
                        }
                    }
                val text = result.text.trim()
                val elapsed = now() - start
                cost += elapsed
                frames = (length - ring.size) / 16
                inference = cost * 1000 / maxOf(1, frames)
                val stable = last == text && text.isNotEmpty()
                lastStable = stable
                val final = hard || pause >= 1280 || rule.close(text, pause, duration, stable)
                if (final) {
                    if (text.isNotBlank() || shown.isNotBlank())
                        send(text, true, hard || pause < 200)
                    shown = ""
                    last = ""
                    id++
                    rev = 0
                    onset = 0
                    end = 0
                    cost = 0
                    ring.fill(0f)
                } else {
                    val common = last.commonPrefixWith(text)
                    if (
                        !slow &&
                            common.length >= 3 &&
                            common != shown &&
                            common.length >= shown.length
                    ) {
                        send(common, false, false)
                        shown = common
                    }
                    next =
                        t + maxOf(if (slow) 1150L else if (pause > 100) 240L else 510L, elapsed * 2)
                    last = text
                }
            }
        } finally {
            vad.release()
        }
    }

    private fun translate() {
        val first = Stats()
        val final = Stats()
        var seen = -1L
        var previous = 0L
        val memory = ArrayDeque<Pair<String, String>>()
        while (running) {
            val l = lines.take()
            if (!l.done && l !== latest) continue
            if (l.onset - previous > 12000) memory.clear()
            val ja = l.words.replace(" ", "")
            val recent = memory.joinToString("。 ") { it.first } + ja
            val glossary = service.terms()
            val exact = glossary.firstOrNull { it.matches(ja, recent) }
            val iterator = java.text.BreakIterator.getWordInstance(java.util.Locale.JAPANESE)
            iterator.setText(ja)
            val tokens = mutableListOf<String>()
            var start = iterator.first()
            while (true) {
                val stop = iterator.next()
                if (stop == java.text.BreakIterator.DONE) break
                tokens.add(ja.substring(start, stop))
                start = stop
            }
            val replacements = mutableMapOf<String, String>()
            val marked =
                tokens
                    .mapIndexed { i, w ->
                        val term = glossary.firstOrNull { it.matches(w, recent) }
                        if (term == null) w else "LT${100+i}ZX".also { replacements[it] = term.es }
                    }
                    .joinToString("")
            fun mt(s: String) = Tasks.await(Models.translator.translate(s), 15, TimeUnit.SECONDS)
            var es = if (ja.isBlank()) "" else exact?.es ?: mt(marked)
            if (exact == null && replacements.isNotEmpty()) {
                if (replacements.keys.all { es.contains(it) })
                    replacements.forEach { (k, v) -> es = es.replace(k, v) }
                else es = mt(ja)
            }
            if (!running || !l.done && l !== latest) continue
            if (es.isNotBlank()) {
                if (seen != l.id) {
                    seen = l.id
                    first.add(now() - l.onset)
                }
                if (l.done) {
                    final.add(now() - l.end)
                    previous = l.end
                    if (!l.uncertain) {
                        memory.addLast(ja to es)
                        if (memory.size > 4) memory.removeFirst()
                    }
                }
                latency =
                    "P95 inicio → texto ${first.p95()} ms · fin → traducción ${final.p95()} ms"
            }
            service.display(
                this,
                ja,
                es,
                if (!l.done) "Provisional" else if (l.uncertain) "Revisar" else "Confirmado",
            )
        }
    }
}
