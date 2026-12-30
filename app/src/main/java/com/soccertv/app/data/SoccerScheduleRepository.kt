package com.soccertv.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

enum class ScheduleSource {
    ESPN,
    KOOORA
}

class SoccerScheduleRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    companion object {
        val TEAM_ALIASES: Map<String, List<String>> = mapOf(
            "Inter Milan" to listOf("Internazionale", "Inter", "FC Internazionale Milano", "Inter Milano"),
            "Atlético Madrid" to listOf("Atletico Madrid", "Atlético de Madrid", "Atletico de Madrid"),
            "AC Milan" to listOf("Milan"),
            "AS Roma" to listOf("Roma"),
            "Bayern Munich" to listOf("FC Bayern München", "FC Bayern Munich", "Bayern"),
            "Paris Saint-Germain" to listOf("PSG", "Paris SG"),
            "Inter Miami" to listOf("Inter Miami CF"),
            "Wolverhampton Wanderers" to listOf("Wolves", "Wolverhampton"),
            "Tottenham Hotspur" to listOf("Tottenham", "Spurs"),
            "Brighton & Hove Albion" to listOf("Brighton"),
            "West Ham United" to listOf("West Ham"),
            "Newcastle United" to listOf("Newcastle"),
            "Nottingham Forest" to listOf("Nottm Forest", "Nott'm Forest"),
            "AFC Bournemouth" to listOf("Bournemouth"),
            "Sporting CP" to listOf("Sporting Lisbon", "Sporting Clube de Portugal"),
            "FC Porto" to listOf("Porto"),
            "Manchester United" to listOf("Man United", "Man Utd"),
            "Manchester City" to listOf("Man City"),
            "Borussia Dortmund" to listOf("Dortmund", "BVB"),
            "Bayer Leverkusen" to listOf("Leverkusen", "Bayer 04 Leverkusen"),
            "RB Leipzig" to listOf("Leipzig"),
            "Eintracht Frankfurt" to listOf("Frankfurt"),
            "Athletic Club" to listOf("Athletic Bilbao"),
            "Real Betis" to listOf("Betis"),
            "Al-Hilal" to listOf("Al Hilal"),
            "Al-Nassr" to listOf("Al Nassr"),
            "Al-Ittihad" to listOf("Al Ittihad"),
            "Al-Ahli" to listOf("Al Ahli"),
            "Olympique Marseille" to listOf("Marseille", "OM"),
            "Olympique Lyonnais" to listOf("Lyon", "OL"),
            "AS Monaco" to listOf("Monaco"),
            "LOSC Lille" to listOf("Lille"),
            "PSV Eindhoven" to listOf("PSV"),
            "SL Benfica" to listOf("Benfica"),
            "Ajax" to listOf("AFC Ajax"),
            "Feyenoord" to listOf("Feyenoord Rotterdam")
        )

        private val aliasToCanonicalKey: Map<String, String> by lazy {
            val map = HashMap<String, String>()
            for ((canonical, alts) in TEAM_ALIASES) {
                val key = normalizeTeamKey(canonical)
                map[key] = key
                for (alt in alts) {
                    map[normalizeTeamKey(alt)] = key
                }
            }
            map
        }

        fun normalizeTeamKey(name: String): String {
            return java.text.Normalizer.normalize(name.trim().lowercase(), java.text.Normalizer.Form.NFD)
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun canonicalTeamKey(name: String): String {
            val norm = normalizeTeamKey(name)
            return aliasToCanonicalKey[norm] ?: norm
        }

        fun canonicalFavoriteSet(teams: Collection<String>): Set<String> =
            teams.filter { it.isNotBlank() }.map { canonicalTeamKey(it) }.toSet()
    }

    data class LeagueSpec(val code: String, val displayName: String)

    val leagues = listOf(
        LeagueSpec("eng.1", "Premier League"),
        LeagueSpec("uefa.champions", "Champions League"),
        LeagueSpec("esp.1", "La Liga"),
        LeagueSpec("ita.1", "Serie A"),
        LeagueSpec("ger.1", "Bundesliga"),
        LeagueSpec("fra.1", "Ligue 1"),
        LeagueSpec("uefa.europa", "Europa League"),
        LeagueSpec("usa.1", "MLS"),
        LeagueSpec("eng.fa", "FA Cup"),
        LeagueSpec("eng.league_cup", "EFL Cup"),
        LeagueSpec("ksa.1", "Saudi Pro League"),
        LeagueSpec("mex.1", "Liga MX"),
        LeagueSpec("ned.1", "Eredivisie"),
        LeagueSpec("por.1", "Primeira Liga"),
        LeagueSpec("eng.2", "EFL Championship"),
        LeagueSpec("sco.1", "Scottish Premiership")
    )

