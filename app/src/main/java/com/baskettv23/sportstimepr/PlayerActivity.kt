package com.baskettv23.sportstimepr

import android.app.PictureInPictureParams
import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder
import kotlin.math.abs

@OptIn(UnstableApi::class)
class PlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var topBar: View
    private lateinit var title: TextView
    private lateinit var indicator: TextView
    private lateinit var audio: AudioManager
    private val handler = Handler(Looper.getMainLooper())

    private var queue: List<Channel> = emptyList()
    private var index = 0
    private var current: Channel? = null
    private var triedHls = false
    private var uaList: List<String> = emptyList()
    private var uaIndex = 0
    private var resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
    private var videoRatio = Rational(16, 9)

    private val hideIndicator = Runnable { indicator.visibility = View.GONE }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUi()

        audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        playerView = findViewById(R.id.playerView)
        topBar = findViewById(R.id.topBar)
        title = findViewById(R.id.title)
        indicator = findViewById(R.id.indicator)
        title.setTextColor(AppTheme.current(this).accent)

        resizeMode = getSharedPreferences("sportstimepr", MODE_PRIVATE)
            .getInt("resize_mode", AspectRatioFrameLayout.RESIZE_MODE_FIT)
        playerView.resizeMode = resizeMode

        playerView.setControllerVisibilityListener(
            PlayerView.ControllerVisibilityListener { v -> topBar.visibility = v }
        )

        // Canal que se abrió y la lista para pasar de canal
        val url = intent.getStringExtra("url")
        if (url.isNullOrBlank()) { finish(); return }
        val single = Channel(
            name = intent.getStringExtra("name") ?: "",
            url = url,
            logo = null,
            group = "",
            userAgent = intent.getStringExtra("ua"),
            referrer = intent.getStringExtra("ref"),
            category = Sport.OTROS,
            source = ""
        )
        val q = PlayerQueue.channels
        val pos = q.indexOfFirst { it.url == url }
        if (pos >= 0) { queue = q; index = pos } else { queue = listOf(single); index = 0 }

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<View>(R.id.btnPrev).setOnClickListener { changeChannel(-1) }
        findViewById<View>(R.id.btnNext).setOnClickListener { changeChannel(+1) }
        findViewById<View>(R.id.btnQuality).setOnClickListener { pickTrack(C.TRACK_TYPE_VIDEO, "Calidad") }
        findViewById<View>(R.id.btnAudio).setOnClickListener { pickTrack(C.TRACK_TYPE_AUDIO, "Audio") }
        findViewById<View>(R.id.btnSubs).setOnClickListener { pickTrack(C.TRACK_TYPE_TEXT, "Subtítulos") }
        findViewById<View>(R.id.btnResize).setOnClickListener { cycleResize() }
        findViewById<View>(R.id.btnPip).setOnClickListener { enterPip() }
        val many = queue.size > 1
        findViewById<View>(R.id.btnPrev).visibility = if (many) View.VISIBLE else View.GONE
        findViewById<View>(R.id.btnNext).visibility = if (many) View.VISIBLE else View.GONE
        findViewById<View>(R.id.btnPip).visibility =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                packageManager.hasSystemFeature("android.software.picture_in_picture")
            ) View.VISIBLE else View.GONE

        setupGestures()
        play(queue[index])
    }

    // ---------- Reproducción ----------

    private fun hostOf(url: String): String =
        try { java.net.URL(url).host } catch (e: Exception) { "" }

    private val prefs by lazy { getSharedPreferences("sportstimepr", MODE_PRIVATE) }

    private fun play(ch: Channel) {
        current = ch
        triedHls = false
        // Orden de prueba: el de la lista, el que funcionó antes con ese servidor, y los más comunes de IPTV
        uaList = listOfNotNull(
            ch.userAgent?.takeIf { it.isNotBlank() },
            prefs.getString("ua_" + hostOf(ch.url), null),
            *USER_AGENTS
        ).distinct()
        uaIndex = 0
        title.text = if (queue.size > 1) "${ch.name}  (${index + 1}/${queue.size})" else ch.name
        start(ch, null)
    }

    private fun start(ch: Channel, forceMime: String?) {
        player?.release()
        player = null

        val ua = uaList.getOrElse(uaIndex) { Repository.UA }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(ua)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20000)
            .setReadTimeoutMs(20000)
        val ref = ch.referrer
        if (!ref.isNullOrBlank()) {
            http.setDefaultRequestProperties(mapOf("Referer" to ref, "Origin" to originOf(ref)))
        }
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http)))
            .build()

        val mime = forceMime ?: if (ch.url.contains("m3u8", ignoreCase = true)) MimeTypes.APPLICATION_M3U8 else null
        val item = MediaItem.Builder().setUri(ch.url).apply { if (mime != null) setMimeType(mime) }.build()

        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // 401/403: algunos servidores IPTV solo aceptan ciertos reproductores (VLC, Smarters…)
                val code = httpCode(error)
                if ((code == 401 || code == 403) && uaIndex < uaList.size - 1) {
                    uaIndex++
                    show("Probando otro modo… (${uaIndex + 1}/${uaList.size})")
                    playerView.post { start(ch, mime) }
                    return
                }
                // Muchos enlaces IPTV son HLS sin ".m3u8" en la URL: se reintenta como HLS
                if (!triedHls && mime == null) {
                    triedHls = true
                    playerView.post { start(ch, MimeTypes.APPLICATION_M3U8) }
                    return
                }
                // Un directo que se quedó atrás: se vuelve al momento actual
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player?.seekToDefaultPosition()
                    player?.prepare()
                    return
                }
                showError(error)
            }

            override fun onPlaybackStateChanged(state: Int) {
                // Se recuerda qué modo funcionó con este servidor
                if (state == Player.STATE_READY) {
                    prefs.edit().putString("ua_" + hostOf(ch.url), ua).apply()
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoRatio = Rational(videoSize.width, videoSize.height)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val subs = tracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.length > 0 }
                val audios = tracks.groups.count { it.type == C.TRACK_TYPE_AUDIO }
                findViewById<View>(R.id.btnSubs).alpha = if (subs) 1f else 0.4f
                findViewById<View>(R.id.btnAudio).alpha = if (audios > 1) 1f else 0.6f
            }
        })

        playerView.player = p
        p.setMediaItem(item)
        p.prepare()
        p.playWhenReady = true
        player = p
    }

    private fun httpCode(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException) return cause.responseCode
            cause = cause.cause
        }
        return null
    }

    /** Explica el error en español, con el código del servidor si lo hay. */
    private fun explain(error: PlaybackException): Pair<String, String> {
        val http = httpCode(error)
        if (http != null) return when (http) {
            404, 410 -> "El enlace ya no existe ($http)" to
                "Quien mantiene la lista lo borró o lo cambió. Actualiza tus listas (⟳) por si ya tiene uno nuevo."
            401 -> "El servidor no aceptó la cuenta ($http)" to
                "Probé ${uaList.size} modos de conexión y ninguno entró. Lo más seguro es que la suscripción de esa lista venció, " +
                "o que la cuenta está abierta en otro aparato a la vez. Pruébala en otra app (VLC o IPTV Smarters) para confirmar."
            403 -> "El servidor bloqueó el canal ($http)" to
                "Probé ${uaList.size} modos de conexión. Puede estar limitado a otro país o necesitar un permiso que la lista no trae."
            429 -> "Demasiadas conexiones ($http)" to
                "El servidor está recibiendo muchas personas. Espera un poco e intenta de nuevo."
            in 500..599 -> "El servidor está caído o lleno ($http)" to
                "Es un problema del servidor del canal. Intenta más tarde."
            else -> "El servidor respondió con error $http" to
                "El canal no está disponible ahora mismo."
        }
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ->
                "No se pudo conectar" to "Revisa tu internet. Si tu internet está bien, el servidor del canal no existe o está apagado."
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "El servidor tardó demasiado" to "El canal no respondió a tiempo. Intenta de nuevo."
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                "El enlace ya no existe" to "Actualiza tus listas (⟳) por si ya tiene uno nuevo."
            PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
                "Conexión no permitida" to "El teléfono bloqueó la conexión a este canal."
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
                "Formato no compatible" to "El enlace no es un video en vivo válido o usa un formato que no se puede abrir."
            PlaybackException.ERROR_CODE_DRM_UNSPECIFIED,
            PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED,
            PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED ->
                "Canal protegido" to "Este canal tiene protección anticopia (DRM) y no se puede ver fuera de su app oficial."
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
                "Tu teléfono no puede reproducirlo" to "El video usa un formato o calidad que tu teléfono no soporta."
            else -> "No se pudo reproducir" to "Error: ${error.errorCodeName}"
        }
    }

    private fun showError(error: PlaybackException) {
        if (isFinishing || isDestroyed) return
        val (head, detail) = explain(error)
        val b = AlertDialog.Builder(this)
            .setTitle("⚠️ $head")
            .setMessage(detail)
            .setPositiveButton("Reintentar") { _, _ -> current?.let { play(it) } }
            .setNegativeButton("Salir") { _, _ -> finish() }
        if (queue.size > 1) b.setNeutralButton("Siguiente canal") { _, _ -> changeChannel(+1) }
        b.show()
    }

    private fun changeChannel(step: Int) {
        if (queue.size <= 1) return
        index = (index + step + queue.size) % queue.size
        play(queue[index])
        show("📺 ${queue[index].name}")
    }

    private fun originOf(ref: String): String =
        try {
            val u = java.net.URL(ref)
            "${u.protocol}://${u.host}"
        } catch (e: Exception) {
            ref
        }

    // ---------- Calidad, audio y subtítulos ----------

    private fun pickTrack(type: Int, name: String) {
        val p = player ?: return
        val has = p.currentTracks.groups.any { it.type == type && it.length > 0 }
        if (!has) {
            show(
                when (type) {
                    C.TRACK_TYPE_VIDEO -> "Este canal tiene una sola calidad"
                    C.TRACK_TYPE_AUDIO -> "Este canal tiene un solo audio"
                    else -> "Este canal no tiene subtítulos"
                }
            )
            return
        }
        TrackSelectionDialogBuilder(this, name, p, type)
            .setAllowAdaptiveSelections(type == C.TRACK_TYPE_VIDEO)
            .setShowDisableOption(type == C.TRACK_TYPE_TEXT)
            .build()
            .show()
    }

    // ---------- Tamaño de la imagen ----------

    private fun cycleResize() {
        val (mode, label) = when (resizeMode) {
            AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_FILL to "Llenar pantalla"
            AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Zoom"
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT to "Ajustar"
        }
        resizeMode = mode
        playerView.resizeMode = mode
        getSharedPreferences("sportstimepr", MODE_PRIVATE).edit().putInt("resize_mode", mode).apply()
        show("⛶ $label")
    }

    // ---------- Gestos: brillo (izquierda) y volumen (derecha) ----------

    private var gesturing = false
    private var startBrightness = 0.5f
    private var startVolume = 0
    private var gestureLeft = true

    private fun setupGestures() {
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean {
                gesturing = false
                gestureLeft = e.x < playerView.width / 2f
                val b = window.attributes.screenBrightness
                startBrightness = if (b < 0) 0.5f else b
                startVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                return false
            }

            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
                val start = e1 ?: return false
                val totalY = start.y - e2.y
                if (!gesturing && (abs(totalY) < 30 || abs(totalY) < abs(e2.x - start.x))) return false
                gesturing = true
                val frac = totalY / playerView.height
                if (gestureLeft) {
                    val b = (startBrightness + frac).coerceIn(0.01f, 1f)
                    window.attributes = window.attributes.apply { screenBrightness = b }
                    show("☀️ Brillo ${(b * 100).toInt()}%")
                } else {
                    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    val v = (startVolume + frac * max * 1.2f).toInt().coerceIn(0, max)
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                    show("🔊 Volumen ${v * 100 / max}%")
                }
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                cycleResize()
                return true
            }
        })
        // Si se está deslizando, el gesto no llega a los controles; un toque normal sí
        playerView.setOnTouchListener { _, ev ->
            detector.onTouchEvent(ev)
            gesturing
        }
    }

    private fun show(msg: String) {
        indicator.text = msg
        indicator.visibility = View.VISIBLE
        handler.removeCallbacks(hideIndicator)
        handler.postDelayed(hideIndicator, 1200)
    }

    // ---------- Control remoto (TV) ----------

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> { changeChannel(+1); return true }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { changeChannel(-1); return true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (!playerView.isControllerFullyVisible && queue.size > 1) {
                    changeChannel(if (keyCode == KeyEvent.KEYCODE_DPAD_UP) +1 else -1)
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    // ---------- Ventana flotante (PiP) ----------

    private fun enterPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val r = videoRatio
            val ratio = when {
                r.toFloat() > 2.39f -> Rational(239, 100)
                r.toFloat() < 1 / 2.39f -> Rational(100, 239)
                else -> r
            }
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(ratio).build())
        } catch (e: Exception) {
            show("Tu teléfono no permite ventana flotante")
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Al salir con el botón de inicio, sigue en ventanita si se está viendo algo
        if (player?.isPlaying == true) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPip: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPip, newConfig)
        playerView.useController = !isInPip
        if (isInPip) {
            topBar.visibility = View.GONE
            indicator.visibility = View.GONE
        }
    }

    // ---------- Ciclo de vida ----------

    private fun hideSystemUi() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun inPip() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        player?.play()
    }

    override fun onPause() {
        super.onPause()
        if (!inPip()) player?.pause()
    }

    override fun onStop() {
        super.onStop()
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
    }

    companion object {
        /** Nombres de reproductor que más aceptan los servidores IPTV. */
        private val USER_AGENTS = arrayOf(
            "VLC/3.0.20 LibVLC/3.0.20",
            "IPTVSmartersPlayer",
            Repository.UA,
            "okhttp/4.12.0",
            "ExoPlayerLib/2.19.1",
            "Lavf/58.76.100"
        )
    }
}
