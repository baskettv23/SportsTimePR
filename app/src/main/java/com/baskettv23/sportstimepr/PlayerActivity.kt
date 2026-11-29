package com.baskettv23.sportstimepr

import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

@OptIn(UnstableApi::class)
class PlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var title: TextView
    private var triedHls = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUi()

        playerView = findViewById(R.id.playerView)
        title = findViewById(R.id.title)
        title.text = intent.getStringExtra("name") ?: ""
        title.setTextColor(AppTheme.current(this).accent)
        playerView.setControllerVisibilityListener(
            PlayerView.ControllerVisibilityListener { visibility -> title.visibility = visibility }
        )
        start(null)
    }

    private fun start(forceMime: String?) {
        player?.release()
        player = null

        val url = intent.getStringExtra("url")
        if (url.isNullOrBlank()) { finish(); return }
        val ua = intent.getStringExtra("ua")?.takeIf { it.isNotBlank() } ?: Repository.UA
        val ref = intent.getStringExtra("ref")

        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(ua)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20000)
            .setReadTimeoutMs(20000)
        if (!ref.isNullOrBlank()) {
            http.setDefaultRequestProperties(mapOf("Referer" to ref, "Origin" to originOf(ref)))
        }
        val dataSource = DefaultDataSource.Factory(this, http)

        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .build()

        val mime = forceMime ?: if (url.contains("m3u8", ignoreCase = true)) MimeTypes.APPLICATION_M3U8 else null
        val item = MediaItem.Builder().setUri(url).apply { if (mime != null) setMimeType(mime) }.build()

        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // Muchos enlaces IPTV son HLS sin ".m3u8" en la URL: se reintenta como HLS
                if (!triedHls && mime == null) {
                    triedHls = true
                    playerView.post { start(MimeTypes.APPLICATION_M3U8) }
                    return
                }
                Toast.makeText(
                    this@PlayerActivity,
                    "No se pudo reproducir este canal (${error.errorCodeName})",
                    Toast.LENGTH_LONG
                ).show()
            }
        })

        playerView.player = p
        p.setMediaItem(item)
        p.prepare()
        p.playWhenReady = true
        player = p
    }

    private fun originOf(ref: String): String =
        try {
            val u = java.net.URL(ref)
            "${u.protocol}://${u.host}"
        } catch (e: Exception) {
            ref
        }

    private fun hideSystemUi() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        player?.play()
    }

    override fun onPause() {
        super.onPause()
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
        player = null
    }
}
