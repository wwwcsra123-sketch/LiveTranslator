package live.translate

import android.Manifest.permission.*
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import org.json.JSONArray

class Main : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var device: TextView
    private lateinit var caption: TextView
    private lateinit var start: Button
    private lateinit var pause: Button
    private lateinit var stop: Button
    private lateinit var source: Button
    private var uid = -1
    private val pref by lazy { getSharedPreferences("lt", 0) }
    private val lime = 0xff62eaca.toInt()

    private fun dp(x: Int) = (resources.displayMetrics.density * x).toInt()

    private lateinit var box: LinearLayout

    private fun label(s: String, size: Int = 15, color: Int = 0xffbcbec8.toInt()) =
        TextView(this).apply {
            text = s
            textSize = size.toFloat()
            setTextColor(color)
            setPadding(0, dp(10), 0, dp(10))
            box.addView(this)
        }

    private fun button(title: String, accent: Boolean = false, run: () -> Unit): Button =
        Button(this).apply {
            text = title
            isAllCaps = false
            textSize = 16f
            setTextColor(if (accent) Color.BLACK else Color.WHITE)
            background =
                GradientDrawable().apply {
                    setColor(if (accent) lime else 0xff24252e.toInt())
                    cornerRadius = dp(16).toFloat()
                }
            setOnClickListener { run() }
            box.addView(this, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        uid = b?.getInt("uid", -1) ?: -1
        loadProfile()
        box =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(22), dp(44), dp(22), dp(48))
            }
        setContentView(
            ScrollView(this).apply {
                setBackgroundColor(0xff101116.toInt())
                addView(box)
            }
        )
        label("LiveTranslate", 28, lime).apply {
            setTypeface(null, 1)
            setCompoundDrawablesWithIntrinsicBounds(R.drawable.mark, 0, 0, 0)
            compoundDrawablePadding = dp(14)
        }
        label("Japonés   →   Español", 20, Color.WHITE)
        caption = label("", 23, Color.WHITE)
        status = label("")
        start =
            button("Preparar modelos", true) {
                if (!Models.ready) Models.prepare(applicationContext) { Session.modelStatus = it }
                else authorize()
            }
        pause = button("Pausar") { command("toggle") }
        stop = button("Detener") { command("stop") }
        source = button("Fuente · Multimedia y juegos") { choose() }
        box.addView(
            Switch(this).apply {
                text = "Subtítulos flotantes"
                isChecked = Session.floating
                setPadding(0, dp(18), 0, dp(12))
                setOnCheckedChangeListener { _, on ->
                    Session.floating = on
                    if (on && !Settings.canDrawOverlays(this@Main)) overlayPermission()
                }
            }
        )
        label("Tamaño del subtítulo")
        box.addView(
            SeekBar(this).apply {
                max = 24
                progress = Session.size.toInt() - 14
                setOnSeekBarChangeListener(
                    object : SeekBar.OnSeekBarChangeListener {
                        override fun onStartTrackingTouch(v: SeekBar) {}

                        override fun onStopTrackingTouch(v: SeekBar) {}

                        override fun onProgressChanged(v: SeekBar, n: Int, user: Boolean) {
                            Session.size = 14f + n
                            caption.textSize = Session.size
                            pref.edit().putFloat("size", Session.size).apply()
                        }
                    }
                )
            }
        )
        button("Glosario personal · editar") { glossary() }
        button("Importar perfil de LiveTranslate") {
            if (Session.open) Toast.makeText(this, "Detén la sesión antes de importar", 0).show()
            else
                AlertDialog.Builder(this)
                    .setMessage(
                        "Se reemplazarán los ajustes y el glosario locales por los del archivo JSON."
                    )
                    .setPositiveButton("Seleccionar") { _, _ ->
                        startActivityForResult(
                            Intent(Intent.ACTION_OPEN_DOCUMENT)
                                .setType("*/*")
                                .addCategory(Intent.CATEGORY_OPENABLE),
                            3,
                        )
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
        }
        label(
            "Audio interno permitido, sin micrófono ni imágenes. La primera preparación descarga ReazonSpeech INT8 y Silero (≈163 MB) y modelos de Google. Usa Wi-Fi. Traducción local con Google Translate vía inglés. … = provisional · [?] = revisar.",
            14,
        )
        device = label("", 13)
    }

    override fun onSaveInstanceState(b: Bundle) {
        b.putInt("uid", uid)
        super.onSaveInstanceState(b)
    }

    private fun loadProfile() {
        Session.size = pref.getFloat("size", 22f)
        Session.original = pref.getBoolean("original", true)
        Session.color = pref.getInt("color", -1)
        Session.opacity = pref.getInt("opacity", 80)
        Session.position = pref.getInt("position", 2)
    }

    private fun importProfile(uri: Uri) {
        kotlin.concurrent.thread {
            val ok =
                runCatching {
                        val text =
                            contentResolver.openInputStream(uri)!!.bufferedReader().use { reader ->
                                val buf = CharArray(262144)
                                var n = 0
                                while (n < buf.size) {
                                    val len = reader.read(buf, n, buf.size - n)
                                    if (len < 0) break
                                    n += len
                                }
                                require(n < buf.size)
                                String(buf, 0, n)
                            }
                        val o = org.json.JSONObject(text)
                        require(o.getInt("liveTranslate") == 1)
                        val terms = o.getJSONArray("terms")
                        require(terms.length() <= 300)
                        for (i in 0 until terms.length()) {
                            val a = terms.getJSONArray(i)
                            require(
                                a.length() == 5 &&
                                    a.getString(0).isNotBlank() &&
                                    a.getString(1).isNotBlank()
                            )
                            for (j in 0..4) require(a.getString(j).length <= 120)
                        }
                        val color = o.getString("color")
                        require(Regex("#[0-9a-fA-F]{6}").matches(color))
                        pref
                            .edit()
                            .putString("terms", terms.toString())
                            .putBoolean("original", o.getBoolean("original"))
                            .putInt("color", Color.parseColor(color))
                            .putFloat("size", o.getInt("size").coerceIn(14, 38).toFloat())
                            .putInt("position", o.getInt("position").coerceIn(0, 2))
                            .putInt("opacity", o.getInt("opacity").coerceIn(0, 100))
                            .commit()
                    }
                    .getOrDefault(false)
            runOnUiThread {
                Toast.makeText(
                        this,
                        if (ok) "Perfil importado" else "No se pudo importar el perfil",
                        0,
                    )
                    .show()
                if (ok) recreate()
            }
        }
    }

    private fun overlayPermission() {
        startActivity(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        )
    }

    private fun authorize() {
        if (Session.floating && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Autoriza la ventana flotante o desactívala", Toast.LENGTH_LONG)
                .show()
            overlayPermission()
            return
        }
        if (
            checkSelfPermission(RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
                Build.VERSION.SDK_INT >= 33 && !pref.getBoolean("asked", false)
        ) {
            pref.edit().putBoolean("asked", true).apply()
            requestPermissions(
                if (Build.VERSION.SDK_INT >= 33) arrayOf(RECORD_AUDIO, POST_NOTIFICATIONS)
                else arrayOf(RECORD_AUDIO),
                1,
            )
            return
        }
        startActivityForResult(
            getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent(),
            2,
        )
    }

    override fun onRequestPermissionsResult(
        code: Int,
        permissions: Array<out String>,
        results: IntArray,
    ) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (checkSelfPermission(RECORD_AUDIO) == 0) authorize()
        else Session.message = "Android exige el permiso de audio. Actívalo en Ajustes."
    }

    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code, result, data)
        if (code == 3) {
            data?.data?.let { importProfile(it) }
            return
        }
        if (code == 2 && result == RESULT_OK && data != null)
            startForegroundService(
                Intent(this, Capture::class.java)
                    .setAction("begin")
                    .putExtra("data", data)
                    .putExtra("uid", uid)
            )
        else Session.message = "Captura no autorizada"
    }

    private fun command(s: String) {
        startService(Intent(this, Capture::class.java).setAction(s))
    }

    private fun choose() {
        val apps =
            packageManager
                .queryIntentActivities(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                    0,
                )
                .filter { it.activityInfo.packageName != packageName }
                .map {
                    it.loadLabel(packageManager).toString() to it.activityInfo.applicationInfo.uid
                }
                .distinctBy { it.second }
                .sortedBy { it.first }
        val options = listOf("Multimedia y juegos" to -1) + apps
        AlertDialog.Builder(this)
            .setTitle("Fuente de audio · UID")
            .setItems(options.map { it.first }.toTypedArray()) { _, n ->
                uid = options[n].second
                source.text = "Fuente · ${options[n].first}"
            }
            .show()
    }

    private fun glossary() {
        val list = terms()
        AlertDialog.Builder(this)
            .setTitle("Glosario")
            .setItems(
                (listOf("＋ Añadir término") + list.map { "${it.ja} → ${it.es}" }).toTypedArray()
            ) { _, n ->
                val t = list.getOrNull(n - 1) ?: Term("", "")
                val panel = LinearLayout(this).apply { orientation = 1 }
                val fields =
                    listOf("Japonés", "Español", "Lectura", "Alias", "Contexto japonés")
                        .mapIndexed { i, h ->
                            EditText(this).apply {
                                hint = h
                                setText(listOf(t.ja, t.es, t.reading, t.alias, t.context)[i])
                                panel.addView(this)
                            }
                        }
                fun save(add: Boolean) {
                    val a = JSONArray(pref.getString("terms", "[]"))
                    if (n > 0) a.remove(n - 1)
                    if (add) a.put(JSONArray(fields.map { it.text.toString().trim() }))
                    pref.edit().putString("terms", a.toString()).apply()
                }
                AlertDialog.Builder(this)
                    .setView(panel)
                    .setPositiveButton("Guardar") { _, _ ->
                        if (fields.take(2).all { it.text.isNotBlank() }) save(true)
                        else Toast.makeText(this, "Japonés y español son obligatorios", 0).show()
                    }
                    .setNegativeButton("Cancelar", null)
                    .apply { if (n > 0) setNeutralButton("Eliminar") { _, _ -> save(false) } }
                    .show()
            }
            .show()
    }

    private val refresh =
        object : Runnable {
            override fun run() {
                val p = Session.pipeline
                val on = Session.open
                val mem = ActivityManager.MemoryInfo()
                val am = getSystemService(ActivityManager::class.java)
                am.getMemoryInfo(mem)
                val power = getSystemService(PowerManager::class.java)
                val battery = getSystemService(BatteryManager::class.java)

                status.text =
                    p?.metrics()
                        ?: if (!Models.ready && Session.modelStatus.isNotEmpty())
                            Session.modelStatus
                        else if (Models.ready && Session.message.startsWith("Prepara"))
                            "Modelos listos"
                        else Session.message
                caption.text = Session.caption
                caption.visibility = if (Session.caption.isBlank()) 8 else 0
                pause.visibility = if (on) 0 else 8
                stop.visibility = pause.visibility
                pause.text = if (p == null) "Reanudar" else "Pausar"
                start.visibility = if (on) 8 else 0
                source.isEnabled = !on
                start.text =
                    if (Models.ready) "Iniciar traducción"
                    else if (Models.loading) "Preparando…" else "Preparar modelos"
                val chip = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else Build.HARDWARE
                device.text =
                    "${Build.MODEL} · $chip · ${Build.SUPPORTED_ABIS.first()} · ${Runtime.getRuntime().availableProcessors()} núcleos\nRAM libre/total ${mem.availMem shr 20}/${mem.totalMem shr 20} MiB · disco ${filesDir.usableSpace shr 20} MiB\n${am.deviceConfigurationInfo.glEsVersion} GLES · ASR CPU · térmico ${power.currentThermalStatus} · batería ${battery.getIntProperty(4)} % · ahorro ${power.isPowerSaveMode}"
                handler.postDelayed(this, 500)
            }
        }

    override fun onResume() {
        super.onResume()
        refresh.run()
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }
}
