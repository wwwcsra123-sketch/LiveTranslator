package live.translate

import android.app.*
import android.content.Intent
import android.graphics.PixelFormat
import android.media.projection.*
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.TextView

object Session {
    var pipeline: Pipeline? = null
    var open = false
    var message = "Prepara los modelos para comenzar."
    @Volatile var modelStatus = ""
    var caption = ""
    var floating = true
    var size = 22f
    var color = -1
    var opacity = 80
    var original = true
    var position = 2
}

class Capture : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var overlay: TextView? = null
    private var uid = -1
    private var version = 0
    private val wm by lazy { getSystemService(WindowManager::class.java) }

    override fun onBind(i: Intent?) = null

    private fun action(name: String) =
        PendingIntent.getService(
            this,
            0,
            Intent(this, Capture::class.java).setAction(name),
            PendingIntent.FLAG_IMMUTABLE,
        )

    fun warn(message: String) {
        if (
            Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == 0
        )
            getSystemService(NotificationManager::class.java).notify(11, notice(false, message))
    }

    private fun notice(paused: Boolean, info: String = ""): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(
                NotificationChannel("audio", "Traducción", NotificationManager.IMPORTANCE_LOW)
            )
        return Notification.Builder(this, "audio")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("LiveTranslate · ${if(paused)"En pausa" else "Audio interno"}")
            .setContentText(info)
            .setOnlyAlertOnce(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, Main::class.java),
                    PendingIntent.FLAG_IMMUTABLE,
                )
            )
            .setOngoing(true)
            .addAction(0, if (paused) "Reanudar" else "Pausar", action("toggle"))
            .addAction(0, "Detener", action("stop"))
            .build()
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        try {
            when (i?.action) {
                "begin" -> {
                    if (Session.open) return START_NOT_STICKY
                    startForeground(
                        11,
                        notice(false),
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
                    )
                    check(Models.ready) { "Vuelve a preparar los modelos" }
                    uid = i.getIntExtra("uid", -1)
                    projection =
                        checkNotNull(
                            getSystemService(MediaProjectionManager::class.java)
                                .getMediaProjection(
                                    Activity.RESULT_OK,
                                    i.getParcelableExtra<Intent>("data")!!,
                                )
                        )
                    projection!!.registerCallback(
                        object : MediaProjection.Callback() {
                            override fun onStop() {
                                if (projection != null)
                                    finishSession("Android finalizó la autorización de captura.")
                            }
                        },
                        main,
                    )
                    Session.open = true
                    resumeAudio()
                }
                "toggle" ->
                    if (Session.open) {
                        if (Session.pipeline != null) {
                            clear()
                            Session.message = "En pausa"
                        } else resumeAudio()
                        startForeground(11, notice(Session.pipeline == null))
                    } else stopSelf()
                else -> finishSession("Sesión detenida")
            }
        } catch (e: Exception) {
            finishSession("Captura no disponible: ${e.message}")
        }
        return START_NOT_STICKY
    }

    private fun resumeAudio() {
        Session.message = "Escuchando"
        val p = Pipeline(this, projection!!, uid)
        Session.pipeline = p
        p.start()
    }

    private fun clear() {
        Session.pipeline?.stop()
        Session.pipeline = null
        Session.caption = ""
        version++
        overlay?.let { runCatching { wm.removeView(it) } }
        overlay = null
    }

    private fun finishSession(msg: String) {
        Session.message = msg
        clear()
        Session.open = false
        val p = projection
        projection = null
        p?.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (projection != null) finishSession("Servicio finalizado")
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    fun error(p: Pipeline, msg: String) {
        main.post { if (p === Session.pipeline) finishSession(msg) }
    }

    fun display(p: Pipeline, ja: String, es: String, state: String) {
        main.post {
            if (p !== Session.pipeline) return@post
            Session.caption = if (es.isBlank()) "" else "$state · $ja\n$es"
            val v = ++version
            if (!Session.floating) overlay?.visibility = View.GONE
            if (Session.floating && Settings.canDrawOverlays(this))
                runCatching {
                        if (overlay == null) {
                            val params =
                                WindowManager.LayoutParams(
                                        -1,
                                        -2,
                                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                                        PixelFormat.TRANSLUCENT,
                                    )
                                    .apply {
                                        gravity =
                                            listOf(
                                                Gravity.TOP,
                                                Gravity.CENTER_VERTICAL,
                                                Gravity.BOTTOM,
                                            )[Session.position]
                                        y =
                                            if (Session.position == 1) 0
                                            else (68 * resources.displayMetrics.density).toInt()
                                        alpha = 0.8f
                                    }
                            overlay =
                                TextView(this).apply {
                                    gravity = Gravity.CENTER
                                    setTextColor(Session.color)
                                    setBackgroundColor(
                                        android.graphics.Color.argb(
                                            Session.opacity * 255 / 100,
                                            5,
                                            6,
                                            8,
                                        )
                                    )
                                    setPadding(24, 14, 24, 14)
                                    wm.addView(this, params)
                                }
                        }
                        overlay?.apply {
                            textSize = Session.size
                            text =
                                (if (Session.original) "$ja\n" else "") +
                                    when (state) {
                                        "Provisional" -> "… $es"
                                        "Revisar" -> "[?] $es"
                                        else -> es
                                    }
                            visibility = if (es.isEmpty()) View.GONE else View.VISIBLE
                        }
                    }
                    .onFailure { Session.message = "No se pudo mostrar la ventana flotante" }
            main.postDelayed(
                {
                    if (version == v) {
                        overlay?.visibility = View.GONE
                        Session.caption = ""
                    }
                },
                (2200L + es.length * 65).coerceAtMost(10000),
            )
        }
    }
}