    val standingsLeagues = listOf(
        LeagueSpec("eng.1", "English Premier League"),
        LeagueSpec("uefa.champions", "UEFA Champions League"),
        LeagueSpec("esp.1", "Spanish LALIGA"),
        LeagueSpec("ita.1", "Italian Serie A"),
        LeagueSpec("ger.1", "German Bundesliga"),
        LeagueSpec("fra.1", "French Ligue 1"),
        LeagueSpec("uefa.europa", "UEFA Europa League"),
        LeagueSpec("ksa.1", "Saudi Pro League"),
        LeagueSpec("usa.1", "MLS"),
        LeagueSpec("ned.1", "Dutch Eredivisie"),
        LeagueSpec("por.1", "Portuguese Primeira Liga"),
        LeagueSpec("eng.2", "English League Championship"),
        LeagueSpec("sco.1", "Scottish Premiership"),
        LeagueSpec("mex.1", "Mexican Liga BBVA MX")
    )

    fun resolveEspnLeagueCode(leagueCode: String, leagueName: String = ""): String? {
        if (leagueCode.contains(".")) return leagueCode
        val lower = leagueName.lowercase()
        return when {
            (lower.contains("premier league") && !lower.contains("egypt") && !lower.contains("scottish")) ||
                leagueName.contains("الإنجليزي") -> "eng.1"
            lower.contains("champions league") || leagueName.contains("أبطال أوروبا") -> "uefa.champions"
            lower.contains("europa league") || leagueName.contains("الدوري الأوروبي") -> "uefa.europa"
            lower.contains("laliga") || lower.contains("la liga") || leagueName.contains("الإسباني") -> "esp.1"
            lower.contains("serie a") || leagueName.contains("الإيطالي") -> "ita.1"
            lower.contains("bundesliga") || leagueName.contains("الألماني") -> "ger.1"
            lower.contains("ligue 1") || leagueName.contains("الفرنسي") -> "fra.1"
            lower.contains("saudi") || leagueName.contains("السعودي") || leagueName.contains("روشن") -> "ksa.1"
            lower.contains("mls") || lower.contains("major league soccer") -> "usa.1"
            lower.contains("eredivisie") || leagueName.contains("الهولندي") -> "ned.1"
            lower.contains("primeira") || lower.contains("portuguese liga") || leagueName.contains("البرتغالي") -> "por.1"
            lower.contains("championship") -> "eng.2"
            lower.contains("scottish") -> "sco.1"
            lower.contains("liga mx") || lower.contains("liga bbva mx") -> "mex.1"
            else -> null
        }
    }

    suspend fun fetchLeagueStandings(
        leagueCode: String,
        leagueName: String = ""
    ): LeagueStandings? = withContext(Dispatchers.IO) {
        val code = resolveEspnLeagueCode(leagueCode, leagueName) ?: return@withContext null
        runCatching {
            val url = "https://site.api.espn.com/apis/v2/sports/soccer/$code/standings"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "JogaTV/1.0")
                .build()
            val body = client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                resp.body?.string() ?: return@withContext null
            }
            val root = json.parseToJsonElement(body).jsonObject
            val title = root["name"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: leagueName.ifBlank { standingsLeagues.firstOrNull { it.code == code }?.displayName ?: code }
            val children = root["children"]?.jsonArray ?: return@withContext null
            val rows = mutableListOf<StandingRow>()
            for (child in children) {
                val entries = child.jsonObject["standings"]?.jsonObject?.get("entries")?.jsonArray ?: continue
                for (entryElem in entries) {
                    val entry = entryElem.jsonObject
                    val teamObj = entry["team"]?.jsonObject ?: continue
                    val tName = teamObj["displayName"]?.jsonPrimitive?.contentOrNull
                        ?: teamObj["name"]?.jsonPrimitive?.contentOrNull ?: continue
                    val tLogo = teamObj["logos"]?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("href")?.jsonPrimitive?.contentOrNull.orEmpty()
                    val statMap = HashMap<String, String>()
                    entry["stats"]?.jsonArray?.forEach { sElem ->
                        val s = sElem.jsonObject
                        val key = s["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                        val v = s["displayValue"]?.jsonPrimitive?.contentOrNull
                            ?: s["value"]?.jsonPrimitive?.contentOrNull
                            ?: ""
                        statMap[key] = v
                    }
                    fun intStat(key: String): Int =
                        statMap[key]?.replace("+", "")?.toDoubleOrNull()?.toInt() ?: 0

                    val noteObj = entry["note"]?.jsonObject
                    val noteColor = noteObj?.get("color")?.jsonPrimitive?.contentOrNull
                        ?.replace("##", "#")
                        ?.trim()
                        .orEmpty()
                    val noteDesc = noteObj?.get("description")?.jsonPrimitive?.contentOrNull.orEmpty()

                    rows.add(
                        StandingRow(
                            rank = intStat("rank"),
                            teamName = tName,
                            teamLogo = tLogo,
                            played = intStat("gamesPlayed"),
                            wins = intStat("wins"),
                            draws = intStat("ties"),
                            losses = intStat("losses"),
                            goalDiff = intStat("pointDifferential"),
                            points = intStat("points"),
                            zoneColor = noteColor,
                            zoneLabel = noteDesc
                        )
                    )
                }
            }
            if (rows.isEmpty()) return@withContext null
            val sorted = rows
                .distinctBy { it.teamName }
                .sortedWith(compareByDescending<StandingRow> { it.points }.thenByDescending { it.goalDiff }.thenBy { it.rank })
                .mapIndexed { idx, r -> r.copy(rank = idx + 1) }
            LeagueStandings(leagueCode = code, leagueName = title, rows = sorted)
        }.getOrNull()
    }

