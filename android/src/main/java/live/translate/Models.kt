package live.translate

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.*
import com.k2fsa.sherpa.onnx.*
import java.io.File
import java.net.URL
import java.security.MessageDigest
import org.json.JSONArray

object Models {
    @Volatile var ready = false
    @Volatile var loading = false
    lateinit var asr: OfflineRecognizer
    lateinit var vadPath: String
    val translator by lazy {
        Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage("ja").setTargetLanguage("es").build()
        )
    }

    fun prepare(ctx: Context, report: (String) -> Unit) {
        if (loading || ready) return
        loading = true
        kotlin.concurrent.thread {
            try {
                val base = ctx.filesDir
                val files =
                    mapOf(
                        "encoder-epoch-99-avg-1.int8.onnx" to
                            "2c7bd08a8a99f9ddd0d9e458456577b1f6279214e51426f114f9eced44c54e1d",
                        "decoder-epoch-99-avg-1.int8.onnx" to
                            "8f0bff94d38797b03b762634ed03211a8e303d06cc4603cdd0cf4199d6eb1485",
                        "joiner-epoch-99-avg-1.int8.onnx" to
                            "49cc7ea1d3d35a40a27442db5e89996da64bf0e683a903dce76e99e57a12e4de",
                        "tokens.txt" to
                            "2c3ac659818a48a0c04010e0593bbc4d7c8a24a054340b01131499c05fd52def",
                        "silero_vad.onnx" to
                            "9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6",
                    )
                for ((name, expected) in files) {
                    val target = File(base, name)
                    if (target.exists()) continue
                    val tmp = File(base, "download.part")
                    val hash = MessageDigest.getInstance("SHA-256")
                    val url =
                        if (name.startsWith("silero"))
                            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$name"
                        else
                            "https://huggingface.co/reazon-research/reazonspeech-k2-v2/resolve/main/$name"
                    report("Descargando $name")
                    URL(url)
                        .openConnection()
                        .apply {
                            connectTimeout = 20000
                            readTimeout = 60000
                        }
                        .getInputStream()
                        .use { input ->
                            tmp.outputStream().use { out ->
                                val buf = ByteArray(65536)
                                var total = 0
                                var mb = 0
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    total += n
                                    check(total < 170000000)
                                    hash.update(buf, 0, n)
                                    out.write(buf, 0, n)
                                    if (total / 1000000 != mb) {
                                        mb = total / 1000000
                                        report("$name · $mb MB")
                                    }
                                }
                            }
                        }
                    check(hash.digest().joinToString("") { "%02x".format(it) } == expected) {
                        "Integridad incorrecta: $name"
                    }
                    check(tmp.renameTo(target))
                }
                val paths = files.keys.map { File(base, it).absolutePath }
                vadPath = paths[4]
                report("Preparando traducción local…")
                Tasks.await(translator.downloadModelIfNeeded(DownloadConditions.Builder().build()))
                val cfg =
                    OfflineRecognizerConfig().apply {
                        modelConfig.apply {
                            transducer = OfflineTransducerModelConfig(paths[0], paths[1], paths[2])
                            tokens = paths[3]
                            numThreads =
                                if (Runtime.getRuntime().availableProcessors() >= 6) 3 else 2
                            modelType = "transducer"
                        }
                    }
                asr = OfflineRecognizer(null, cfg)
                ready = true
                report("Modelos listos · JA → ES")
            } catch (t: Throwable) {
                report("Error al preparar: ${t.message}. Reintenta con conexión y espacio libre.")
            } finally {
                loading = false
            }
        }
    }
}

fun Context.terms(): List<Term> {
    val a = JSONArray(getSharedPreferences("lt", 0).getString("terms", "[]"))
    return List(a.length()) {
        val r = a.getJSONArray(it)
        Term(r.getString(0), r.getString(1), r.optString(2), r.optString(3), r.optString(4))
    }
}
