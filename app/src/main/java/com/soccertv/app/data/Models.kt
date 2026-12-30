package com.soccertv.app.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class SourceType {
    XTREAM,
    M3U
}

@Immutable
@Serializable
data class PlaylistSource(
    val id: String,
    val name: String,
    val type: SourceType,
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val m3uUrl: String = "",
    val lastSyncedMs: Long = 0L,
    val channelCount: Int = 0
)

@Immutable
@Serializable
data class Channel(
    val id: String,
    val sourceId: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String = "",
    val groupTitle: String = "",
    val epgChannelId: String = ""
)

@Immutable
data class SoccerMatch(
    val id: String,
    val leagueCode: String,
    val leagueName: String,
    val leagueLogo: String = "",
    val homeTeam: String,
    val awayTeam: String,
    val homeKey: String = homeTeam,
    val awayKey: String = awayTeam,
    val homeShort: String,
    val awayShort: String,
    val homeLogo: String,
    val awayLogo: String,
    val homeColor: String = "",
    val awayColor: String = "",
    val homeScore: String,
    val awayScore: String,
    val startTimeMs: Long,
    val statusState: String, // "pre", "in", "post"
    val statusDetail: String,
    val broadcasters: List<String>
)

data class MatchedChannel(
    val channel: Channel,
    val matchReason: String,
    val score: Int
)

data class LineupPlayer(
    val name: String,
    val jersey: String,
    val position: String,
    val starter: Boolean,
    val lastName: String = "",
    val formationPlace: Int = 0
)

data class TeamLineup(
    val teamName: String,
    val formation: String,
    val players: List<LineupPlayer>,
    val teamColor: String = "",
    val teamLogo: String = ""
)

data class MatchLineups(
    val home: TeamLineup?,
    val away: TeamLineup?
)

@Immutable
data class StandingRow(
    val rank: Int,
    val teamName: String,
    val teamLogo: String,
    val played: Int,
    val wins: Int,
    val draws: Int,
    val losses: Int,
    val goalDiff: Int,
    val points: Int,
    val zoneColor: String = "",
    val zoneLabel: String = "",
    val isLive: Boolean = false,
    val liveDeltaPoints: Int = 0,
    val liveScoreText: String = ""
)

@Immutable
data class LeagueStandings(
    val leagueCode: String,
    val leagueName: String,
    val rows: List<StandingRow>,
    val hasLiveOverlay: Boolean = false
)