    fun applyLiveMatchesOverlay(
        base: LeagueStandings,
        matches: List<SoccerMatch>
    ): LeagueStandings {
        val liveLeagueMatches = matches.filter { m ->
            m.statusState == "in" &&
                (resolveEspnLeagueCode(m.leagueCode, m.leagueName) == base.leagueCode)
        }
        if (liveLeagueMatches.isEmpty()) return base.copy(hasLiveOverlay = false)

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
            liveByTeam[canonicalTeamKey(m.homeTeam)] = homeDelta
            if (m.homeKey.isNotBlank()) liveByTeam[canonicalTeamKey(m.homeKey)] = homeDelta
            liveByTeam[canonicalTeamKey(m.awayTeam)] = awayDelta
            if (m.awayKey.isNotBlank()) liveByTeam[canonicalTeamKey(m.awayKey)] = awayDelta
        }

        var appliedAny = false
        val updatedRows = base.rows.map { row ->
            val delta = liveByTeam[canonicalTeamKey(row.teamName)]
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

        // Qualification/relegation zones belong to table position (1..N), not the team that previously held it
        val zoneByPos = base.rows.map { it.zoneColor to it.zoneLabel }
        val resorted = updatedRows
            .sortedWith(compareByDescending<StandingRow> { it.points }.thenByDescending { it.goalDiff }.thenBy { it.rank })
            .mapIndexed { idx, r ->
                val (zColor, zLabel) = zoneByPos.getOrElse(idx) { "" to "" }
                r.copy(
                    rank = idx + 1,
                    zoneColor = zColor,
                    zoneLabel = zLabel
                )
            }
        return base.copy(rows = resorted, hasLiveOverlay = true)
    }

