package com.soccertv.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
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
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.effect.RgbMatrix
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.load

class PlayerActivity : ComponentActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private var currentUrl: String = ""
    private var activeUrl: String = ""
    private var channelName: String = ""
    private var channelLogo: String = ""
    private var channelUrls: List<String> = emptyList()
    private var channelNames: List<String> = emptyList()
    private var channelLogos: List<String> = emptyList()
    private var currentIndex: Int = 0
    private var triedHlsFallback = false
    private var userPaused = false
    private var useColorFix = false
    private var bufferMode = 1 // 0 = Fast (3s), 1 = Balanced (8s, default), 2 = Large (15s)
    private var aspectMode = 0 // 0 = Fit, 1 = Fill, 2 = Zoom
    private var autoRetryCount = 0
    private var streamSpecBadge: String = ""

    private lateinit var bufferingOverlay: LinearLayout
    private lateinit var bufferLogoView: ImageView
    private lateinit var titleText: TextView
    private lateinit var statusText: TextView

    // Translucent non-interactive info strip (shown briefly on channel zap)
    private lateinit var infoToastBar: LinearLayout
    private lateinit var infoToastLogo: ImageView
    private lateinit var infoToastTitle: TextView
    private lateinit var infoToastSpec: TextView
    private lateinit var infoToastHint: TextView

    // TiviMate-inspired translucent bottom control panel (opened on OK)
    private lateinit var controlsBar: LinearLayout
    private lateinit var barLogoView: ImageView
    private lateinit var barChannelTitle: TextView
    private lateinit var barMetaText: TextView
    private lateinit var btnPlayPause: TextView
    private lateinit var btnChannels: TextView
    private lateinit var btnColorFix: TextView
    private lateinit var btnBuffer: TextView
    private lateinit var btnAspect: TextView
    private lateinit var btnReload: TextView

    // TiviMate-inspired translucent left channel drawer (opened on LEFT or Channels button)
    private lateinit var channelDrawer: LinearLayout
    private lateinit var drawerListView: ListView
    private var drawerAdapter: BaseAdapter? = null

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
        private const val EXTRA_LOGO = "extra_logo"
        private const val EXTRA_URLS = "extra_urls"
        private const val EXTRA_NAMES = "extra_names"
        private const val EXTRA_LOGOS = "extra_logos"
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
            val safeIdx = startIndex.coerceIn(0, maxOf(0, capped.size - 1))
            val urls = ArrayList(capped.map { it.streamUrl })
            val names = ArrayList(capped.map { it.name })
            val logos = ArrayList(capped.map { it.logoUrl })
            val initialLogo = capped.getOrNull(safeIdx)?.logoUrl ?: ""
            val intent = Intent(context, PlayerActivity::class.java).apply {
                putExtra(EXTRA_URL, streamUrl)
                putExtra(EXTRA_NAME, channelName)
                putExtra(EXTRA_LOGO, initialLogo)
                putStringArrayListExtra(EXTRA_URLS, urls)
                putStringArrayListExtra(EXTRA_NAMES, names)
                putStringArrayListExtra(EXTRA_LOGOS, logos)
                putExtra(EXTRA_INDEX, safeIdx)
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
        channelLogo = intent.getStringExtra(EXTRA_LOGO) ?: ""
        channelUrls = intent.getStringArrayListExtra(EXTRA_URLS) ?: listOf(currentUrl)
        channelNames = intent.getStringArrayListExtra(EXTRA_NAMES) ?: listOf(channelName)
        channelLogos = intent.getStringArrayListExtra(EXTRA_LOGOS) ?: List(channelUrls.size) { channelLogo }
        currentIndex = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, maxOf(0, channelUrls.size - 1))
        if (channelUrls.isEmpty()) {
            channelUrls = listOf(currentUrl)
            channelNames = listOf(channelName)
            channelLogos = listOf(channelLogo)
            currentIndex = 0
        }
        channelLogo = channelLogos.getOrElse(currentIndex) { channelLogo }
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

        // Centered Translucent Buffering Card (with channel logo)
        bufferingOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(20), dp(28), dp(20))
            background = GradientDrawable().apply {
                setColor(Color.argb(188, 10, 16, 28)) // ~74% translucent dark glass
                cornerRadius = 18f * density
                setStroke(dp(1), Color.argb(95, 255, 255, 255))
            }
        }
        bufferLogoView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.argb(36, 255, 255, 255))
                cornerRadius = 10f * density
            }
            visibility = View.GONE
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
            setPadding(0, dp(10), 0, dp(4))
        }
        statusText = TextView(this).apply {
            text = "Connecting to stream..."
            setTextColor(Color.rgb(186, 198, 214))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
        }
        bufferingOverlay.addView(
            bufferLogoView,
            LinearLayout.LayoutParams(dp(76), dp(48)).apply { bottomMargin = dp(10) }
        )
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

        // TiviMate-Style Translucent Zap Info Strip (shown briefly on channel switch)
        infoToastBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(26), dp(22), dp(26), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.argb(0, 6, 10, 18),
                    Color.argb(150, 6, 10, 18),
                    Color.argb(205, 6, 10, 18)
                )
            )
            visibility = View.GONE
        }
        infoToastLogo = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(6), dp(4), dp(6), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.argb(38, 255, 255, 255))
                cornerRadius = 10f * density
                setStroke(dp(1), Color.argb(45, 255, 255, 255))
            }
            visibility = View.GONE
        }
        val toastTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        infoToastTitle = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        infoToastSpec = TextView(this).apply {
            setTextColor(Color.rgb(134, 239, 172))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
        }
        toastTextCol.addView(infoToastTitle)
        toastTextCol.addView(infoToastSpec)

        infoToastHint = TextView(this).apply {
            setTextColor(Color.argb(200, 226, 232, 240))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.END
        }
        infoToastBar.addView(
            infoToastLogo,
            LinearLayout.LayoutParams(dp(58), dp(38)).apply { rightMargin = dp(14) }
        )
        infoToastBar.addView(
            toastTextCol,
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

        // TiviMate-Style Translucent Bottom Control Panel (opened on OK button)
        controlsBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(26), dp(28), dp(22))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.argb(0, 6, 10, 18),
                    Color.argb(165, 8, 13, 24),
                    Color.argb(215, 7, 11, 20) // ~84% at bottom edge, fading smoothly into live video
                )
            )
            visibility = View.GONE
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        barLogoView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(6), dp(4), dp(6), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.argb(40, 255, 255, 255))
                cornerRadius = 10f * density
                setStroke(dp(1), Color.argb(55, 255, 255, 255))
            }
            visibility = View.GONE
        }
        val barTitleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        barChannelTitle = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        barMetaText = TextView(this).apply {
            setTextColor(Color.argb(215, 203, 213, 225))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        barTitleCol.addView(barChannelTitle)
        barTitleCol.addView(barMetaText)

        headerRow.addView(
            barLogoView,
            LinearLayout.LayoutParams(dp(64), dp(42)).apply { rightMargin = dp(14) }
        )
        headerRow.addView(
            barTitleCol,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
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
            return TextView(this).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isFocusable = true
                isClickable = true
                setPadding(dp(16), dp(9), dp(16), dp(9))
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
        btnAspect = makeControlPill(Color.rgb(168, 85, 247)) {
            cycleAspectMode()
        }
        btnReload = makeControlPill(Color.rgb(148, 163, 184)) {
            rebufferStream("Reloading stream...")
            closeControlsBar()
        }

        val pills = listOf(btnPlayPause, btnChannels, btnColorFix, btnBuffer, btnAspect, btnReload)
        pills.forEachIndexed { idx, pill ->
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                if (idx < pills.lastIndex) rightMargin = dp(8)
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

        // TiviMate-Style Translucent Left Channel Drawer (overlay mode — video visible behind)
        val drawerWidthPx = dp(370)
        channelDrawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(14), dp(20))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    Color.argb(208, 7, 11, 20), // ~81% on far left
                    Color.argb(176, 9, 14, 26), // ~69% across list (matches TiviMate #B3000000 overlay)
                    Color.argb(135, 9, 14, 26)  // soft translucent edge melting into live video
                )
            )
            visibility = View.GONE
        }
        val drawerHeader = TextView(this).apply {
            text = "Channels (${channelNames.size})"
            setTextColor(Color.rgb(34, 197, 94))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), 0, dp(10), dp(12))
        }
        channelDrawer.addView(drawerHeader)

        drawerListView = ListView(this).apply {
            divider = null
            dividerHeight = dp(4)
            isFocusable = true
            isFocusableInTouchMode = true
            choiceMode = ListView.CHOICE_MODE_SINGLE
            selector = StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_focused),
                    GradientDrawable().apply {
                        setColor(Color.argb(56, 255, 255, 255))
                        cornerRadius = 12f * density
                        setStroke(dp(2), Color.argb(220, 56, 189, 248))
                    }
                )
                addState(
                    intArrayOf(android.R.attr.state_selected),
                    GradientDrawable().apply {
                        setColor(Color.argb(50, 255, 255, 255))
                        cornerRadius = 12f * density
                        setStroke(dp(2), Color.argb(210, 56, 189, 248))
                    }
                )
                addState(intArrayOf(), GradientDrawable().apply { setColor(Color.TRANSPARENT) })
            }
        }

        val adapter = object : BaseAdapter() {
            override fun getCount(): Int = channelNames.size
            override fun getItem(position: Int): Any = channelNames[position]
            override fun getItemId(position: Int): Long = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row: LinearLayout
                val logoImg: ImageView
                val fallbackTv: TextView
                val nameTv: TextView
                val liveDot: TextView

                if (convertView is LinearLayout && convertView.tag is RowHolder) {
                    row = convertView
                    val h = convertView.tag as RowHolder
                    logoImg = h.logoImg
                    fallbackTv = h.fallbackTv
                    nameTv = h.nameTv
                    liveDot = h.liveDot
                } else {
                    row = LinearLayout(this@PlayerActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(10), dp(8), dp(12), dp(8))
                    }
                    val logoBox = FrameLayout(this@PlayerActivity).apply {
                        background = GradientDrawable().apply {
                            setColor(Color.argb(34, 255, 255, 255))
                            cornerRadius = 8f * density
                        }
                    }
                    logoImg = ImageView(this@PlayerActivity).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        setPadding(dp(4), dp(3), dp(4), dp(3))
                    }
                    fallbackTv = TextView(this@PlayerActivity).apply {
                        text = "TV"
                        setTextColor(Color.argb(170, 203, 213, 225))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                    }
                    logoBox.addView(
                        fallbackTv,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                    logoBox.addView(
                        logoImg,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )

                    nameTv = TextView(this@PlayerActivity).apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    liveDot = TextView(this@PlayerActivity).apply {
                        text = "▶"
                        setTextColor(Color.rgb(34, 197, 94))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        typeface = Typeface.DEFAULT_BOLD
                    }

                    row.addView(
                        logoBox,
                        LinearLayout.LayoutParams(dp(44), dp(30)).apply { rightMargin = dp(10) }
                    )
                    row.addView(
                        nameTv,
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    )
                    row.addView(
                        liveDot,
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { leftMargin = dp(6) }
                    )
                    row.tag = RowHolder(logoImg, fallbackTv, nameTv, liveDot)
                }

                val isCurrent = position == currentIndex
                val chName = channelNames[position]
                val logoUrl = channelLogos.getOrNull(position).orEmpty()

                row.background = GradientDrawable().apply {
                    cornerRadius = 12f * density
                    if (isCurrent) {
                        setColor(Color.argb(56, 34, 197, 94))
                        setStroke(dp(1), Color.argb(155, 34, 197, 94))
                    } else {
                        setColor(Color.argb(24, 255, 255, 255))
                    }
                }
                nameTv.text = chName
                nameTv.setTextColor(if (isCurrent) Color.rgb(134, 239, 172) else Color.WHITE)
                nameTv.typeface = if (isCurrent) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                liveDot.visibility = if (isCurrent) View.VISIBLE else View.GONE

                if (logoUrl.isNotBlank()) {
                    fallbackTv.visibility = View.GONE
                    logoImg.visibility = View.VISIBLE
                    logoImg.load(logoUrl) {
                        crossfade(false)
                        size(128, 96)
                        listener(
                            onError = { _, _ ->
                                logoImg.visibility = View.GONE
                                fallbackTv.visibility = View.VISIBLE
                            }
                        )
                    }
                } else {
                    logoImg.setImageDrawable(null)
                    logoImg.visibility = View.GONE
                    fallbackTv.visibility = View.VISIBLE
                }

                return row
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
        aspectMode = prefs.getInt("aspect_mode", 0).coerceIn(0, 2)
        useColorFix = isChannelColorFixEnabled(currentUrl)
        applyAspectMode()
        updateCurrentChannelLogos()
        updateControlsUi()
        buildAndStartPlayer(activeUrl)
    }

    private data class RowHolder(
        val logoImg: ImageView,
        val fallbackTv: TextView,
        val nameTv: TextView,
        val liveDot: TextView
    )

    private fun updateCurrentChannelLogos() {
        val logo = channelLogo.trim()
        listOf(bufferLogoView, infoToastLogo, barLogoView).forEach { img ->
            if (logo.isNotBlank()) {
                img.visibility = View.VISIBLE
                img.load(logo) {
                    crossfade(true)
                    size(160, 110)
                    listener(onError = { _, _ -> img.visibility = View.GONE })
                }
            } else {
                img.setImageDrawable(null)
                img.visibility = View.GONE
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun applyAspectMode() {
        playerView.resizeMode = when (aspectMode) {
            1 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
    }

    private fun aspectLabel(): String = when (aspectMode) {
        1 -> "Fill"
        2 -> "Zoom"
        else -> "Fit"
    }

    private fun cycleAspectMode() {
        aspectMode = (aspectMode + 1) % 3
        getSharedPreferences("player_prefs", Context.MODE_PRIVATE)
            .edit()
            .putInt("aspect_mode", aspectMode)
            .apply()
        applyAspectMode()
        updateControlsUi()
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
                focused -> Color.argb(95, 255, 255, 255) // frosted white glass focus (TiviMate style)
                active -> Color.argb(72, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                else -> Color.argb(38, 255, 255, 255) // subtle translucent pill
            }
            setColor(bg)
            val strokeW = ((if (focused) 2.2f else 1.0f) * density).toInt()
            val strokeC = when {
                focused -> Color.WHITE
                active -> accentColor
                else -> Color.argb(70, 255, 255, 255)
            }
            setStroke(strokeW, strokeC)
        }
    }

    private fun refreshPillVisual(pill: TextView, density: Float = resources.displayMetrics.density) {
        val accent = (pill.tag as? Int) ?: Color.rgb(34, 197, 94)
        val active = (pill === btnColorFix && useColorFix) ||
            (pill === btnBuffer && bufferMode != 1) ||
            (pill === btnAspect && aspectMode != 0) ||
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
        val metaParts = buildList {
            if (streamSpecBadge.isNotBlank()) add(streamSpecBadge)
            if (useColorFix) add("Color Fix ON")
            add("Buffer: ${bufferShortLabel()}")
            add("UP/DOWN: Zap • BACK: Hide")
        }
        barMetaText.text = metaParts.joinToString("  •  ")

        infoToastTitle.text = "$channelName$pos" + if (useColorFix) "  [Color Fix]" else ""
        if (streamSpecBadge.isNotBlank()) {
            infoToastSpec.text = streamSpecBadge
            infoToastSpec.visibility = View.VISIBLE
        } else {
            infoToastSpec.visibility = View.GONE
        }
        infoToastHint.text = "OK: Controls  •  LEFT: Channels  •  UP/DOWN: Switch"

        btnPlayPause.text = if (userPaused) "▶ Play" else "⏸ Pause"
        btnChannels.text = "☰ Channels (${channelNames.size})"
        btnColorFix.text = if (useColorFix) "Color Fix: ON" else "Color Fix: OFF"
        btnBuffer.text = "Buffer: ${bufferShortLabel()}"
        btnAspect.text = "Aspect: ${aspectLabel()}"
        btnReload.text = "↻ Reload"

        val density = resources.displayMetrics.density
        listOf(btnPlayPause, btnChannels, btnColorFix, btnBuffer, btnAspect, btnReload).forEach {
            refreshPillVisual(it, density)
        }
    }

    @OptIn(UnstableApi::class)
    private fun refreshStreamSpecBadge(exo: ExoPlayer) {
        val vf = exo.videoFormat
        val parts = mutableListOf<String>()
        if (vf != null && vf.height > 0) {
            val res = when {
                vf.height >= 2100 -> "4K"
                vf.height >= 1000 -> "1080p"
                vf.height >= 700 -> "720p"
                else -> "${vf.height}p"
            }
            parts.add(res)
            if (vf.frameRate > 1f) {
                parts.add("${Math.round(vf.frameRate)}fps")
            }
            val codecLabel = when {
                vf.sampleMimeType?.contains("hevc", ignoreCase = true) == true -> "HEVC"
                vf.sampleMimeType?.contains("avc", ignoreCase = true) == true -> "H.264"
                vf.sampleMimeType?.contains("av01", ignoreCase = true) == true -> "AV1"
                else -> ""
            }
            if (codecLabel.isNotBlank()) parts.add(codecLabel)
        }
        streamSpecBadge = parts.joinToString(" • ")
        updateControlsUi()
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
        streamSpecBadge = ""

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
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                refreshStreamSpecBadge(exoPlayer)
            }

            override fun onTracksChanged(tracks: Tracks) {
                refreshStreamSpecBadge(exoPlayer)
            }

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
                        refreshStreamSpecBadge(exoPlayer)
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
        channelLogo = channelLogos.getOrElse(currentIndex) { "" }
        streamSpecBadge = ""
        triedHlsFallback = false
        autoRetryCount = 0
        userPaused = false
        val desiredColorFix = isChannelColorFixEnabled(currentUrl)
        titleText.text = channelName
        updateCurrentChannelLogos()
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
