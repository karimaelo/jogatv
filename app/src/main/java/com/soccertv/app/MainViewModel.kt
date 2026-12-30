package com.soccertv.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.soccertv.app.data.AppUpdateInfo
import com.soccertv.app.data.AppUpdater
import com.soccertv.app.data.Channel
import com.soccertv.app.data.ChannelMatcher
import com.soccertv.app.data.CloudProfile
import com.soccertv.app.data.CloudSession
import com.soccertv.app.data.CloudSyncRepository
import com.soccertv.app.data.LeagueStandings
import com.soccertv.app.data.MatchLineups
import com.soccertv.app.data.MatchedChannel
import com.soccertv.app.data.PlaylistRepository
import com.soccertv.app.data.PlaylistSource
import com.soccertv.app.data.ScheduleSource
import com.soccertv.app.data.SoccerMatch
import com.soccertv.app.data.SoccerScheduleRepository
import com.soccertv.app.data.SourceType
import com.soccertv.app.data.StandingRow
import com.soccertv.app.data.WebConsoleServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

enum class AppTab {
    MATCHES,
    FAVORITES,
    TABLES,
    CHANNELS,
    SOURCES
}

data class MainUiState(
    val selectedTab: AppTab = AppTab.MATCHES,
    val selectedDate: LocalDate = LocalDate.now(),
    val scheduleSource: ScheduleSource = ScheduleSource.ESPN,
    val selectedLeagueFilter: String = "ALL",
    val liveOnly: Boolean = false,
    val matches: List<SoccerMatch> = emptyList(),
    val isInitializing: Boolean = true,
    val isLoadingMatches: Boolean = true,
    val sources: List<PlaylistSource> = emptyList(),
    val channels: List<Channel> = emptyList(),
    val favoriteTeams: Set<String> = emptySet(),
    val favoriteLeagues: Set<String> = emptySet(),
    val favoriteChannels: Set<String> = emptySet(),
    val hiddenGroups: Set<String> = emptySet(),
    val allTeams: List<String> = emptyList(),
    val teamLogos: Map<String, String> = emptyMap(),
    val lastRefreshedTime: String = "",
    val webConsoleUrl: String = "",
    val currentVersion: String = "1.0.0",
    val availableUpdate: AppUpdateInfo? = null,
    val isDownloadingUpdate: Boolean = false,
    val downloadProgress: Int = 0,
    val updateError: String? = null,
    val selectedMatch: SoccerMatch? = null,
    val matchedChannels: List<MatchedChannel> = emptyList(),
    val isMatchingChannels: Boolean = false,
    val matchLineups: MatchLineups? = null,
    val isLoadingLineups: Boolean = false,
    val matchStandings: LeagueStandings? = null,
    val isLoadingMatchStandings: Boolean = false,
    val selectedTableLeagueCode: String = "eng.1",
    val leagueStandings: LeagueStandings? = null,
    val isLoadingStandings: Boolean = false,
    val isSyncingSource: Boolean = false,
    val statusMessage: String? = null,
    val cloudEmail: String? = null,
    val isCloudSyncing: Boolean = false,
    val cloudSyncStatus: String? = null,
    val qrPairingUrl: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val playlistRepo = PlaylistRepository(application)
    private val scheduleRepo = SoccerScheduleRepository()
    private val appUpdater = AppUpdater(application)
    private val cloudSync = CloudSyncRepository(application)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    @Volatile
    private var indexedChannels: List<ChannelMatcher.IndexedChannel> = emptyList()

    @Volatile
    private var currentSession: CloudSession? = null

    @Volatile
    private var lastCloudUpdatedAtMs: Long = 0L

    @Volatile
    private var lastCatalogSignature: String = ""

    @Volatile
    private var rawLeagueStandings: LeagueStandings? = null

    @Volatile
    private var rawMatchStandings: LeagueStandings? = null

    val standingsLeagues: List<SoccerScheduleRepository.LeagueSpec>
        get() = scheduleRepo.standingsLeagues

    private var pairingJob: Job? = null

    private val webConsole = WebConsoleServer(
        port = 8888,
        repo = playlistRepo,
        getAvailableLeagues = {
            val fromMatches = _uiState.value.matches.map { it.leagueName }
            val fromEspn = scheduleRepo.leagues.map { it.displayName }
            (fromMatches + fromEspn).distinct()
        },
        getAvailableTeams = {
            val fromMatches = _uiState.value.matches.flatMap { listOf(it.homeTeam, it.awayTeam) }
            (fromMatches + _uiState.value.allTeams + com.soccertv.app.data.KnownTeams.popularTeams).distinct()
        },
        onStateUpdated = {
            reloadFromStorage()
        }
    )

    init {
        loadInitialData()
        startAutoRefreshLoop()
        webConsole.start(viewModelScope)
        checkForUpdates(silent = true)
    }

    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(statusMessage = "Checking GitHub for updates...") }
            }
            val update = appUpdater.checkForUpdate()
            if (update != null) {
                _uiState.update { it.copy(availableUpdate = update, statusMessage = null) }
            } else if (!silent) {
                _uiState.update { it.copy(statusMessage = "You're on the latest version (v${appUpdater.getCurrentVersionName()}).") }
            }
        }
    }

    fun startUpdateDownload() {
        val update = _uiState.value.availableUpdate ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloadingUpdate = true, downloadProgress = 0, updateError = null) }
            val result = appUpdater.downloadApk(update.downloadUrl) { pct ->
                _uiState.update { it.copy(downloadProgress = pct) }
            }
            result.onSuccess { file ->
                val installErr = appUpdater.installApk(file)
                if (installErr == null) {
                    _uiState.update {
                        it.copy(
                            isDownloadingUpdate = false,
                            availableUpdate = null,
                            updateError = null,
                            statusMessage = "Launching installer..."
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isDownloadingUpdate = false,
                            updateError = installErr
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateError = "Download failed: ${err.message ?: "Network error"}"
                    )
                }
            }
        }
    }

    fun dismissUpdatePrompt() {
        _uiState.update { it.copy(availableUpdate = null, updateError = null) }
    }

    private fun reloadFromStorage() {
        viewModelScope.launch {
            val sources = playlistRepo.getSources()
            val channels = playlistRepo.getChannels()
            val favs = playlistRepo.getFavoriteTeams()
            val favLeagues = playlistRepo.getFavoriteLeagues()
            val favChannels = playlistRepo.getFavoriteChannels()
            val hiddenGroups = playlistRepo.getHiddenGroups()
            indexedChannels = withContext(Dispatchers.Default) {
                ChannelMatcher.buildIndex(channels)
            }
            _uiState.update { state ->
                val nextFilter = when {
                    favLeagues.isNotEmpty() && state.selectedLeagueFilter == "ALL" -> "MY_LEAGUES"
                    favLeagues.isEmpty() && state.selectedLeagueFilter == "MY_LEAGUES" -> "ALL"
                    else -> state.selectedLeagueFilter
                }
                state.copy(
                    sources = sources,
                    channels = channels,
                    favoriteTeams = favs,
                    favoriteLeagues = favLeagues,
                    favoriteChannels = favChannels,
                    hiddenGroups = hiddenGroups,
                    selectedLeagueFilter = nextFilter
                )
            }
            pushCurrentStateToCloud()
        }
    }

    fun shutdownForExit() {
        pairingJob?.cancel()
        webConsole.stop()
    }

    override fun onCleared() {
        super.onCleared()
        pairingJob?.cancel()
        webConsole.stop()
    }

    private fun startAutoRefreshLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(60_000L)
                val today = LocalDate.now()
                val currentSource = _uiState.value.scheduleSource
                if (_uiState.value.selectedDate == today && !_uiState.value.isInitializing) {
                    val refreshed = runCatching { scheduleRepo.fetchMatchesForDate(today, currentSource) }
                        .getOrNull()
                    if (refreshed != null) {
                        val nowStr = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a"))
                        _uiState.update { st ->
                            st.copy(
                                matches = refreshed,
                                lastRefreshedTime = nowStr,
                                leagueStandings = rawLeagueStandings?.let { applyLiveMatchesOverlay(it, refreshed) } ?: st.leagueStandings,
                                matchStandings = rawMatchStandings?.let { applyLiveMatchesOverlay(it, refreshed) } ?: st.matchStandings
                            )
                        }
                    }
                }
                // Scheduled background cloud sync: automatically pull edits made on jogatv-sync.web.app or other TVs
                val session = currentSession
                if (session != null && !_uiState.value.isInitializing && !_uiState.value.isCloudSyncing) {
                    val remote = cloudSync.fetchProfile(session).getOrNull()
                    if (remote != null && remote.updatedAtMs > lastCloudUpdatedAtMs) {
                        syncWithCloud(mergeLocal = false, silent = true)
                    }
                }
            }
        }
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isInitializing = true, isLoadingMatches = true) }

            val sources = playlistRepo.getSources()
            val channels = playlistRepo.getChannels()
            val favs = playlistRepo.getFavoriteTeams()
            val favLeagues = playlistRepo.getFavoriteLeagues()
            val favChannels = playlistRepo.getFavoriteChannels()
            val hiddenGroups = playlistRepo.getHiddenGroups()
            val savedSession = cloudSync.getSavedSession()
            currentSession = savedSession

            indexedChannels = withContext(Dispatchers.Default) {
                ChannelMatcher.buildIndex(channels)
            }

            val consoleIp = withContext(Dispatchers.IO) { webConsole.getLocalIpAddress() }
            _uiState.update {
                it.copy(
                    sources = sources,
                    channels = channels,
                    favoriteTeams = favs,
                    favoriteLeagues = favLeagues,
                    favoriteChannels = favChannels,
                    hiddenGroups = hiddenGroups,
                    selectedLeagueFilter = if (favLeagues.isNotEmpty()) "MY_LEAGUES" else "ALL",
                    webConsoleUrl = "http://$consoleIp:8888",
                    currentVersion = appUpdater.getCurrentVersionName(),
                    cloudEmail = savedSession?.email,
                    isInitializing = false
                )
            }
            loadMatches(_uiState.value.selectedDate)
            if (savedSession != null) {
                syncWithCloud(mergeLocal = false, silent = true)
            }
            launch {
                val logosMap = runCatching { scheduleRepo.fetchAllTeamsWithLogos() }.getOrDefault(emptyMap())
                if (logosMap.isNotEmpty()) {
                    _uiState.update { state ->
                        state.copy(
                            allTeams = logosMap.keys.sorted(),
                            teamLogos = state.teamLogos + logosMap.filterValues { it.isNotBlank() }
                        )
                    }
                }
            }
        }
    }

    fun favoriteLeagueCodes(favLeagues: Set<String> = _uiState.value.favoriteLeagues): Set<String> {
        return favLeagues.mapNotNull { fav -> scheduleRepo.resolveEspnLeagueCode("", fav) }.toSet()
    }

    fun isFavoriteLeagueCode(code: String, favLeagues: Set<String> = _uiState.value.favoriteLeagues): Boolean {
        val resolved = scheduleRepo.resolveEspnLeagueCode(code, code) ?: code
        return resolved in favoriteLeagueCodes(favLeagues)
    }

    fun toggleFavoriteLeagueByCode(code: String, canonicalName: String) {
        val existingMatch = _uiState.value.favoriteLeagues.firstOrNull { fav ->
            fav.equals(canonicalName, ignoreCase = true) ||
                scheduleRepo.resolveEspnLeagueCode("", fav) == code
        }
        toggleFavoriteLeague(existingMatch ?: canonicalName)
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(selectedTab = tab, statusMessage = null) }
        if (tab == AppTab.TABLES && _uiState.value.leagueStandings == null && !_uiState.value.isLoadingStandings) {
            val favCodes = favoriteLeagueCodes(_uiState.value.favoriteLeagues)
            val preferredCode = standingsLeagues.firstOrNull { it.code in favCodes }?.code
                ?: _uiState.value.selectedTableLeagueCode
            loadLeagueStandings(preferredCode)
        }
    }

    fun loadLeagueStandings(leagueCode: String, forceRefresh: Boolean = false) {
        if (!forceRefresh && _uiState.value.selectedTableLeagueCode == leagueCode && _uiState.value.leagueStandings != null) {
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(selectedTableLeagueCode = leagueCode, isLoadingStandings = true) }
            val fetched = scheduleRepo.fetchLeagueStandings(leagueCode)
            rawLeagueStandings = fetched
            val withLive = fetched?.let { applyLiveMatchesOverlay(it, _uiState.value.matches) }
            _uiState.update {
                if (it.selectedTableLeagueCode == leagueCode) {
                    it.copy(leagueStandings = withLive, isLoadingStandings = false)
                } else it
            }
        }
    }

    fun loadMatchStandings(match: SoccerMatch) {
        if (_uiState.value.matchStandings != null && _uiState.value.selectedMatch?.id == match.id) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMatchStandings = true) }
            val fetched = scheduleRepo.fetchLeagueStandings(match.leagueCode, match.leagueName)
            rawMatchStandings = fetched
            val withLive = fetched?.let { applyLiveMatchesOverlay(it, _uiState.value.matches) }
            _uiState.update {
                if (it.selectedMatch?.id == match.id) {
                    it.copy(matchStandings = withLive, isLoadingMatchStandings = false)
                } else it
            }
        }
    }

    private fun applyLiveMatchesOverlay(
        base: LeagueStandings,
        matches: List<SoccerMatch>
    ): LeagueStandings {
        val liveLeagueMatches = matches.filter { m ->
            m.statusState == "in" &&
                (scheduleRepo.resolveEspnLeagueCode(m.leagueCode, m.leagueName) == base.leagueCode)
        }
        if (liveLeagueMatches.isEmpty()) return base.copy(hasLiveOverlay = false)

        // Map each live team name -> (deltaPoints, deltaGD, isWin, isDraw, isLoss, scoreText)
        data class LiveDelta(val pts: Int, val gd: Int, val w: Int, val d: Int, val l: Int, val score: String)
        val liveByTeam = HashMap<String, LiveDelta>()
        for (m in liveLeagueMatches) {
            val hs = m.homeScore.toIntOrNull() ?: 0
            val ascr = m.awayScore.toIntOrNull() ?: 0
            val scoreStr = "$hs - $ascr"
            val homeDelta = when {
                hs > ascr -> LiveDelta(3, hs - ascr, 1, 0, 0, scoreStr)
                hs < ascr -> LiveDelta(0, hs - ascr, 0, 0, 1, scoreStr)
                else -> LiveDelta(1, 0, 0, 1, 0, scoreStr)
            }
            val awayDelta = when {
                ascr > hs -> LiveDelta(3, ascr - hs, 1, 0, 0, scoreStr)
                ascr < hs -> LiveDelta(0, ascr - hs, 0, 0, 1, scoreStr)
                else -> LiveDelta(1, 0, 0, 1, 0, scoreStr)
            }
            liveByTeam[m.homeTeam.lowercase()] = homeDelta
            if (m.homeKey.isNotBlank()) liveByTeam[m.homeKey.lowercase()] = homeDelta
            liveByTeam[m.awayTeam.lowercase()] = awayDelta
            if (m.awayKey.isNotBlank()) liveByTeam[m.awayKey.lowercase()] = awayDelta
        }

        var appliedAny = false
        val updatedRows = base.rows.map { row ->
            val delta = liveByTeam[row.teamName.lowercase()]
            if (delta != null) {
                appliedAny = true
                row.copy(
                    played = row.played + 1,
                    wins = row.wins + delta.w,
                    draws = row.draws + delta.d,
                    losses = row.losses + delta.l,
                    goalDiff = row.goalDiff + delta.gd,
                    points = row.points + delta.pts,
                    isLive = true,
                    liveDeltaPoints = delta.pts,
                    liveScoreText = delta.score
                )
            } else {
                row
            }
        }
        if (!appliedAny) return base.copy(hasLiveOverlay = false)

        val resorted = updatedRows
            .sortedWith(compareByDescending<StandingRow> { it.points }.thenByDescending { it.goalDiff }.thenBy { it.rank })
            .mapIndexed { idx, r -> r.copy(rank = idx + 1) }
        return base.copy(rows = resorted, hasLiveOverlay = true)
    }

    fun selectDate(date: LocalDate) {
        _uiState.update { it.copy(selectedDate = date) }
        loadMatches(date)
    }

    fun selectLeagueFilter(code: String) {
        _uiState.update { it.copy(selectedLeagueFilter = code) }
    }

    fun toggleLiveOnly() {
        _uiState.update { it.copy(liveOnly = !it.liveOnly) }
    }

    fun clearLiveFilter() {
        _uiState.update { it.copy(liveOnly = false) }
    }

    fun toggleScheduleSource() {
        val next = if (_uiState.value.scheduleSource == ScheduleSource.ESPN) {
            ScheduleSource.KOOORA
        } else {
            ScheduleSource.ESPN
        }
        _uiState.update { it.copy(scheduleSource = next) }
        loadMatches(_uiState.value.selectedDate)
    }

    fun loadMatches(date: LocalDate = _uiState.value.selectedDate) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMatches = true) }
            val matches = runCatching { scheduleRepo.fetchMatchesForDate(date, _uiState.value.scheduleSource) }
                .getOrDefault(emptyList())
            val nowStr = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a"))
            _uiState.update {
                it.copy(
                    matches = matches,
                    isLoadingMatches = false,
                    lastRefreshedTime = nowStr
                )
            }
        }
    }

    fun openMatch(match: SoccerMatch) {
        _uiState.update {
            it.copy(
                selectedMatch = match,
                matchedChannels = emptyList(),
                isMatchingChannels = true,
                matchLineups = null,
                isLoadingLineups = false
            )
        }
        viewModelScope.launch {
            val favCh = _uiState.value.favoriteChannels
            val matched = withContext(Dispatchers.Default) {
                ChannelMatcher.findMatchingChannels(match, indexedChannels, favCh)
            }
            _uiState.update {
                if (it.selectedMatch?.id == match.id) {
                    it.copy(matchedChannels = matched, isMatchingChannels = false)
                } else {
                    it
                }
            }
        }
        loadLineups(match)
    }

    fun loadLineups(match: SoccerMatch) {
        if (_uiState.value.matchLineups != null || _uiState.value.isLoadingLineups) return
        _uiState.update { it.copy(isLoadingLineups = true) }
        viewModelScope.launch {
            val lineups = scheduleRepo.fetchMatchLineups(
                leagueCode = match.leagueCode,
                eventId = match.id,
                startTimeMs = match.startTimeMs,
                homeShort = match.homeShort,
                awayShort = match.awayShort
            )
            _uiState.update {
                if (it.selectedMatch?.id == match.id) {
                    it.copy(matchLineups = lineups, isLoadingLineups = false)
                } else {
                    it
                }
            }
        }
    }

    fun closeMatch() {
        rawMatchStandings = null
        _uiState.update {
            it.copy(
                selectedMatch = null,
                matchedChannels = emptyList(),
                isMatchingChannels = false,
                matchLineups = null,
                isLoadingLineups = false,
                matchStandings = null,
                isLoadingMatchStandings = false
            )
        }
    }

    fun toggleFavoriteTeam(teamName: String) {
        viewModelScope.launch {
            val updated = playlistRepo.toggleFavoriteTeam(teamName)
            _uiState.update { it.copy(favoriteTeams = updated) }
            pushCurrentStateToCloud()
        }
    }

    fun toggleFavoriteChannel(channelId: String) {
        viewModelScope.launch {
            val updated = playlistRepo.toggleFavoriteChannel(channelId)
            _uiState.update { it.copy(favoriteChannels = updated) }
            val openMatch = _uiState.value.selectedMatch
            if (openMatch != null) {
                val matched = withContext(Dispatchers.Default) {
                    ChannelMatcher.findMatchingChannels(openMatch, indexedChannels, updated)
                }
                _uiState.update {
                    if (it.selectedMatch?.id == openMatch.id) it.copy(matchedChannels = matched) else it
                }
            }
            pushCurrentStateToCloud()
        }
    }

    fun toggleFavoriteLeague(leagueName: String) {
        viewModelScope.launch {
            val updated = playlistRepo.toggleFavoriteLeague(leagueName)
            _uiState.update { state ->
                val nextFilter = when {
                    updated.isNotEmpty() && state.selectedLeagueFilter == "ALL" -> "MY_LEAGUES"
                    updated.isEmpty() && state.selectedLeagueFilter == "MY_LEAGUES" -> "ALL"
                    else -> state.selectedLeagueFilter
                }
                state.copy(
                    favoriteLeagues = updated,
                    selectedLeagueFilter = nextFilter
                )
            }
            pushCurrentStateToCloud()
        }
    }

    fun addXtreamSource(name: String, serverUrl: String, username: String, password: String) {
        if (serverUrl.isBlank() || username.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(statusMessage = "Please enter server URL, username, and password.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingSource = true, statusMessage = "Connecting to Xtream server...") }
            val result = playlistRepo.addXtreamSource(name, serverUrl, username, password)
            result.onSuccess { src ->
                val sources = playlistRepo.getSources()
                val channels = playlistRepo.getChannels()
                indexedChannels = withContext(Dispatchers.Default) {
                    ChannelMatcher.buildIndex(channels)
                }
                _uiState.update {
                    it.copy(
                        sources = sources,
                        channels = channels,
                        isSyncingSource = false,
                        statusMessage = "Loaded ${src.channelCount} channels from ${src.name}"
                    )
                }
                pushCurrentStateToCloud()
                pushChannelCatalogToCloud(channels, force = true)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSyncingSource = false,
                        statusMessage = "Xtream error: ${err.message ?: "Failed to connect"}"
                    )
                }
            }
        }
    }

    fun addM3uSource(name: String, m3uUrl: String) {
        if (m3uUrl.isBlank()) {
            _uiState.update { it.copy(statusMessage = "Please enter an M3U playlist URL.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingSource = true, statusMessage = "Downloading M3U playlist...") }
            val result = playlistRepo.addM3uSource(name, m3uUrl)
            result.onSuccess { src ->
                val sources = playlistRepo.getSources()
                val channels = playlistRepo.getChannels()
                indexedChannels = withContext(Dispatchers.Default) {
                    ChannelMatcher.buildIndex(channels)
                }
                _uiState.update {
                    it.copy(
                        sources = sources,
                        channels = channels,
                        isSyncingSource = false,
                        statusMessage = "Loaded ${src.channelCount} channels from ${src.name}"
                    )
                }
                pushCurrentStateToCloud()
                pushChannelCatalogToCloud(channels, force = true)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSyncingSource = false,
                        statusMessage = "M3U error: ${err.message ?: "Failed to load"}"
                    )
                }
            }
        }
    }

    fun refreshSource(sourceId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingSource = true, statusMessage = "Refreshing playlist...") }
            val result = playlistRepo.refreshSource(sourceId)
            result.onSuccess { count ->
                val sources = playlistRepo.getSources()
                val channels = playlistRepo.getChannels()
                indexedChannels = withContext(Dispatchers.Default) {
                    ChannelMatcher.buildIndex(channels)
                }
                _uiState.update {
                    it.copy(
                        sources = sources,
                        channels = channels,
                        isSyncingSource = false,
                        statusMessage = "Refreshed: $count channels"
                    )
                }
                pushChannelCatalogToCloud(channels, force = true)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSyncingSource = false,
                        statusMessage = "Refresh failed: ${err.message}"
                    )
                }
            }
        }
    }

    fun removeSource(sourceId: String) {
        viewModelScope.launch {
            playlistRepo.removeSource(sourceId)
            val sources = playlistRepo.getSources()
            val channels = playlistRepo.getChannels()
            indexedChannels = withContext(Dispatchers.Default) {
                ChannelMatcher.buildIndex(channels)
            }
            _uiState.update {
                it.copy(
                    sources = sources,
                    channels = channels,
                    statusMessage = "Playlist removed"
                )
            }
            pushCurrentStateToCloud()
            pushChannelCatalogToCloud(channels, force = true)
        }
    }

    fun startQrPairing() {
        pairingJob?.cancel()
        val pairing = cloudSync.createPairingSession()
        _uiState.update {
            it.copy(
                qrPairingUrl = pairing.qrUrl,
                cloudSyncStatus = "Scan the QR code with your phone to sign in."
            )
        }
        pairingJob = viewModelScope.launch {
            val deadline = System.currentTimeMillis() + 5 * 60_000L
            while (isActive && System.currentTimeMillis() < deadline) {
                val session = cloudSync.pollPairingOnce(pairing)
                if (session != null) {
                    currentSession = session
                    _uiState.update {
                        it.copy(
                            qrPairingUrl = null,
                            cloudEmail = session.email,
                            cloudSyncStatus = "Signed in as ${session.email}. Syncing..."
                        )
                    }
                    syncWithCloud(mergeLocal = true, silent = false)
                    return@launch
                }
                delay(2500L)
            }
            _uiState.update {
                it.copy(
                    qrPairingUrl = null,
                    cloudSyncStatus = "QR code expired. Click 'Scan QR to Sign In' to generate a fresh code."
                )
            }
        }
    }

    fun cancelQrPairing() {
        pairingJob?.cancel()
        pairingJob = null
        _uiState.update { it.copy(qrPairingUrl = null) }
    }

    fun signInCloud(email: String, password: String, isSignUp: Boolean) {
        if (email.isBlank() || password.length < 6) {
            _uiState.update { it.copy(cloudSyncStatus = "Enter a valid email and a password (6+ chars).") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCloudSyncing = true, cloudSyncStatus = if (isSignUp) "Creating account..." else "Signing in...") }
            val result = if (isSignUp) {
                cloudSync.signUpWithEmail(email, password)
            } else {
                cloudSync.signInWithEmail(email, password)
            }
            result.onSuccess { session ->
                pairingJob?.cancel()
                currentSession = session
                _uiState.update {
                    it.copy(
                        qrPairingUrl = null,
                        cloudEmail = session.email,
                        isCloudSyncing = false,
                        cloudSyncStatus = "Signed in as ${session.email}. Syncing..."
                    )
                }
                syncWithCloud(mergeLocal = true, silent = false)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCloudSyncing = false,
                        cloudSyncStatus = err.message ?: "Sign-in failed."
                    )
                }
            }
        }
    }

    fun signOutCloud() {
        pairingJob?.cancel()
        viewModelScope.launch {
            cloudSync.signOut()
            currentSession = null
            _uiState.update {
                it.copy(
                    cloudEmail = null,
                    qrPairingUrl = null,
                    isCloudSyncing = false,
                    cloudSyncStatus = "Signed out of cloud sync."
                )
            }
        }
    }

    fun syncNow() {
        lastCatalogSignature = ""
        syncWithCloud(mergeLocal = false, silent = false)
    }

    private fun syncWithCloud(mergeLocal: Boolean, silent: Boolean) {
        val session = currentSession ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCloudSyncing = true,
                    cloudSyncStatus = if (silent) it.cloudSyncStatus else "Syncing with cloud..."
                )
            }
            val fetchRes = cloudSync.fetchProfile(session)
            fetchRes.onSuccess { cloudProfile ->
                val localSources = playlistRepo.getSources()
                val localChannels = playlistRepo.getChannels()
                val localTeams = playlistRepo.getFavoriteTeams()
                val localLeagues = playlistRepo.getFavoriteLeagues()
                val localFavChannels = playlistRepo.getFavoriteChannels()
                val localHiddenGroups = playlistRepo.getHiddenGroups()

                if (cloudProfile == null) {
                    // Brand-new cloud account: upload current local TV config
                    val nameMap = buildFavChannelNames(localChannels, localFavChannels)
                    val initial = CloudProfile(
                        email = session.email,
                        updatedAtMs = System.currentTimeMillis(),
                        sources = localSources,
                        favoriteLeagues = localLeagues,
                        favoriteTeams = localTeams,
                        favoriteChannels = localFavChannels,
                        favoriteChannelNames = nameMap,
                        hiddenGroups = localHiddenGroups
                    )
                    cloudSync.pushProfile(session, initial)
                    lastCloudUpdatedAtMs = initial.updatedAtMs
                    pushChannelCatalogToCloud(localChannels, force = true)
                    val nowStr = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a"))
                    _uiState.update {
                        it.copy(
                            isCloudSyncing = false,
                            cloudSyncStatus = "Uploaded to cloud at $nowStr"
                        )
                    }
                    return@onSuccess
                }

                val targetSources = if (mergeLocal) {
                    mergeSources(cloudProfile.sources, localSources)
                } else {
                    cloudProfile.sources
                }
                val targetLeagues = if (mergeLocal) cloudProfile.favoriteLeagues + localLeagues else cloudProfile.favoriteLeagues
                val targetTeams = if (mergeLocal) cloudProfile.favoriteTeams + localTeams else cloudProfile.favoriteTeams
                val targetFavChannels = if (mergeLocal) cloudProfile.favoriteChannels + localFavChannels else cloudProfile.favoriteChannels
                val targetHiddenGroups = if (mergeLocal) cloudProfile.hiddenGroups + localHiddenGroups else cloudProfile.hiddenGroups

                playlistRepo.saveFavoriteLeagues(targetLeagues)
                playlistRepo.saveFavoriteTeams(targetTeams)
                playlistRepo.saveFavoriteChannels(targetFavChannels)
                playlistRepo.saveHiddenGroups(targetHiddenGroups)
                val (syncedSources, syncedChannels) = playlistRepo.applyCloudSources(targetSources)

                indexedChannels = withContext(Dispatchers.Default) {
                    ChannelMatcher.buildIndex(syncedChannels)
                }

                if (mergeLocal) {
                    val mergedNames = cloudProfile.favoriteChannelNames + buildFavChannelNames(syncedChannels, targetFavChannels)
                    val pushedAt = System.currentTimeMillis()
                    cloudSync.pushProfile(
                        session,
                        CloudProfile(
                            email = session.email,
                            updatedAtMs = pushedAt,
                            sources = syncedSources,
                            favoriteLeagues = targetLeagues,
                            favoriteTeams = targetTeams,
                            favoriteChannels = targetFavChannels,
                            favoriteChannelNames = mergedNames,
                            hiddenGroups = targetHiddenGroups
                        )
                    )
                    lastCloudUpdatedAtMs = pushedAt
                } else {
                    lastCloudUpdatedAtMs = maxOf(lastCloudUpdatedAtMs, cloudProfile.updatedAtMs)
                }

                val nowStr = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a"))
                pushChannelCatalogToCloud(syncedChannels, force = mergeLocal)
                _uiState.update { state ->
                    val nextFilter = when {
                        targetLeagues.isNotEmpty() && state.selectedLeagueFilter == "ALL" -> "MY_LEAGUES"
                        targetLeagues.isEmpty() && state.selectedLeagueFilter == "MY_LEAGUES" -> "ALL"
                        else -> state.selectedLeagueFilter
                    }
                    state.copy(
                        sources = syncedSources,
                        channels = syncedChannels,
                        favoriteLeagues = targetLeagues,
                        favoriteTeams = targetTeams,
                        favoriteChannels = targetFavChannels,
                        hiddenGroups = targetHiddenGroups,
                        selectedLeagueFilter = nextFilter,
                        isCloudSyncing = false,
                        cloudSyncStatus = "Synced at $nowStr (${syncedSources.size} playlists, ${syncedChannels.size} ch)"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCloudSyncing = false,
                        cloudSyncStatus = if (silent) it.cloudSyncStatus else "Sync failed: ${err.message}"
                    )
                }
            }
        }
    }

    private fun pushCurrentStateToCloud() {
        val session = currentSession ?: return
        viewModelScope.launch {
            val sources = playlistRepo.getSources()
            val channels = playlistRepo.getChannels()
            val favLeagues = playlistRepo.getFavoriteLeagues()
            val favTeams = playlistRepo.getFavoriteTeams()
            val favChannels = playlistRepo.getFavoriteChannels()
            val hiddenGroups = playlistRepo.getHiddenGroups()
            val nameMap = buildFavChannelNames(channels, favChannels)
            val profile = CloudProfile(
                email = session.email,
                updatedAtMs = System.currentTimeMillis(),
                sources = sources,
                favoriteLeagues = favLeagues,
                favoriteTeams = favTeams,
                favoriteChannels = favChannels,
                favoriteChannelNames = nameMap,
                hiddenGroups = hiddenGroups
            )
            cloudSync.pushProfile(session, profile).onSuccess {
                lastCloudUpdatedAtMs = maxOf(lastCloudUpdatedAtMs, profile.updatedAtMs)
                val nowStr = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a"))
                _uiState.update { it.copy(cloudSyncStatus = "Saved to cloud at $nowStr") }
            }
        }
    }

    private fun mergeSources(cloud: List<PlaylistSource>, local: List<PlaylistSource>): List<PlaylistSource> {
        val out = ArrayList<PlaylistSource>(cloud)
        for (ls in local) {
            val exists = out.any { cs ->
                cs.id == ls.id ||
                    (cs.type == SourceType.XTREAM && ls.type == SourceType.XTREAM &&
                        cs.serverUrl.equals(ls.serverUrl, ignoreCase = true) &&
                        cs.username.equals(ls.username, ignoreCase = true)) ||
                    (cs.type == SourceType.M3U && ls.type == SourceType.M3U &&
                        cs.m3uUrl.equals(ls.m3uUrl, ignoreCase = true))
            }
            if (!exists) out.add(ls)
        }
        return out
    }

    private fun pushChannelCatalogToCloud(channels: List<Channel>, force: Boolean = false) {
        val session = currentSession ?: return
        val sig = "${session.uid}:${channels.size}:${channels.firstOrNull()?.id}:${channels.lastOrNull()?.id}"
        if (!force && sig == lastCatalogSignature) return
        lastCatalogSignature = sig
        viewModelScope.launch {
            cloudSync.pushChannelCatalog(session, channels)
        }
    }

    private fun buildFavChannelNames(channels: List<Channel>, favIds: Set<String>): Map<String, String> {
        if (favIds.isEmpty()) return emptyMap()
        val out = HashMap<String, String>(favIds.size)
        for (ch in channels) {
            if (ch.id in favIds) out[ch.id] = ch.name
        }
        return out
    }
}