    suspend fun fetchAllTeamsWithLogos(): Map<String, String> = withContext(Dispatchers.IO) {
        val deferred = leagues.map { league ->
            async {
                runCatching {
                    val url = "https://site.api.espn.com/apis/site/v2/sports/soccer/${league.code}/teams?limit=100"
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", "JogaTV/1.0")
                        .build()
                    val body = client.newCall(request).execute().use { resp ->
                        if (!resp.isSuccessful) return@runCatching emptyList<Pair<String, String>>()
                        resp.body?.string() ?: return@runCatching emptyList<Pair<String, String>>()
                    }
                    val root = json.parseToJsonElement(body).jsonObject
                    val teamsArr = root["sports"]?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("leagues")?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("teams")?.jsonArray ?: return@runCatching emptyList<Pair<String, String>>()
                    val pairs = mutableListOf<Pair<String, String>>()
                    for (elem in teamsArr) {
                        val teamObj = elem.jsonObject["team"]?.jsonObject ?: continue
                        val displayName = teamObj["displayName"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                            ?: continue
                        val logo = teamObj["logos"]?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("href")?.jsonPrimitive?.contentOrNull.orEmpty()
                        pairs.add(displayName to logo)
                        val shortName = teamObj["shortDisplayName"]?.jsonPrimitive?.contentOrNull
                        if (!shortName.isNullOrBlank() && shortName != displayName && logo.isNotBlank()) {
                            pairs.add(shortName to logo)
                        }
                    }
                    pairs
                }.getOrDefault(emptyList())
            }
        }
        val result = linkedMapOf<String, String>()
        for ((name, logo) in deferred.awaitAll().flatten()) {
            val existing = result[name]
            if (existing.isNullOrBlank() || (logo.isNotBlank() && existing.isBlank())) {
                result[name] = logo
            }
        }
        // Common display-name aliases so KnownTeams names always resolve to ESPN logos
        for ((canonical, alts) in TEAM_ALIASES) {
            val found = result[canonical]?.takeIf { it.isNotBlank() }
                ?: alts.firstNotNullOfOrNull { alt -> result[alt]?.takeIf { it.isNotBlank() } }
            if (found != null) {
                if (result[canonical].isNullOrBlank()) result[canonical] = found
                for (alt in alts) {
                    if (result[alt].isNullOrBlank()) result[alt] = found
                }
            }
        }
        result
    }

    suspend fun fetchAllTeams(): List<String> = fetchAllTeamsWithLogos().keys.sorted()

    suspend fun fetchMatchesForDate(
        date: LocalDate,
        source: ScheduleSource = ScheduleSource.ESPN
    ): List<SoccerMatch> = withContext(Dispatchers.IO) {
        val today = LocalDate.now()
        if (source == ScheduleSource.KOOORA && date == today) {
            val koooraMatches = runCatching { fetchKoooraTodayMatches() }.getOrDefault(emptyList())
            if (koooraMatches.isNotEmpty()) {
                val espnToday = runCatching { fetchEspnMatchesForDate(today) }.getOrDefault(emptyList())
                return@withContext enrichKoooraWithEspnNames(koooraMatches, espnToday)
            }
        }
        val espnMatches = fetchEspnMatchesForDate(date)
        if (date == today && espnMatches.isNotEmpty()) {
            val koooraMatches = runCatching { fetchKoooraTodayMatches() }.getOrDefault(emptyList())
            if (koooraMatches.isNotEmpty()) {
                return@withContext mergeKoooraBroadcasters(espnMatches, koooraMatches)
            }
        }
        espnMatches
    }

    private fun pickUsableTeamColor(primary: String?, alt: String?): String {
        fun isGood(hex: String?): Boolean {
            val clean = hex?.trim()?.removePrefix("#") ?: return false
            if (clean.length != 6) return false
            val rgb = clean.toIntOrNull(16) ?: return false
            val r = (rgb shr 16) and 0xFF
            val g = (rgb shr 8) and 0xFF
            val b = rgb and 0xFF
            val luma = 0.299 * r + 0.587 * g + 0.114 * b
            return luma in 38.0..225.0
        }
        return when {
            isGood(primary) -> primary!!.trim().removePrefix("#")
            isGood(alt) -> alt!!.trim().removePrefix("#")
            else -> ""
        }
    }

    private fun parseIsoInstant(dateStr: String): Long {
        return runCatching { Instant.parse(dateStr).toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(dateStr).toInstant().toEpochMilli() }
            .getOrDefault(0L)
    }

    private fun enrichKoooraWithEspnNames(
        koooraMatches: List<SoccerMatch>,
        espnMatches: List<SoccerMatch>
    ): List<SoccerMatch> {
        if (espnMatches.isEmpty()) return koooraMatches
        return koooraMatches.map { km ->
            val em = espnMatches.firstOrNull { e ->
                val timeClose = kotlin.math.abs(e.startTimeMs - km.startTimeMs) <= 10 * 60_000L
                val codeMatch = (km.homeShort.isNotBlank() && e.homeShort.equals(km.homeShort, ignoreCase = true)) ||
                    (km.awayShort.isNotBlank() && e.awayShort.equals(km.awayShort, ignoreCase = true))
                timeClose && codeMatch
            }
            if (em != null) {
                km.copy(
                    homeKey = em.homeTeam,
                    awayKey = em.awayTeam,
                    leagueName = em.leagueName,
                    leagueLogo = em.leagueLogo.ifBlank { km.leagueLogo },
                    homeColor = em.homeColor,
                    awayColor = em.awayColor
                )
            } else {
                km
            }
        }
    }

    private fun mapKoooraTeamName(arabicName: String): String {
        val map = mapOf(
            "مانشستر سيتي" to "Manchester City",
            "مانشستر يونايتد" to "Manchester United",
            "أرسنال" to "Arsenal",
            "ارسنال" to "Arsenal",
            "ليفربول" to "Liverpool",
            "تشيلسي" to "Chelsea",
            "توتنهام" to "Tottenham Hotspur",
            "نيوكاسل" to "Newcastle United",
            "أستون فيلا" to "Aston Villa",
            "ريال مدريد" to "Real Madrid",
            "برشلونة" to "Barcelona",
            "أتلتيكو مدريد" to "Atlético Madrid",
            "باريس سان جيرمان" to "Paris Saint-Germain",
            "بايرن ميونخ" to "Bayern Munich",
            "بوروسيا دورتموند" to "Borussia Dortmund",
            "باير ليفركوزن" to "Bayer Leverkusen",
            "إنتر ميلان" to "Inter Milan",
            "انتر ميلان" to "Inter Milan",
            "ميلان" to "AC Milan",
            "يوفنتوس" to "Juventus",
            "نابولي" to "Napoli",
            "روما" to "AS Roma",
            "كومو" to "Como",
            "الهلال" to "Al-Hilal",
            "النصر" to "Al-Nassr",
            "الاتحاد" to "Al-Ittihad",
            "الأهلي" to "Al-Ahli",
            "إنتر ميامي" to "Inter Miami"
        )
        for ((ar, en) in map) {
            if (arabicName.contains(ar)) return en
        }
        return arabicName
    }

    private fun mapKoooraLeagueName(arabicName: String): String {
        val rules = listOf(
            "الإنجليزي الدرجة الأولى" to "English League Championship",
            "التشامبيونشيب" to "English League Championship",
            "الإنجليزي الدرجة الثانية" to "English League One",
            "الإنجليزي الدرجة الثالثة" to "English League Two",
            "الإنجليزي الممتاز" to "English Premier League",
            "أبطال أوروبا" to "UEFA Champions League",
            "الدوري الأوروبي" to "UEFA Europa League",
            "المؤتمر الأوروبي" to "UEFA Conference League",
            "الإسباني" to "Spanish LALIGA",
            "الإيطالي" to "Italian Serie A",
            "الألماني" to "German Bundesliga",
            "الفرنسي" to "French Ligue 1",
            "البرتغالي الدرجة الثانية" to "Portuguese Liga 2",
            "البرتغالي" to "Portuguese Liga",
            "الهولندي" to "Dutch Eredivisie",
            "السعودي" to "Saudi Pro League",
            "روشن" to "Saudi Pro League",
            "المصري الممتاز" to "Egyptian Premier League",
            "كأس الاتحاد الإنجليزي" to "English FA Cup",
            "كأس الرابطة الإنجليزية" to "English Carabao Cup",
            "الأمريكي" to "MLS",
            "المكسيكي" to "Mexican Liga BBVA MX",
            "الاسكتلندي" to "Scottish Premiership"
        )
        for ((needle, english) in rules) {
            if (arabicName.contains(needle)) return english
        }
        return arabicName
    }

    private fun mergeKoooraBroadcasters(
        espnMatches: List<SoccerMatch>,
        koooraMatches: List<SoccerMatch>
    ): List<SoccerMatch> {
        return espnMatches.map { em ->
            val koooraMatch = koooraMatches.firstOrNull { km ->
                val timeClose = kotlin.math.abs(km.startTimeMs - em.startTimeMs) <= 10 * 60_000L
                val codeMatch = (km.homeShort.equals(em.homeShort, ignoreCase = true) ||
                    km.awayShort.equals(em.awayShort, ignoreCase = true))
                timeClose && codeMatch
            }
            if (koooraMatch != null && koooraMatch.broadcasters.isNotEmpty()) {
                em.copy(broadcasters = (em.broadcasters + koooraMatch.broadcasters).distinct())
            } else {
                em
            }
        }
    }

    private fun fetchKoooraTodayMatches(): List<SoccerMatch> {
        val url = "https://www.kooora.com/%D9%83%D8%B1%D8%A9-%D8%A7%D9%84%D9%82%D8%AF%D9%85/%D9%85%D8%A8%D8%A7%D8%B1%D9%8A%D8%A7%D8%AA-%D8%A7%D9%84%D9%8A%D9%88%D9%85"
        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
            )
            .build()

        val html = client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string() ?: return emptyList()
        }

