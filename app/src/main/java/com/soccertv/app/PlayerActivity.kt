package com.soccertv.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

class PlayerActivity : ComponentActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private var currentUrl: String = ""
    private var activeUrl: String = ""
    private var channelName: String = ""
    private var channelUrls: List<String> = emptyList()
    private var channelNames: List<String> = emptyList()
    private var currentIndex: Int = 0
    private var triedHlsFallback = false
    private var userPaused = false
    private var useSoftwareVideo = false
    private var bufferMode = 1 // 0 = Fast (3s), 1 = Balanced (8s, default), 2 = Large (15s)
    private var autoRetryCount = 0

    private lateinit var bufferingOverlay: LinearLayout
    private lateinit var titleText: TextView
    private lateinit var statusText: TextView
    private lateinit var controlsBar: LinearLayout
    private lateinit var barTitle: TextView
    private lateinit var channelDrawer: LinearLayout
    private lateinit var drawerDecoderBtn: TextView
    private lateinit var drawerBufferBtn: TextView
    private lateinit var drawerListView: ListView
    private var drawerAdapter: ArrayAdapter<String>? = null

    private val uiHandler = Handler(Looper.getMainLooper())
    private val hideControlsRunnable = Runnable {
        controlsBar.visibility = View.GONE
    }
    private val reconnectRunnable = Runnable {
        rebufferStream("Reconnecting to stream...")
    }
    private val stallWatchdogRunnable = Runnable {
        if (!userPaused && player?.playbackState == Player.STATE_BUFFERING) {
            rebufferStream("Stream stalled — reconnecting...")
        }
    }

    companion object {
        private const val EXTRA_URL = "extra_url"
        private const val EXTRA_NAME = "extra_name"
        private const val EXTRA_URLS = "extra_urls"
        private const val EXTRA_NAMES = "extra_names"
        private const val EXTRA_INDEX = "extra_index"

        @Volatile
        private var activeInstance: PlayerActivity? = null

        fun stopIfRunning() {
            activeInstance?.let { inst ->
                inst.runOnUiThread {
                    inst.releasePlayer()
                    inst.finish()
                }
            }
            activeInstance = null
        }

        fun launch(
            context: Context,
            streamUrl: String,
            channelName: String,
            playlist: List<com.soccertv.app.data.Channel> = emptyList(),
            startIndex: Int = 0
        ) {
            val capped = if (playlist.size > 120) playlist.take(120) else playlist
            val urls = ArrayList(capped.map { it.streamUrl })
            val names = ArrayList(capped.map { it.name })
            val intent = Intent(context, PlayerActivity::class.java).apply {
                putExtra(EXTRA_URL, streamUrl)
                putExtra(EXTRA_NAME, channelName)
                putStringArrayListExtra(EXTRA_URLS, urls)
                putStringArrayListExtra(EXTRA_NAMES, names)
                putExtra(EXTRA_INDEX, startIndex.coerceIn(0, maxOf(0, capped.size - 1)))
            }
            context.startActivity(intent)
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activeInstance = this
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        currentUrl = intent.getStringExtra(EXTRA_URL) ?: ""
        channelName = intent.getStringExtra(EXTRA_NAME) ?: "Live Stream"
        channelUrls = intent.getStringArrayListExtra(EXTRA_URLS) ?: listOf(currentUrl)
        channelNames = intent.getStringArrayListExtra(EXTRA_NAMES) ?: listOf(channelName)
        currentIndex = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, maxOf(0, channelUrls.size - 1))
        if (channelUrls.isEmpty()) {
            channelUrls = listOf(currentUrl)
            channelNames = listOf(channelName)
            currentIndex = 0
        }
        activeUrl = currentUrl

        if (currentUrl.isBlank()) {
            finish()
            return
        }

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        playerView = PlayerView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            useController = false
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
        }
        root.addView(playerView)

        // Centered Buffering Overlay
        bufferingOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 36, 48, 36)
            background = GradientDrawable().apply {
                setColor(Color.argb(215, 15, 23, 42))
                cornerRadius = 24f
                setStroke(2, Color.argb(140, 34, 197, 94))
            }
        }

        val spinner = ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.rgb(34, 197, 94))
        }
        titleText = TextView(this).apply {
            text = channelName
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 6)
        }
        statusText = TextView(this).apply {
            text = "Connecting to stream..."
            setTextColor(Color.rgb(148, 163, 184))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
        }

        bufferingOverlay.addView(spinner)
        bufferingOverlay.addView(titleText)
        bufferingOverlay.addView(statusText)
        root.addView(
            bufferingOverlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        // Bottom Channel Info Bar
        controlsBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(36, 22, 36, 22)
            background = GradientDrawable().apply {
                setColor(Color.argb(200, 11, 17, 32))
            }
            visibility = View.GONE
        }
        barTitle = TextView(this).apply {
            text = formatBarText()
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
        }
        controlsBar.addView(barTitle)
        root.addView(
            controlsBar,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )

        // Left-side Channel Drawer Overlay (opened with DPAD_LEFT)
        val density = resources.displayMetrics.density
        val drawerWidthPx = (360 * density).toInt()
        channelDrawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * density).toInt(), (24 * density).toInt(), (16 * density).toInt(), (24 * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.argb(235, 11, 17, 32))
            }
            visibility = View.GONE
        }
        val drawerHeader = TextView(this).apply {
            text = "Channels (${channelNames.size})"
            setTextColor(Color.rgb(34, 197, 94))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(12, 0, 12, (8 * density).toInt())
        }
        channelDrawer.addView(drawerHeader)

        drawerDecoderBtn = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            isFocusable = true
            isClickable = true
            setPadding((14 * density).toInt(), (10 * density).toInt(), (14 * density).toInt(), (10 * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.argb(255, 22, 32, 50))
                cornerRadius = 12f * density
                setStroke((1.5f * density).toInt(), Color.argb(180, 56, 189, 248))
            }
            setOnClickListener {
                toggleSoftwareVideoDecoder()
                closeDrawer()
            }
            setOnFocusChangeListener { v, hasFocus ->
                (v.background as? GradientDrawable)?.setStroke(
                    ((if (hasFocus) 2.5f else 1.2f) * density).toInt(),
                    if (hasFocus) Color.WHITE else Color.argb(160, 56, 189, 248)
                )
            }
        }
        val decLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (8 * density).toInt() }
        channelDrawer.addView(drawerDecoderBtn, decLp)

        drawerBufferBtn = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            isFocusable = true
            isClickable = true
            setPadding((14 * density).toInt(), (10 * density).toInt(), (14 * density).toInt(), (10 * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.argb(255, 22, 32, 50))
                cornerRadius = 12f * density
                setStroke((1.5f * density).toInt(), Color.argb(180, 34, 197, 94))
            }
            setOnClickListener {
                cycleBufferMode()
                closeDrawer()
            }
            setOnFocusChangeListener { v, hasFocus ->
                (v.background as? GradientDrawable)?.setStroke(
                    ((if (hasFocus) 2.5f else 1.2f) * density).toInt(),
                    if (hasFocus) Color.WHITE else Color.argb(160, 34, 197, 94)
                )
            }
        }
        val bufLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (10 * density).toInt() }
        channelDrawer.addView(drawerBufferBtn, bufLp)

        drawerListView = ListView(this).apply {
            divider = null
            dividerHeight = (4 * density).toInt()
            isFocusable = true
            isFocusableInTouchMode = true
            choiceMode = ListView.CHOICE_MODE_SINGLE
        }
        val adapter = object : ArrayAdapter<String>(
            this,
            android.R.layout.simple_list_item_1,
            channelNames
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val tv = super.getView(position, convertView, parent) as TextView
                val isCurrent = position == currentIndex
                tv.text = if (isCurrent) "▶  ${channelNames[position]}" else channelNames[position]
                tv.setTextColor(if (isCurrent) Color.rgb(34, 197, 94) else Color.WHITE)
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                tv.setPadding(18, 16, 18, 16)
                tv.maxLines = 1
                return tv
            }
        }
        drawerAdapter = adapter
        drawerListView.adapter = adapter
        drawerListView.setOnItemClickListener { _, _, position, _ ->
            jumpToChannel(position)
            closeDrawer()
        }
        channelDrawer.addView(
            drawerListView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        root.addView(
            channelDrawer,
            FrameLayout.LayoutParams(
                drawerWidthPx,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.START
            )
        )

        setContentView(root)

        val prefs = getSharedPreferences("player_prefs", Context.MODE_PRIVATE)
        bufferMode = prefs.getInt("buffer_mode", 1).coerceIn(0, 2)
        useSoftwareVideo = isChannelSoftwarePreferred(currentUrl)
        updateDecoderUi()
        buildAndStartPlayer(activeUrl)
    }

    private fun cycleBufferMode() {
        bufferMode = (bufferMode + 1) % 3
        getSharedPreferences("player_prefs", Context.MODE_PRIVATE)
            .edit()
            .putInt("buffer_mode", bufferMode)
            .apply()
        updateDecoderUi()
        val label = when (bufferMode) {
            0 -> "Fast (3s)"
            2 -> "Large Anti-Buffer (15s)"
            else -> "Balanced (8s)"
        }
        statusText.text = "Buffer: $label — reloading..."
        bufferingOverlay.visibility = View.VISIBLE
        buildAndStartPlayer(activeUrl)
        showControlsTemporarily()
    }

    private fun isChannelSoftwarePreferred(url: String): Boolean {
        val prefs = getSharedPreferences("player_prefs", Context.MODE_PRIVATE)
        val set = prefs.getStringSet("sw_channels", emptySet()) ?: emptySet()
        return url in set
    }

    private fun setChannelSoftwarePreferred(url: String, sw: Boolean) {
        val prefs = getSharedPreferences("player_prefs", Context.MODE_PRIVATE)
        val next = (prefs.getStringSet("sw_channels", emptySet()) ?: emptySet()).toMutableSet()
        if (sw) next.add(url) else next.remove(url)
        prefs.edit().putStringSet("sw_channels", next).apply()
    }

    private fun updateDecoderUi() {
        val modeText = if (useSoftwareVideo) "SW (Color Fix)" else "HW (Fast)"
        val nextAction = if (useSoftwareVideo) "Switch to HW" else "Switch to SW (Fix Blue Tint)"
        drawerDecoderBtn.text = "Decoder: $modeText  •  $nextAction"
        val bufLabel = when (bufferMode) {
            0 -> "Fast (3s)"
            2 -> "Large (15s)"
            else -> "Balanced (8s)"
        }
        drawerBufferBtn.text = "Buffer: $bufLabel  •  Tap to change"
        barTitle.text = formatBarText()
    }

    private fun toggleSoftwareVideoDecoder() {
        useSoftwareVideo = !useSoftwareVideo
        setChannelSoftwarePreferred(currentUrl, useSoftwareVideo)
        updateDecoderUi()
        val msg = if (useSoftwareVideo) "Switching to Software video (color fix)..." else "Switching to Hardware video..."
        statusText.text = msg
        bufferingOverlay.visibility = View.VISIBLE
        buildAndStartPlayer(activeUrl)
        showControlsTemporarily()
    }

    @OptIn(UnstableApi::class)
    private fun buildAndStartPlayer(url: String) {
        releasePlayer()

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("VLC/3.0.18 LibVLC/3.0.18")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10000)
            .setReadTimeoutMs(10000)

        val renderersFactory = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
            .apply {
                if (useSoftwareVideo) {
                    setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                        val all = MediaCodecSelector.DEFAULT.getDecoderInfos(
                            mimeType,
                            requiresSecureDecoder,
                            requiresTunnelingDecoder
                        )
                        if (mimeType.startsWith("video/", ignoreCase = true)) {
                            val sw = all.filter {
                                it.softwareOnly ||
                                    it.name.startsWith("OMX.google.", ignoreCase = true) ||
                                    it.name.startsWith("c2.android.", ignoreCase = true)
                            }
                            sw.ifEmpty { all }
                        } else {
                            all
                        }
                    }
                }
            }

        val (minBuf, maxBuf, startBuf, rebufBuf) = when (bufferMode) {
            0 -> intArrayOf(3000, 15000, 1200, 2000)    // Fast zapping
            2 -> intArrayOf(15000, 50000, 3500, 6000)   // Large anti-buffer cushion
            else -> intArrayOf(8000, 30000, 2000, 4000) // Balanced default
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minBuf, maxBuf, startBuf, rebufBuf)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .setLoadControl(loadControl)
            .build()

        player = exoPlayer
        playerView.player = exoPlayer

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        if (!userPaused) {
                            statusText.text = if (exoPlayer.currentPosition > 0L) "Buffering..." else "Connecting to stream..."
                            bufferingOverlay.visibility = View.VISIBLE
                            uiHandler.removeCallbacks(stallWatchdogRunnable)
                            uiHandler.postDelayed(stallWatchdogRunnable, 12_000L)
                        }
                    }
                    Player.STATE_READY -> {
                        autoRetryCount = 0
                        uiHandler.removeCallbacks(stallWatchdogRunnable)
                        bufferingOverlay.visibility = View.GONE
                        showControlsTemporarily()
                    }
                    Player.STATE_ENDED -> {
                        uiHandler.removeCallbacks(stallWatchdogRunnable)
                        if (!userPaused) {
                            statusText.text = "Stream interrupted — reconnecting..."
                            bufferingOverlay.visibility = View.VISIBLE
                            uiHandler.removeCallbacks(reconnectRunnable)
                            uiHandler.postDelayed(reconnectRunnable, 1500L)
                        }
                    }
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                uiHandler.removeCallbacks(stallWatchdogRunnable)
                if (!triedHlsFallback && activeUrl.endsWith(".ts", ignoreCase = true)) {
                    triedHlsFallback = true
                    activeUrl = activeUrl.dropLast(3) + ".m3u8"
                    statusText.text = "Retrying stream (HLS)..."
                    bufferingOverlay.visibility = View.VISIBLE
                    playUrl(activeUrl)
                } else if (autoRetryCount < 5 && !userPaused) {
                    autoRetryCount++
                    val waitMs = (autoRetryCount * 1500L).coerceAtMost(5000L)
                    statusText.text = "Connection dropped — reconnecting ($autoRetryCount/5)..."
                    bufferingOverlay.visibility = View.VISIBLE
                    uiHandler.removeCallbacks(reconnectRunnable)
                    uiHandler.postDelayed(reconnectRunnable, waitMs)
                } else {
                    bufferingOverlay.visibility = View.GONE
                    Toast.makeText(
                        this@PlayerActivity,
                        "Playback error: ${error.errorCodeName}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        })

        playUrl(url)
    }

    private fun formatBarText(): String {
        val pos = if (channelUrls.size > 1) " (${currentIndex + 1}/${channelUrls.size})" else ""
        val dec = if (useSoftwareVideo) "[SW]" else "[HW]"
        return "$channelName$pos $dec  •  LEFT: Channels  •  MENU: HW/SW  •  UP/DOWN: Switch  •  OK: Pause"
    }

    private fun openDrawer() {
        drawerAdapter?.notifyDataSetChanged()
        channelDrawer.visibility = View.VISIBLE
        drawerListView.setSelection(currentIndex)
        drawerListView.requestFocus()
    }

    private fun closeDrawer() {
        channelDrawer.visibility = View.GONE
    }

    private fun jumpToChannel(index: Int) {
        if (channelUrls.isEmpty()) return
        currentIndex = index.coerceIn(0, channelUrls.size - 1)
        currentUrl = channelUrls[currentIndex]
        activeUrl = currentUrl
        channelName = channelNames.getOrElse(currentIndex) { "Channel ${currentIndex + 1}" }
        triedHlsFallback = false
        autoRetryCount = 0
        val desiredSw = isChannelSoftwarePreferred(currentUrl)
        titleText.text = channelName
        drawerAdapter?.notifyDataSetChanged()
        if (desiredSw != useSoftwareVideo) {
            useSoftwareVideo = desiredSw
            updateDecoderUi()
            statusText.text = "Switching channel..."
            bufferingOverlay.visibility = View.VISIBLE
            buildAndStartPlayer(activeUrl)
        } else {
            updateDecoderUi()
            rebufferStream("Switching channel...")
        }
        showControlsTemporarily()
    }

    private fun switchChannel(delta: Int) {
        if (channelUrls.size <= 1) {
            rebufferStream("Re-buffering stream...")
            return
        }
        val next = (currentIndex + delta + channelUrls.size) % channelUrls.size
        jumpToChannel(next)
    }

    private fun rebufferStream(message: String = "Re-buffering stream...") {
        userPaused = false
        statusText.text = message
        bufferingOverlay.visibility = View.VISIBLE
        playUrl(activeUrl)
    }

    private fun playUrl(url: String) {
        val exo = player ?: return
        exo.setMediaItem(MediaItem.fromUri(url))
        exo.prepare()
        exo.playWhenReady = true
    }

    private fun showControlsTemporarily() {
        controlsBar.visibility = View.VISIBLE
        uiHandler.removeCallbacks(hideControlsRunnable)
        uiHandler.postDelayed(hideControlsRunnable, 4000L)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (channelDrawer.visibility == View.VISIBLE) {
            when (keyCode) {
                KeyEvent.KEYCODE_BACK,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    closeDrawer()
                    return true
                }
            }
            return super.onKeyDown(keyCode, event)
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                openDrawer()
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                player?.let { exo ->
                    if (exo.isPlaying) {
                        userPaused = true
                        exo.pause()
                    } else {
                        userPaused = false
                        statusText.text = "Resuming..."
                        bufferingOverlay.visibility = View.VISIBLE
                        exo.play()
                    }
                }
                showControlsTemporarily()
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_CHANNEL_UP -> {
                switchChannel(1)
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                switchChannel(-1)
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                rebufferStream("Re-buffering stream...")
                showControlsTemporarily()
                return true
            }
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_INFO -> {
                toggleSoftwareVideoDecoder()
                return true
            }
            KeyEvent.KEYCODE_BACK -> {
                releasePlayer()
                finish()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun releasePlayer() {
        uiHandler.removeCallbacksAndMessages(null)
        player?.let { exo ->
            runCatching {
                exo.playWhenReady = false
                exo.stop()
                exo.clearMediaItems()
                exo.release()
            }
        }
        player = null
    }

    override fun onPause() {
        super.onPause()
        uiHandler.removeCallbacks(reconnectRunnable)
        player?.pause()
    }

    override fun onStop() {
        super.onStop()
        // Never leave background audio/video playing when leaving the player or pressing Home
        releasePlayer()
        if (!isFinishing) {
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        releasePlayer()
        if (activeInstance === this) {
            activeInstance = null
        }
    }
}
