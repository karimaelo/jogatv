package com.soccertv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import com.soccertv.app.data.Channel
import com.soccertv.app.data.ChannelMatcher
import com.soccertv.app.data.LeagueStandings
import com.soccertv.app.data.MatchLineups
import com.soccertv.app.data.MatchedChannel
import com.soccertv.app.data.PlaylistSource
import com.soccertv.app.data.ScheduleSource
import com.soccertv.app.data.SoccerMatch
import com.soccertv.app.data.SoccerScheduleRepository
import com.soccertv.app.data.SourceType
import com.soccertv.app.data.StandingRow
import com.soccertv.app.data.TeamLineup
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// TiviMate 6.0-inspired obsidian cinema palette (charcoal depth, frosted glass, luminous white TV focus)
private val BgDark = Color(0xFF0D1014)
private val BgTopGlow = Color(0xFF151A22)
private val PanelDark = Color(0xFF14181F)
private val CardDark = Color(0xFF1A1F27)
private val CardFocused = Color(0xFF28303B)
private val DialogGlass = Color(0xEC141820)
private val GlassTint = Color(0x14FFFFFF)
private val HairlineBorder = Color(0x16FFFFFF)
private val AccentGreen = Color(0xFF22C55E)
private val FocusCyan = Color(0xFFFFFFFF) // Luminous white TV focus highlight (TiviMate / Google TV style)
private val LiveRed = Color(0xFFEF4444)
private val GoldStar = Color(0xFFFACC15)
private val MutedText = Color(0xFF9AA3AF)

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = BgDark,
                    surface = CardDark,
                    primary = AccentGreen,
                    onPrimary = Color.Black,
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = BgDark) {
                    SoccerTvApp(viewModel)
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SoccerTvApp(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var splashAnimDone by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        PlayerActivity.onFavoriteChannelToggled = { chId ->
            viewModel.toggleFavoriteChannel(chId)
        }
    }

    val showSplash = state.isInitializing || !splashAnimDone
    if (showSplash) {
        JogaSplashScreen(
            isInitializing = state.isInitializing,
            onAnimationComplete = { splashAnimDone = true }
        )
        return
    }

    LaunchedEffect(state.pendingApkToInstall) {
        val apk = state.pendingApkToInstall ?: return@LaunchedEffect
        // Allow the update AlertDialog window to dismiss cleanly before launching Android's PackageInstaller
        delay(180)
        viewModel.launchPendingApkInstall(context, apk)
    }

    LaunchedEffect(state.statusMessage) {
        if (state.statusMessage != null) {
            delay(6000)
            viewModel.clearStatusMessage()
        }
    }

    state.availableUpdate?.let { update ->
        val updateBtnFocus = remember { FocusRequester() }
        var updateBtnFocused by remember { mutableStateOf(false) }
        LaunchedEffect(update.versionTag) {
            delay(80)
            runCatching { updateBtnFocus.requestFocus() }
        }
        AlertDialog(
            onDismissRequest = { if (!state.isDownloadingUpdate) viewModel.dismissUpdatePrompt() },
            containerColor = DialogGlass,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    "Update Available (${update.versionTag})",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        "A newer version of JogaTV is available on GitHub (current: v${state.currentVersion}).",
                        color = MutedText,
                        fontSize = 14.sp
                    )
                    if (update.releaseNotes.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(update.releaseNotes, color = Color.White, fontSize = 13.sp, maxLines = 4)
                    }
                    if (state.isDownloadingUpdate) {
                        Spacer(Modifier.height(14.dp))
                        val pctText = if (state.downloadProgress > 0) "${state.downloadProgress}%" else "starting..."
                        Text(
                            "Downloading update... $pctText",
                            color = AccentGreen,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    state.updateError?.let { err ->
                        Spacer(Modifier.height(12.dp))
                        Text(err, color = LiveRed, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    modifier = Modifier
                        .focusRequester(updateBtnFocus)
                        .onFocusChanged { updateBtnFocused = it.isFocused },
                    onClick = { viewModel.startUpdateDownload() },
                    enabled = !state.isDownloadingUpdate,
                    border = if (updateBtnFocused) BorderStroke(2.dp, Color.White) else null,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color.Black)
                ) {
                    Text(if (state.isDownloadingUpdate) "Downloading..." else "Update Now", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                if (!state.isDownloadingUpdate) {
                    TextButton(onClick = { viewModel.dismissUpdatePrompt() }) {
                        Text("Later", color = MutedText)
                    }
                }
            }
        )
    }

    var showExitConfirm by remember { mutableStateOf(false) }
    val exitAppNow: () -> Unit = {
        PlayerActivity.stopIfRunning()
        viewModel.shutdownForExit()
        (context as? android.app.Activity)?.finishAffinity()
        kotlin.system.exitProcess(0)
    }
    if (showExitConfirm) {
        val exitFocus = remember { FocusRequester() }
        var exitBtnFocused by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(60)
            runCatching { exitFocus.requestFocus() }
        }
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            containerColor = DialogGlass,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text("Exit JogaTV?", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "This will stop any active playback and close JogaTV completely.",
                    color = MutedText,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    modifier = Modifier
                        .focusRequester(exitFocus)
                        .onFocusChanged { exitBtnFocused = it.isFocused },
                    onClick = { exitAppNow() },
                    border = if (exitBtnFocused) BorderStroke(2.dp, Color.White) else null,
                    colors = ButtonDefaults.buttonColors(containerColor = LiveRed, contentColor = Color.White)
                ) {
                    Text("Exit App", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text("Stay", color = MutedText)
                }
            }
        )
    }

    if (state.selectedMatch != null) {
        BackHandler { viewModel.closeMatch() }
        MatchDetailScreen(
            match = state.selectedMatch!!,
            matchedChannels = state.matchedChannels,
            isMatchingChannels = state.isMatchingChannels,
            matchLineups = state.matchLineups,
            isLoadingLineups = state.isLoadingLineups,
            matchStandings = state.matchStandings,
            isLoadingStandings = state.isLoadingMatchStandings,
            allChannels = state.channels,
            favoriteTeams = state.favoriteTeams,
            favoriteChannels = state.favoriteChannels,
            isLeagueFavorite = state.selectedMatch!!.leagueName in state.favoriteLeagues ||
                viewModel.isFavoriteLeagueCode(state.selectedMatch!!.leagueCode, state.favoriteLeagues),
            onToggleFavorite = { viewModel.toggleFavoriteTeam(it) },
            onToggleFavoriteChannel = { viewModel.toggleFavoriteChannel(it) },
            onLoadLineups = { viewModel.loadLineups(state.selectedMatch!!) },
            onLoadStandings = { viewModel.loadMatchStandings(state.selectedMatch!!) },
            onPlayChannel = { ch, list, idx -> PlayerActivity.launch(context, ch.streamUrl, ch.name, list, idx) },
            onBack = { viewModel.closeMatch() }
        )
        return
    }

    var navExpanded by remember { mutableStateOf(false) }
    val railWidth by animateDpAsState(targetValue = if (navExpanded) 230.dp else 76.dp, label = "railWidth")
    val channelsFirstGroupFocus = remember { FocusRequester() }
    val matchesTabFocus = remember { FocusRequester() }
    val favoritesTabFocus = remember { FocusRequester() }
    val tablesTabFocus = remember { FocusRequester() }
    val channelsTabFocus = remember { FocusRequester() }
    val sourcesTabFocus = remember { FocusRequester() }

    BackHandler {
        if (state.selectedTab != AppTab.MATCHES) {
            viewModel.selectTab(AppTab.MATCHES)
        } else {
            showExitConfirm = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(BgTopGlow, BgDark, Color(0xFF0A0C10))
                )
            )
    ) {
        // Main Content Area (fixed 76dp left inset so expanding the drawer never squishes content)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 76.dp)
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .focusProperties {
                    // Prevent UP/DOWN at the top or bottom of content from jumping diagonally into the left sidebar (e.g. Exit JogaTV)
                    exit = { direction ->
                        if (direction == FocusDirection.Down || direction == FocusDirection.Up) {
                            FocusRequester.Cancel
                        } else {
                            FocusRequester.Default
                        }
                    }
                }
                .focusGroup()
        ) {
            state.statusMessage?.let { msg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AccentGreen.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Text(text = msg, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(12.dp))
            }

            when (state.selectedTab) {
                AppTab.MATCHES -> MatchesScreen(
                    state = state,
                    onSelectDate = { viewModel.selectDate(it) },
                    onSelectLeague = { viewModel.selectLeagueFilter(it) },
                    onToggleLiveOnly = { viewModel.toggleLiveOnly() },
                    onClearLiveFilter = { viewModel.clearLiveFilter() },
                    onToggleSource = { viewModel.toggleScheduleSource() },
                    onRefresh = { viewModel.loadMatches() },
                    onMatchClick = { viewModel.openMatch(it) },
                    onGoToSources = { viewModel.selectTab(AppTab.SOURCES) }
                )
                AppTab.FAVORITES -> FavoritesScreen(
                    favoriteTeams = state.favoriteTeams,
                    favoriteLeagues = state.favoriteLeagues,
                    matches = state.matches,
                    selectedDate = state.selectedDate,
                    allTeams = state.allTeams,
                    teamLogos = state.teamLogos,
                    onToggleFavorite = { viewModel.toggleFavoriteTeam(it) },
                    onMatchClick = { viewModel.openMatch(it) }
                )
                AppTab.TABLES -> TablesScreen(
                    leagues = viewModel.standingsLeagues,
                    favoriteLeagues = state.favoriteLeagues,
                    favoriteLeagueCodes = viewModel.favoriteLeagueCodes(state.favoriteLeagues),
                    favoriteTeams = state.favoriteTeams,
                    selectedLeagueCode = state.selectedTableLeagueCode,
                    standings = state.leagueStandings,
                    isLoading = state.isLoadingStandings,
                    onSelectLeague = { viewModel.loadLeagueStandings(it) },
                    onToggleFavoriteLeague = { code, name -> viewModel.toggleFavoriteLeagueByCode(code, name) },
                    onRefresh = { viewModel.loadLeagueStandings(state.selectedTableLeagueCode, forceRefresh = true) }
                )
                AppTab.CHANNELS -> AllChannelsScreen(
                    channels = state.channels,
                    favoriteChannels = state.favoriteChannels,
                    hiddenGroups = state.hiddenGroups,
                    firstGroupFocusRequester = channelsFirstGroupFocus,
                    onToggleFavoriteChannel = { viewModel.toggleFavoriteChannel(it) },
                    onPlayChannel = { ch, list, idx -> PlayerActivity.launch(context, ch.streamUrl, ch.name, list, idx) }
                )
                AppTab.SOURCES -> SourcesScreen(
                    sources = state.sources,
                    matches = state.matches,
                    favoriteLeagues = state.favoriteLeagues,
                    webConsoleUrl = state.webConsoleUrl,
                    currentVersion = state.currentVersion,
                    isSyncing = state.isSyncingSource,
                    cloudEmail = state.cloudEmail,
                    isCloudSyncing = state.isCloudSyncing,
                    cloudSyncStatus = state.cloudSyncStatus,
                    qrPairingUrl = state.qrPairingUrl,
                    onStartQrPairing = { viewModel.startQrPairing() },
                    onCancelQrPairing = { viewModel.cancelQrPairing() },
                    onSignInCloud = { email, pass, isSignUp -> viewModel.signInCloud(email, pass, isSignUp) },
                    onSignOutCloud = { viewModel.signOutCloud() },
                    onSyncCloudNow = { viewModel.syncNow() },
                    onAddXtream = { n, u, user, pass -> viewModel.addXtreamSource(n, u, user, pass) },
                    onAddM3u = { n, url -> viewModel.addM3uSource(n, url) },
                    onRefreshSource = { viewModel.refreshSource(it) },
                    onRemoveSource = { viewModel.removeSource(it) },
                    onToggleFavoriteLeague = { viewModel.toggleFavoriteLeague(it) },
                    onCheckUpdates = { viewModel.checkForUpdates(silent = false) }
                )
            }
        }

        // Dimmed backdrop when side panel is expanded (TiviMate 6.0 translucent overlay)
        if (navExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(1f)
                    .background(Color.Black.copy(alpha = 0.48f))
            )
        }

        // Left Side Navigation Panel (TiviMate 6.0 obsidian glass overlay)
        Box(
            modifier = Modifier
                .width(railWidth)
                .fillMaxHeight()
                .zIndex(2f)
                .background(
                    if (navExpanded) {
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xEB0B0D11),
                                Color(0xD4101319)
                            )
                        )
                    } else {
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xFF0B0D11), Color(0xFF0D1015))
                        )
                    }
                )
        ) {
            // Hairline right glass edge divider
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = if (navExpanded) 0.10f else 0.06f))
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .focusProperties {
                        // Entering the sidebar from anywhere in content always focuses the currently open tab
                        enter = {
                            when (state.selectedTab) {
                                AppTab.MATCHES -> matchesTabFocus
                                AppTab.FAVORITES -> favoritesTabFocus
                                AppTab.TABLES -> tablesTabFocus
                                AppTab.CHANNELS -> channelsTabFocus
                                AppTab.SOURCES -> sourcesTabFocus
                            }
                        }
                    }
                    .focusGroup()
                    .onFocusChanged { navExpanded = it.hasFocus }
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyDown &&
                            keyEvent.key == Key.DirectionRight &&
                            state.selectedTab == AppTab.CHANNELS
                        ) {
                            val moved = runCatching { channelsFirstGroupFocus.requestFocus(); true }.getOrDefault(false)
                            if (moved) return@onPreviewKeyEvent true
                        }
                        false
                    }
                    .padding(horizontal = 12.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        JogaTvLogo(modifier = Modifier.size(38.dp))
                        if (navExpanded) {
                            Spacer(Modifier.width(12.dp))
                            Row {
                                Text(
                                    text = "Joga",
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                                Text(
                                    text = "TV",
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AccentGreen,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    SideNavItem(
                        label = "Matches",
                        icon = Icons.Default.SportsSoccer,
                        selected = state.selectedTab == AppTab.MATCHES,
                        expanded = navExpanded,
                        modifier = Modifier.focusRequester(matchesTabFocus),
                        onClick = { viewModel.selectTab(AppTab.MATCHES) }
                    )
                    SideNavItem(
                        label = "Favorites (${state.favoriteTeams.size})",
                        icon = Icons.Default.Star,
                        selected = state.selectedTab == AppTab.FAVORITES,
                        expanded = navExpanded,
                        modifier = Modifier.focusRequester(favoritesTabFocus),
                        onClick = { viewModel.selectTab(AppTab.FAVORITES) }
                    )
                    SideNavItem(
                        label = "Tables",
                        icon = Icons.Default.Leaderboard,
                        selected = state.selectedTab == AppTab.TABLES,
                        expanded = navExpanded,
                        modifier = Modifier.focusRequester(tablesTabFocus),
                        onClick = { viewModel.selectTab(AppTab.TABLES) }
                    )
                    SideNavItem(
                        label = "Channels",
                        icon = Icons.Default.LiveTv,
                        selected = state.selectedTab == AppTab.CHANNELS,
                        expanded = navExpanded,
                        modifier = Modifier.focusRequester(channelsTabFocus),
                        onClick = { viewModel.selectTab(AppTab.CHANNELS) }
                    )
                    SideNavItem(
                        label = "Settings",
                        icon = Icons.Default.Settings,
                        selected = state.selectedTab == AppTab.SOURCES,
                        expanded = navExpanded,
                        modifier = Modifier.focusRequester(sourcesTabFocus),
                        onClick = { viewModel.selectTab(AppTab.SOURCES) }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SideNavItem(
                        label = "Exit JogaTV",
                        icon = Icons.Default.PowerSettingsNew,
                        selected = false,
                        expanded = navExpanded,
                        onClick = { showExitConfirm = true }
                    )
                    if (navExpanded) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(
                                text = "v${state.currentVersion}",
                                color = MutedText,
                                fontSize = 12.sp
                            )
                            if (state.channels.isNotEmpty()) {
                                Text(
                                    text = "${state.channels.size} channels",
                                    color = AccentGreen,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SideNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bgColor = when {
        focused -> Color.White
        selected -> Color.White.copy(alpha = 0.10f)
        else -> Color.Transparent
    }
    val fgColor = when {
        focused -> Color(0xFF0D1014)
        selected -> Color.White
        else -> Color(0xFF9AA3AF)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = if (focused) 1.03f else 1f
                scaleY = if (focused) 1.03f else 1f
            }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .focusable(),
        shape = RoundedCornerShape(14.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (expanded) 14.dp else 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
        ) {
            if (selected && !focused && expanded) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(18.dp)
                        .background(AccentGreen, RoundedCornerShape(2.dp))
                )
                Spacer(Modifier.width(10.dp))
            }
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected && !focused) AccentGreen else fgColor,
                modifier = Modifier.size(22.dp)
            )
            if (expanded) {
                Spacer(Modifier.width(14.dp))
                Text(
                    text = label,
                    color = fgColor,
                    fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun NavTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .focusable(),
        shape = RoundedCornerShape(10.dp),
        color = when {
            selected -> AccentGreen
            focused -> CardFocused
            else -> CardDark
        },
        border = if (focused) BorderStroke(2.dp, FocusCyan) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.Black else Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = if (selected) Color.Black else Color.White,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
fun MatchesScreen(
    state: MainUiState,
    onSelectDate: (LocalDate) -> Unit,
    onSelectLeague: (String) -> Unit,
    onToggleLiveOnly: () -> Unit,
    onClearLiveFilter: () -> Unit,
    onToggleSource: () -> Unit,
    onRefresh: () -> Unit,
    onMatchClick: (SoccerMatch) -> Unit,
    onGoToSources: () -> Unit
) {
    val today = LocalDate.now()
    val dateOptions = listOf(
        today.minusDays(1) to "Yesterday",
        today to "Today",
        today.plusDays(1) to "Tomorrow",
        today.plusDays(2) to today.plusDays(2).format(DateTimeFormatter.ofPattern("EEE MMM d"))
    )

    Column(modifier = Modifier.fillMaxSize()) {
        if (state.sources.isEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                colors = CardDefaults.cardColors(containerColor = PanelDark),
                border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "No Xtream or M3U playlist loaded yet. Add one to watch games directly.",
                        color = Color.White,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick = onGoToSources,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color.Black)
                    ) {
                        Text("Add Playlist", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Single Compact Top Bar: Date Dropdown + LIVE + League Dropdown + Source + Refresh
        var showDateMenu by remember { mutableStateOf(false) }
        var showLeagueMenu by remember { mutableStateOf(false) }
        val availableLeagues = remember(state.matches, state.favoriteLeagues) {
            state.matches.groupBy { it.leagueName }.map { (name, list) ->
                Triple(name, list.firstOrNull { it.leagueLogo.isNotBlank() }?.leagueLogo ?: "", list.size)
            }.sortedWith(compareByDescending<Triple<String, String, Int>> { it.first in state.favoriteLeagues }.thenBy { it.first })
        }
        val currentLeagueLabel = remember(state.selectedLeagueFilter, state.matches.size) {
            when (state.selectedLeagueFilter) {
                "MY_LEAGUES" -> "★ My Leagues"
                "ALL" -> "All (${state.matches.size})"
                "FAV" -> "★ My Teams"
                else -> state.selectedLeagueFilter
            }
        }

        val dateLabel = remember(state.selectedDate, today) {
            when (state.selectedDate) {
                today -> "Today"
                today.plusDays(1) -> "Tomorrow"
                today.minusDays(1) -> "Yesterday"
                else -> state.selectedDate.format(DateTimeFormatter.ofPattern("EEE M/d"))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChipButton(
                    label = "$dateLabel ▾",
                    selected = state.selectedDate == today,
                    onClick = { showDateMenu = true }
                )
                LiveFilterChip(
                    active = state.liveOnly,
                    onClick = onToggleLiveOnly
                )
                FilterChipButton(
                    label = "$currentLeagueLabel ▾",
                    selected = state.selectedLeagueFilter != "ALL",
                    onClick = { showLeagueMenu = true }
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.lastRefreshedTime.isNotBlank()) {
                    Text(
                        text = state.lastRefreshedTime,
                        color = MutedText,
                        fontSize = 11.sp
                    )
                }
                FilterChipButton(
                    label = if (state.scheduleSource == ScheduleSource.KOOORA) "Kooora (AR)" else "ESPN (EN)",
                    selected = state.scheduleSource == ScheduleSource.KOOORA,
                    onClick = onToggleSource
                )
                FilterChipButton(
                    label = "Refresh",
                    selected = false,
                    icon = Icons.Default.Refresh,
                    onClick = onRefresh
                )
            }
        }

        if (showDateMenu) {
            val dateFocusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                runCatching { dateFocusRequester.requestFocus() }
            }
            val dateChoices = remember(today) {
                (-3L..10L).map { offset ->
                    val d = today.plusDays(offset)
                    val label = when (offset) {
                        -1L -> "Yesterday (${d.format(DateTimeFormatter.ofPattern("EEE M/d"))})"
                        0L -> "Today (${d.format(DateTimeFormatter.ofPattern("EEE M/d"))})"
                        1L -> "Tomorrow (${d.format(DateTimeFormatter.ofPattern("EEE M/d"))})"
                        else -> d.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
                    }
                    d to label
                }
            }
            AlertDialog(
                onDismissRequest = { showDateMenu = false },
                containerColor = DialogGlass,
                shape = RoundedCornerShape(20.dp),
                title = {
                    Text("Select Date", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                },
                text = {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(dateChoices.size) { idx ->
                            val (date, label) = dateChoices[idx]
                            val isSelected = state.selectedDate == date
                            LeagueMenuOptionRow(
                                label = label,
                                logoUrl = "",
                                count = null,
                                selected = isSelected,
                                modifier = if (isSelected || idx == 0) Modifier.focusRequester(dateFocusRequester) else Modifier,
                                onClick = {
                                    onSelectDate(date)
                                    showDateMenu = false
                                }
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showDateMenu = false }) {
                        Text("Close", color = MutedText)
                    }
                }
            )
        }

        if (showLeagueMenu) {
            val leagueFocusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                runCatching { leagueFocusRequester.requestFocus() }
            }
            AlertDialog(
                onDismissRequest = { showLeagueMenu = false },
                containerColor = DialogGlass,
                shape = RoundedCornerShape(20.dp),
                title = {
                    Text("Filter by League", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                },
                text = {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item {
                            LeagueMenuOptionRow(
                                label = "All Leagues",
                                logoUrl = "",
                                count = state.matches.size,
                                selected = state.selectedLeagueFilter == "ALL",
                                modifier = Modifier.focusRequester(leagueFocusRequester),
                                onClick = {
                                    onSelectLeague("ALL")
                                    showLeagueMenu = false
                                }
                            )
                        }
                        if (state.favoriteLeagues.isNotEmpty()) {
                            item {
                                LeagueMenuOptionRow(
                                    label = "★ My Leagues",
                                    logoUrl = "",
                                    count = null,
                                    selected = state.selectedLeagueFilter == "MY_LEAGUES",
                                    onClick = {
                                        onSelectLeague("MY_LEAGUES")
                                        showLeagueMenu = false
                                    }
                                )
                            }
                        }
                        if (state.favoriteTeams.isNotEmpty()) {
                            item {
                                LeagueMenuOptionRow(
                                    label = "★ My Teams",
                                    logoUrl = "",
                                    count = null,
                                    selected = state.selectedLeagueFilter == "FAV",
                                    onClick = {
                                        onSelectLeague("FAV")
                                        showLeagueMenu = false
                                    }
                                )
                            }
                        }
                        items(availableLeagues) { (name, logo, count) ->
                            LeagueMenuOptionRow(
                                label = if (name in state.favoriteLeagues) "$name ★" else name,
                                logoUrl = logo,
                                count = count,
                                selected = state.selectedLeagueFilter == name,
                                onClick = {
                                    onSelectLeague(name)
                                    showLeagueMenu = false
                                }
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showLeagueMenu = false }) {
                        Text("Close", color = MutedText)
                    }
                }
            )
        }

        Spacer(Modifier.height(12.dp))

        val favTeamKeys = remember(state.favoriteTeams) {
            SoccerScheduleRepository.canonicalFavoriteSet(state.favoriteTeams)
        }
        fun isTeamFav(name: String, key: String = ""): Boolean =
            (name.isNotBlank() && SoccerScheduleRepository.canonicalTeamKey(name) in favTeamKeys) ||
                (key.isNotBlank() && SoccerScheduleRepository.canonicalTeamKey(key) in favTeamKeys)
        fun isMatchTeamFav(m: SoccerMatch): Boolean =
            isTeamFav(m.homeTeam, m.homeKey) || isTeamFav(m.awayTeam, m.awayKey)

        val filtered = remember(state.matches, state.selectedLeagueFilter, favTeamKeys, state.favoriteLeagues, state.liveOnly) {
            val baseList = if (state.liveOnly) {
                state.matches.filter { it.statusState == "in" }
            } else {
                state.matches
            }
            val list = when (state.selectedLeagueFilter) {
                "MY_LEAGUES" -> baseList.filter {
                    it.leagueName in state.favoriteLeagues || isMatchTeamFav(it)
                }
                "ALL" -> baseList
                "FAV" -> baseList.filter { isMatchTeamFav(it) }
                else -> baseList.filter { it.leagueName == state.selectedLeagueFilter }
            }
            // Bubble favorite-team matches to top when viewing All
            list.sortedByDescending { isMatchTeamFav(it) }
        }

        if (state.isLoadingMatches) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentGreen)
            }
        } else if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(CardDark, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SportsSoccer,
                            contentDescription = null,
                            tint = MutedText,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (state.liveOnly) "No live matches right now" else "No soccer matches found for this selection",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Your filters may be hiding matches.",
                        color = MutedText,
                        fontSize = 14.sp
                    )
                    if (state.liveOnly) {
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = onClearLiveFilter,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp)
                        ) {
                            Text("Clear Live filter", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        } else {
            val topGames = remember(filtered, favTeamKeys) {
                filtered.filter { isMatchTeamFav(it) }.take(12)
            }
            val groupedByLeague = remember(filtered, state.favoriteLeagues) {
                filtered.groupBy { it.leagueName }
                    .entries
                    .sortedByDescending { it.key in state.favoriteLeagues }
                    .toList()
            }
            val datePrefix = remember(state.selectedDate, today) {
                when (state.selectedDate) {
                    today -> "Today"
                    today.plusDays(1) -> "Tomorrow"
                    today.minusDays(1) -> "Yesterday"
                    else -> state.selectedDate.format(DateTimeFormatter.ofPattern("EEE M/d"))
                }
            }
            var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(30_000L)
                    nowMs = System.currentTimeMillis()
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                if (topGames.isNotEmpty() && state.selectedLeagueFilter in setOf("ALL", "MY_LEAGUES")) {
                    item(key = "section_top_games") {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(bottom = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .background(CardDark, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = FocusCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Top Games",
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                            ) {
                                items(topGames, key = { "top_${it.id}" }) { match ->
                                    MatchCard(
                                        match = match,
                                        isHomeFav = isTeamFav(match.homeTeam, match.homeKey),
                                        isAwayFav = isTeamFav(match.awayTeam, match.awayKey),
                                        isLeagueFav = match.leagueName in state.favoriteLeagues,
                                        datePrefix = datePrefix,
                                        nowMs = nowMs,
                                        modifier = Modifier.width(196.dp),
                                        onClick = { onMatchClick(match) }
                                    )
                                }
                            }
                        }
                    }
                }

                items(groupedByLeague, key = { "league_${it.key}" }) { (leagueName, leagueMatches) ->
                    val leagueLogo = leagueMatches.firstOrNull { it.leagueLogo.isNotBlank() }?.leagueLogo ?: ""
                    val isFavLeague = leagueName in state.favoriteLeagues
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            if (leagueLogo.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .padding(2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = leagueLogo,
                                        contentDescription = leagueName,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .background(CardDark, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SportsSoccer,
                                        contentDescription = null,
                                        tint = AccentGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = leagueName,
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (isFavLeague) {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = GoldStar,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            items(leagueMatches, key = { "${leagueName}_${it.id}" }) { match ->
                                MatchCard(
                                    match = match,
                                    isHomeFav = isTeamFav(match.homeTeam, match.homeKey),
                                    isAwayFav = isTeamFav(match.awayTeam, match.awayKey),
                                    isLeagueFav = isFavLeague,
                                    datePrefix = datePrefix,
                                    nowMs = nowMs,
                                    modifier = Modifier.width(196.dp),
                                    onClick = { onMatchClick(match) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LeagueMenuOptionRow(
    label: String,
    logoUrl: String,
    count: Int?,
    selected: Boolean,
    isFavorite: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .focusable(),
        shape = RoundedCornerShape(12.dp),
        color = when {
            focused -> Color.White
            selected -> AccentGreen.copy(alpha = 0.16f)
            else -> GlassTint
        },
        border = if (selected && !focused) BorderStroke(1.dp, AccentGreen.copy(alpha = 0.45f)) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (logoUrl.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .padding(2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = logoUrl,
                            contentDescription = label,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = label,
                    color = when {
                        focused -> BgDark
                        selected -> AccentGreen
                        else -> Color.White
                    },
                    fontSize = 14.sp,
                    fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isFavorite) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = "Favorite",
                        tint = GoldStar,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            if (count != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$count",
                    color = if (focused) BgDark.copy(alpha = 0.7f) else MutedText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun FilterChipButton(
    label: String,
    selected: Boolean,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .graphicsLayer {
                scaleX = if (focused) 1.03f else 1f
                scaleY = if (focused) 1.03f else 1f
            }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(22.dp))
            .clickable { onClick() }
            .focusable(),
        shape = RoundedCornerShape(22.dp),
        color = when {
            focused -> Color.White
            selected -> AccentGreen.copy(alpha = 0.18f)
            else -> GlassTint
        },
        border = when {
            focused -> null
            selected -> BorderStroke(1.dp, AccentGreen.copy(alpha = 0.55f))
            else -> BorderStroke(0.5.dp, HairlineBorder)
        }
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .padding(
                    horizontal = if (label.isBlank()) 10.dp else 14.dp,
                    vertical = 8.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    null,
                    tint = when {
                        focused -> BgDark
                        selected -> AccentGreen
                        else -> Color.White.copy(alpha = 0.9f)
                    },
                    modifier = Modifier.size(16.dp)
                )
                if (label.isNotBlank()) Spacer(Modifier.width(6.dp))
            }
            if (label.isNotBlank()) {
                Text(
                    text = label,
                    color = when {
                        focused -> BgDark
                        selected -> AccentGreen
                        else -> Color.White
                    },
                    fontSize = 13.sp,
                    fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private val CrestDominantColorCache = java.util.concurrent.ConcurrentHashMap<String, Color>()

private val CardPanelPalette = listOf(
    Color(0xFF5F8FE6), // Soft Cornflower Blue
    Color(0xFFE59F41), // Warm Amber
    Color(0xFF5E9E69), // Sage Green
    Color(0xFF6F637B), // Muted Plum
    Color(0xFFC87E8C), // Dusty Rose
    Color(0xFF4E8E92), // Muted Teal
    Color(0xFF52718C), // Cool Slate Blue
    Color(0xFFA594CE)  // Soft Lavender
)

private fun sampleDominantCrestColor(bitmap: android.graphics.Bitmap): Color? {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return null
    val stepX = (w / 16).coerceAtLeast(1)
    val stepY = (h / 16).coerceAtLeast(1)

    var opaqueCount = 0
    var allR = 0L
    var allG = 0L
    var allB = 0L

    var chromaCount = 0
    var chrR = 0L
    var chrG = 0L
    var chrB = 0L

    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val px = bitmap.getPixel(x, y)
            val a = (px ushr 24) and 0xFF
            if (a >= 128) {
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                opaqueCount++
                allR += r
                allG += g
                allB += b
                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                if (maxC - minC >= 38) {
                    chromaCount++
                    chrR += r
                    chrG += g
                    chrB += b
                }
            }
            x += stepX
        }
        y += stepY
    }

    if (opaqueCount == 0) return null
    return if (chromaCount * 4 >= opaqueCount) {
        Color(
            red = (chrR / chromaCount).toInt(),
            green = (chrG / chromaCount).toInt(),
            blue = (chrB / chromaCount).toInt()
        )
    } else {
        Color(
            red = (allR / opaqueCount).toInt(),
            green = (allG / opaqueCount).toInt(),
            blue = (allB / opaqueCount).toInt()
        )
    }
}

private fun resolveCardColors(
    match: SoccerMatch,
    sampledHomeCrest: Color? = null,
    sampledAwayCrest: Color? = null
): Pair<Color, Color> {
    fun parseHexColor(hex: String): Color? {
        val clean = hex.trim().removePrefix("#")
        if (clean.length != 6) return null
        val rgb = clean.toIntOrNull(16) ?: return null
        return Color(0xFF000000.toInt() or rgb)
    }

    fun colorDist(a: Color, b: Color): Float {
        return kotlin.math.abs(a.red - b.red) +
            kotlin.math.abs(a.green - b.green) +
            kotlin.math.abs(a.blue - b.blue)
    }

    fun luma(c: Color): Float = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
    fun isReddish(c: Color): Boolean = c.red > c.green + 0.16f && c.red > c.blue + 0.16f
    fun isBluish(c: Color): Boolean = c.blue > c.red + 0.16f && c.blue >= c.green
    fun isGreenish(c: Color): Boolean = c.green > c.red + 0.12f && c.green > c.blue + 0.06f
    fun isYellowish(c: Color): Boolean = c.red > 0.62f && c.green > 0.48f && c.blue < 0.35f

    fun clashesWithCrest(panel: Color, crest: Color): Boolean {
        if (colorDist(panel, crest) < 0.72f) return true
        if (isReddish(crest) && isReddish(panel)) return true
        if (isBluish(crest) && isBluish(panel)) return true
        if (isGreenish(crest) && isGreenish(panel)) return true
        if (isYellowish(crest) && isYellowish(panel)) return true
        val crestLuma = luma(crest)
        val panelLuma = luma(panel)
        // Very light / white crest needs a richer darker panel; very dark crest needs an airy brighter panel
        if (crestLuma > 0.76f && panelLuma > 0.56f) return true
        if (crestLuma < 0.24f && panelLuma < 0.44f) return true
        return false
    }

    fun pickContrastingPanel(sampledCrest: Color?, teamColorHex: String, seed: String, avoid: Color? = null): Color {
        val crest = sampledCrest ?: parseHexColor(teamColorHex)
        val start = (seed.hashCode().let { if (it < 0) -it else it }) % CardPanelPalette.size
        for (offset in CardPanelPalette.indices) {
            val candidate = CardPanelPalette[(start + offset) % CardPanelPalette.size]
            if (avoid != null && colorDist(candidate, avoid) < 0.40f) continue
            if (crest != null && clashesWithCrest(candidate, crest)) continue
            return candidate
        }
        return CardPanelPalette
            .filter { avoid == null || colorDist(it, avoid) >= 0.30f }
            .maxByOrNull { c -> if (crest != null) colorDist(c, crest) else 1f }
            ?: CardPanelPalette[start]
    }

    val home = pickContrastingPanel(sampledHomeCrest, match.homeColor, match.homeTeam)
    val away = pickContrastingPanel(sampledAwayCrest, match.awayColor, match.awayTeam, avoid = home)
    return home to away
}

@Composable
fun MatchCard(
    match: SoccerMatch,
    isHomeFav: Boolean,
    isAwayFav: Boolean,
    isLeagueFav: Boolean = false,
    datePrefix: String = "",
    nowMs: Long = System.currentTimeMillis(),
    modifier: Modifier = Modifier.fillMaxWidth(),
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var sampledHomeCrest by remember(match.homeLogo) { mutableStateOf(CrestDominantColorCache[match.homeLogo]) }
    var sampledAwayCrest by remember(match.awayLogo) { mutableStateOf(CrestDominantColorCache[match.awayLogo]) }

    val (targetHomeBg, targetAwayBg) = remember(match.id, match.homeColor, match.awayColor, sampledHomeCrest, sampledAwayCrest) {
        resolveCardColors(match, sampledHomeCrest, sampledAwayCrest)
    }
    val homeBg by animateColorAsState(targetValue = targetHomeBg, animationSpec = tween(220), label = "homeBg")
    val awayBg by animateColorAsState(targetValue = targetAwayBg, animationSpec = tween(220), label = "awayBg")

    val homeLogoReq = remember(match.homeLogo) {
        if (match.homeLogo.isBlank()) null
        else ImageRequest.Builder(context).data(match.homeLogo).size(128, 128).allowHardware(false).build()
    }
    val awayLogoReq = remember(match.awayLogo) {
        if (match.awayLogo.isBlank()) null
        else ImageRequest.Builder(context).data(match.awayLogo).size(128, 128).allowHardware(false).build()
    }
    val localTime = remember(match.startTimeMs) {
        if (match.startTimeMs == 0L) "" else {
            Instant.ofEpochMilli(match.startTimeMs)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("h:mm a"))
        }
    }
    val diffMs = if (match.startTimeMs > 0L) match.startTimeMs - nowMs else Long.MAX_VALUE
    val minsUntil = if (diffMs in -120_000L..1_800_000L) {
        ((diffMs + 59_999L) / 60_000L).toInt().coerceAtLeast(0)
    } else -1
    val isStartingSoon = match.statusState == "pre" && minsUntil in 0..30

    val badgeText = when {
        match.statusState == "in" -> "LIVE ${match.statusDetail}"
        match.statusState == "post" -> if (localTime.isNotBlank()) "$localTime • ${match.statusDetail.ifBlank { "FT" }}" else match.statusDetail.ifBlank { "FT" }
        isStartingSoon && minsUntil >= 1 -> "In ${minsUntil}m"
        isStartingSoon -> "Starting soon"
        else -> if (datePrefix.isNotBlank() && localTime.isNotBlank()) "$datePrefix $localTime" else localTime
    }

    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = if (focused) 1.035f else 1f
                scaleY = if (focused) 1.035f else 1f
            }
            .clip(RoundedCornerShape(14.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .focusable(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF161A21),
        border = BorderStroke(
            width = if (focused) 2.5.dp else 0.8.dp,
            color = when {
                focused -> Color.White
                isHomeFav || isAwayFav -> GoldStar.copy(alpha = 0.55f)
                else -> HairlineBorder
            }
        )
    ) {
        Column {
            // Split-Color Team Crest Banner (compact StreamFC proportions)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(homeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        if (homeLogoReq != null) {
                            AsyncImage(
                                model = homeLogoReq,
                                contentDescription = match.homeTeam,
                                modifier = Modifier
                                    .padding(top = 18.dp, bottom = 4.dp)
                                    .size(42.dp),
                                contentScale = ContentScale.Fit,
                                onSuccess = { state ->
                                    if (sampledHomeCrest == null) {
                                        val bmp = (state.result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                                        val sampled = bmp?.let { sampleDominantCrestColor(it) }
                                        if (sampled != null) {
                                            CrestDominantColorCache[match.homeLogo] = sampled
                                            sampledHomeCrest = sampled
                                        }
                                    }
                                }
                            )
                        } else {
                            Text(
                                text = match.homeShort.take(3).uppercase(),
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(awayBg),
                        contentAlignment = Alignment.Center
                    ) {
                        if (awayLogoReq != null) {
                            AsyncImage(
                                model = awayLogoReq,
                                contentDescription = match.awayTeam,
                                modifier = Modifier
                                    .padding(top = 18.dp, bottom = 4.dp)
                                    .size(42.dp),
                                contentScale = ContentScale.Fit,
                                onSuccess = { state ->
                                    if (sampledAwayCrest == null) {
                                        val bmp = (state.result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                                        val sampled = bmp?.let { sampleDominantCrestColor(it) }
                                        if (sampled != null) {
                                            CrestDominantColorCache[match.awayLogo] = sampled
                                            sampledAwayCrest = sampled
                                        }
                                    }
                                }
                            )
                        } else {
                            Text(
                                text = match.awayShort.take(3).uppercase(),
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Top-left compact floating time / countdown / LIVE pill
                if (badgeText.isNotBlank()) {
                    Text(
                        text = badgeText,
                        color = Color.White,
                        fontSize = 8.5.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(5.dp)
                            .background(
                                color = when {
                                    match.statusState == "in" -> LiveRed
                                    isStartingSoon -> Color(0xE0D97706)
                                    else -> Color(0xB3090B0E)
                                },
                                shape = RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 5.dp, vertical = 1.5.dp)
                    )
                }

                // Top-right compact TV count pill
                if (match.broadcasters.isNotEmpty()) {
                    Text(
                        text = "${match.broadcasters.size} TV",
                        color = AccentGreen,
                        fontSize = 8.5.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .background(Color(0xB3090B0E), RoundedCornerShape(6.dp))
                            .padding(horizontal = 5.dp, vertical = 1.5.dp)
                    )
                }
            }

            // Bottom Obsidian Footer with Team Names, Stars & Scores
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF161A21))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                BroadcastTeamLine(
                    name = match.homeTeam,
                    score = if (match.statusState != "pre") match.homeScore else "",
                    isFav = isHomeFav
                )
                BroadcastTeamLine(
                    name = match.awayTeam,
                    score = if (match.statusState != "pre") match.awayScore else "",
                    isFav = isAwayFav
                )
            }
        }
    }
}

@Composable
fun LiveFilterChip(active: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .graphicsLayer {
                scaleX = if (focused) 1.03f else 1f
                scaleY = if (focused) 1.03f else 1f
            }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(22.dp))
            .clickable { onClick() }
            .focusable(),
        shape = RoundedCornerShape(22.dp),
        color = when {
            focused -> Color.White
            active -> LiveRed
            else -> GlassTint
        },
        border = if (!focused && !active) BorderStroke(0.5.dp, HairlineBorder) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(if (active && !focused) Color.White else LiveRed, CircleShape)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "LIVE",
                color = when {
                    focused -> BgDark
                    else -> Color.White
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun BroadcastTeamLine(name: String, score: String, isFav: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (isFav) {
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.Star, null, tint = GoldStar, modifier = Modifier.size(13.dp))
            }
        }
        if (score.isNotBlank()) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = score,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun TeamScoreRow(name: String, logo: String, score: String, isFav: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            if (logo.isNotBlank()) {
                AsyncImage(
                    model = logo,
                    contentDescription = name,
                    modifier = Modifier.size(26.dp),
                    contentScale = ContentScale.Fit
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .background(CardDark, CircleShape)
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = name,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (isFav) {
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Default.Star, null, tint = GoldStar, modifier = Modifier.size(16.dp))
            }
        }
        if (score.isNotBlank()) {
            Text(
                text = score,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun MatchDetailScreen(
    match: SoccerMatch,
    matchedChannels: List<MatchedChannel>,
    isMatchingChannels: Boolean,
    matchLineups: MatchLineups?,
    isLoadingLineups: Boolean,
    matchStandings: LeagueStandings?,
    isLoadingStandings: Boolean,
    allChannels: List<Channel>,
    favoriteTeams: Set<String>,
    favoriteChannels: Set<String>,
    isLeagueFavorite: Boolean = false,
    onToggleFavorite: (String) -> Unit,
    onToggleFavoriteChannel: (String) -> Unit,
    onLoadLineups: () -> Unit,
    onLoadStandings: () -> Unit,
    onPlayChannel: (Channel, List<Channel>, Int) -> Unit,
    onBack: () -> Unit
) {
    var showSearch by remember { mutableStateOf(false) }
    var showFavoritesOnly by remember { mutableStateOf(false) }
    var showLineups by remember { mutableStateOf(false) }
    var showTable by remember { mutableStateOf(false) }
    var manualQuery by remember { mutableStateOf("") }
    val localTime = remember(match.startTimeMs) {
        if (match.startTimeMs == 0L) "" else {
            Instant.ofEpochMilli(match.startTimeMs)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("EEE, MMM d • h:mm a"))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(BgTopGlow, BgDark, Color(0xFF0A0C10))
                )
            )
            .padding(26.dp)
    ) {
        // Sleek Translucent Hero Match Header
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = PanelDark,
            border = BorderStroke(0.8.dp, HairlineBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FilterChipButton(
                    label = "Back",
                    selected = false,
                    icon = Icons.Default.ArrowBack,
                    onClick = onBack
                )
                if (match.homeLogo.isNotBlank()) {
                    AsyncImage(
                        model = match.homeLogo,
                        contentDescription = match.homeTeam,
                        modifier = Modifier.size(38.dp),
                        contentScale = ContentScale.Fit
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    val scoreText = if (match.statusState != "pre" && match.homeScore.isNotBlank()) {
                        "${match.homeTeam}  ${match.homeScore} - ${match.awayScore}  ${match.awayTeam}"
                    } else {
                        "${match.homeTeam}  vs  ${match.awayTeam}"
                    }
                    Text(
                        text = scoreText,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${match.leagueName}  •  $localTime" +
                            if (match.broadcasters.isNotEmpty()) "  •  ${match.broadcasters.joinToString(", ")}" else "",
                        fontSize = 13.sp,
                        color = MutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (match.awayLogo.isNotBlank()) {
                    AsyncImage(
                        model = match.awayLogo,
                        contentDescription = match.awayTeam,
                        modifier = Modifier.size(38.dp),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Favorite Team Toggles + Channels / Lineups / Search
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val favTeamKeys = remember(favoriteTeams) {
                SoccerScheduleRepository.canonicalFavoriteSet(favoriteTeams)
            }
            val homeFav = SoccerScheduleRepository.canonicalTeamKey(match.homeTeam) in favTeamKeys ||
                (match.homeKey.isNotBlank() && SoccerScheduleRepository.canonicalTeamKey(match.homeKey) in favTeamKeys)
            val awayFav = SoccerScheduleRepository.canonicalTeamKey(match.awayTeam) in favTeamKeys ||
                (match.awayKey.isNotBlank() && SoccerScheduleRepository.canonicalTeamKey(match.awayKey) in favTeamKeys)
            FilterChipButton(
                label = if (homeFav) "★ ${match.homeTeam} (Favorited)" else "☆ Favorite ${match.homeTeam}",
                selected = homeFav,
                onClick = { onToggleFavorite(match.homeKey) }
            )
            FilterChipButton(
                label = if (awayFav) "★ ${match.awayTeam} (Favorited)" else "☆ Favorite ${match.awayTeam}",
                selected = awayFav,
                onClick = { onToggleFavorite(match.awayKey) }
            )
            FilterChipButton(
                label = "Channels",
                selected = !showLineups && !showTable && !showFavoritesOnly && !showSearch,
                icon = Icons.Default.LiveTv,
                onClick = {
                    showLineups = false
                    showTable = false
                    showFavoritesOnly = false
                    showSearch = false
                    manualQuery = ""
                }
            )
            FilterChipButton(
                label = if (isLoadingLineups) "Lineups..." else "Lineups",
                selected = showLineups,
                icon = Icons.Default.SportsSoccer,
                onClick = {
                    showLineups = true
                    showTable = false
                    showFavoritesOnly = false
                    showSearch = false
                    onLoadLineups()
                }
            )
            FilterChipButton(
                label = if (isLoadingStandings) "Table..." else "Table",
                selected = showTable,
                icon = Icons.Default.Leaderboard,
                onClick = {
                    showTable = true
                    showLineups = false
                    showFavoritesOnly = false
                    showSearch = false
                    onLoadStandings()
                }
            )
            if (favoriteChannels.isNotEmpty()) {
                FilterChipButton(
                    label = "★ My Channels (${favoriteChannels.size})",
                    selected = showFavoritesOnly,
                    onClick = {
                        showLineups = false
                        showTable = false
                        showFavoritesOnly = !showFavoritesOnly
                        if (showFavoritesOnly) {
                            showSearch = false
                            manualQuery = ""
                        }
                    }
                )
            }
            FilterChipButton(
                label = "",
                selected = showSearch,
                icon = Icons.Default.Search,
                onClick = {
                    showLineups = false
                    showTable = false
                    showFavoritesOnly = false
                    showSearch = !showSearch
                    if (!showSearch) manualQuery = ""
                }
            )
        }

        Spacer(Modifier.height(14.dp))

        if (showLineups) {
            LineupsView(
                lineups = matchLineups,
                isLoading = isLoadingLineups,
                homeLogoFallback = match.homeLogo,
                awayLogoFallback = match.awayLogo,
                homeColorFallback = match.homeColor,
                awayColorFallback = match.awayColor
            )
            return
        }

        if (showTable) {
            StandingsTableView(
                standings = matchStandings,
                isLoading = isLoadingStandings,
                favoriteTeams = favoriteTeams,
                isLeagueFavorite = isLeagueFavorite,
                highlightTeams = setOf(match.homeTeam, match.awayTeam, match.homeKey, match.awayKey),
                modifier = Modifier.fillMaxSize()
            )
            return
        }

        if (showSearch) {
            TvTextField(
                value = manualQuery,
                onValueChange = { manualQuery = it },
                label = "Search all ${allChannels.size} channels",
                placeholder = "e.g. beIN, Sky, Sport TV",
                leadingIcon = Icons.Default.Search
            )
            Spacer(Modifier.height(14.dp))
        }

        val displayList: List<MatchedChannel> = remember(manualQuery, matchedChannels, showFavoritesOnly, favoriteChannels, allChannels) {
            when {
                showFavoritesOnly -> {
                    val byId = allChannels.associateBy { it.id }
                    favoriteChannels.mapNotNull { id ->
                        byId[id]?.let { MatchedChannel(it, "★ Favorite Channel", 250) }
                    }
                }
                manualQuery.length < 2 -> matchedChannels
                else -> {
                    val q = manualQuery.lowercase().trim()
                    val out = ArrayList<MatchedChannel>(80)
                    for (i in allChannels.indices) {
                        val ch = allChannels[i]
                        if (ch.name.contains(q, ignoreCase = true) || ch.groupTitle.contains(q, ignoreCase = true)) {
                            val isFav = ch.id in favoriteChannels
                            out.add(
                                MatchedChannel(
                                    ch,
                                    if (isFav) "★ Favorite • Search match" else "Search match",
                                    if (isFav) 200 else 100
                                )
                            )
                            if (out.size >= 80) break
                        }
                    }
                    out.sortByDescending { it.score }
                    out
                }
            }
        }

        if (isMatchingChannels && manualQuery.isBlank() && !showFavoritesOnly) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = AccentGreen)
                    Spacer(Modifier.height(10.dp))
                    Text("Matching broadcasters in your playlist...", color = MutedText, fontSize = 14.sp)
                }
            }
        } else if (allChannels.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No Xtream or M3U channels loaded yet. Go to 'Xtream / M3U' tab to add your playlist.",
                    color = MutedText,
                    fontSize = 16.sp
                )
            }
        } else if (displayList.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No automatic broadcaster match found. Use the search box above (e.g. 'beIN', 'Sky', 'USA', 'NBC').",
                    color = MutedText,
                    fontSize = 15.sp
                )
            }
        } else {
            Text(
                text = when {
                    showFavoritesOnly -> "★ Favorite Channels (${displayList.size})"
                    manualQuery.isBlank() -> "Matched Channels (${displayList.size})"
                    else -> "Search Results (${displayList.size})"
                },
                color = AccentGreen,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            val channelList = remember(displayList) { displayList.map { it.channel } }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(displayList.size, key = { idx -> displayList[idx].channel.id }) { idx ->
                    val item = displayList[idx]
                    ChannelRowCard(
                        channel = item.channel,
                        subtitle = "${item.matchReason} • ${item.channel.groupTitle.ifBlank { "Live TV" }}",
                        isFavorite = item.channel.id in favoriteChannels,
                        onToggleFavorite = { onToggleFavoriteChannel(item.channel.id) },
                        onClick = { onPlayChannel(item.channel, channelList, idx) }
                    )
                }
            }
        }
    }
}

@Composable
fun ChannelRowCard(
    channel: Channel,
    subtitle: String,
    isFavorite: Boolean = false,
    rowModifier: Modifier = Modifier,
    onToggleFavorite: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = rowModifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused }
                .clip(RoundedCornerShape(10.dp))
                .clickable { onClick() }
                .focusable(),
            shape = RoundedCornerShape(10.dp),
            color = when {
                focused -> Color.White.copy(alpha = 0.14f)
                else -> Color.Transparent
            }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    // Frameless channel logo with TiviMate-style TV badge placeholder when missing/broken
                    val tvPlaceholder = painterResource(id = R.drawable.ic_channel_tv_placeholder)
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(34.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (channel.logoUrl.isNotBlank()) {
                            AsyncImage(
                                model = channel.logoUrl,
                                contentDescription = channel.name,
                                placeholder = tvPlaceholder,
                                error = tvPlaceholder,
                                fallback = tvPlaceholder,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Image(
                                painter = tvPlaceholder,
                                contentDescription = channel.name,
                                modifier = Modifier.size(34.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = channel.name,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isFavorite) {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = "Favorite",
                                    tint = GoldStar,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Text(
                            text = subtitle,
                            color = if (focused) Color.White.copy(alpha = 0.78f) else MutedText,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play",
                    tint = if (focused) Color.White else AccentGreen,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        if (onToggleFavorite != null) {
            var starFocused by remember { mutableStateOf(false) }
            Surface(
                modifier = Modifier
                    .size(46.dp)
                    .onFocusChanged { starFocused = it.isFocused }
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onToggleFavorite() }
                    .focusable(),
                shape = RoundedCornerShape(10.dp),
                color = when {
                    starFocused -> Color.White
                    else -> Color.Transparent
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isFavorite) "Remove Favorite" else "Add Favorite",
                        tint = when {
                            starFocused -> BgDark
                            isFavorite -> GoldStar
                            else -> MutedText.copy(alpha = 0.65f)
                        },
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun FavoritesScreen(
    favoriteTeams: Set<String>,
    favoriteLeagues: Set<String>,
    matches: List<SoccerMatch>,
    selectedDate: LocalDate,
    allTeams: List<String>,
    teamLogos: Map<String, String>,
    onToggleFavorite: (String) -> Unit,
    onMatchClick: (SoccerMatch) -> Unit
) {
    var showTeamPicker by remember { mutableStateOf(false) }
    var showTeamsDropdown by remember { mutableStateOf(false) }
    var selectedTeamFilter by remember { mutableStateOf<String?>(null) }
    var teamSearch by remember { mutableStateOf("") }
    val resolvedTeamLogos = remember(teamLogos, matches) {
        val map = LinkedHashMap<String, String>(teamLogos)
        for (m in matches) {
            if (m.homeLogo.isNotBlank()) {
                map.putIfAbsent(m.homeTeam, m.homeLogo)
                if (m.homeKey.isNotBlank()) map.putIfAbsent(m.homeKey, m.homeLogo)
            }
            if (m.awayLogo.isNotBlank()) {
                map.putIfAbsent(m.awayTeam, m.awayLogo)
                if (m.awayKey.isNotBlank()) map.putIfAbsent(m.awayKey, m.awayLogo)
            }
        }
        map
    }
    val lowerTeamLogos = remember(resolvedTeamLogos) {
        resolvedTeamLogos.entries.associate { (k, v) -> k.lowercase() to v }
    }
    fun resolveLogo(teamName: String): String {
        val exact = resolvedTeamLogos[teamName]
        if (!exact.isNullOrBlank()) return exact
        val lower = teamName.lowercase()
        val lowerHit = lowerTeamLogos[lower]
        if (!lowerHit.isNullOrBlank()) return lowerHit
        return lowerTeamLogos.entries.firstOrNull { (k, v) ->
            v.isNotBlank() && (k.contains(lower) || lower.contains(k))
        }?.value ?: ""
    }
    val datePrefix = remember(selectedDate) {
        val today = LocalDate.now()
        when (selectedDate) {
            today -> "Today"
            today.plusDays(1) -> "Tomorrow"
            today.minusDays(1) -> "Yesterday"
            else -> selectedDate.format(DateTimeFormatter.ofPattern("EEE M/d"))
        }
    }
    val sortedFavTeams = remember(favoriteTeams) { favoriteTeams.toList().sorted() }
    LaunchedEffect(favoriteTeams) {
        if (selectedTeamFilter != null && selectedTeamFilter !in favoriteTeams) {
            selectedTeamFilter = null
        }
    }
    val allTeamsInSchedule = remember(matches, allTeams, favoriteTeams) {
        val fromMatches = matches.flatMap { listOf(it.homeTeam, it.awayTeam) }
        val all = (fromMatches + allTeams + com.soccertv.app.data.KnownTeams.popularTeams + favoriteTeams).distinct().sorted()
        // Show favorited teams first for quick management
        val favs = all.filter { it in favoriteTeams }
        val rest = all.filter { it !in favoriteTeams }
        favs + rest
    }
    val favTeamKeys = remember(favoriteTeams) {
        SoccerScheduleRepository.canonicalFavoriteSet(favoriteTeams)
    }
    val allFavMatches = remember(matches, favTeamKeys) {
        matches.filter {
            SoccerScheduleRepository.canonicalTeamKey(it.homeTeam) in favTeamKeys ||
                SoccerScheduleRepository.canonicalTeamKey(it.awayTeam) in favTeamKeys ||
                (it.homeKey.isNotBlank() && SoccerScheduleRepository.canonicalTeamKey(it.homeKey) in favTeamKeys) ||
                (it.awayKey.isNotBlank() && SoccerScheduleRepository.canonicalTeamKey(it.awayKey) in favTeamKeys)
        }
    }
    val displayedMatches = remember(allFavMatches, selectedTeamFilter) {
        val sel = selectedTeamFilter
        if (sel == null) allFavMatches
        else {
            val selKey = SoccerScheduleRepository.canonicalTeamKey(sel)
            allFavMatches.filter {
                SoccerScheduleRepository.canonicalTeamKey(it.homeTeam) == selKey ||
                    SoccerScheduleRepository.canonicalTeamKey(it.awayTeam) == selKey ||
                    (it.homeKey.isNotBlank() && SoccerScheduleRepository.canonicalTeamKey(it.homeKey) == selKey) ||
                    (it.awayKey.isNotBlank() && SoccerScheduleRepository.canonicalTeamKey(it.awayKey) == selKey)
            }
        }
    }

    if (showTeamsDropdown) {
        val firstItemFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            delay(40)
            runCatching { firstItemFocus.requestFocus() }
        }
        AlertDialog(
            onDismissRequest = { showTeamsDropdown = false },
            containerColor = DialogGlass,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    "My Favorite Teams (${sortedFavTeams.size})",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                LazyColumn(
                    modifier = Modifier.height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "all_my_teams") {
                        LeagueMenuOptionRow(
                            label = "★ All Favorite Teams",
                            logoUrl = "",
                            count = allFavMatches.size,
                            selected = selectedTeamFilter == null,
                            modifier = Modifier.focusRequester(firstItemFocus),
                            onClick = {
                                selectedTeamFilter = null
                                showTeamsDropdown = false
                            }
                        )
                    }
                    items(sortedFavTeams, key = { "fav_tm_$it" }) { team ->
                        val teamMatchCount = allFavMatches.count {
                            it.homeTeam == team || it.awayTeam == team || it.homeKey == team || it.awayKey == team
                        }
                        val teamLogo = resolveLogo(team)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LeagueMenuOptionRow(
                                label = if (teamLogo.isNotBlank()) team else "★ $team",
                                logoUrl = teamLogo,
                                count = if (teamMatchCount > 0) teamMatchCount else null,
                                selected = selectedTeamFilter == team,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    selectedTeamFilter = team
                                    showTeamsDropdown = false
                                }
                            )
                            var delFocused by remember { mutableStateOf(false) }
                            Surface(
                                modifier = Modifier
                                    .size(44.dp)
                                    .onFocusChanged { delFocused = it.isFocused }
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onToggleFavorite(team) }
                                    .focusable(),
                                shape = RoundedCornerShape(12.dp),
                                color = if (delFocused) LiveRed else GlassTint
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Remove $team",
                                        tint = if (delFocused) Color.White else LiveRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showTeamsDropdown = false }) {
                    Text("Close", color = MutedText)
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Single compact header row (matches MatchesScreen dropdown style)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (showTeamPicker) {
                    "Manage Favorite Teams (${favoriteTeams.size})"
                } else {
                    "Favorite Team Matches (${displayedMatches.size})"
                },
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!showTeamPicker && favoriteTeams.isNotEmpty()) {
                    val dropdownLabel = if (selectedTeamFilter != null) {
                        "★ $selectedTeamFilter ▾"
                    } else {
                        "★ My Teams (${favoriteTeams.size}) ▾"
                    }
                    FilterChipButton(
                        label = dropdownLabel,
                        selected = true,
                        onClick = { showTeamsDropdown = true }
                    )
                }
                FilterChipButton(
                    label = if (showTeamPicker) "Show Matches (${displayedMatches.size})" else "Add / Manage Teams",
                    selected = showTeamPicker,
                    icon = if (showTeamPicker) Icons.Default.SportsSoccer else Icons.Default.Add,
                    onClick = { showTeamPicker = !showTeamPicker }
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        if (showTeamPicker) {
            TvTextField(
                value = teamSearch,
                onValueChange = { teamSearch = it },
                label = "Search teams to favorite",
                placeholder = "e.g. Inter, Arsenal, Real Madrid",
                leadingIcon = Icons.Default.Search
            )
            Spacer(Modifier.height(12.dp))

            val filteredTeams = remember(teamSearch, allTeamsInSchedule) {
                if (teamSearch.isBlank()) allTeamsInSchedule.take(60)
                else allTeamsInSchedule.filter { it.contains(teamSearch, ignoreCase = true) }.take(60)
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 240.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filteredTeams) { team ->
                    val isFav = SoccerScheduleRepository.canonicalTeamKey(team) in favTeamKeys
                    var focused by remember { mutableStateOf(false) }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focused = it.isFocused }
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToggleFavorite(team) }
                            .focusable(),
                        shape = RoundedCornerShape(12.dp),
                        color = if (focused) Color.White else CardDark,
                        border = when {
                            focused -> null
                            isFav -> BorderStroke(1.dp, AccentGreen.copy(alpha = 0.55f))
                            else -> BorderStroke(0.5.dp, HairlineBorder)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val pickerLogo = resolveLogo(team)
                            if (pickerLogo.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .padding(2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = pickerLogo,
                                        contentDescription = team,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(
                                text = team,
                                color = if (focused) BgDark else Color.White,
                                fontSize = 15.sp,
                                fontWeight = if (focused || isFav) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = if (isFav) Icons.Default.Star else Icons.Outlined.StarBorder,
                                contentDescription = null,
                                tint = when {
                                    isFav -> GoldStar
                                    focused -> BgDark.copy(alpha = 0.6f)
                                    else -> MutedText
                                }
                            )
                        }
                    }
                }
            }
        } else {
            if (favoriteTeams.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No favorite teams yet. Click '+ Add / Manage Teams' to star your favorite clubs.",
                        color = MutedText,
                        fontSize = 15.sp
                    )
                }
            } else if (displayedMatches.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (selectedTeamFilter != null) "No matches today for $selectedTeamFilter."
                        else "No matches today for your favorited teams.",
                        color = MutedText,
                        fontSize = 15.sp
                    )
                }
            } else {
                var favNowMs by remember { mutableStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(30_000L)
                        favNowMs = System.currentTimeMillis()
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.FixedSize(196.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(start = 4.dp, top = 4.dp, end = 4.dp, bottom = 24.dp)
                ) {
                    items(displayedMatches, key = { it.id }) { match ->
                        MatchCard(
                            match = match,
                            isHomeFav = SoccerScheduleRepository.canonicalTeamKey(match.homeTeam) in favTeamKeys ||
                                (match.homeKey.isNotBlank() && SoccerScheduleRepository.canonicalTeamKey(match.homeKey) in favTeamKeys),
                            isAwayFav = SoccerScheduleRepository.canonicalTeamKey(match.awayTeam) in favTeamKeys ||
                                (match.awayKey.isNotBlank() && SoccerScheduleRepository.canonicalTeamKey(match.awayKey) in favTeamKeys),
                            isLeagueFav = match.leagueName in favoriteLeagues,
                            datePrefix = datePrefix,
                            nowMs = favNowMs,
                            modifier = Modifier.width(196.dp),
                            onClick = { onMatchClick(match) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TablesScreen(
    leagues: List<SoccerScheduleRepository.LeagueSpec>,
    favoriteLeagues: Set<String>,
    favoriteLeagueCodes: Set<String>,
    favoriteTeams: Set<String>,
    selectedLeagueCode: String,
    standings: LeagueStandings?,
    isLoading: Boolean,
    onSelectLeague: (String) -> Unit,
    onToggleFavoriteLeague: (String, String) -> Unit,
    onRefresh: () -> Unit
) {
    var showLeaguePicker by remember { mutableStateOf(false) }
    val isSpecFavorite: (SoccerScheduleRepository.LeagueSpec) -> Boolean = { spec ->
        spec.code in favoriteLeagueCodes || spec.displayName in favoriteLeagues
    }
    val orderedLeagues = remember(leagues, favoriteLeagues, favoriteLeagueCodes) {
        leagues.sortedWith(
            compareByDescending<SoccerScheduleRepository.LeagueSpec> { isSpecFavorite(it) }
                .thenBy { leagues.indexOf(it) }
        )
    }
    val currentSpec = remember(selectedLeagueCode, leagues) {
        leagues.firstOrNull { it.code == selectedLeagueCode }
    }
    val currentLeagueTitle = remember(selectedLeagueCode, leagues, standings) {
        standings?.leagueName?.takeIf { it.isNotBlank() }
            ?: currentSpec?.displayName
            ?: "League Table"
    }
    val isCurrentLeagueFav = remember(selectedLeagueCode, favoriteLeagueCodes, favoriteLeagues, currentLeagueTitle) {
        selectedLeagueCode in favoriteLeagueCodes ||
            currentLeagueTitle in favoriteLeagues ||
            (currentSpec != null && currentSpec.displayName in favoriteLeagues)
    }

    if (showLeaguePicker) {
        val firstFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            delay(40)
            runCatching { firstFocus.requestFocus() }
        }
        AlertDialog(
            onDismissRequest = { showLeaguePicker = false },
            containerColor = DialogGlass,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text("Select League Table", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(orderedLeagues.size, key = { orderedLeagues[it].code }) { idx ->
                        val spec = orderedLeagues[idx]
                        val isFav = isSpecFavorite(spec)
                        val isSel = spec.code == selectedLeagueCode
                        LeagueMenuOptionRow(
                            label = spec.displayName,
                            logoUrl = "",
                            count = null,
                            selected = isSel,
                            isFavorite = isFav,
                            modifier = if (isSel || idx == 0) Modifier.focusRequester(firstFocus) else Modifier,
                            onClick = {
                                onSelectLeague(spec.code)
                                showLeaguePicker = false
                            }
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showLeaguePicker = false }) {
                    Text("Close", color = MutedText)
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChipButton(
                    label = if (isCurrentLeagueFav) "★ $currentLeagueTitle ▾" else "$currentLeagueTitle ▾",
                    selected = true,
                    icon = Icons.Default.Leaderboard,
                    onClick = { showLeaguePicker = true }
                )
                FilterChipButton(
                    label = if (isCurrentLeagueFav) "★ Favorited" else "☆ Favorite",
                    selected = isCurrentLeagueFav,
                    onClick = {
                        val toggleName = currentSpec?.displayName ?: currentLeagueTitle
                        onToggleFavoriteLeague(selectedLeagueCode, toggleName)
                    }
                )
                if (standings?.hasLiveOverlay == true) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(LiveRed.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(LiveRed, CircleShape)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "LIVE TABLE",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            FilterChipButton(
                label = "Refresh",
                selected = false,
                icon = Icons.Default.Refresh,
                onClick = onRefresh
            )
        }

        Spacer(Modifier.height(14.dp))

        StandingsTableView(
            standings = standings,
            isLoading = isLoading,
            favoriteTeams = favoriteTeams,
            isLeagueFavorite = isCurrentLeagueFav,
            highlightTeams = emptySet(),
            modifier = Modifier.fillMaxSize()
        )
    }
}

private fun resolveZoneBarColor(zoneColorHex: String, zoneLabel: String): Color {
    val label = zoneLabel.lowercase()
    return when {
        label.contains("champions") -> AccentGreen
        label.contains("europa") || label.contains("conference") || label.contains("playoff") -> Color(0xFF38BDF8)
        label.contains("relegation") -> LiveRed
        zoneColorHex.isNotBlank() -> {
            val clean = zoneColorHex.trim().removePrefix("#")
            if (clean.length == 6) {
                clean.toIntOrNull(16)?.let { Color(0xFF000000.toInt() or it) } ?: Color.Transparent
            } else Color.Transparent
        }
        else -> Color.Transparent
    }
}

@Composable
fun StandingsTableView(
    standings: LeagueStandings?,
    isLoading: Boolean,
    favoriteTeams: Set<String>,
    isLeagueFavorite: Boolean = false,
    highlightTeams: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    if (isLoading) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = AccentGreen)
                Spacer(Modifier.height(10.dp))
                Text("Loading live table...", color = MutedText, fontSize = 14.sp)
            }
        }
        return
    }
    if (standings == null || standings.rows.isEmpty()) {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(16.dp),
            color = PanelDark,
            border = BorderStroke(0.8.dp, HairlineBorder)
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Leaderboard,
                        contentDescription = null,
                        tint = MutedText,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "No league table available for this competition",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Cup / knockout matches don't have a standings table.",
                        color = MutedText,
                        fontSize = 13.sp
                    )
                }
            }
        }
        return
    }

    val highlightKeys = remember(highlightTeams) {
        SoccerScheduleRepository.canonicalFavoriteSet(highlightTeams)
    }
    val favKeys = remember(favoriteTeams) {
        SoccerScheduleRepository.canonicalFavoriteSet(favoriteTeams)
    }

    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp),
            shape = RoundedCornerShape(16.dp),
            color = PanelDark,
            border = BorderStroke(0.8.dp, HairlineBorder)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF171B22))
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = standings.leagueName,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (isLeagueFavorite) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = "Favorite League",
                                tint = GoldStar,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (standings.hasLiveOverlay) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .background(LiveRed.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(LiveRed, CircleShape)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "LIVE • As it stands",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Text(
                        text = "${standings.rows.size} teams",
                        color = MutedText,
                        fontSize = 12.sp
                    )
                }

                // Column Labels
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(Modifier.width(7.dp))
                    Text("#", color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
                    Text("TEAM", color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (standings.hasLiveOverlay) {
                        Spacer(Modifier.width(56.dp))
                    }
                    Text("P", color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(42.dp))
                    Text("W", color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(38.dp))
                    Text("D", color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(38.dp))
                    Text("L", color = MutedText, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(38.dp))
                    Text("PTS", color = AccentGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(46.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.8.dp)
                        .background(HairlineBorder)
                )

                // Standings Rows
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(standings.rows.size, key = { idx -> "${standings.leagueCode}_${standings.rows[idx].teamName}" }) { idx ->
                        val row = standings.rows[idx]
                        val rowKey = SoccerScheduleRepository.canonicalTeamKey(row.teamName)
                        val isMatchTeam = rowKey in highlightKeys
                        val isFav = rowKey in favKeys
                        val zoneBar = resolveZoneBarColor(row.zoneColor, row.zoneLabel)
                        var focused by remember { mutableStateOf(false) }

                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { focused = it.isFocused }
                                    .focusable()
                                    .background(
                                        when {
                                            focused -> Color.White.copy(alpha = 0.14f)
                                            isMatchTeam -> AccentGreen.copy(alpha = 0.14f)
                                            else -> Color.Transparent
                                        }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Qualification / relegation zone bar
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(22.dp)
                                        .background(zoneBar, RoundedCornerShape(2.dp))
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${row.rank}",
                                    color = if (focused || isMatchTeam) Color.White else MutedText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(26.dp)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (row.teamLogo.isNotBlank()) {
                                        AsyncImage(
                                            model = row.teamLogo,
                                            contentDescription = row.teamName,
                                            modifier = Modifier.size(22.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Text(
                                        text = row.teamName,
                                        color = if (isMatchTeam || focused) Color.White else Color(0xFFE5E7EB),
                                        fontSize = 14.sp,
                                        fontWeight = if (isMatchTeam || isFav || focused) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isFav) {
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = null,
                                            tint = GoldStar,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                if (standings.hasLiveOverlay) {
                                    Box(
                                        modifier = Modifier
                                            .width(56.dp)
                                            .padding(end = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (row.isLive) {
                                            val liveBg = when (row.liveDeltaPoints) {
                                                3 -> Color(0xFF159A53) // Winning (solid green)
                                                1 -> Color(0xFF7D8590) // Draw (solid gray)
                                                else -> Color(0xFFD93025) // Losing (solid red)
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .width(44.dp)
                                                    .background(liveBg, RoundedCornerShape(6.dp))
                                                    .padding(vertical = 2.5.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = row.liveScoreText,
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = "${row.played}",
                                    color = if (row.isLive) Color.White else Color(0xFFD1D5DB),
                                    fontSize = 13.5.sp,
                                    fontWeight = if (row.isLive) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.width(42.dp)
                                )
                                Text(
                                    text = "${row.wins}",
                                    color = MutedText,
                                    fontSize = 13.sp,
                                    modifier = Modifier.width(38.dp)
                                )
                                Text(
                                    text = "${row.draws}",
                                    color = MutedText,
                                    fontSize = 13.sp,
                                    modifier = Modifier.width(38.dp)
                                )
                                Text(
                                    text = "${row.losses}",
                                    color = MutedText,
                                    fontSize = 13.sp,
                                    modifier = Modifier.width(38.dp)
                                )
                                Text(
                                    text = "${row.points}",
                                    color = if (row.isLive) AccentGreen else Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.width(46.dp)
                                )
                            }
                            if (idx < standings.rows.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .height(0.5.dp)
                                        .background(Color.White.copy(alpha = 0.05f))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AllChannelsScreen(
    channels: List<Channel>,
    favoriteChannels: Set<String>,
    hiddenGroups: Set<String> = emptySet(),
    firstGroupFocusRequester: FocusRequester = remember { FocusRequester() },
    onToggleFavoriteChannel: (String) -> Unit,
    onPlayChannel: (Channel, List<Channel>, Int) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current

    val groupedMap = remember(channels) {
        val map = LinkedHashMap<String, MutableList<Channel>>()
        for (i in channels.indices) {
            val ch = channels[i]
            val group = ch.groupTitle.trim().ifBlank { "Other Channels" }
            map.getOrPut(group) { ArrayList() }.add(ch)
        }
        map
    }
    val allGroupNames = remember(groupedMap) { groupedMap.keys.toList() }
    val visibleGroupNames = remember(allGroupNames, hiddenGroups) {
        if (hiddenGroups.isEmpty()) allGroupNames else allGroupNames.filter { it !in hiddenGroups }
    }
    val favList = remember(channels, favoriteChannels) {
        val byId = channels.associateBy { it.id }
        favoriteChannels.mapNotNull { byId[it] }
    }

    val favKey = "__FAVORITES__"
    var selectedGroup by remember(visibleGroupNames) {
        mutableStateOf(if (favList.isNotEmpty()) favKey else visibleGroupNames.firstOrNull() ?: favKey)
    }
    LaunchedEffect(hiddenGroups, visibleGroupNames) {
        if (selectedGroup != favKey && selectedGroup in hiddenGroups) {
            selectedGroup = if (favList.isNotEmpty()) favKey else visibleGroupNames.firstOrNull() ?: favKey
        }
    }

    val activeChannels = remember(selectedGroup, groupedMap, favList) {
        if (selectedGroup == favKey) favList else groupedMap[selectedGroup].orEmpty()
    }
    val channelListState = rememberLazyListState()
    LaunchedEffect(selectedGroup) {
        channelListState.scrollToItem(0)
    }

    // Search ALWAYS includes channels from hidden groups too
    val searchResults = remember(query, channels, favoriteChannels) {
        if (query.isBlank()) {
            emptyList()
        } else {
            val q = query.trim()
            val favHits = ArrayList<Channel>()
            val otherHits = ArrayList<Channel>()
            for (i in channels.indices) {
                val ch = channels[i]
                if (ch.name.contains(q, ignoreCase = true) || ch.groupTitle.contains(q, ignoreCase = true)) {
                    if (ch.id in favoriteChannels) favHits.add(ch) else otherHits.add(ch)
                    if (favHits.size + otherHits.size >= 150) break
                }
            }
            (favHits + otherHits).take(120)
        }
    }
    val matchingGroups = remember(query, visibleGroupNames) {
        if (query.isBlank()) emptyList()
        else visibleGroupNames.filter { it.contains(query.trim(), ignoreCase = true) }.take(12)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TvTextField(
            value = query,
            onValueChange = { query = it },
            label = "Search ${channels.size} channels or ${visibleGroupNames.size} groups",
            placeholder = "e.g. Sky, beIN, NBC, ESPN",
            leadingIcon = Icons.Default.Search
        )
        Spacer(Modifier.height(12.dp))

        if (channels.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No channels loaded. Add an Xtream login or M3U link in Settings.", color = MutedText)
            }
        } else if (query.isNotBlank()) {
            if (matchingGroups.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(matchingGroups) { grp ->
                        FilterChipButton(
                            label = "$grp (${groupedMap[grp]?.size ?: 0})",
                            selected = false,
                            onClick = {
                                selectedGroup = grp
                                query = ""
                            }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Text(
                text = "Search Results (${searchResults.size})",
                color = AccentGreen,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            if (searchResults.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No channels matching \"$query\".", color = MutedText, fontSize = 15.sp)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(searchResults.size, key = { idx -> searchResults[idx].id }) { idx ->
                        val ch = searchResults[idx]
                        ChannelRowCard(
                            channel = ch,
                            subtitle = ch.groupTitle.ifBlank { "Live TV" },
                            isFavorite = ch.id in favoriteChannels,
                            onToggleFavorite = { onToggleFavoriteChannel(ch.id) },
                            onClick = { onPlayChannel(ch, searchResults, idx) }
                        )
                    }
                }
            }
        } else {
            // Two-Pane TiviMate 6.0 Layout: Left = Obsidian Glass Groups Column, Right = Channels
            val selectedGroupFocus = remember { FocusRequester() }
            val firstChannelFocus = remember { FocusRequester() }
            val groupListState = rememberLazyListState()
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Left Pane: Groups inside sleek obsidian glass panel
                Surface(
                    modifier = Modifier
                        .width(280.dp)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    color = PanelDark,
                    border = BorderStroke(0.8.dp, HairlineBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 12.dp)
                            .focusProperties {
                                // Returning from Channels -> Groups always focuses the currently selected group
                                enter = {
                                    val targetKey = if (selectedGroup == favKey) favKey else "grp_$selectedGroup"
                                    val visible = groupListState.layoutInfo.visibleItemsInfo.any { it.key == targetKey }
                                    if (visible) selectedGroupFocus else FocusRequester.Default
                                }
                            }
                            .focusGroup()
                    ) {
                        Text(
                            text = "GROUPS  •  ${visibleGroupNames.size}",
                            color = MutedText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(bottom = 10.dp, start = 8.dp)
                        )
                        LazyColumn(
                            state = groupListState,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            item(key = favKey) {
                                val favMod = Modifier
                                    .focusRequester(firstGroupFocusRequester)
                                    .then(if (selectedGroup == favKey) Modifier.focusRequester(selectedGroupFocus) else Modifier)
                                ChannelGroupRow(
                                    label = "Favorites",
                                    count = favList.size,
                                    isFavoritesGroup = true,
                                    selected = selectedGroup == favKey,
                                    modifier = favMod,
                                    onFocused = { selectedGroup = favKey },
                                    onClick = {
                                        selectedGroup = favKey
                                        val jumped = runCatching { firstChannelFocus.requestFocus(); true }.getOrDefault(false)
                                        if (!jumped) focusManager.moveFocus(FocusDirection.Right)
                                    }
                                )
                            }
                            items(visibleGroupNames, key = { "grp_$it" }) { grp ->
                                ChannelGroupRow(
                                    label = grp,
                                    count = groupedMap[grp]?.size ?: 0,
                                    isFavoritesGroup = false,
                                    selected = selectedGroup == grp,
                                    modifier = if (selectedGroup == grp) Modifier.focusRequester(selectedGroupFocus) else Modifier,
                                    onFocused = { selectedGroup = grp },
                                    onClick = {
                                        selectedGroup = grp
                                        val jumped = runCatching { firstChannelFocus.requestFocus(); true }.getOrDefault(false)
                                        if (!jumped) focusManager.moveFocus(FocusDirection.Right)
                                    }
                                )
                            }
                        }
                    }
                }

                // Right Pane: Channels inside Selected Group
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = if (selectedGroup == favKey) {
                            "★ Favorite Channels (${activeChannels.size})"
                        } else {
                            "$selectedGroup (${activeChannels.size})"
                        },
                        color = AccentGreen,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    if (activeChannels.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (selectedGroup == favKey) "No favorite channels yet" else "No channels in this group",
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (selectedGroup == favKey) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Pick any group on the left or search above, then press RIGHT → OK on ★ to favorite.",
                                        color = MutedText,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .fillMaxSize()
                                .focusProperties {
                                    // Moving Right from any group into Channels always lands on the 1st channel at the top
                                    enter = {
                                        val firstVisible = channelListState.layoutInfo.visibleItemsInfo.any { it.index == 0 }
                                        if (activeChannels.isNotEmpty() && firstVisible) firstChannelFocus else FocusRequester.Default
                                    }
                                }
                                .focusGroup(),
                            shape = RoundedCornerShape(16.dp),
                            color = PanelDark,
                            border = BorderStroke(0.8.dp, HairlineBorder)
                        ) {
                            LazyColumn(
                                state = channelListState,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                items(activeChannels.size, key = { idx -> activeChannels[idx].id }) { idx ->
                                    val ch = activeChannels[idx]
                                    Column {
                                        ChannelRowCard(
                                            channel = ch,
                                            subtitle = ch.groupTitle.ifBlank { "Live TV" },
                                            isFavorite = ch.id in favoriteChannels,
                                            rowModifier = if (idx == 0) Modifier.focusRequester(firstChannelFocus) else Modifier,
                                            onToggleFavorite = { onToggleFavoriteChannel(ch.id) },
                                            onClick = { onPlayChannel(ch, activeChannels, idx) }
                                        )
                                        if (idx < activeChannels.lastIndex) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp)
                                                    .height(0.6.dp)
                                                    .background(Color.White.copy(alpha = 0.06f))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChannelGroupRow(
    label: String,
    count: Int,
    isFavoritesGroup: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .focusable(),
        shape = RoundedCornerShape(10.dp),
        color = when {
            focused -> Color.White
            selected -> Color.White.copy(alpha = 0.09f)
            else -> Color.Transparent
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (selected && !focused) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(16.dp)
                            .background(AccentGreen, RoundedCornerShape(2.dp))
                    )
                    Spacer(Modifier.width(8.dp))
                }
                if (isFavoritesGroup) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = if (focused) Color(0xFFD97706) else GoldStar,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = label,
                    color = when {
                        focused -> BgDark
                        selected -> Color.White
                        else -> Color(0xFFD1D5DB)
                    },
                    fontSize = 14.sp,
                    fontWeight = if (selected || focused || isFavoritesGroup) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = count.toString(),
                color = when {
                    focused -> BgDark.copy(alpha = 0.72f)
                    selected -> AccentGreen
                    else -> MutedText
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun SourcesScreen(
    sources: List<PlaylistSource>,
    matches: List<SoccerMatch>,
    favoriteLeagues: Set<String>,
    webConsoleUrl: String,
    currentVersion: String,
    isSyncing: Boolean,
    cloudEmail: String?,
    isCloudSyncing: Boolean,
    cloudSyncStatus: String?,
    qrPairingUrl: String?,
    onStartQrPairing: () -> Unit,
    onCancelQrPairing: () -> Unit,
    onSignInCloud: (String, String, Boolean) -> Unit,
    onSignOutCloud: () -> Unit,
    onSyncCloudNow: () -> Unit,
    onAddXtream: (String, String, String, String) -> Unit,
    onAddM3u: (String, String) -> Unit,
    onRefreshSource: (String) -> Unit,
    onRemoveSource: (String) -> Unit,
    onToggleFavoriteLeague: (String) -> Unit,
    onCheckUpdates: () -> Unit
) {
    var mode by remember { mutableStateOf(SourceType.XTREAM) }
    var name by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var m3uUrl by remember { mutableStateOf("") }
    var showEmailDialog by remember { mutableStateOf(false) }

    // QR Code / Email Cloud Sign-In Dialog
    if (qrPairingUrl != null || showEmailDialog) {
        var emailInput by remember { mutableStateOf("") }
        var passInput by remember { mutableStateOf("") }
        var createAccountMode by remember { mutableStateOf(false) }
        val cancelFocus = remember { FocusRequester() }
        LaunchedEffect(qrPairingUrl, showEmailDialog) {
            runCatching { cancelFocus.requestFocus() }
        }
        AlertDialog(
            onDismissRequest = {
                onCancelQrPairing()
                showEmailDialog = false
            },
            containerColor = DialogGlass,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = if (showEmailDialog) {
                        if (createAccountMode) "Create JogaTV Cloud Account" else "Sign In to JogaTV Cloud"
                    } else {
                        "Scan QR to Sign In & Sync"
                    },
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                if (showEmailDialog) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Sign in with any email to sync playlists, leagues, teams, and favorite channels across all TVs.",
                            color = MutedText,
                            fontSize = 13.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChipButton("Sign In", !createAccountMode) { createAccountMode = false }
                            FilterChipButton("Create Account", createAccountMode) { createAccountMode = true }
                        }
                        TvTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = "Email",
                            placeholder = "you@example.com"
                        )
                        TvTextField(
                            value = passInput,
                            onValueChange = { passInput = it },
                            label = "Password",
                            placeholder = "At least 6 characters",
                            isPassword = true
                        )
                        if (!cloudSyncStatus.isNullOrBlank()) {
                            Text(cloudSyncStatus, color = FocusCyan, fontSize = 12.sp)
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(Color.White, RoundedCornerShape(12.dp))
                                .padding(8.dp)
                        ) {
                            QrCodeImage(url = qrPairingUrl.orEmpty(), sizeDp = 176)
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "1. Point your phone camera at the QR code.",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "2. Sign in or create an account with any email at jogatv-sync.web.app.",
                                color = Color.LightGray,
                                fontSize = 13.sp
                            )
                            Text(
                                "3. Tap 'Approve & Link TV' — this TV signs in and syncs automatically!",
                                color = Color.LightGray,
                                fontSize = 13.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = AccentGreen,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Waiting for approval...",
                                    color = AccentGreen,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (showEmailDialog) {
                    Button(
                        onClick = {
                            onSignInCloud(emailInput, passInput, createAccountMode)
                            showEmailDialog = false
                        },
                        enabled = !isCloudSyncing,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color.Black)
                    ) {
                        Text(if (createAccountMode) "Create & Sync" else "Sign In & Sync", fontWeight = FontWeight.Bold)
                    }
                } else {
                    TextButton(
                        onClick = {
                            onCancelQrPairing()
                            showEmailDialog = true
                        }
                    ) {
                        Text("Type Email on TV", color = FocusCyan)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.focusRequester(cancelFocus),
                    onClick = {
                        onCancelQrPairing()
                        showEmailDialog = false
                    }
                ) {
                    Text("Close", color = MutedText)
                }
            }
        )
    }

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        // Left: Cloud Account Sync + Add Source Form
        Surface(
            modifier = Modifier.weight(1f),
            color = PanelDark,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(0.8.dp, HairlineBorder)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Settings & Sync", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    FilterChipButton(
                        label = "v$currentVersion • Check Update",
                        selected = false,
                        icon = Icons.Default.Refresh,
                        onClick = onCheckUpdates
                    )
                }

                // Cloud Account Sync Card (Firebase Auth + Firestore + Hosted Web Portal)
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = if (cloudEmail != null) AccentGreen.copy(alpha = 0.12f) else GlassTint,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (cloudEmail != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "✓ Cloud Sync Active",
                                    color = AccentGreen,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = cloudEmail,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Edit anywhere: jogatv-sync.web.app",
                                    color = FocusCyan,
                                    fontSize = 12.sp
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChipButton(
                                    label = if (isCloudSyncing) "Syncing..." else "Sync Now",
                                    selected = true,
                                    icon = Icons.Default.Refresh,
                                    onClick = { if (!isCloudSyncing) onSyncCloudNow() }
                                )
                                FilterChipButton(
                                    label = "Sign Out",
                                    selected = false,
                                    onClick = onSignOutCloud
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Cloud Sync (All TVs & Web)",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Sync playlists, leagues, teams & channels via jogatv-sync.web.app",
                                    color = MutedText,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            FilterChipButton(
                                label = "Scan QR to Sign In",
                                selected = true,
                                onClick = onStartQrPairing
                            )
                        }
                    }
                    if (!cloudSyncStatus.isNullOrBlank()) {
                        Text(text = cloudSyncStatus, color = FocusCyan, fontSize = 12.sp)
                    }
                }

                if (webConsoleUrl.isNotBlank()) {
                    var showLocalConsole by remember(cloudEmail) { mutableStateOf(cloudEmail == null) }
                    if (cloudEmail != null) {
                        Spacer(Modifier.height(6.dp))
                        FilterChipButton(
                            label = if (showLocalConsole) "Hide Local Wi-Fi Console" else "Show Local Wi-Fi Console",
                            selected = showLocalConsole,
                            onClick = { showLocalConsole = !showLocalConsole }
                        )
                    }
                    if (showLocalConsole) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(FocusCyan.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            QrCodeImage(url = webConsoleUrl, sizeDp = 76)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Local Wi-Fi Web Console",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = webConsoleUrl,
                                    color = FocusCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChipButton("Xtream Codes Login", mode == SourceType.XTREAM) { mode = SourceType.XTREAM }
                    FilterChipButton("M3U Playlist URL", mode == SourceType.M3U) { mode = SourceType.M3U }
                }

                Spacer(Modifier.height(12.dp))

                TvTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Name (optional)",
                    placeholder = "My IPTV"
                )
                Spacer(Modifier.height(10.dp))

                if (mode == SourceType.XTREAM) {
                    TvTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = "Server URL",
                        placeholder = "http://server-address.com:port"
                    )
                    Spacer(Modifier.height(10.dp))
                    TvTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = "Username",
                        placeholder = "Enter username"
                    )
                    Spacer(Modifier.height(10.dp))
                    TvTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Password",
                        placeholder = "Enter password",
                        isPassword = true
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { onAddXtream(name, serverUrl, username, password) },
                        enabled = !isSyncing,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black)
                        } else {
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Connect & Load Channels", fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    TvTextField(
                        value = m3uUrl,
                        onValueChange = { m3uUrl = it },
                        label = "M3U / M3U8 Playlist Link",
                        placeholder = "http://example.com/playlist.m3u"
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { onAddM3u(name, m3uUrl) },
                        enabled = !isSyncing,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black)
                        } else {
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Load M3U Playlist", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Right: Saved Sources + Favorite Leagues
        Column(modifier = Modifier.weight(1f)) {
            Text("Saved Playlists (${sources.size})", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(10.dp))
            if (sources.isEmpty()) {
                Text("No playlists added yet.", color = MutedText, fontSize = 14.sp)
            } else {
                LazyColumn(
                    modifier = Modifier.weight(0.45f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sources, key = { it.id }) { src ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = CardDark),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(src.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${src.type.name} • ${src.channelCount} channels",
                                        color = AccentGreen,
                                        fontSize = 12.sp
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onRefreshSource(src.id) }, enabled = !isSyncing) {
                                        Icon(Icons.Default.Refresh, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                    OutlinedButton(onClick = { onRemoveSource(src.id) }, enabled = !isSyncing) {
                                        Icon(Icons.Default.Delete, null, tint = LiveRed, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "Favorite Leagues (${favoriteLeagues.size} selected)",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                if (favoriteLeagues.isEmpty()) "Select leagues below to show only those on the Matches screen."
                else "Matches screen defaults to your selected leagues.",
                color = MutedText,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))

            val leagueLogoMap = remember(matches) {
                matches.filter { it.leagueLogo.isNotBlank() }
                    .associate { it.leagueName to it.leagueLogo }
            }
            val availableLeagues = remember(matches, favoriteLeagues) {
                (matches.map { it.leagueName } + favoriteLeagues).distinct().sorted()
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(availableLeagues) { league ->
                    val isFav = league in favoriteLeagues
                    val logoUrl = leagueLogoMap[league].orEmpty()
                    var focused by remember { mutableStateOf(false) }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focused = it.isFocused }
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToggleFavoriteLeague(league) }
                            .focusable(),
                        shape = RoundedCornerShape(12.dp),
                        color = if (focused) Color.White else CardDark,
                        border = when {
                            focused -> null
                            isFav -> BorderStroke(0.8.dp, AccentGreen.copy(alpha = 0.45f))
                            else -> BorderStroke(0.5.dp, HairlineBorder)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                if (logoUrl.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                            .padding(2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AsyncImage(
                                            model = logoUrl,
                                            contentDescription = league,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                }
                                Text(
                                    league,
                                    color = if (focused) BgDark else Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = if (focused || isFav) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = if (isFav) Icons.Default.Star else Icons.Outlined.StarBorder,
                                contentDescription = null,
                                tint = when {
                                    isFav -> GoldStar
                                    focused -> BgDark.copy(alpha = 0.6f)
                                    else -> MutedText
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    leadingIcon: ImageVector? = null,
    isPassword: Boolean = false,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    var isEditing by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val interactionSource = remember { MutableInteractionSource() }

    // Allow pointer/touch click (e.g. scrcpy) to enter edit mode too
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                isEditing = true
            }
        }
    }

    // Explicitly show/hide IME when toggling edit mode
    LaunchedEffect(isEditing) {
        if (isEditing) {
            delay(60)
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    // Pressing Back while editing cleanly exits edit mode without leaving the screen
    BackHandler(enabled = isEditing) {
        isEditing = false
    }

    val activeBorderColor = if (isEditing) AccentGreen else Color.White

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        readOnly = !isEditing,
        label = { Text(label) },
        placeholder = if (placeholder.isNotBlank()) {
            { Text(placeholder, color = MutedText) }
        } else null,
        leadingIcon = if (leadingIcon != null) {
            {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (isEditing) AccentGreen else if (isFocused) Color.White else MutedText
                )
            }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        interactionSource = interactionSource,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(
            onDone = {
                isEditing = false
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (!state.isFocused && isEditing) {
                    isEditing = false
                }
            }
            .onPreviewKeyEvent { event ->
                val k = event.key
                if (!isEditing) {
                    when (k) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (event.type == KeyEventType.KeyUp) {
                                isEditing = true
                            }
                            true
                        }
                        Key.DirectionUp -> if (event.type == KeyEventType.KeyDown) focusManager.moveFocus(FocusDirection.Up) else false
                        Key.DirectionDown -> if (event.type == KeyEventType.KeyDown) focusManager.moveFocus(FocusDirection.Down) else false
                        Key.DirectionLeft -> if (event.type == KeyEventType.KeyDown) focusManager.moveFocus(FocusDirection.Left) else false
                        Key.DirectionRight -> if (event.type == KeyEventType.KeyDown) focusManager.moveFocus(FocusDirection.Right) else false
                        else -> false
                    }
                } else {
                    when (k) {
                        Key.DirectionCenter -> {
                            if (event.type == KeyEventType.KeyUp) {
                                keyboardController?.show()
                            }
                            true
                        }
                        Key.Escape -> {
                            if (event.type == KeyEventType.KeyUp) {
                                isEditing = false
                            }
                            true
                        }
                        else -> false
                    }
                }
            },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = activeBorderColor,
            unfocusedBorderColor = HairlineBorder,
            focusedLabelColor = activeBorderColor,
            unfocusedLabelColor = MutedText,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedPlaceholderColor = MutedText,
            unfocusedPlaceholderColor = MutedText,
            cursorColor = if (isEditing) AccentGreen else Color.Transparent,
            focusedContainerColor = Color.White.copy(alpha = 0.08f),
            unfocusedContainerColor = Color.White.copy(alpha = 0.05f)
        )
    )
}


@Composable
fun QrCodeImage(url: String, sizeDp: Int = 96) {
    val bitmap = remember(url) {
        runCatching {
            val size = 512
            val bitMatrix = com.google.zxing.qrcode.QRCodeWriter()
                .encode(url, com.google.zxing.BarcodeFormat.QR_CODE, size, size)
            val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.RGB_565)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bmp.setPixel(
                        x,
                        y,
                        if (bitMatrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                    )
                }
            }
            bmp.asImageBitmap()
        }.getOrNull()
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "QR Code for $url",
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White)
                .padding(4.dp)
        )
    }
}


@Composable
fun LineupsView(
    lineups: MatchLineups?,
    isLoading: Boolean,
    homeLogoFallback: String = "",
    awayLogoFallback: String = "",
    homeColorFallback: String = "",
    awayColorFallback: String = ""
) {
    if (isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = AccentGreen)
                Spacer(Modifier.height(10.dp))
                Text("Loading lineups...", color = MutedText, fontSize = 14.sp)
            }
        }
        return
    }
    val hasAnyPlayers = lineups?.home?.players?.isNotEmpty() == true ||
        lineups?.away?.players?.isNotEmpty() == true
    if (lineups == null || !hasAnyPlayers) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            color = PanelDark,
            border = BorderStroke(0.8.dp, HairlineBorder)
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .background(CardDark, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SportsSoccer,
                            contentDescription = null,
                            tint = MutedText,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "No lineup available yet",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Official lineups are usually posted about 1 hour before kickoff.",
                        color = MutedText,
                        fontSize = 13.sp
                    )
                }
            }
        }
        return
    }

    var showBenchList by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val cardWidthModifier = if (showBenchList) {
            Modifier.fillMaxWidth()
        } else {
            Modifier.fillMaxWidth().widthIn(max = 660.dp)
        }

        // FotMob-style dark header bar: Home Crest + Name + Formation | Pitch / Bench Toggle | Formation + Away Name + Crest
        Surface(
            modifier = cardWidthModifier,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = if (showBenchList) 16.dp else 0.dp, bottomEnd = if (showBenchList) 16.dp else 0.dp),
            color = Color(0xFF171A20),
            border = BorderStroke(0.8.dp, HairlineBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Home team info
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val hLogo = lineups.home?.teamLogo?.ifBlank { homeLogoFallback } ?: homeLogoFallback
                    if (hLogo.isNotBlank()) {
                        AsyncImage(
                            model = hLogo,
                            contentDescription = lineups.home?.teamName,
                            modifier = Modifier.size(24.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Text(
                        text = lineups.home?.teamName ?: "",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val hf = lineups.home?.formation.orEmpty()
                    if (hf.isNotBlank()) {
                        Text(
                            text = hf,
                            color = MutedText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Pitch / Bench & List toggle
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChipButton(
                        label = "Pitch",
                        selected = !showBenchList,
                        onClick = { showBenchList = false }
                    )
                    FilterChipButton(
                        label = "Bench & List",
                        selected = showBenchList,
                        onClick = { showBenchList = true }
                    )
                }

                // Away team info
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier.weight(1f)
                ) {
                    val af = lineups.away?.formation.orEmpty()
                    if (af.isNotBlank()) {
                        Text(
                            text = af,
                            color = MutedText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = lineups.away?.teamName ?: "",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val aLogo = lineups.away?.teamLogo?.ifBlank { awayLogoFallback } ?: awayLogoFallback
                    if (aLogo.isNotBlank()) {
                        AsyncImage(
                            model = aLogo,
                            contentDescription = lineups.away?.teamName,
                            modifier = Modifier.size(24.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }
        }

        if (showBenchList) {
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                lineups.home?.let { TeamLineupColumn(it, Modifier.weight(1f)) }
                lineups.away?.let { TeamLineupColumn(it, Modifier.weight(1f)) }
            }
        } else {
            FotMobDarkPitchView(
                home = lineups.home,
                away = lineups.away,
                homeColorHex = lineups.home?.teamColor?.ifBlank { homeColorFallback } ?: homeColorFallback,
                awayColorHex = lineups.away?.teamColor?.ifBlank { awayColorFallback } ?: awayColorFallback,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 660.dp)
                    .weight(1f)
            )
        }
    }
}

private data class PositionedPlayer(
    val player: com.soccertv.app.data.LineupPlayer,
    val xFraction: Float, // 0..1 across full horizontal pitch
    val yFraction: Float, // 0..1 top..bottom
    val isGoalkeeper: Boolean
)

private fun tacticalDepthRank(posRaw: String): Int {
    val p = posRaw.uppercase().trim()
    return when {
        p == "G" || p == "GK" -> 0
        p in setOf("LB", "RB", "CD-L", "CD", "CD-R", "CB", "SW", "D", "LCB", "RCB") -> 1
        p in setOf("LWB", "RWB", "CDM-L", "CDM", "CDM-R", "DM", "LDM", "RDM") -> 2
        p in setOf("LM", "CM-L", "CM", "CM-R", "RM", "M", "LCM", "RCM") -> 3
        p in setOf("AM-L", "AM", "AM-R", "CAM", "LAM", "RAM") -> 4
        p in setOf("LW", "RW", "LF", "RF", "CF-L", "CF-R") -> 5
        p in setOf("F", "CF", "ST", "S") -> 6
        else -> 3
    }
}

private fun tacticalSideRank(posRaw: String): Int {
    val p = posRaw.uppercase().trim()
    return when {
        p in setOf("LB", "LWB", "LM", "LW", "LF", "AM-L", "LAM") -> -2
        p in setOf("CD-L", "LCB", "CDM-L", "LDM", "CM-L", "LCM", "CF-L") -> -1
        p in setOf("CD-R", "RCB", "CDM-R", "RDM", "CM-R", "RCM", "CF-R") -> 1
        p in setOf("RB", "RWB", "RM", "RW", "RF", "AM-R", "RAM") -> 2
        else -> 0
    }
}

private fun layoutTeamOnHorizontalPitch(
    team: TeamLineup?,
    isHome: Boolean
): List<PositionedPlayer> {
    if (team == null) return emptyList()
    val starters = team.players.filter { it.starter }
    if (starters.isEmpty()) return emptyList()

    val gk = starters.firstOrNull { it.position.equals("G", ignoreCase = true) || it.position.equals("GK", ignoreCase = true) }
        ?: starters.firstOrNull { it.formationPlace == 1 }
        ?: starters.first()

    val outfield = starters
        .filter { it !== gk }
        .sortedWith(compareBy<com.soccertv.app.data.LineupPlayer> { tacticalDepthRank(it.position) }.thenBy { it.formationPlace })

    // Parse formation counts like "4-2-3-1" or "3-4-2-1"
    val parsedCounts = team.formation
        .split("-", " ")
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it > 0 }

    val lines = mutableListOf<List<com.soccertv.app.data.LineupPlayer>>()
    lines.add(listOf(gk))

    if (parsedCounts.isNotEmpty() && parsedCounts.sum() == outfield.size) {
        var cursor = 0
        for (cnt in parsedCounts) {
            lines.add(outfield.subList(cursor, cursor + cnt))
            cursor += cnt
        }
    } else {
        // Fallback: group by depth rank buckets (DEF / MID / FWD)
        val defs = outfield.filter { tacticalDepthRank(it.position) <= 1 }
        val mids = outfield.filter { tacticalDepthRank(it.position) in 2..4 }
        val fwds = outfield.filter { tacticalDepthRank(it.position) >= 5 }
        if (defs.isNotEmpty()) lines.add(defs)
        if (mids.isNotEmpty()) lines.add(mids)
        if (fwds.isNotEmpty()) lines.add(fwds)
        if (lines.size == 1 && outfield.isNotEmpty()) lines.add(outfield)
    }

    val totalLines = lines.size
    val out = ArrayList<PositionedPlayer>(starters.size)
    // Home spans x = 0.055 .. 0.440 (GK on left -> striker near center)
    // Away spans x = 0.945 .. 0.560 (GK on right -> striker near center, mirrored!)
    lines.forEachIndexed { lineIdx, linePlayers ->
        val progress = if (totalLines <= 1) 0f else lineIdx.toFloat() / (totalLines - 1).toFloat()
        val x = if (isHome) {
            0.055f + progress * (0.438f - 0.055f)
        } else {
            0.945f - progress * (0.945f - 0.562f)
        }

        // Order top-to-bottom: Home has Left side at top; Away is mirrored (Right side at top)
        val ordered = if (isHome) {
            linePlayers.sortedWith(compareBy<com.soccertv.app.data.LineupPlayer> { tacticalSideRank(it.position) }.thenBy { it.formationPlace })
        } else {
            linePlayers.sortedWith(compareByDescending<com.soccertv.app.data.LineupPlayer> { tacticalSideRank(it.position) }.thenBy { it.formationPlace })
        }

        val n = ordered.size
        ordered.forEachIndexed { idx, player ->
            val y = when (n) {
                1 -> 0.50f
                2 -> if (idx == 0) 0.30f else 0.70f
                3 -> when (idx) {
                    0 -> 0.19f
                    1 -> 0.50f
                    else -> 0.81f
                }
                4 -> 0.14f + idx * ((0.82f - 0.14f) / 3f)
                else -> 0.13f + idx * ((0.82f - 0.13f) / (n - 1).coerceAtLeast(1).toFloat())
            }
            out.add(
                PositionedPlayer(
                    player = player,
                    xFraction = x,
                    yFraction = y,
                    isGoalkeeper = lineIdx == 0
                )
            )
        }
    }
    return out
}

private fun parseKitColor(hex: String, fallback: Color): Color {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6) return fallback
    val rgb = clean.toIntOrNull(16) ?: return fallback
    val c = Color(0xFF000000.toInt() or rgb)
    val luma = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
    return if (luma < 0.14f) Color(0xFF334155) else c
}

@Composable
fun FotMobDarkPitchView(
    home: TeamLineup?,
    away: TeamLineup?,
    homeColorHex: String,
    awayColorHex: String,
    modifier: Modifier = Modifier
) {
    val homeNodes = remember(home) { layoutTeamOnHorizontalPitch(home, isHome = true) }
    val awayNodes = remember(away) { layoutTeamOnHorizontalPitch(away, isHome = false) }
    val homeKit = remember(homeColorHex) { parseKitColor(homeColorHex, Color(0xFFE5E7EB)) }
    val awayKit = remember(awayColorHex, homeKit) {
        val candidate = parseKitColor(awayColorHex, Color(0xFFEF4444))
        val dist = kotlin.math.abs(candidate.red - homeKit.red) +
            kotlin.math.abs(candidate.green - homeKit.green) +
            kotlin.math.abs(candidate.blue - homeKit.blue)
        if (dist < 0.45f) Color(0xFF3B82F6) else candidate
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
        color = Color(0xFF23252A),
        border = BorderStroke(0.8.dp, HairlineBorder)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val pitchW = maxWidth
            val pitchH = maxHeight

            // Exact FotMob dark pitch geometry: flat charcoal, bold 4.dp lines, flush 18yd/6yd boxes + flush penalty D-arcs
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val lineColor = Color.White.copy(alpha = 0.085f)
                val strokeW = 4.dp.toPx()
                val stroke = Stroke(width = strokeW, cap = StrokeCap.Butt)
                val cornerLg = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                val cornerSm = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                // Halfway line flush from top to bottom edge
                drawLine(
                    color = lineColor,
                    start = Offset(w / 2f, 0f),
                    end = Offset(w / 2f, h),
                    strokeWidth = strokeW
                )

                // Center circle (FotMob ratio: diameter ~29% of pitch height, no center dot)
                drawCircle(
                    color = lineColor,
                    radius = h * 0.145f,
                    center = Offset(w / 2f, h / 2f),
                    style = stroke
                )

                // Left & Right 18-yard penalty boxes (proportional to pitch height so never over-stretched on wide screens)
                val boxH = h * 0.50f
                val boxW = (boxH * 0.44f).coerceAtMost(w * 0.145f)
                val boxTop = (h - boxH) / 2f
                drawRoundRect(
                    color = lineColor,
                    topLeft = Offset(-strokeW, boxTop),
                    size = Size(boxW + strokeW, boxH),
                    cornerRadius = cornerLg,
                    style = stroke
                )
                drawRoundRect(
                    color = lineColor,
                    topLeft = Offset(w - boxW, boxTop),
                    size = Size(boxW + strokeW, boxH),
                    cornerRadius = cornerLg,
                    style = stroke
                )

                // Left & Right 6-yard goal boxes (proportional to pitch height)
                val sixH = h * 0.235f
                val sixW = (sixH * 0.40f).coerceAtMost(w * 0.058f)
                val sixTop = (h - sixH) / 2f
                drawRoundRect(
                    color = lineColor,
                    topLeft = Offset(-strokeW, sixTop),
                    size = Size(sixW + strokeW, sixH),
                    cornerRadius = cornerSm,
                    style = stroke
                )
                drawRoundRect(
                    color = lineColor,
                    topLeft = Offset(w - sixW, sixTop),
                    size = Size(sixW + strokeW, sixH),
                    cornerRadius = cornerSm,
                    style = stroke
                )

                // Left & Right penalty D-arcs — mathematically flush on x = boxW and x = w - boxW (zero gap!)
                val arcR = boxH * 0.243f
                val alphaDeg = 46.1f
                val cosAlpha = cos(Math.toRadians(alphaDeg.toDouble())).toFloat() // 0.6934
                val leftCx = boxW - arcR * cosAlpha
                val rightCx = (w - boxW) + arcR * cosAlpha
                drawArc(
                    color = lineColor,
                    startAngle = -alphaDeg,
                    sweepAngle = alphaDeg * 2f,
                    useCenter = false,
                    topLeft = Offset(leftCx - arcR, h / 2f - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = stroke
                )
                drawArc(
                    color = lineColor,
                    startAngle = 180f - alphaDeg,
                    sweepAngle = alphaDeg * 2f,
                    useCenter = false,
                    topLeft = Offset(rightCx - arcR, h / 2f - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = stroke
                )
            }

            // Render all 22 positioned players using exact measured width & height for pixel-perfect vertical & horizontal centering
            val allNodes = remember(homeNodes, awayNodes, homeKit, awayKit) {
                homeNodes.map { it to homeKit } + awayNodes.map { it to awayKit }
            }
            Layout(
                content = {
                    allNodes.forEach { (node, kitColor) ->
                        PitchPlayerNode(
                            player = node.player,
                            kitColor = if (node.isGoalkeeper) Color(0xFF374151) else kitColor,
                            isGoalkeeper = node.isGoalkeeper,
                            modifier = Modifier.widthIn(max = 96.dp)
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) { measurables, constraints ->
                val w = constraints.maxWidth
                val h = constraints.maxHeight
                val circleCenterOffsetPx = 17.dp.roundToPx() // Align the 34dp jersey circle center directly on cy
                val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
                val placeables = measurables.map { it.measure(childConstraints) }
                layout(w, h) {
                    placeables.forEachIndexed { idx, placeable ->
                        val node = allNodes[idx].first
                        val cx = (w * node.xFraction).toInt()
                        val cy = (h * node.yFraction).toInt()
                        val x = (cx - placeable.width / 2).coerceIn(0, (w - placeable.width).coerceAtLeast(0))
                        val y = (cy - circleCenterOffsetPx).coerceIn(0, (h - placeable.height).coerceAtLeast(0))
                        placeable.placeRelative(x, y)
                    }
                }
            }
        }
    }
}

@Composable
private fun PitchPlayerNode(
    player: com.soccertv.app.data.LineupPlayer,
    kitColor: Color,
    isGoalkeeper: Boolean,
    modifier: Modifier = Modifier
) {
    val luma = 0.299f * kitColor.red + 0.587f * kitColor.green + 0.114f * kitColor.blue
    val numColor = if (luma > 0.62f) Color(0xFF111418) else Color.White
    val shortName = remember(player.lastName, player.name) {
        player.lastName.ifBlank { player.name.substringAfterLast(' ') }
    }
    val jerseyText = player.jersey.ifBlank { "?" }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Crisp FotMob-inspired circular jersey medallion
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(kitColor)
                .then(
                    Modifier.background(
                        Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.18f), Color.Transparent)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            // Subtle crisp outer ring
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = CircleShape,
                color = Color.Transparent,
                border = BorderStroke(
                    width = 1.5.dp,
                    color = if (isGoalkeeper) AccentGreen.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.38f)
                )
            ) {}
            Text(
                text = jerseyText,
                color = numColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(Modifier.height(3.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .background(Color(0x99121418), RoundedCornerShape(6.dp))
                .padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
            if (player.jersey.isNotBlank()) {
                Text(
                    text = "${player.jersey} ",
                    color = MutedText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            Text(
                text = shortName,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TeamLineupColumn(team: TeamLineup, modifier: Modifier = Modifier) {
    val starters = remember(team) { team.players.filter { it.starter } }
    val subs = remember(team) { team.players.filter { !it.starter } }

    Card(
        modifier = modifier.fillMaxSize(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(team.teamName, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                if (team.formation.isNotBlank()) {
                    Text(
                        text = team.formation,
                        color = AccentGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(AccentGreen.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (starters.isNotEmpty()) {
                    item {
                        Text("Starting XI", color = AccentGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    items(starters) { p ->
                        LineupPlayerRow(player = p, isStarter = true)
                    }
                }
                if (subs.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text("Substitutes", color = MutedText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    items(subs) { p ->
                        LineupPlayerRow(player = p, isStarter = false)
                    }
                }
            }
        }
    }
}

@Composable
fun LineupPlayerRow(player: com.soccertv.app.data.LineupPlayer, isStarter: Boolean) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .focusable(),
        shape = RoundedCornerShape(6.dp),
        color = when {
            focused -> CardFocused
            isStarter -> BgDark
            else -> Color.Transparent
        },
        border = if (focused) BorderStroke(1.5.dp, FocusCyan) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = if (isStarter) 7.dp else 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                val badgeText = player.jersey.ifBlank {
                    player.name.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString("")
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(
                            color = if (isStarter) AccentGreen.copy(alpha = 0.2f) else GlassTint,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeText,
                        color = if (isStarter) AccentGreen else Color.LightGray,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = player.name,
                    color = if (isStarter || focused) Color.White else Color.LightGray,
                    fontSize = if (isStarter) 14.sp else 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(player.position, color = if (focused) FocusCyan else MutedText, fontSize = 12.sp)
        }
    }
}

@Composable
fun JogaTvLogo(
    modifier: Modifier = Modifier,
    ballRotation: Float = 0f,
    playScale: Float = 1f,
    playAlpha: Float = 1f,
    playOffsetXFraction: Float = 0f
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = minOf(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val corner = s * 0.24f

        // 1. Vibrant HD Emerald Rounded-Square Badge
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF34D399), Color(0xFF22C55E), Color(0xFF15803D)),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            ),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(corner, corner)
        )

        // Subtle top-left glass specular sheen for HD depth
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                startY = 0f,
                endY = h * 0.48f
            ),
            topLeft = Offset.Zero,
            size = Size(w, h * 0.55f),
            cornerRadius = CornerRadius(corner, corner)
        )

        // Crisp subtle inner edge highlight
        drawRoundRect(
            color = Color.White.copy(alpha = 0.22f),
            topLeft = Offset(s * 0.015f, s * 0.015f),
            size = Size(w - s * 0.03f, h - s * 0.03f),
            cornerRadius = CornerRadius(corner * 0.94f, corner * 0.94f),
            style = Stroke(width = s * 0.022f)
        )

        // 2. Crisp Vector Soccer Ball (outer ring + pentagon + geodesic rim forks)
        val ballRadius = s * 0.34f
        val pentRadius = s * 0.192f
        val forkRadius = s * 0.275f

        rotate(degrees = ballRotation, pivot = Offset(cx, cy)) {
            val pentPath = Path()
            val spokePath = Path()
            for (k in 0 until 5) {
                val deg = -90.0 + k * 72.0
                val rad = Math.toRadians(deg)
                val radL = Math.toRadians(deg - 19.0)
                val radR = Math.toRadians(deg + 19.0)

                val px = cx + (pentRadius * cos(rad)).toFloat()
                val py = cy + (pentRadius * sin(rad)).toFloat()
                if (k == 0) pentPath.moveTo(px, py) else pentPath.lineTo(px, py)

                val fx = cx + (forkRadius * cos(rad)).toFloat()
                val fy = cy + (forkRadius * sin(rad)).toFloat()
                val lx = cx + (ballRadius * cos(radL)).toFloat()
                val ly = cy + (ballRadius * sin(radL)).toFloat()
                val rx = cx + (ballRadius * cos(radR)).toFloat()
                val ry = cy + (ballRadius * sin(radR)).toFloat()

                spokePath.moveTo(px, py)
                spokePath.lineTo(fx, fy)
                spokePath.moveTo(lx, ly)
                spokePath.lineTo(fx, fy)
                spokePath.lineTo(rx, ry)
            }
            pentPath.close()

            // Dark emerald contrast backing inside central pentagon
            drawPath(
                path = pentPath,
                color = Color(0xFF0A381F).copy(alpha = 0.42f)
            )

            // Outer ball ring
            drawCircle(
                color = Color.White,
                radius = ballRadius,
                center = Offset(cx, cy),
                style = Stroke(width = s * 0.044f)
            )

            // Central pentagon outline
            drawPath(
                path = pentPath,
                color = Color.White,
                style = Stroke(
                    width = s * 0.032f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Geodesic seam spokes & rim forks
            drawPath(
                path = spokePath,
                color = Color.White,
                style = Stroke(
                    width = s * 0.030f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        // 3. Bold Rounded Play Triangle inside the Soccer Ball
        if (playAlpha > 0.01f && playScale > 0.01f) {
            val offsetX = playOffsetXFraction * s
            val pcy = cy + s * 0.012f
            translate(left = offsetX, top = 0f) {
                scale(scale = playScale, pivot = Offset(cx, pcy)) {
                    val triPath = Path().apply {
                        moveTo(cx - s * 0.052f, pcy - s * 0.078f)
                        lineTo(cx + s * 0.088f, pcy)
                        lineTo(cx - s * 0.052f, pcy + s * 0.078f)
                        close()
                    }
                    val cornerEffect = PathEffect.cornerPathEffect(s * 0.026f)

                    // Subtle shadow behind play triangle
                    translate(left = 0f, top = s * 0.012f) {
                        drawPath(
                            path = triPath,
                            color = Color.Black.copy(alpha = 0.28f * playAlpha),
                            style = androidx.compose.ui.graphics.drawscope.Fill
                        )
                    }

                    // Solid white play triangle with smooth rounded corners
                    drawPath(
                        path = triPath,
                        color = Color.White.copy(alpha = playAlpha),
                        style = Stroke(
                            width = s * 0.024f,
                            join = StrokeJoin.Round,
                            pathEffect = cornerEffect
                        )
                    )
                    drawPath(
                        path = triPath,
                        color = Color.White.copy(alpha = playAlpha)
                    )
                }
            }
        }
    }
}

@Composable
fun JogaSplashScreen(
    isInitializing: Boolean,
    onAnimationComplete: () -> Unit
) {
    val logoScale = remember { Animatable(0.68f) }
    val logoAlpha = remember { Animatable(0f) }
    val ballRotation = remember { Animatable(-34f) }

    val playScale = remember { Animatable(0f) }
    val playAlpha = remember { Animatable(0f) }
    val playOffsetX = remember { Animatable(-0.42f) }

    val rippleProgress = remember { Animatable(0f) }

    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(26f) }

    val loaderAlpha = remember { Animatable(0f) }

    val infiniteTransition = rememberInfiniteTransition(label = "splashPulse")
    val barProgress by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerBar"
    )
    val glowBreath by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowBreath"
    )

    LaunchedEffect(Unit) {
        // Stage 1: Large soccer ball badge scales & settles smoothly
        launch { logoAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing)) }
        launch {
            logoScale.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
            )
        }
        launch { ballRotation.animateTo(0f, tween(520, easing = FastOutSlowInEasing)) }

        delay(440)

        // Stage 2: Play triangle glides in and snaps into the center of the soccer ball
        launch { playAlpha.animateTo(1f, tween(220)) }
        launch {
            playOffsetX.animateTo(
                0f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
            )
        }
        launch {
            playScale.animateTo(
                1f,
                spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)
            )
        }
        // Expanding stadium ring ripple when play icon locks in
        delay(120)
        launch { rippleProgress.animateTo(1f, tween(680, easing = FastOutSlowInEasing)) }

        delay(320)

        // Stage 3: JogaTV title reveals crisply below the logo
        launch { titleAlpha.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
        launch { titleOffsetY.animateTo(0f, tween(420, easing = FastOutSlowInEasing)) }

        delay(220)
        launch { loaderAlpha.animateTo(1f, tween(300)) }

        delay(750)
        onAnimationComplete()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050A14)),
        contentAlignment = Alignment.Center
    ) {
        // HD Stadium Radial Spotlight Background
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height * 0.42f)
            val maxR = minOf(size.width, size.height) * 0.72f * glowBreath
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        AccentGreen.copy(alpha = 0.20f * logoAlpha.value),
                        Color(0xFF0F2922).copy(alpha = 0.16f * logoAlpha.value),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR
                ),
                radius = maxR,
                center = center
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Big HD Vector Logo (154dp) with pixel-centered emerald ripple ring
            Box(contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(154.dp)) {
                    val rp = rippleProgress.value
                    if (rp > 0.01f && rp < 0.99f) {
                        val ringRadius = (size.minDimension * 0.48f) + (120.dp.toPx() * rp)
                        drawCircle(
                            color = AccentGreen.copy(alpha = (1f - rp) * 0.60f),
                            radius = ringRadius,
                            center = center,
                            style = Stroke(width = (3.5.dp.toPx()) * (1f - rp * 0.6f))
                        )
                    }
                }
                JogaTvLogo(
                    modifier = Modifier
                        .size(154.dp)
                        .graphicsLayer {
                            scaleX = logoScale.value
                            scaleY = logoScale.value
                            alpha = logoAlpha.value
                        },
                    ballRotation = ballRotation.value,
                    playScale = playScale.value,
                    playAlpha = playAlpha.value,
                    playOffsetXFraction = playOffsetX.value
                )
            }

            Spacer(Modifier.height(26.dp))

            // JogaTV Brand Wordmark
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = titleOffsetY.value
                }
            ) {
                Text(
                    text = "Joga",
                    fontSize = 48.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    color = Color.White
                )
                Text(
                    text = "TV",
                    fontSize = 48.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    color = AccentGreen
                )
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = if (isInitializing) "Loading channels & live matches..." else "Ready for kickoff",
                color = MutedText,
                fontSize = 14.sp,
                letterSpacing = 0.4.sp,
                modifier = Modifier.graphicsLayer {
                    alpha = loaderAlpha.value
                }
            )

            Spacer(Modifier.height(18.dp))

            // Sleek HD Animated Loading Track
            Box(
                modifier = Modifier
                    .width(210.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(CardDark)
                    .graphicsLayer { alpha = loaderAlpha.value }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val segWidth = size.width * 0.40f
                    val startX = (barProgress * size.width) - segWidth / 2f
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, AccentGreen, Color(0xFF6EE7B7), Color.Transparent),
                            startX = startX,
                            endX = startX + segWidth
                        ),
                        topLeft = Offset(startX, 0f),
                        size = Size(segWidth, size.height),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                    )
                }
            }
        }
    }
}