        val startMarker = "<script id=\"__NEXT_DATA__\""
        val scriptStart = html.indexOf(startMarker)
        if (scriptStart < 0) return emptyList()
        val jsonStart = html.indexOf('>', scriptStart) + 1
        val jsonEnd = html.indexOf("</script>", jsonStart)
        if (jsonStart <= 0 || jsonEnd <= jsonStart) return emptyList()

        val nextDataText = html.substring(jsonStart, jsonEnd)
        val root = json.parseToJsonElement(nextDataText).jsonObject
        val competitions = root["props"]?.jsonObject
            ?.get("pageProps")?.jsonObject
            ?.get("data")?.jsonArray ?: return emptyList()

        val matches = mutableListOf<SoccerMatch>()
        for (compElem in competitions) {
            val compObj = compElem.jsonObject
            val compInfo = compObj["competition"]?.jsonObject
            val compId = compInfo?.get("id")?.jsonPrimitive?.contentOrNull ?: "kooora"
            val rawCompName = compInfo?.get("name")?.jsonPrimitive?.contentOrNull ?: "Football"
            val compName = mapKoooraLeagueName(rawCompName)
            val compLogo = compInfo?.get("image")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull ?: ""
            val matchArr = compObj["matches"]?.jsonArray ?: continue

            for (mElem in matchArr) {
                val m = mElem.jsonObject
                val id = m["id"]?.jsonPrimitive?.contentOrNull ?: continue
                val startDateStr = m["startDate"]?.jsonPrimitive?.contentOrNull ?: continue
                val startMs = parseIsoInstant(startDateStr)

                val teamA = m["teamA"]?.jsonObject ?: continue
                val teamB = m["teamB"]?.jsonObject ?: continue
                val rawHomeName = teamA["name"]?.jsonPrimitive?.contentOrNull ?: "Home"
                val rawAwayName = teamB["name"]?.jsonPrimitive?.contentOrNull ?: "Away"
                val homeKey = mapKoooraTeamName(rawHomeName)
                val awayKey = mapKoooraTeamName(rawAwayName)
                val homeShort = teamA["codeName"]?.jsonPrimitive?.contentOrNull ?: rawHomeName
                val awayShort = teamB["codeName"]?.jsonPrimitive?.contentOrNull ?: rawAwayName
                val homeLogo = teamA["image"]?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull ?: ""
                val awayLogo = teamB["image"]?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull ?: ""

                val scoreObj = m["score"] as? JsonObject
                val homeScore = scoreObj?.get("teamA")?.jsonPrimitive?.intOrNull?.toString() ?: ""
                val awayScore = scoreObj?.get("teamB")?.jsonPrimitive?.intOrNull?.toString() ?: ""

                val rawStatus = m["status"]?.jsonPrimitive?.contentOrNull ?: "FIXTURE"
                val periodObj = m["period"] as? JsonObject
                val periodType = periodObj?.get("type")?.jsonPrimitive?.contentOrNull
                val minute = periodObj?.get("minute")?.jsonPrimitive?.intOrNull

                val statusState = when (rawStatus) {
                    "LIVE" -> "in"
                    "RESULT" -> "post"
                    else -> "pre"
                }
                val statusDetail = when (rawStatus) {
                    "LIVE" -> when (periodType) {
                        "HALF_TIME" -> "HT"
                        "EXTRA_TIME_HALF_TIME" -> "ET HT"
                        "PENALTIES" -> "PEN"
                        else -> if (minute != null) "$minute'" else "LIVE"
                    }
                    "RESULT" -> "FT"
                    else -> ""
                }

                val broadcasters = mutableListOf<String>()
                m["tvChannels"]?.jsonArray?.forEach { chElem ->
                    chElem.jsonObject["name"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                        ?.let { broadcasters.add(it) }
                }

                matches.add(
                    SoccerMatch(
                        id = id,
                        leagueCode = compId,
                        leagueName = compName,
                        leagueLogo = compLogo,
                        homeTeam = rawHomeName,
                        awayTeam = rawAwayName,
                        homeKey = homeKey,
                        awayKey = awayKey,
                        homeShort = homeShort,
                        awayShort = awayShort,
                        homeLogo = homeLogo,
                        awayLogo = awayLogo,
                        homeScore = homeScore,
                        awayScore = awayScore,
                        startTimeMs = startMs,
                        statusState = statusState,
                        statusDetail = statusDetail,
                        broadcasters = broadcasters.distinct()
                    )
                )
            }
        }

        return matches
            .distinctBy { it.id }
            .sortedWith(compareBy<SoccerMatch> {
                when (it.statusState) {
                    "in" -> 0
                    "pre" -> 1
                    else -> 2
                }
            }.thenBy { it.startTimeMs })
    }

