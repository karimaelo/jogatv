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
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.load
import com.soccertv.app.data.PlaylistRepository
import kotlinx.coroutines.launch

class PlayerActivity : ComponentActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private var currentId: String = ""
    private var currentUrl: String = ""
    private var activeUrl: String = ""
    private var channelName: String = ""
    private var channelLogo: String = ""
    private var channelIds: MutableList<String> = mutableListOf()
    private var channelUrls: MutableList<String> = mutableListOf()
    private var channelNames: MutableList<String> = mutableListOf()
    private var channelLogos: MutableList<String> = mutableListOf()
    private var favoriteChannelIds: MutableSet<String> = linkedSetOf()
    private var isFavoritesList: Boolean = false
    private var lastRemovedIndex: Int = 0
    private var currentIndex: Int = 0
    private var triedHlsFallback = false
    private var userPaused = false
    private var bufferMode = 1 // 0 = Fast (3s), 1 = Balanced (8s, default), 2 = Large (15s)
    private var autoRetryCount = 0
    private var streamSpecBadge: String = ""

    private lateinit var bufferingSpinner: ProgressBar

    // Translucent non-interactive info strip (shown briefly on channel zap)
    private lateinit var infoToastBar: LinearLayout
    private lateinit var infoToastLogo: ImageView
    private lateinit var infoToastTitle: TextView
    private lateinit var infoToastSpec: TextView
    private lateinit var infoToastHint: TextView

    // TiviMate-style translucent bottom control panel (opened on OK)
    private lateinit var controlsBar: LinearLayout
    private lateinit var barLogoView: ImageView
    private lateinit var barChannelTitle: TextView
    private lateinit var barMetaText: TextView

    private data class IconAction(
        val container: LinearLayout,
        val circle: FrameLayout,
        val icon: ImageView,
        val label: TextView
    )

    private lateinit var actionPlayPause: IconAction
    private lateinit var actionChannels: IconAction
    private lateinit var actionFavorite: IconAction
    private lateinit var actionBuffer: IconAction

    // TiviMate-style translucent left channel drawer (opened on LEFT or Channels button)
    private lateinit var channelDrawer: LinearLayout
    private lateinit var drawerHeader: TextView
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
        rebufferStream()
    }
    private val stallWatchdogRunnable = Runnable {
        if (!userPaused && player?.playbackState == Player.STATE_BUFFERING) {
            rebufferStream()
        }
    }

    companion object {
        private const val EXTRA_ID = "extra_id"
        private const val EXTRA_URL = "extra_url"
        private const val EXTRA_NAME = "extra_name"
        private const val EXTRA_LOGO = "extra_logo"
        private const val EXTRA_IDS = "extra_ids"
        private const val EXTRA_URLS = "extra_urls"
        private const val EXTRA_NAMES = "extra_names"
        private const val EXTRA_LOGOS = "extra_logos"
        private const val EXTRA_INDEX = "extra_index"

        @Volatile
        private var activeInstance: PlayerActivity? = null

        @Volatile
        var onFavoriteChannelToggled: ((String) -> Unit)? = null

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
            val ids = ArrayList(capped.map { it.id })
            val urls = ArrayList(capped.map { it.streamUrl })
            val names = ArrayList(capped.map { it.name })
            val logos = ArrayList(capped.map { it.logoUrl })
            val initialId = capped.getOrNull(safeIdx)?.id ?: ""
            val initialLogo = capped.getOrNull(safeIdx)?.logoUrl ?: ""
            val intent = Intent(context, PlayerActivity::class.java).apply {
                putExtra(EXTRA_ID, initialId)
                putExtra(EXTRA_URL, streamUrl)
                putExtra(EXTRA_NAME, channelName)
                putExtra(EXTRA_LOGO, initialLogo)
                putStringArrayListExtra(EXTRA_IDS, ids)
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

        currentId = intent.getStringExtra(EXTRA_ID) ?: ""
        currentUrl = intent.getStringExtra(EXTRA_URL) ?: ""
        channelName = intent.getStringExtra(EXTRA_NAME) ?: "Live Stream"
        channelLogo = intent.getStringExtra(EXTRA_LOGO) ?: ""
        channelIds = (intent.getStringArrayListExtra(EXTRA_IDS) ?: listOf(currentId)).toMutableList()
        channelUrls = (intent.getStringArrayListExtra(EXTRA_URLS) ?: listOf(currentUrl)).toMutableList()
        channelNames = (intent.getStringArrayListExtra(EXTRA_NAMES) ?: listOf(channelName)).toMutableList()
        channelLogos = (intent.getStringArrayListExtra(EXTRA_LOGOS) ?: List(channelUrls.size) { channelLogo }).toMutableList()
        currentIndex = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, maxOf(0, channelUrls.size - 1))
        if (channelUrls.isEmpty()) {
            channelIds = mutableListOf(currentId)
            channelUrls = mutableListOf(currentUrl)
            channelNames = mutableListOf(channelName)
            channelLogos = mutableListOf(channelLogo)
            currentIndex = 0
        }
        currentId = channelIds.getOrElse(currentIndex) { currentId }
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

        // Minimal TiviMate-style floating spinner (no box, no text clutter)
        bufferingSpinner = ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.rgb(34, 197, 94))
        }
        root.addView(
            bufferingSpinner,
            FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER)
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
            LinearLayout.LayoutParams(dp(50), dp(36)).apply { rightMargin = dp(14) }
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

        // TiviMate-Style Translucent Bottom Control Panel (floating circular icons + subtle labels)
        controlsBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(28), dp(32), dp(22))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.argb(0, 6, 8, 12),
                    Color.argb(175, 8, 10, 14),
                    Color.argb(232, 6, 8, 12)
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
            setTextColor(Color.argb(195, 203, 213, 225))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        barTitleCol.addView(barChannelTitle)
        barTitleCol.addView(barMetaText)

        headerRow.addView(
            barLogoView,
            LinearLayout.LayoutParams(dp(52), dp(38)).apply { rightMargin = dp(14) }
        )
        headerRow.addView(
            barTitleCol,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        controlsBar.addView(
            headerRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(16)
            }
        )

        // TiviMate-style horizontal row of borderless circular icon actions
        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun makeIconAction(iconRes: Int, onClickAction: () -> Unit): IconAction {
            lateinit var actionRef: IconAction
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isFocusable = true
                isClickable = true
                minimumWidth = dp(112)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                setOnClickListener {
                    scheduleHideControls()
                    onClickAction()
                }
                setOnFocusChangeListener { _, hasFocus ->
                    if (hasFocus) scheduleHideControls()
                    refreshActionVisual(actionRef, density)
                }
            }
            val circle = FrameLayout(this)
            val icon = ImageView(this).apply {
                setImageResource(iconRes)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            circle.addView(
                icon,
                FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)
            )
            val lbl = TextView(this).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
                maxLines = 1
            }
            col.addView(
                circle,
                LinearLayout.LayoutParams(dp(48), dp(48)).apply { bottomMargin = dp(6) }
            )
            col.addView(
                lbl,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            actionRef = IconAction(col, circle, icon, lbl)
            return actionRef
        }

        actionPlayPause = makeIconAction(R.drawable.ic_player_pause) {
            togglePlayPause()
        }
        actionChannels = makeIconAction(R.drawable.ic_player_channels) {
            closeControlsBar()
            openDrawer()
        }
        actionFavorite = makeIconAction(R.drawable.ic_player_star_outline) {
            toggleCurrentChannelFavorite()
        }
        actionBuffer = makeIconAction(R.drawable.ic_player_buffer) {
            cycleBufferMode()
        }

        val allActions = listOf(actionPlayPause, actionChannels, actionFavorite, actionBuffer)
        allActions.forEachIndexed { idx, act ->
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                if (idx < allActions.lastIndex) rightMargin = dp(18)
            }
            actionsRow.addView(act.container, lp)
        }
        controlsBar.addView(
            actionsRow,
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

        // TiviMate-Style Translucent Left Channel Drawer (unified panel, clean borderless rows)
        val drawerWidthPx = dp(360)
        channelDrawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(22), dp(14), dp(20))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    Color.argb(218, 9, 11, 15),
                    Color.argb(192, 11, 14, 20),
                    Color.argb(148, 11, 14, 20)
                )
            )
            visibility = View.GONE
        }
        drawerHeader = TextView(this).apply {
            text = "Channels (${channelNames.size})"
            setTextColor(Color.rgb(34, 197, 94))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), 0, dp(12), dp(10))
        }
        channelDrawer.addView(drawerHeader)

        drawerListView = ListView(this).apply {
            divider = GradientDrawable().apply { setColor(Color.argb(18, 255, 255, 255)) }
            dividerHeight = 1
            isFocusable = true
            isFocusableInTouchMode = true
            choiceMode = ListView.CHOICE_MODE_SINGLE
            selector = StateListDrawable().apply {
                val highlight = GradientDrawable().apply {
                    setColor(Color.argb(48, 255, 255, 255))
                    cornerRadius = 10f * density
                }
                addState(intArrayOf(android.R.attr.state_focused), highlight)
                addState(intArrayOf(android.R.attr.state_selected), highlight)
                addState(intArrayOf(), GradientDrawable().apply { setColor(Color.TRANSPARENT) })
            }
        }

        val adapter = object : BaseAdapter() {
            override fun getCount(): Int = channelNames.size
            override fun getItem(position: Int): Any = channelNames[position]
            override fun getItemId(position: Int): Long = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row: LinearLayout
                val activeBar: View
                val logoImg: ImageView
                val numTv: TextView
                val nameTv: TextView
                val liveDot: TextView

                if (convertView is LinearLayout && convertView.tag is RowHolder) {
                    row = convertView
                    val h = convertView.tag as RowHolder
                    activeBar = h.activeBar
                    logoImg = h.logoImg
                    numTv = h.numTv
                    nameTv = h.nameTv
                    liveDot = h.liveDot
                } else {
                    row = LinearLayout(this@PlayerActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(8), dp(10), dp(12), dp(10))
                        background = null
                    }
                    activeBar = View(this@PlayerActivity).apply {
                        background = GradientDrawable().apply {
                            setColor(Color.rgb(34, 197, 94))
                            cornerRadius = 2f * density
                        }
                    }
                    logoImg = ImageView(this@PlayerActivity).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    numTv = TextView(this@PlayerActivity).apply {
                        setTextColor(Color.argb(170, 203, 213, 225))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.END
                    }
                    nameTv = TextView(this@PlayerActivity).apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    liveDot = TextView(this@PlayerActivity).apply {
                        text = "▶"
                        setTextColor(Color.rgb(34, 197, 94))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        typeface = Typeface.DEFAULT_BOLD
                    }

                    row.addView(
                        activeBar,
                        LinearLayout.LayoutParams(dp(3), dp(22)).apply { rightMargin = dp(8) }
                    )
                    row.addView(
                        logoImg,
                        LinearLayout.LayoutParams(dp(36), dp(30)).apply { rightMargin = dp(10) }
                    )
                    row.addView(
                        numTv,
                        LinearLayout.LayoutParams(dp(24), ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(8) }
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
                        ).apply { leftMargin = dp(8) }
                    )
                    row.tag = RowHolder(activeBar, logoImg, numTv, nameTv, liveDot)
                }

                val isCurrent = currentId.isNotBlank() && channelIds.getOrNull(position) == currentId ||
                    (currentId.isBlank() && position == currentIndex)
                val chName = channelNames[position]
                val logoUrl = channelLogos.getOrNull(position).orEmpty()

                activeBar.visibility = if (isCurrent) View.VISIBLE else View.INVISIBLE
                row.setBackgroundColor(if (isCurrent) Color.argb(30, 34, 197, 94) else Color.TRANSPARENT)
                numTv.text = "${position + 1}"
                numTv.setTextColor(if (isCurrent) Color.rgb(134, 239, 172) else Color.argb(165, 203, 213, 225))
                nameTv.text = chName
                nameTv.setTextColor(if (isCurrent) Color.rgb(134, 239, 172) else Color.WHITE)
                nameTv.typeface = if (isCurrent) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                liveDot.visibility = if (isCurrent) View.VISIBLE else View.GONE

                if (logoUrl.isNotBlank()) {
                    logoImg.load(logoUrl) {
                        crossfade(false)
                        size(128, 96)
                        placeholder(R.drawable.ic_channel_tv_placeholder)
                        error(R.drawable.ic_channel_tv_placeholder)
                        fallback(R.drawable.ic_channel_tv_placeholder)
                    }
                } else {
                    logoImg.setImageResource(R.drawable.ic_channel_tv_placeholder)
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
        lifecycleScope.launch {
            val savedFavs = runCatching { PlaylistRepository(this@PlayerActivity).getFavoriteChannels() }
                .getOrDefault(emptySet())
            favoriteChannelIds.clear()
            favoriteChannelIds.addAll(savedFavs)
            isFavoritesList = channelIds.isNotEmpty() &&
                channelIds.all { it.isNotBlank() && it in savedFavs }
            updateControlsUi()
        }
        updateCurrentChannelLogos()
        updateControlsUi()
        buildAndStartPlayer(activeUrl)
    }

    private data class RowHolder(
        val activeBar: View,
        val logoImg: ImageView,
        val numTv: TextView,
        val nameTv: TextView,
        val liveDot: TextView
    )

    private fun isCurrentChannelFavorite(): Boolean =
        currentId.isNotBlank() && currentId in favoriteChannelIds

    private fun toggleCurrentChannelFavorite() {
        val chId = currentId.ifBlank { return }
        val removedNow: Boolean
        if (chId in favoriteChannelIds) {
            favoriteChannelIds.remove(chId)
            removedNow = true
        } else {
            favoriteChannelIds.add(chId)
            removedNow = false
        }
        if (isFavoritesList) {
            if (removedNow) {
                val idx = channelIds.indexOf(chId)
                if (idx >= 0) {
                    lastRemovedIndex = idx
                    channelIds.removeAt(idx)
                    channelUrls.removeAt(idx)
                    channelNames.removeAt(idx)
                    channelLogos.removeAt(idx)
                    currentIndex = -1
                }
            } else {
                if (chId !in channelIds) {
                    val insertAt = lastRemovedIndex.coerceIn(0, channelIds.size)
                    channelIds.add(insertAt, chId)
                    channelUrls.add(insertAt, currentUrl)
                    channelNames.add(insertAt, channelName)
                    channelLogos.add(insertAt, channelLogo)
                    currentIndex = insertAt
                }
            }
            drawerHeader.text = "Channels (${channelNames.size})"
            drawerAdapter?.notifyDataSetChanged()
        }
        val cb = onFavoriteChannelToggled
        if (cb != null) {
            cb(chId)
        } else {
            lifecycleScope.launch {
                runCatching { PlaylistRepository(this@PlayerActivity).toggleFavoriteChannel(chId) }
            }
        }
        updateControlsUi()
    }

    private fun updateCurrentChannelLogos() {
        val logo = channelLogo.trim()
        listOf(infoToastLogo, barLogoView).forEach { img ->
            img.visibility = View.VISIBLE
            if (logo.isNotBlank()) {
                img.load(logo) {
                    crossfade(true)
                    size(160, 110)
                    placeholder(R.drawable.ic_channel_tv_placeholder)
                    error(R.drawable.ic_channel_tv_placeholder)
                    fallback(R.drawable.ic_channel_tv_placeholder)
                }
            } else {
                img.setImageResource(R.drawable.ic_channel_tv_placeholder)
            }
        }
    }

    private fun refreshActionVisual(action: IconAction, density: Float = resources.displayMetrics.density) {
        val focused = action.container.isFocused
        val isFavHighlight = action === actionFavorite && isCurrentChannelFavorite()

        action.circle.background = if (focused) {
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(236, 239, 243)) // Crisp TiviMate off-white circular focus halo
            }
        } else {
            null
        }

        val iconTint = when {
            focused && isFavHighlight -> Color.rgb(202, 138, 4) // Rich gold star inside white circle
            focused -> Color.rgb(15, 18, 24)                    // Dark obsidian icon inside white circle
            isFavHighlight -> Color.rgb(250, 204, 21)           // Gold star when favorited
            else -> Color.argb(210, 214, 220, 228)              // Clean muted silver icon
        }
        action.icon.setColorFilter(iconTint)

        action.label.setTextColor(
            when {
                focused -> Color.WHITE
                isFavHighlight -> Color.rgb(250, 204, 21)
                else -> Color.argb(175, 186, 194, 206)
            }
        )
        action.label.typeface = if (focused) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        action.container.scaleX = if (focused) 1.05f else 1f
        action.container.scaleY = if (focused) 1.05f else 1f
    }

    private fun bufferShortLabel(): String = when (bufferMode) {
        0 -> "Fast (3s)"
        2 -> "Large (15s)"
        else -> "Balanced (8s)"
    }

    private fun updateControlsUi() {
        val pos = if (channelUrls.size > 1 && currentIndex in channelUrls.indices) {
            " (${currentIndex + 1}/${channelUrls.size})"
        } else ""
        barChannelTitle.text = "$channelName$pos"
        val metaParts = buildList {
            if (streamSpecBadge.isNotBlank()) add(streamSpecBadge)
            add("UP/DOWN: Zap • BACK: Hide")
        }
        barMetaText.text = metaParts.joinToString("  •  ")

        infoToastTitle.text = "$channelName$pos"
        if (streamSpecBadge.isNotBlank()) {
            infoToastSpec.text = streamSpecBadge
            infoToastSpec.visibility = View.VISIBLE
        } else {
            infoToastSpec.visibility = View.GONE
        }
        infoToastHint.text = "OK: Controls  •  LEFT: Channels  •  UP/DOWN: Switch"

        actionPlayPause.icon.setImageResource(
            if (userPaused) R.drawable.ic_player_play else R.drawable.ic_player_pause
        )
        actionPlayPause.label.text = if (userPaused) "Play" else "Pause"

        actionChannels.label.text = "Channels (${channelNames.size})"

        val fav = isCurrentChannelFavorite()
        actionFavorite.icon.setImageResource(
            if (fav) R.drawable.ic_player_star_filled else R.drawable.ic_player_star_outline
        )
        actionFavorite.label.text = if (fav) "Remove Favorite" else "Add to Favorites"
        actionFavorite.container.visibility = if (currentId.isNotBlank()) View.VISIBLE else View.GONE

        actionBuffer.label.text = bufferShortLabel()

        val density = resources.displayMetrics.density
        listOf(actionPlayPause, actionChannels, actionFavorite, actionBuffer).forEach {
            refreshActionVisual(it, density)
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
        actionPlayPause.container.requestFocus()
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
                bufferingSpinner.visibility = View.VISIBLE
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
        bufferingSpinner.visibility = View.VISIBLE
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
                            bufferingSpinner.visibility = View.VISIBLE
                            uiHandler.removeCallbacks(stallWatchdogRunnable)
                            uiHandler.postDelayed(stallWatchdogRunnable, 12_000L)
                        }
                    }
                    Player.STATE_READY -> {
                        autoRetryCount = 0
                        uiHandler.removeCallbacks(stallWatchdogRunnable)
                        bufferingSpinner.visibility = View.GONE
                        refreshStreamSpecBadge(exoPlayer)
                        showInfoToastBriefly()
                    }
                    Player.STATE_ENDED -> {
                        uiHandler.removeCallbacks(stallWatchdogRunnable)
                        if (!userPaused) {
                            bufferingSpinner.visibility = View.VISIBLE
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
                    bufferingSpinner.visibility = View.VISIBLE
                    playUrl(activeUrl)
                } else if (autoRetryCount < 5 && !userPaused) {
                    autoRetryCount++
                    val waitMs = (autoRetryCount * 1500L).coerceAtMost(5000L)
                    bufferingSpinner.visibility = View.VISIBLE
                    uiHandler.removeCallbacks(reconnectRunnable)
                    uiHandler.postDelayed(reconnectRunnable, waitMs)
                } else {
                    bufferingSpinner.visibility = View.GONE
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
        drawerHeader.text = "Channels (${channelNames.size})"
        drawerAdapter?.notifyDataSetChanged()
        channelDrawer.visibility = View.VISIBLE
        if (channelNames.isNotEmpty()) {
            val sel = if (currentIndex in channelNames.indices) currentIndex
            else lastRemovedIndex.coerceIn(0, channelNames.lastIndex)
            drawerListView.setSelection(sel)
        }
        drawerListView.requestFocus()
    }

    private fun closeDrawer() {
        channelDrawer.visibility = View.GONE
    }

    private fun jumpToChannel(index: Int) {
        if (channelUrls.isEmpty()) return
        currentIndex = index.coerceIn(0, channelUrls.size - 1)
        currentId = channelIds.getOrElse(currentIndex) { "" }
        currentUrl = channelUrls[currentIndex]
        activeUrl = currentUrl
        channelName = channelNames.getOrElse(currentIndex) { "Channel ${currentIndex + 1}" }
        channelLogo = channelLogos.getOrElse(currentIndex) { "" }
        streamSpecBadge = ""
        triedHlsFallback = false
        autoRetryCount = 0
        userPaused = false
        updateCurrentChannelLogos()
        drawerAdapter?.notifyDataSetChanged()
        updateControlsUi()
        rebufferStream()
        showInfoToastBriefly()
    }

    private fun switchChannel(delta: Int) {
        if (channelUrls.isEmpty()) {
            rebufferStream()
            return
        }
        if (currentIndex !in channelUrls.indices) {
            val startAt = lastRemovedIndex.coerceIn(0, channelUrls.lastIndex)
            jumpToChannel(startAt)
            return
        }
        if (channelUrls.size <= 1) {
            rebufferStream()
            return
        }
        val next = (currentIndex + delta + channelUrls.size) % channelUrls.size
        jumpToChannel(next)
    }

    private fun rebufferStream(@Suppress("UNUSED_PARAMETER") message: String = "") {
        userPaused = false
        bufferingSpinner.visibility = View.VISIBLE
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
                rebufferStream()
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
