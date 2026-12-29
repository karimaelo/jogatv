package com.soccertv.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.soccertv.app.data.AppUpdateInfo
import com.soccertv.app.data.AppUpdater
import com.soccertv.app.data.Channel
import com.soccertv.app.data.ChannelMatcher
import com.soccertv.app.data.MatchLineups
import com.soccertv.app.data.MatchedChannel
import com.soccertv.app.data.PlaylistRepository
import com.soccertv.app.data.PlaylistSource
import com.soccertv.app.data.ScheduleSource
import com.soccertv.app.data.SoccerMatch
import com.soccertv.app.data.SoccerScheduleRepository
import com.soccertv.app.data.WebConsoleServer
import kotlinx.coroutines.Dispatchers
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
    val allTeams: List<String> = emptyList(),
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
    val isSyncingSource: Boolean = false,
    val statusMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val playlistRepo = PlaylistRepository(application)
    private val scheduleRepo = SoccerScheduleRepository()
    private val appUpdater = AppUpdater(application)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    @Volatile
    private var indexedChannels: List<ChannelMatcher.IndexedChannel> = emptyList()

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
                    selectedLeagueFilter = nextFilter
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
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
                        _uiState.update {
                            it.copy(matches = refreshed, lastRefreshedTime = nowStr)
                        }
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
                    selectedLeagueFilter = if (favLeagues.isNotEmpty()) "MY_LEAGUES" else "ALL",
                    webConsoleUrl = "http://$consoleIp:8888",
                    currentVersion = appUpdater.getCurrentVersionName(),
                    isInitializing = false
                )
            }
            loadMatches(_uiState.value.selectedDate)
            launch {
                val apiTeams = runCatching { scheduleRepo.fetchAllTeams() }.getOrDefault(emptyList())
                if (apiTeams.isNotEmpty()) {
                    _uiState.update { it.copy(allTeams = apiTeams) }
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(selectedTab = tab, statusMessage = null) }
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
        _uiState.update {
            it.copy(
                selectedMatch = null,
                matchedChannels = emptyList(),
                isMatchingChannels = false,
                matchLineups = null,
                isLoadingLineups = false
            )
        }
    }

    fun toggleFavoriteTeam(teamName: String) {
        viewModelScope.launch {
            val updated = playlistRepo.toggleFavoriteTeam(teamName)
            _uiState.update { it.copy(favoriteTeams = updated) }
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
        }
    }
}