    suspend fun fetchMatchLineups(
        leagueCode: String,
        eventId: String,
        startTimeMs: Long = 0L,
        homeShort: String = "",
        awayShort: String = ""
    ): MatchLineups? = withContext(Dispatchers.IO) {
        runCatching {
            var targetLeague = leagueCode
            var targetEvent = eventId

            // If this match came from Kooora (non-ESPN leagueCode), resolve its ESPN match ID
            if (!targetLeague.contains(".")) {
                val espnToday = fetchEspnMatchesForDate(LocalDate.now())
                val matched = espnToday.firstOrNull { em ->
                    val timeClose = kotlin.math.abs(em.startTimeMs - startTimeMs) <= 10 * 60_000L
                    val codeMatch = (homeShort.isNotBlank() && em.homeShort.equals(homeShort, ignoreCase = true)) ||
                        (awayShort.isNotBlank() && em.awayShort.equals(awayShort, ignoreCase = true))
                    timeClose && codeMatch
                } ?: return@withContext null
                targetLeague = matched.leagueCode
                targetEvent = matched.id
            }

            val url = "https://site.api.espn.com/apis/site/v2/sports/soccer/$targetLeague/summary?event=$targetEvent"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "JogaTV/1.0")
                .build()
            val body = client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                resp.body?.string() ?: return@withContext null
            }
            val root = json.parseToJsonElement(body).jsonObject
            val rosters = root["rosters"]?.jsonArray ?: return@withContext null
            if (rosters.isEmpty()) return@withContext null

