package com.soccertv.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

class PlaylistRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val sourcesFile = File(context.filesDir, "sources.json")
    private val channelsFile = File(context.filesDir, "channels.json")
    private val favoritesFile = File(context.filesDir, "favorite_teams.json")
    private val favoriteLeaguesFile = File(context.filesDir, "favorite_leagues.json")
    private val favoriteChannelsFile = File(context.filesDir, "favorite_channels.json")
    private val hiddenGroupsFile = File(context.filesDir, "hidden_groups.json")

    suspend fun getSources(): List<PlaylistSource> = withContext(Dispatchers.IO) {
        if (!sourcesFile.exists()) return@withContext emptyList()
        runCatching {
            json.decodeFromString<List<PlaylistSource>>(sourcesFile.readText())
        }.getOrDefault(emptyList())
    }

    private fun saveSources(sources: List<PlaylistSource>) {
        sourcesFile.writeText(json.encodeToString(sources))
    }

    suspend fun getChannels(): List<Channel> = withContext(Dispatchers.IO) {
        if (!channelsFile.exists()) return@withContext emptyList()
        runCatching {
            json.decodeFromString<List<Channel>>(channelsFile.readText())
        }.getOrDefault(emptyList())
    }

    private fun saveChannels(channels: List<Channel>) {
        channelsFile.writeText(json.encodeToString(channels))
    }

    suspend fun getFavoriteTeams(): Set<String> = withContext(Dispatchers.IO) {
        if (!favoritesFile.exists()) return@withContext emptySet()
        runCatching {
            json.decodeFromString<Set<String>>(favoritesFile.readText())
        }.getOrDefault(emptySet())
    }

    suspend fun toggleFavoriteTeam(teamName: String): Set<String> = withContext(Dispatchers.IO) {
        val current = getFavoriteTeams().toMutableSet()
        if (current.contains(teamName)) {
            current.remove(teamName)
        } else {
            current.add(teamName)
        }
        favoritesFile.writeText(json.encodeToString(current))
        current
    }

    suspend fun getFavoriteLeagues(): Set<String> = withContext(Dispatchers.IO) {
        if (!favoriteLeaguesFile.exists()) return@withContext emptySet()
        runCatching {
            json.decodeFromString<Set<String>>(favoriteLeaguesFile.readText())
        }.getOrDefault(emptySet())
    }

    suspend fun toggleFavoriteLeague(leagueName: String): Set<String> = withContext(Dispatchers.IO) {
        val current = getFavoriteLeagues().toMutableSet()
        if (current.contains(leagueName)) {
            current.remove(leagueName)
        } else {
            current.add(leagueName)
        }
        favoriteLeaguesFile.writeText(json.encodeToString(current))
        current
    }

    suspend fun getFavoriteChannels(): Set<String> = withContext(Dispatchers.IO) {
        if (!favoriteChannelsFile.exists()) return@withContext emptySet()
        runCatching {
            json.decodeFromString<Set<String>>(favoriteChannelsFile.readText())
        }.getOrDefault(emptySet())
    }

    suspend fun toggleFavoriteChannel(channelId: String): Set<String> = withContext(Dispatchers.IO) {
        val current = getFavoriteChannels().toMutableSet()
        if (current.contains(channelId)) {
            current.remove(channelId)
        } else {
            current.add(channelId)
        }
        favoriteChannelsFile.writeText(json.encodeToString(current))
        current
    }

    suspend fun addXtreamSource(
        name: String,
        serverUrl: String,
        username: String,
        password: String
    ): Result<PlaylistSource> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = normalizeServerUrl(serverUrl)
            val sourceId = UUID.randomUUID().toString()
            val fetched = fetchXtreamChannels(sourceId, cleanUrl, username.trim(), password.trim())
            val source = PlaylistSource(
                id = sourceId,
                name = name.ifBlank { cleanUrl.removePrefix("http://").removePrefix("https://") },
                type = SourceType.XTREAM,
                serverUrl = cleanUrl,
                username = username.trim(),
                password = password.trim(),
                lastSyncedMs = System.currentTimeMillis(),
                channelCount = fetched.size
            )
            val updatedSources = getSources() + source
            saveSources(updatedSources)
            val updatedChannels = getChannels() + fetched
            saveChannels(updatedChannels)
            source
        }
    }

    suspend fun addM3uSource(
        name: String,
        m3uUrl: String
    ): Result<PlaylistSource> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = m3uUrl.trim()
            val sourceId = UUID.randomUUID().toString()
            val fetched = fetchM3uChannels(sourceId, cleanUrl)
            val source = PlaylistSource(
                id = sourceId,
                name = name.ifBlank { "M3U Playlist" },
                type = SourceType.M3U,
                m3uUrl = cleanUrl,
                lastSyncedMs = System.currentTimeMillis(),
                channelCount = fetched.size
            )
            val updatedSources = getSources() + source
            saveSources(updatedSources)
            val updatedChannels = getChannels() + fetched
            saveChannels(updatedChannels)
            source
        }
    }

    suspend fun refreshSource(sourceId: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val sources = getSources()
            val target = sources.find { it.id == sourceId }
                ?: error("Source not found")
            val fetched = when (target.type) {
                SourceType.XTREAM -> fetchXtreamChannels(
                    target.id,
                    target.serverUrl,
                    target.username,
                    target.password
                )
                SourceType.M3U -> fetchM3uChannels(target.id, target.m3uUrl)
            }
            val remainingChannels = getChannels().filterNot { it.sourceId == sourceId }
            saveChannels(remainingChannels + fetched)
            val updatedSources = sources.map {
                if (it.id == sourceId) {
                    it.copy(lastSyncedMs = System.currentTimeMillis(), channelCount = fetched.size)
                } else it
            }
            saveSources(updatedSources)
            fetched.size
        }
    }

    suspend fun removeSource(sourceId: String) = withContext(Dispatchers.IO) {
        saveSources(getSources().filterNot { it.id == sourceId })
        saveChannels(getChannels().filterNot { it.sourceId == sourceId })
    }

    suspend fun saveFavoriteTeams(teams: Set<String>) = withContext(Dispatchers.IO) {
        favoritesFile.writeText(json.encodeToString(teams))
    }

    suspend fun saveFavoriteLeagues(leagues: Set<String>) = withContext(Dispatchers.IO) {
        favoriteLeaguesFile.writeText(json.encodeToString(leagues))
    }

    suspend fun saveFavoriteChannels(channelIds: Set<String>) = withContext(Dispatchers.IO) {
        favoriteChannelsFile.writeText(json.encodeToString(channelIds))
    }

    suspend fun getHiddenGroups(): Set<String> = withContext(Dispatchers.IO) {
        if (!hiddenGroupsFile.exists()) return@withContext emptySet()
        runCatching {
            json.decodeFromString<Set<String>>(hiddenGroupsFile.readText())
        }.getOrDefault(emptySet())
    }

    suspend fun saveHiddenGroups(groups: Set<String>) = withContext(Dispatchers.IO) {
        hiddenGroupsFile.writeText(json.encodeToString(groups))
    }

    suspend fun applyCloudSources(
        cloudSources: List<PlaylistSource>
    ): Pair<List<PlaylistSource>, List<Channel>> = withContext(Dispatchers.IO) {
        val existingChannelsBySource = getChannels().groupBy { it.sourceId }
        val finalSources = ArrayList<PlaylistSource>(cloudSources.size)
        val finalChannels = ArrayList<Channel>()

        for (src in cloudSources) {
            val cached = existingChannelsBySource[src.id]
            if (!cached.isNullOrEmpty()) {
                finalChannels.addAll(cached)
                finalSources.add(src.copy(channelCount = cached.size))
            } else {
                val fetched = runCatching {
                    when (src.type) {
                        SourceType.XTREAM -> fetchXtreamChannels(
                            src.id,
                            normalizeServerUrl(src.serverUrl),
                            src.username.trim(),
                            src.password.trim()
                        )
                        SourceType.M3U -> fetchM3uChannels(src.id, src.m3uUrl.trim())
                    }
                }.getOrDefault(emptyList())
                finalChannels.addAll(fetched)
                finalSources.add(
                    src.copy(
                        lastSyncedMs = if (fetched.isNotEmpty()) System.currentTimeMillis() else src.lastSyncedMs,
                        channelCount = fetched.size
                    )
                )
            }
        }
        saveSources(finalSources)
        saveChannels(finalChannels)
        finalSources to finalChannels
    }

    private fun normalizeServerUrl(raw: String): String {
        var url = raw.trim().trimEnd('/')
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            url = "http://$url"
        }
        return url
    }

    private fun fetchXtreamChannels(
        sourceId: String,
        serverUrl: String,
        username: String,
        password: String
    ): List<Channel> {
        val encUser = URLEncoder.encode(username, "UTF-8")
        val encPass = URLEncoder.encode(password, "UTF-8")

        // 1. Fetch categories (optional, best-effort)
        val categoryMap = mutableMapOf<String, String>()
        runCatching {
            val catUrl = "$serverUrl/player_api.php?username=$encUser&password=$encPass&action=get_live_categories"
            val catBody = executeGet(catUrl)
            val arr = json.parseToJsonElement(catBody).jsonArray
            for (elem in arr) {
                val obj = elem.jsonObject
                val cid = obj["category_id"]?.jsonPrimitive?.contentOrNull ?: continue
                val cname = obj["category_name"]?.jsonPrimitive?.contentOrNull ?: continue
                categoryMap[cid] = cname
            }
        }

        // 2. Fetch live streams
        val streamsUrl = "$serverUrl/player_api.php?username=$encUser&password=$encPass&action=get_live_streams"
        val streamsBody = executeGet(streamsUrl)
        val parsed = json.parseToJsonElement(streamsBody)
        if (parsed !is JsonArray) {
            error("Invalid Xtream response (check URL/credentials)")
        }

        val result = ArrayList<Channel>(parsed.size)
        for (elem in parsed) {
            val obj = elem as? JsonObject ?: continue
            val streamId = obj["stream_id"]?.jsonPrimitive?.contentOrNull ?: continue
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
            val logo = obj["stream_icon"]?.jsonPrimitive?.contentOrNull ?: ""
            val epgId = obj["epg_channel_id"]?.jsonPrimitive?.contentOrNull ?: ""
            val catId = obj["category_id"]?.jsonPrimitive?.contentOrNull ?: ""
            val groupTitle = categoryMap[catId] ?: ""
            val streamUrl = "$serverUrl/live/$encUser/$encPass/$streamId.ts"
            result.add(
                Channel(
                    id = "${sourceId}_$streamId",
                    sourceId = sourceId,
                    name = name,
                    streamUrl = streamUrl,
                    logoUrl = logo,
                    groupTitle = groupTitle,
                    epgChannelId = epgId
                )
            )
        }
        return result
    }

    private fun fetchM3uChannels(sourceId: String, m3uUrl: String): List<Channel> {
        val request = Request.Builder()
            .url(m3uUrl)
            .header("User-Agent", "SoccerTV/1.0")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code} fetching M3U")
            }
            val body = response.body ?: error("Empty M3U response")
            val channels = mutableListOf<Channel>()

            var pendingName = ""
            var pendingLogo = ""
            var pendingGroup = ""
            var pendingTvgId = ""
            var index = 0

            body.byteStream().bufferedReader().useLines { lines ->
                for (rawLine in lines) {
                    val line = rawLine.trim()
                    if (line.isEmpty()) continue
                    if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                        pendingLogo = extractAttr(line, "tvg-logo")
                        pendingGroup = extractAttr(line, "group-title")
                        pendingTvgId = extractAttr(line, "tvg-id")
                        val tvgName = extractAttr(line, "tvg-name")
                        val commaIdx = line.lastIndexOf(',')
                        val displayName = if (commaIdx >= 0 && commaIdx < line.length - 1) {
                            line.substring(commaIdx + 1).trim()
                        } else {
                            ""
                        }
                        pendingName = displayName.ifBlank { tvgName }
                    } else if (!line.startsWith("#")) {
                        if (line.startsWith("http://", true) ||
                            line.startsWith("https://", true) ||
                            line.startsWith("rtmp://", true) ||
                            line.startsWith("rtsp://", true)
                        ) {
                            val name = pendingName.ifBlank { "Channel ${index + 1}" }
                            channels.add(
                                Channel(
                                    id = "${sourceId}_m3u_$index",
                                    sourceId = sourceId,
                                    name = name,
                                    streamUrl = line,
                                    logoUrl = pendingLogo,
                                    groupTitle = pendingGroup,
                                    epgChannelId = pendingTvgId
                                )
                            )
                            index++
                        }
                        pendingName = ""
                        pendingLogo = ""
                        pendingGroup = ""
                        pendingTvgId = ""
                    }
                }
            }
            return channels
        }
    }

    private fun extractAttr(line: String, attr: String): String {
        val pattern = Regex("""$attr="([^"]*)"""", RegexOption.IGNORE_CASE)
        return pattern.find(line)?.groupValues?.getOrNull(1)?.trim() ?: ""
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "SoccerTV/1.0")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code} from server")
            }
            return response.body?.string() ?: error("Empty response")
        }
    }
}
