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
import com.soccertv.app.data.ScheduleSource
import com.soccertv.app.data.SoccerMatch
import com.soccertv.app.data.SoccerScheduleRepository
import com.soccertv.app.data.StandingRow
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.time.LocalDate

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
    private lateinit var actionTables: IconAction
    private lateinit var actionBuffer: IconAction

    // TiviMate-style translucent left channel drawer (opened on LEFT or Channels button)
    private lateinit var channelDrawer: LinearLayout
    private lateinit var drawerHeader: TextView
    private lateinit var drawerListView: ListView
    private var drawerAdapter: BaseAdapter? = null

    // Translucent right-side Live Tables overlay (League Picker -> Live Standings)
    private val scheduleRepo = SoccerScheduleRepository()
    private var favoriteLeagueCodes: Set<String> = emptySet()
    private var favoriteTeamKeys: Set<String> = emptySet()
    private var orderedTableLeagues: List<SoccerScheduleRepository.LeagueSpec> = emptyList()
    private var currentTableRows: List<StandingRow> = emptyList()
    private var currentTableHasLive: Boolean = false
    private var tableOverlayMode: Int = 0 // 0 = league picker, 1 = standings view
    private var lastSelectedLeagueIndex: Int = 0
    private var cachedLiveMatches: List<SoccerMatch> = emptyList()
    private var cachedLiveMatchesAtMs: Long = 0L

    private lateinit var tablesOverlay: LinearLayout
    private lateinit var tablesHeaderTitle: TextView
    private lateinit var tablesHeaderStar: TextView
    private lateinit var tablesHeaderLiveBadge: TextView
    private lateinit var tablesHeaderHint: TextView
    private lateinit var tablesColumnHeader: LinearLayout
    private lateinit var tablesColumnLiveSpacer: View
    private lateinit var tablesLoadingSpinner: ProgressBar
    private lateinit var tablesEmptyText: TextView
    private lateinit var tablesLeagueListView: ListView
    private var tablesLeagueAdapter: BaseAdapter? = null
    private lateinit var tablesStandingsListView: ListView
    private var tablesStandingsAdapter: BaseAdapter? = null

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
        actionTables = makeIconAction(R.drawable.ic_player_table) {
            closeControlsBar()
            openTablesOverlay()
        }
        actionBuffer = makeIconAction(R.drawable.ic_player_buffer) {
            cycleBufferMode()
        }

        val allActions = listOf(actionPlayPause, actionChannels, actionFavorite, actionTables, actionBuffer)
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

        // Translucent Right-Side Live Tables Overlay (League Picker -> Live Standings)
        val tablesWidthPx = dp(490)
        tablesOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.RIGHT_LEFT,
                intArrayOf(
                    Color.argb(232, 9, 11, 15),
                    Color.argb(214, 12, 15, 21),
                    Color.argb(182, 12, 15, 21)
                )
            )
            visibility = View.GONE
        }

        val tablesHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, dp(6), dp(2))
        }
        tablesHeaderTitle = TextView(this).apply {
            text = "Live Tables"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        tablesHeaderStar = TextView(this).apply {
            text = "★"
            setTextColor(Color.rgb(245, 197, 66))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            visibility = View.GONE
        }
        tablesHeaderLiveBadge = TextView(this).apply {
            text = "● LIVE"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(2), dp(8), dp(2))
            background = GradientDrawable().apply {
                setColor(Color.argb(95, 229, 72, 77))
                cornerRadius = 10f * density
            }
            visibility = View.GONE
        }
        tablesHeaderRow.addView(
            tablesHeaderTitle,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        tablesHeaderRow.addView(
            tablesHeaderStar,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = dp(6)
            }
        )
        tablesHeaderRow.addView(
            View(this),
            LinearLayout.LayoutParams(0, 1, 1f)
        )
        tablesHeaderRow.addView(
            tablesHeaderLiveBadge,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        tablesOverlay.addView(tablesHeaderRow)

        tablesHeaderHint = TextView(this).apply {
            text = "OK: Open Table  •  BACK / RIGHT: Close"
            setTextColor(Color.argb(175, 186, 194, 206))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(dp(6), dp(2), dp(6), dp(10))
        }
        tablesOverlay.addView(tablesHeaderHint)

        // Standings column header (hidden during League Picker)
        tablesColumnHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply { setColor(Color.argb(35, 255, 255, 255)) }
            visibility = View.GONE
        }
        fun colLabel(text: String, widthDp: Int, color: Int = Color.rgb(148, 163, 184), gravity: Int = Gravity.CENTER): TextView {
            return TextView(this).apply {
                this.text = text
                setTextColor(color)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = Typeface.DEFAULT_BOLD
                this.gravity = gravity
                layoutParams = LinearLayout.LayoutParams(dp(widthDp), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        }
        tablesColumnHeader.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(8), 1) })
        tablesColumnHeader.addView(colLabel("#", 24, gravity = Gravity.START))
        tablesColumnHeader.addView(
            TextView(this).apply {
                text = "TEAM"
                setTextColor(Color.rgb(148, 163, 184))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        tablesColumnLiveSpacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(48), 1)
            visibility = View.GONE
        }
        tablesColumnHeader.addView(tablesColumnLiveSpacer)
        tablesColumnHeader.addView(colLabel("P", 28))
        tablesColumnHeader.addView(colLabel("W", 26))
        tablesColumnHeader.addView(colLabel("D", 26))
        tablesColumnHeader.addView(colLabel("L", 26))
        tablesColumnHeader.addView(colLabel("PTS", 34, color = Color.rgb(34, 197, 94)))
        tablesOverlay.addView(
            tablesColumnHeader,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(4)
            }
        )

        val tablesBodyContainer = FrameLayout(this)

        tablesLoadingSpinner = ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.rgb(34, 197, 94))
            visibility = View.GONE
        }
        tablesBodyContainer.addView(
            tablesLoadingSpinner,
            FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER)
        )

        tablesEmptyText = TextView(this).apply {
            text = "No standings available right now."
            setTextColor(Color.rgb(160, 170, 185))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        tablesBodyContainer.addView(
            tablesEmptyText,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )

        fun makeOverlayListSelector(): StateListDrawable = StateListDrawable().apply {
            val highlight = GradientDrawable().apply {
                setColor(Color.argb(46, 255, 255, 255))
                cornerRadius = 10f * density
            }
            addState(intArrayOf(android.R.attr.state_focused), highlight)
            addState(intArrayOf(android.R.attr.state_selected), highlight)
            addState(intArrayOf(), GradientDrawable().apply { setColor(Color.TRANSPARENT) })
        }

        // Step 1: League Picker ListView
        tablesLeagueListView = ListView(this).apply {
            divider = GradientDrawable().apply { setColor(Color.argb(18, 255, 255, 255)) }
            dividerHeight = 1
            isFocusable = true
            isFocusableInTouchMode = true
            choiceMode = ListView.CHOICE_MODE_SINGLE
            selector = makeOverlayListSelector()
        }
        orderedTableLeagues = scheduleRepo.standingsLeagues
        val leagueAdapter = object : BaseAdapter() {
            override fun getCount(): Int = orderedTableLeagues.size
            override fun getItem(position: Int): Any = orderedTableLeagues[position]
            override fun getItemId(position: Int): Long = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row: LinearLayout
                val nameTv: TextView
                val starTv: TextView
                val arrowTv: TextView

                if (convertView is LinearLayout && convertView.tag is LeagueRowHolder) {
                    row = convertView
                    val h = convertView.tag as LeagueRowHolder
                    nameTv = h.nameTv
                    starTv = h.starTv
                    arrowTv = h.arrowTv
                } else {
                    row = LinearLayout(this@PlayerActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(12), dp(12), dp(12), dp(12))
                    }
                    nameTv = TextView(this@PlayerActivity).apply {
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    starTv = TextView(this@PlayerActivity).apply {
                        text = "★"
                        setTextColor(Color.rgb(245, 197, 66))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    }
                    arrowTv = TextView(this@PlayerActivity).apply {
                        text = "›"
                        setTextColor(Color.argb(165, 203, 213, 225))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                    }
                    row.addView(nameTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    row.addView(
                        starTv,
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            leftMargin = dp(8)
                            rightMargin = dp(10)
                        }
                    )
                    row.addView(arrowTv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                    row.tag = LeagueRowHolder(nameTv, starTv, arrowTv)
                }

                val spec = orderedTableLeagues[position]
                val isFav = spec.code in favoriteLeagueCodes
                nameTv.text = spec.displayName
                nameTv.typeface = if (isFav) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                starTv.visibility = if (isFav) View.VISIBLE else View.GONE
                return row
            }
        }
        tablesLeagueAdapter = leagueAdapter
        tablesLeagueListView.adapter = leagueAdapter
        tablesLeagueListView.setOnItemClickListener { _, _, position, _ ->
            lastSelectedLeagueIndex = position
            orderedTableLeagues.getOrNull(position)?.let { spec ->
                loadAndShowStandingsInPlayer(spec)
            }
        }
        tablesBodyContainer.addView(
            tablesLeagueListView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        // Step 2: Live Standings ListView
        tablesStandingsListView = ListView(this).apply {
            divider = GradientDrawable().apply { setColor(Color.argb(14, 255, 255, 255)) }
            dividerHeight = 1
            isFocusable = true
            isFocusableInTouchMode = true
            choiceMode = ListView.CHOICE_MODE_SINGLE
            selector = makeOverlayListSelector()
            visibility = View.GONE
        }
        val standingsAdapter = object : BaseAdapter() {
            override fun getCount(): Int = currentTableRows.size
            override fun getItem(position: Int): Any = currentTableRows[position]
            override fun getItemId(position: Int): Long = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row: LinearLayout
                val h: StandingRowHolder

                if (convertView is LinearLayout && convertView.tag is StandingRowHolder) {
                    row = convertView
                    h = convertView.tag as StandingRowHolder
                } else {
                    row = LinearLayout(this@PlayerActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(8), dp(8), dp(8), dp(8))
                    }
                    val zoneBar = View(this@PlayerActivity)
                    val rankTv = TextView(this@PlayerActivity).apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        typeface = Typeface.DEFAULT_BOLD
                    }
                    val logoImg = ImageView(this@PlayerActivity).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    val teamNameTv = TextView(this@PlayerActivity).apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    val favStarTv = TextView(this@PlayerActivity).apply {
                        text = "★"
                        setTextColor(Color.rgb(245, 197, 66))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    }
                    val teamGroup = LinearLayout(this@PlayerActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    teamGroup.addView(
                        logoImg,
                        LinearLayout.LayoutParams(dp(20), dp(20)).apply { rightMargin = dp(8) }
                    )
                    teamGroup.addView(
                        teamNameTv,
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    )
                    teamGroup.addView(
                        favStarTv,
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            leftMargin = dp(4)
                        }
                    )

                    val liveSlot = FrameLayout(this@PlayerActivity)
                    val liveScoreTv = TextView(this@PlayerActivity).apply {
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                        maxLines = 1
                    }
                    liveSlot.addView(
                        liveScoreTv,
                        FrameLayout.LayoutParams(dp(42), dp(20), Gravity.CENTER)
                    )

                    fun statTv(widthDp: Int, bold: Boolean = false): TextView = TextView(this@PlayerActivity).apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (bold) 13.5f else 12.5f)
                        if (bold) typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(dp(widthDp), ViewGroup.LayoutParams.WRAP_CONTENT)
                    }
                    val playedTv = statTv(28)
                    val winsTv = statTv(26)
                    val drawsTv = statTv(26)
                    val lossesTv = statTv(26)
                    val ptsTv = statTv(34, bold = true)

                    row.addView(zoneBar, LinearLayout.LayoutParams(dp(3), dp(20)).apply { rightMargin = dp(5) })
                    row.addView(rankTv, LinearLayout.LayoutParams(dp(24), ViewGroup.LayoutParams.WRAP_CONTENT))
                    row.addView(teamGroup, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    row.addView(liveSlot, LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.WRAP_CONTENT))
                    row.addView(playedTv)
                    row.addView(winsTv)
                    row.addView(drawsTv)
                    row.addView(lossesTv)
                    row.addView(ptsTv)

                    h = StandingRowHolder(zoneBar, rankTv, logoImg, teamNameTv, favStarTv, liveSlot, liveScoreTv, playedTv, winsTv, drawsTv, lossesTv, ptsTv)
                    row.tag = h
                }

                val item = currentTableRows[position]
                val isFavTeam = SoccerScheduleRepository.canonicalTeamKey(item.teamName) in favoriteTeamKeys
                val labelLower = item.zoneLabel.lowercase()
                val zoneColor = when {
                    labelLower.contains("champions") -> Color.rgb(34, 197, 94)
                    labelLower.contains("europa") || labelLower.contains("conference") || labelLower.contains("playoff") -> Color.rgb(56, 189, 248)
                    labelLower.contains("relegation") -> Color.rgb(229, 72, 77)
                    item.zoneColor.isNotBlank() -> {
                        val hex = item.zoneColor.trim().removePrefix("#")
                        if (hex.length == 6) hex.toIntOrNull(16)?.let { 0xFF000000.toInt() or it } ?: Color.TRANSPARENT
                        else Color.TRANSPARENT
                    }
                    else -> Color.TRANSPARENT
                }
                h.zoneBar.background = GradientDrawable().apply {
                    setColor(zoneColor)
                    cornerRadius = 2f * density
                }
                h.rankTv.text = "${item.rank}"
                h.rankTv.setTextColor(if (isFavTeam) Color.WHITE else Color.rgb(148, 163, 184))
                h.teamNameTv.text = item.teamName
                h.teamNameTv.setTextColor(if (isFavTeam || item.isLive) Color.WHITE else Color.rgb(229, 231, 235))
                h.teamNameTv.typeface = if (isFavTeam) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                h.favStarTv.visibility = if (isFavTeam) View.VISIBLE else View.GONE

                if (item.teamLogo.isNotBlank()) {
                    h.logoImg.visibility = View.VISIBLE
                    h.logoImg.load(item.teamLogo) {
                        crossfade(false)
                        size(64, 64)
                    }
                } else {
                    h.logoImg.visibility = View.GONE
                }

                h.liveSlot.visibility = if (currentTableHasLive) View.VISIBLE else View.GONE
                if (item.isLive) {
                    h.liveScoreTv.visibility = View.VISIBLE
                    h.liveScoreTv.text = item.liveScoreText
                    val pillColor = when (item.liveDeltaPoints) {
                        3 -> Color.rgb(21, 154, 83)   // Winning (solid green)
                        1 -> Color.rgb(125, 133, 144) // Draw (solid gray)
                        else -> Color.rgb(217, 48, 37) // Losing (solid red)
                    }
                    h.liveScoreTv.background = GradientDrawable().apply {
                        setColor(pillColor)
                        cornerRadius = 6f * density
                    }
                } else {
                    h.liveScoreTv.visibility = View.INVISIBLE
                }

                h.playedTv.text = "${item.played}"
                h.playedTv.setTextColor(if (item.isLive) Color.WHITE else Color.rgb(209, 213, 219))
                h.playedTv.typeface = if (item.isLive) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                h.winsTv.text = "${item.wins}"
                h.winsTv.setTextColor(Color.rgb(148, 163, 184))
                h.drawsTv.text = "${item.draws}"
                h.drawsTv.setTextColor(Color.rgb(148, 163, 184))
                h.lossesTv.text = "${item.losses}"
                h.lossesTv.setTextColor(Color.rgb(148, 163, 184))
                h.ptsTv.text = "${item.points}"
                h.ptsTv.setTextColor(if (item.isLive) Color.rgb(34, 197, 94) else Color.WHITE)
                return row
            }
        }
        tablesStandingsAdapter = standingsAdapter
        tablesStandingsListView.adapter = standingsAdapter
        tablesBodyContainer.addView(
            tablesStandingsListView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        tablesOverlay.addView(
            tablesBodyContainer,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        root.addView(
            tablesOverlay,
            FrameLayout.LayoutParams(
                tablesWidthPx,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.END
            )
        )

        setContentView(root)

        val prefs = getSharedPreferences("player_prefs", Context.MODE_PRIVATE)
        bufferMode = prefs.getInt("buffer_mode", 1).coerceIn(0, 2)
        lifecycleScope.launch {
            val repo = PlaylistRepository(this@PlayerActivity)
            val savedFavs = runCatching { repo.getFavoriteChannels() }.getOrDefault(emptySet())
            val savedFavLeagues = runCatching { repo.getFavoriteLeagues() }.getOrDefault(emptySet())
            val savedFavTeams = runCatching { repo.getFavoriteTeams() }.getOrDefault(emptySet())
            favoriteChannelIds.clear()
            favoriteChannelIds.addAll(savedFavs)
            favoriteLeagueCodes = savedFavLeagues.mapNotNull { scheduleRepo.resolveEspnLeagueCode("", it) }.toSet()
            favoriteTeamKeys = SoccerScheduleRepository.canonicalFavoriteSet(savedFavTeams)
            orderedTableLeagues = scheduleRepo.standingsLeagues.sortedWith(
                compareByDescending<SoccerScheduleRepository.LeagueSpec> { it.code in favoriteLeagueCodes }
                    .thenBy { scheduleRepo.standingsLeagues.indexOf(it) }
            )
            tablesLeagueAdapter?.notifyDataSetChanged()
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

    private data class LeagueRowHolder(
        val nameTv: TextView,
        val starTv: TextView,
        val arrowTv: TextView
    )

    private data class StandingRowHolder(
        val zoneBar: View,
        val rankTv: TextView,
        val logoImg: ImageView,
        val teamNameTv: TextView,
        val favStarTv: TextView,
        val liveSlot: FrameLayout,
        val liveScoreTv: TextView,
        val playedTv: TextView,
        val winsTv: TextView,
        val drawsTv: TextView,
        val lossesTv: TextView,
        val ptsTv: TextView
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

        actionTables.label.text = "Tables"
        actionBuffer.label.text = bufferShortLabel()

        val density = resources.displayMetrics.density
        listOf(actionPlayPause, actionChannels, actionFavorite, actionTables, actionBuffer).forEach {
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
        closeTablesOverlay()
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
        if (controlsBar.visibility == View.VISIBLE ||
            channelDrawer.visibility == View.VISIBLE ||
            tablesOverlay.visibility == View.VISIBLE
        ) return
        updateControlsUi()
        infoToastBar.visibility = View.VISIBLE
        uiHandler.removeCallbacks(hideInfoToastRunnable)
        uiHandler.postDelayed(hideInfoToastRunnable, 3500L)
    }

    private fun openTablesOverlay() {
        closeControlsBar()
        closeDrawer()
        infoToastBar.visibility = View.GONE
        orderedTableLeagues = scheduleRepo.standingsLeagues.sortedWith(
            compareByDescending<SoccerScheduleRepository.LeagueSpec> { it.code in favoriteLeagueCodes }
                .thenBy { scheduleRepo.standingsLeagues.indexOf(it) }
        )
        tablesLeagueAdapter?.notifyDataSetChanged()
        tablesOverlay.visibility = View.VISIBLE
        showTablesLeaguePicker()
    }

    private fun showTablesLeaguePicker() {
        tableOverlayMode = 0
        tablesHeaderTitle.text = "Live Tables"
        tablesHeaderStar.visibility = View.GONE
        tablesHeaderLiveBadge.visibility = View.GONE
        tablesHeaderHint.text = "OK: Open Table  •  BACK / RIGHT: Close"
        tablesColumnHeader.visibility = View.GONE
        tablesLoadingSpinner.visibility = View.GONE
        tablesEmptyText.visibility = View.GONE
        tablesStandingsListView.visibility = View.GONE
        tablesLeagueListView.visibility = View.VISIBLE
        val sel = lastSelectedLeagueIndex.coerceIn(0, maxOf(0, orderedTableLeagues.lastIndex))
        tablesLeagueListView.setSelection(sel)
        tablesLeagueListView.requestFocus()
    }

    private fun loadAndShowStandingsInPlayer(spec: SoccerScheduleRepository.LeagueSpec) {
        tableOverlayMode = 1
        tablesHeaderTitle.text = spec.displayName
        tablesHeaderStar.visibility = if (spec.code in favoriteLeagueCodes) View.VISIBLE else View.GONE
        tablesHeaderLiveBadge.visibility = View.GONE
        tablesHeaderHint.text = "BACK / LEFT: Leagues  •  RIGHT: Close"
        tablesLeagueListView.visibility = View.GONE
        tablesStandingsListView.visibility = View.GONE
        tablesColumnHeader.visibility = View.GONE
        tablesEmptyText.visibility = View.GONE
        tablesLoadingSpinner.visibility = View.VISIBLE

        lifecycleScope.launch {
            val now = System.currentTimeMillis()
            val standingsDeferred = async {
                runCatching { scheduleRepo.fetchLeagueStandings(spec.code, spec.displayName) }.getOrNull()
            }
            val matchesDeferred = async {
                if (now - cachedLiveMatchesAtMs < 45_000L && cachedLiveMatches.isNotEmpty()) {
                    cachedLiveMatches
                } else {
                    val fresh = runCatching {
                        scheduleRepo.fetchMatchesForDate(LocalDate.now(), ScheduleSource.ESPN)
                    }.getOrDefault(emptyList())
                    if (fresh.isNotEmpty()) {
                        cachedLiveMatches = fresh
                        cachedLiveMatchesAtMs = System.currentTimeMillis()
                    }
                    fresh
                }
            }
            val fetched = standingsDeferred.await()
            val liveMatches = matchesDeferred.await()
            if (tablesOverlay.visibility != View.VISIBLE || tableOverlayMode != 1) return@launch

            val finalTable = fetched?.let { scheduleRepo.applyLiveMatchesOverlay(it, liveMatches) }
            tablesLoadingSpinner.visibility = View.GONE

            if (finalTable == null || finalTable.rows.isEmpty()) {
                tablesEmptyText.visibility = View.VISIBLE
                return@launch
            }

            tablesHeaderTitle.text = finalTable.leagueName
            tablesHeaderLiveBadge.visibility = if (finalTable.hasLiveOverlay) View.VISIBLE else View.GONE
            tablesColumnLiveSpacer.visibility = if (finalTable.hasLiveOverlay) View.VISIBLE else View.GONE
            currentTableRows = finalTable.rows
            currentTableHasLive = finalTable.hasLiveOverlay
            tablesStandingsAdapter?.notifyDataSetChanged()
            tablesColumnHeader.visibility = View.VISIBLE
            tablesStandingsListView.visibility = View.VISIBLE
            tablesStandingsListView.setSelection(0)
            tablesStandingsListView.requestFocus()
        }
    }

    private fun closeTablesOverlay() {
        tablesOverlay.visibility = View.GONE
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
        closeTablesOverlay()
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
        if (tablesOverlay.visibility == View.VISIBLE) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    if (tableOverlayMode == 1) {
                        showTablesLeaguePicker()
                    } else {
                        closeTablesOverlay()
                    }
                }
                return true
            }
            if (event.action == KeyEvent.ACTION_DOWN) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (tableOverlayMode == 1) {
                            showTablesLeaguePicker()
                        } else {
                            closeTablesOverlay()
                        }
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        closeTablesOverlay()
                        return true
                    }
                }
            }
            return super.dispatchKeyEvent(event)
        }
        if (controlsBar.visibility == View.VISIBLE && event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_DOWN) closeControlsBar()
            return true
        }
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
        if (tablesOverlay.visibility == View.VISIBLE) {
            return super.onKeyDown(keyCode, event)
        }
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
