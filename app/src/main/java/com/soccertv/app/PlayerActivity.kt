package com.soccertv.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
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
import androidx.media3.effect.RgbMatrix
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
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
    private var useColorFix = false
    private var bufferMode = 1 // 0 = Fast (3s), 1 = Balanced (8s, default), 2 = Large (15s)
    private var autoRetryCount = 0

    private lateinit var bufferingOverlay: LinearLayout
    private lateinit var titleText: TextView
    private lateinit var statusText: TextView

    // Brief non-interactive info strip (shown on channel zap)
    private lateinit var infoToastBar: LinearLayout
    private lateinit var infoToastTitle: TextView
    private lateinit var infoToastHint: TextView

    // Interactive bottom control bar (opened on OK)
    private lateinit var controlsBar: LinearLayout
    private lateinit var barChannelTitle: TextView
    private lateinit var barMetaText: TextView
    private lateinit var btnPlayPause: TextView
    private lateinit var btnChannels: TextView
    private lateinit var btnColorFix: TextView
    private lateinit var btnBuffer: TextView
    private lateinit var btnReload: TextView

    // Clean left-side channel drawer (opened on LEFT or Channels button)
    private lateinit var channelDrawer: LinearLayout
    private lateinit var drawerListView: ListView
    private var drawerAdapter: ArrayAdapter<String>? = null

    private val uiHandler = Handler(Looper.getMainLooper())
    private val hideInfoToastRunnable = Runnable {
        infoToastBar.visibility = View.GONE
    }
    private val hideControlsRunnable = Runnable {
        closeControlsBar()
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
        private const val TAG = "JogaPlayer"
        private const val EXTRA_URL = "extra_url"
        private const val EXTRA_NAME = "extra_name"
        private const val EXTRA_URLS = "extra_urls"
        private const val EXTRA_NAMES = "extra_names"
        private const val EXTRA_INDEX = "extra_index"

        // Exact BT.709 Cb <-> Cr (NV12 <-> NV21) chroma-swap inverse matrix (OpenGL 4x4 column-major).
        // Fixes MediaTek Fire TV HEVC blue-skin / Smurf color inversion on GPU at full frame rate.
        private val UV_SWAP_BT709_MATRIX = floatArrayOf(
            0.0322f,  0.1726f,  1.1404f, 0f,
            0.1082f,  0.9807f, -0.1275f, 0f,
            0.8596f, -0.1533f, -0.0129f, 0f,
            0f,       0f,       0f,      1f
        )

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

        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        playerView = PlayerView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            useController = false
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
        }
        root.addView(playerView)

        // Centered Buffering Overlay
        bufferingOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(22), dp(28), dp(22))
            background = GradientDrawable().apply {
                setColor(Color.argb(215, 15, 23, 42))
                cornerRadius = 16f * density
                setStroke(dp(1), Color.argb(140, 34, 197, 94))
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
            setPadding(0, dp(12), 0, dp(4))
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

        // Lightweight Non-Interactive Info Strip (shown briefly on channel zap)
        infoToastBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(24), dp(14), dp(24), dp(14))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(10, 8, 13, 24), Color.argb(225, 8, 13, 24))
            )
            visibility = View.GONE
        }
        infoToastTitle = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
        }
        infoToastHint = TextView(this).apply {
            setTextColor(Color.rgb(148, 163, 184))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.END
        }
        infoToastBar.addView(
            infoToastTitle,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        infoToastBar.addView(
            infoToastHint,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        root.addView(
            infoToastBar,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )

        // Interactive Bottom Control Bar (opened on OK button)
        controlsBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(18), dp(28), dp(22))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(215, 10, 15, 28), Color.argb(245, 7, 11, 20))
            )
            visibility = View.GONE
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        barChannelTitle = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
        }
        barMetaText = TextView(this).apply {
            setTextColor(Color.rgb(148, 163, 184))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.END
        }
        headerRow.addView(
            barChannelTitle,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        headerRow.addView(
            barMetaText,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        controlsBar.addView(
            headerRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
        )

        val pillsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun makeControlPill(accentColor: Int, onClickAction: () -> Unit): TextView {
            val pill = TextView(this).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isFocusable = true
                isClickable = true
                setPadding(dp(18), dp(10), dp(18), dp(10))
                tag = accentColor
                background = buildPillDrawable(density, focused = false, active = false, accentColor = accentColor)
                setOnClickListener {
                    scheduleHideControls()
                    onClickAction()
                }
                setOnFocusChangeListener { v, hasFocus ->
                    if (hasFocus) scheduleHideControls()
                    refreshPillVisual(v as TextView, density)
                }
            }
            return pill
        }

        btnPlayPause = makeControlPill(Color.rgb(34, 197, 94)) {
            togglePlayPause()
        }
        btnChannels = makeControlPill(Color.rgb(148, 163, 184)) {
            closeControlsBar()
            openDrawer()
        }
        btnColorFix = makeControlPill(Color.rgb(56, 189, 248)) {
            toggleColorFix()
        }
        btnBuffer = makeControlPill(Color.rgb(34, 197, 94)) {
            cycleBufferMode()
        }
        btnReload = makeControlPill(Color.rgb(148, 163, 184)) {
            rebufferStream("Reloading stream...")
            closeControlsBar()
        }

        val pills = listOf(btnPlayPause, btnChannels, btnColorFix, btnBuffer, btnReload)
        pills.forEachIndexed { idx, pill ->
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                if (idx < pills.lastIndex) rightMargin = dp(10)
            }
            pillsRow.addView(pill, lp)
        }
        controlsBar.addView(
            pillsRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        root.addView(
            controlsBar,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )

        // Clean Left-side Channel Drawer Overlay (opened with DPAD_LEFT — channels only)
        val drawerWidthPx = dp(340)
        channelDrawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(16), dp(24))
            background = GradientDrawable().apply {
                setColor(Color.argb(238, 11, 17, 32))
            }
            visibility = View.GONE
        }
        val drawerHeader = TextView(this).apply {
            text = "Channels (${channelNames.size})"
            setTextColor(Color.rgb(34, 197, 94))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), 0, dp(8), dp(12))
        }
        channelDrawer.addView(drawerHeader)

        drawerListView = ListView(this).apply {
            divider = null
            dividerHeight = dp(4)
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
                tv.setPadding(dp(12), dp(11), dp(12), dp(11))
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
        useColorFix = isChannelColorFixEnabled(currentUrl)
        updateControlsUi()
        buildAndStartPlayer(activeUrl)
    }

    private fun buildPillDrawable(
        density: Float,
        focused: Boolean,
        active: Boolean,
        accentColor: Int
    ): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = 22f * density
            val bg = when {
                focused -> Color.argb(255, 36, 52, 78)
                active -> Color.argb(70, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                else -> Color.argb(220, 20, 29, 46)
            }
            setColor(bg)
            val strokeW = ((if (focused) 2.5f else 1.2f) * density).toInt()
            val strokeC = when {
                focused -> Color.WHITE
                active -> accentColor
                else -> Color.argb(120, 100, 116, 139)
            }
            setStroke(strokeW, strokeC)
        }
    }

    private fun refreshPillVisual(pill: TextView, density: Float = resources.displayMetrics.density) {
        val accent = (pill.tag as? Int) ?: Color.rgb(34, 197, 94)
        val active = (pill === btnColorFix && useColorFix) ||
            (pill === btnBuffer && bufferMode != 1) ||
            (pill === btnPlayPause && userPaused)
        pill.background = buildPillDrawable(density, pill.isFocused, active, accent)
    }

    private fun bufferShortLabel(): String = when (bufferMode) {
        0 -> "Fast (3s)"
        2 -> "Large (15s)"
        else -> "Balanced (8s)"
    }

    private fun updateControlsUi() {
        val pos = if (channelUrls.size > 1) " (${currentIndex + 1}/${channelUrls.size})" else ""
        barChannelTitle.text = "$channelName$pos"
        val badges = buildList {
            if (useColorFix) add("Color Fix ON")
            add("Buffer: ${bufferShortLabel()}")
            add("UP/DOWN: Zap • BACK: Hide")
        }.joinToString("  •  ")
        barMetaText.text = badges

        infoToastTitle.text = "$channelName$pos" + if (useColorFix) "  [Color Fix]" else ""
        infoToastHint.text = "OK: Controls  •  LEFT: Channels  •  UP/DOWN: Switch"

        btnPlayPause.text = if (userPaused) "▶  Play" else "⏸  Pause"
        btnChannels.text = "☰  Channels (${channelNames.size})"
        btnColorFix.text = if (useColorFix) "Color Fix: ON" else "Color Fix: OFF"
        btnBuffer.text = "Buffer: ${bufferShortLabel()}"
        btnReload.text = "↻  Reload"

        val density = resources.displayMetrics.density
        listOf(btnPlayPause, btnChannels, btnColorFix, btnBuffer, btnReload).forEach {
            refreshPillVisual(it, density)
        }
    }

    private fun openControlsBar() {
        closeDrawer()
        infoToastBar.visibility = View.GONE
        updateControlsUi()
        controlsBar.visibility = View.VISIBLE
        btnPlayPause.requestFocus()
        scheduleHideControls()
    }

    private fun closeControlsBar() {
        uiHandler.removeCallbacks(hideControlsRunnable)
        controlsBar.visibility = View.GONE
    }

    private fun scheduleHideControls() {
        uiHandler.removeCallbacks(hideControlsRunnable)
        uiHandler.postDelayed(hideControlsRunnable, 6000L)
    }

    private fun showInfoToastBriefly() {
        if (controlsBar.visibility == View.VISIBLE || channelDrawer.visibility == View.VISIBLE) return
        updateControlsUi()
        infoToastBar.visibility = View.VISIBLE
        uiHandler.removeCallbacks(hideInfoToastRunnable)
        uiHandler.postDelayed(hideInfoToastRunnable, 3500L)
    }

    private fun togglePlayPause() {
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
        updateControlsUi()
    }

    private fun cycleBufferMode() {
        bufferMode = (bufferMode + 1) % 3
        getSharedPreferences("player_prefs", Context.MODE_PRIVATE)
            .edit()
            .putInt("buffer_mode", bufferMode)
            .apply()
        updateControlsUi()
        statusText.text = "Buffer: ${bufferShortLabel()} — reloading..."
        bufferingOverlay.visibility = View.VISIBLE
        buildAndStartPlayer(activeUrl)
    }

    private fun isChannelColorFixEnabled(url: String): Boolean {
        val prefs = getSharedPreferences("player_prefs", Context.MODE_PRIVATE)
        val set = prefs.getStringSet("color_fix_channels", emptySet()) ?: emptySet()
        return url in set
    }

    private fun setChannelColorFixEnabled(url: String, enabled: Boolean) {
        val prefs = getSharedPreferences("player_prefs", Context.MODE_PRIVATE)
        val next = (prefs.getStringSet("color_fix_channels", emptySet()) ?: emptySet()).toMutableSet()
        if (enabled) next.add(url) else next.remove(url)
        prefs.edit().putStringSet("color_fix_channels", next).apply()
    }

    private fun toggleColorFix() {
        useColorFix = !useColorFix
        setChannelColorFixEnabled(currentUrl, useColorFix)
        updateControlsUi()
        Log.i(TAG, "Color Fix toggled -> $useColorFix for $channelName")
        statusText.text = if (useColorFix) "Applying GPU Color Fix..." else "Disabling Color Fix..."
        bufferingOverlay.visibility = View.VISIBLE
        buildAndStartPlayer(activeUrl)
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

        if (useColorFix) {
            runCatching {
                exoPlayer.setVideoEffects(
                    listOf(RgbMatrix { _, _ -> UV_SWAP_BT709_MATRIX })
                )
            }.onFailure { err ->
                Log.w(TAG, "Failed to attach GPU Color Fix effect", err)
            }
        }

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
                        showInfoToastBriefly()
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

    private fun openDrawer() {
        closeControlsBar()
        infoToastBar.visibility = View.GONE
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
        userPaused = false
        val desiredColorFix = isChannelColorFixEnabled(currentUrl)
        titleText.text = channelName
        drawerAdapter?.notifyDataSetChanged()
        if (desiredColorFix != useColorFix) {
            useColorFix = desiredColorFix
            updateControlsUi()
            statusText.text = "Switching channel..."
            bufferingOverlay.visibility = View.VISIBLE
            buildAndStartPlayer(activeUrl)
        } else {
            updateControlsUi()
            rebufferStream("Switching channel...")
        }
        showInfoToastBriefly()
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

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (controlsBar.visibility == View.VISIBLE && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BACK,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    closeControlsBar()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    scheduleHideControls()
                    return super.dispatchKeyEvent(event)
                }
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER -> {
                    scheduleHideControls()
                    return super.dispatchKeyEvent(event)
                }
            }
        }
        return super.dispatchKeyEvent(event)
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

        if (controlsBar.visibility == View.VISIBLE) {
            return super.onKeyDown(keyCode, event)
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_INFO -> {
                openControlsBar()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                togglePlayPause()
                showInfoToastBriefly()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                openDrawer()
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
                showInfoToastBriefly()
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