            fun parseTeam(obj: JsonObject): TeamLineup {
                val teamObj = obj["team"]?.jsonObject
                val tName = teamObj?.get("displayName")?.jsonPrimitive?.contentOrNull ?: "Team"
                val rawPrimary = teamObj?.get("color")?.jsonPrimitive?.contentOrNull?.trim()?.removePrefix("#").orEmpty()
                val tColor = if (rawPrimary.length == 6 && rawPrimary.toIntOrNull(16) != null) {
                    rawPrimary
                } else {
                    pickUsableTeamColor(rawPrimary, teamObj?.get("alternateColor")?.jsonPrimitive?.contentOrNull)
                }
                val tLogo = teamObj?.get("logo")?.jsonPrimitive?.contentOrNull
                    ?: teamObj?.get("logos")?.jsonArray?.firstOrNull()?.jsonObject?.get("href")?.jsonPrimitive?.contentOrNull
                    ?: ""
                val formation = obj["formation"]?.jsonPrimitive?.contentOrNull ?: ""
                val players = obj["roster"]?.jsonArray?.mapNotNull { pElem ->
                    val p = pElem.jsonObject
                    val ath = p["athlete"]?.jsonObject
                    val name = ath?.get("displayName")?.jsonPrimitive?.contentOrNull
                        ?: return@mapNotNull null
                    val lastName = ath["lastName"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                        ?: name.substringAfterLast(' ').ifBlank { name }
                    val jersey = p["jersey"]?.jsonPrimitive?.contentOrNull ?: ""
                    val pos = p["position"]?.jsonObject?.get("abbreviation")?.jsonPrimitive?.contentOrNull ?: ""
                    val starter = p["starter"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false
                    val formationPlace = p["formationPlace"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
                    LineupPlayer(
                        name = name,
                        jersey = jersey,
                        position = pos,
                        starter = starter,
                        lastName = lastName,
                        formationPlace = formationPlace
                    )
                }.orEmpty()
                return TeamLineup(tName, formation, players, tColor, tLogo)
            }

            val homeObj = rosters.firstOrNull {
                it.jsonObject["homeAway"]?.jsonPrimitive?.contentOrNull == "home"
            }?.jsonObject ?: rosters.getOrNull(0)?.jsonObject
            val awayObj = rosters.firstOrNull {
                it.jsonObject["homeAway"]?.jsonPrimitive?.contentOrNull == "away"
            }?.jsonObject ?: rosters.getOrNull(1)?.jsonObject

            MatchLineups(
                home = homeObj?.let { parseTeam(it) },
                away = awayObj?.let { parseTeam(it) }
            )
        }.getOrNull()
    }

    private suspend fun fetchEspnMatchesForDate(date: LocalDate): List<SoccerMatch> = withContext(Dispatchers.IO) {
        val dateParam = date.format(DateTimeFormatter.BASIC_ISO_DATE)
        val deferred = leagues.map { league ->
            async {
                runCatching { fetchLeagueMatches(league, dateParam) }.getOrDefault(emptyList())
            }
        }
        deferred.awaitAll()
            .flatten()
            .distinctBy { it.id }
            .sortedWith(compareBy<SoccerMatch> {
                when (it.statusState) {
                    "in" -> 0
                    "pre" -> 1
                    else -> 2
                }
            }.thenBy { it.startTimeMs })
    }

    private fun fetchLeagueMatches(league: LeagueSpec, dateParam: String): List<SoccerMatch> {
        val url = "https://site.api.espn.com/apis/site/v2/sports/soccer/${league.code}/scoreboard?dates=$dateParam"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "SoccerTV/1.0")
            .build()

        val body = client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string() ?: return emptyList()
        }

        val root = json.parseToJsonElement(body).jsonObject
        val leagueObj = root["leagues"]?.jsonArray?.firstOrNull()?.jsonObject
        val leagueTitle = leagueObj?.get("name")?.jsonPrimitive?.contentOrNull ?: league.displayName
        val leagueLogo = leagueObj?.get("logos")?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("href")?.jsonPrimitive?.contentOrNull ?: ""
        val events = root["events"]?.jsonArray ?: return emptyList()

        val matches = mutableListOf<SoccerMatch>()
        for (eventElem in events) {
            val event = eventElem.jsonObject
            val id = event["id"]?.jsonPrimitive?.contentOrNull ?: continue
            val dateStr = event["date"]?.jsonPrimitive?.contentOrNull ?: continue
            val startMs = parseIsoInstant(dateStr)

            val comp = event["competitions"]?.jsonArray?.firstOrNull()?.jsonObject ?: continue
            val competitors = comp["competitors"]?.jsonArray ?: continue
            val homeObj = competitors.firstOrNull {
                it.jsonObject["homeAway"]?.jsonPrimitive?.contentOrNull == "home"
            }?.jsonObject ?: competitors.getOrNull(0)?.jsonObject ?: continue
            val awayObj = competitors.firstOrNull {
                it.jsonObject["homeAway"]?.jsonPrimitive?.contentOrNull == "away"
            }?.jsonObject ?: competitors.getOrNull(1)?.jsonObject ?: continue

            val homeTeamObj = homeObj["team"]?.jsonObject ?: continue
            val awayTeamObj = awayObj["team"]?.jsonObject ?: continue

            val homeName = homeTeamObj["displayName"]?.jsonPrimitive?.contentOrNull
                ?: homeTeamObj["name"]?.jsonPrimitive?.contentOrNull ?: "Home"
            val awayName = awayTeamObj["displayName"]?.jsonPrimitive?.contentOrNull
                ?: awayTeamObj["name"]?.jsonPrimitive?.contentOrNull ?: "Away"
            val homeShort = homeTeamObj["shortDisplayName"]?.jsonPrimitive?.contentOrNull ?: homeName
            val awayShort = awayTeamObj["shortDisplayName"]?.jsonPrimitive?.contentOrNull ?: awayName
            val homeLogo = homeTeamObj["logo"]?.jsonPrimitive?.contentOrNull ?: ""
            val awayLogo = awayTeamObj["logo"]?.jsonPrimitive?.contentOrNull ?: ""
            val homeColor = pickUsableTeamColor(
                homeTeamObj["color"]?.jsonPrimitive?.contentOrNull,
                homeTeamObj["alternateColor"]?.jsonPrimitive?.contentOrNull
            )
            val awayColor = pickUsableTeamColor(
                awayTeamObj["color"]?.jsonPrimitive?.contentOrNull,
                awayTeamObj["alternateColor"]?.jsonPrimitive?.contentOrNull
            )

            val homeScore = homeObj["score"]?.jsonPrimitive?.contentOrNull ?: ""
            val awayScore = awayObj["score"]?.jsonPrimitive?.contentOrNull ?: ""

            val statusObj = comp["status"]?.jsonObject ?: event["status"]?.jsonObject
            val statusType = statusObj?.get("type")?.jsonObject
            val statusState = statusType?.get("state")?.jsonPrimitive?.contentOrNull ?: "pre"
            val statusDetail = statusType?.get("shortDetail")?.jsonPrimitive?.contentOrNull ?: ""

            val broadcasters = mutableSetOf<String>()
            comp["broadcasts"]?.jsonArray?.forEach { b ->
                b.jsonObject["names"]?.jsonArray?.forEach { n ->
                    n.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() }?.let { broadcasters.add(it) }
                }
            }
            comp["geoBroadcasts"]?.jsonArray?.forEach { gb ->
                gb.jsonObject["media"]?.jsonObject?.get("shortName")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }?.let { broadcasters.add(it) }
            }

            matches.add(
                SoccerMatch(
                    id = id,
                    leagueCode = league.code,
                    leagueName = leagueTitle,
                    leagueLogo = leagueLogo,
                    homeTeam = homeName,
                    awayTeam = awayName,
                    homeShort = homeShort,
                    awayShort = awayShort,
                    homeLogo = homeLogo,
                    awayLogo = awayLogo,
                    homeColor = homeColor,
                    awayColor = awayColor,
                    homeScore = homeScore,
                    awayScore = awayScore,
                    startTimeMs = startMs,
                    statusState = statusState,
                    statusDetail = statusDetail,
                    broadcasters = broadcasters.toList()
                )
            )
        }
        return matches
    }
}
