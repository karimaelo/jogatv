package com.soccertv.app.data

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class CloudSession(
    val uid: String,
    val email: String,
    val refreshToken: String
)

data class CloudProfile(
    val email: String,
    val updatedAtMs: Long,
    val sources: List<PlaylistSource>,
    val favoriteLeagues: Set<String>,
    val favoriteTeams: Set<String>,
    val favoriteChannels: Set<String>,
    val favoriteChannelNames: Map<String, String>,
    val hiddenGroups: Set<String> = emptySet()
)

data class TvPairingSession(
    val code: String,
    val keyBytes: ByteArray,
    val qrUrl: String
)

class CloudSyncRepository(private val context: Context) {

    companion object {
        const val PROJECT_ID = "jogatv-sync"
        const val API_KEY = "AIzaSyAdUZLvpVcqZMYEDDTcTGdjkvQ8zFzYHwk"
        const val WEB_PORTAL_URL = "https://jogatv-sync.web.app"
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val sessionFile = File(context.filesDir, "cloud_auth.json")
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val formMedia = "application/x-www-form-urlencoded".toMediaType()

    @Volatile
    private var cachedIdToken: String? = null

    @Volatile
    private var cachedIdTokenExpiresAtMs: Long = 0L

    suspend fun getSavedSession(): CloudSession? = withContext(Dispatchers.IO) {
        if (!sessionFile.exists()) return@withContext null
        runCatching { json.decodeFromString<CloudSession>(sessionFile.readText()) }.getOrNull()
    }

    suspend fun saveSession(session: CloudSession) = withContext(Dispatchers.IO) {
        sessionFile.writeText(json.encodeToString(session))
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        cachedIdToken = null
        cachedIdTokenExpiresAtMs = 0L
        if (sessionFile.exists()) sessionFile.delete()
    }

    fun createPairingSession(): TvPairingSession {
        val rng = SecureRandom()
        val codeBytes = ByteArray(16)
        rng.nextBytes(codeBytes)
        val code = codeBytes.joinToString("") { "%02x".format(it) }

        val keyBytes = ByteArray(32)
        rng.nextBytes(keyBytes)
        val keyB64Url = Base64.encodeToString(keyBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        return TvPairingSession(
            code = code,
            keyBytes = keyBytes,
            qrUrl = "$WEB_PORTAL_URL/?code=$code#k=$keyB64Url"
        )
    }

    suspend fun signInWithEmail(email: String, password: String): Result<CloudSession> = withContext(Dispatchers.IO) {
        authWithPassword(
            endpoint = "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=$API_KEY",
            email = email,
            password = password
        )
    }

    suspend fun signUpWithEmail(email: String, password: String): Result<CloudSession> = withContext(Dispatchers.IO) {
        authWithPassword(
            endpoint = "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=$API_KEY",
            email = email,
            password = password
        )
    }

    private fun authWithPassword(endpoint: String, email: String, password: String): Result<CloudSession> {
        return runCatching {
            val payload = buildJsonObject {
                put("email", email.trim())
                put("password", password)
                put("returnSecureToken", true)
            }.toString()
            val req = Request.Builder()
                .url(endpoint)
                .post(payload.toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val msg = parseFirebaseAuthError(body)
                    error(msg)
                }
                val root = json.parseToJsonElement(body).jsonObject
                val uid = root["localId"]?.jsonPrimitive?.contentOrNull ?: error("Missing uid")
                val idToken = root["idToken"]?.jsonPrimitive?.contentOrNull ?: error("Missing idToken")
                val refreshToken = root["refreshToken"]?.jsonPrimitive?.contentOrNull ?: error("Missing refreshToken")
                val respEmail = root["email"]?.jsonPrimitive?.contentOrNull ?: email.trim()

                cachedIdToken = idToken
                cachedIdTokenExpiresAtMs = System.currentTimeMillis() + 50 * 60_000L
                val session = CloudSession(uid = uid, email = respEmail, refreshToken = refreshToken)
                sessionFile.writeText(json.encodeToString(session))
                session
            }
        }
    }

    suspend fun pollPairingOnce(pairing: TvPairingSession): CloudSession? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://firestore.googleapis.com/v1/projects/$PROJECT_ID/databases/(default)/documents/tv_pairings/${pairing.code}?key=$API_KEY"
            val req = Request.Builder().url(url).get().build()
            val docObj = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string() ?: return@withContext null
                json.parseToJsonElement(body).jsonObject
            }
            val fields = docObj["fields"]?.jsonObject ?: return@withContext null
            val cipherB64 = fields["ciphertext"]?.jsonObject?.get("stringValue")?.jsonPrimitive?.contentOrNull
                ?: return@withContext null
            val ivB64 = fields["iv"]?.jsonObject?.get("stringValue")?.jsonPrimitive?.contentOrNull
                ?: return@withContext null

            val cipherBytes = Base64.decode(cipherB64, Base64.DEFAULT)
            val ivBytes = Base64.decode(ivB64, Base64.DEFAULT)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(pairing.keyBytes, "AES"), GCMParameterSpec(128, ivBytes))
            val plain = String(cipher.doFinal(cipherBytes), Charsets.UTF_8)

            val payload = json.parseToJsonElement(plain).jsonObject
            val refreshToken = payload["refreshToken"]?.jsonPrimitive?.contentOrNull ?: return@withContext null
            val email = payload["email"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val uid = payload["uid"]?.jsonPrimitive?.contentOrNull ?: return@withContext null

            val session = CloudSession(uid = uid, email = email, refreshToken = refreshToken)
            val idToken = getValidIdToken(session).getOrElse { return@withContext null }
            sessionFile.writeText(json.encodeToString(session))

            // Clean up ephemeral pairing doc immediately now that TV is authenticated
            runCatching {
                val delUrl = "https://firestore.googleapis.com/v1/projects/$PROJECT_ID/databases/(default)/documents/tv_pairings/${pairing.code}"
                val delReq = Request.Builder()
                    .url(delUrl)
                    .header("Authorization", "Bearer $idToken")
                    .delete()
                    .build()
                client.newCall(delReq).execute().close()
            }
            session
        }.getOrNull()
    }

    suspend fun fetchProfile(session: CloudSession): Result<CloudProfile?> = withContext(Dispatchers.IO) {
        runCatching {
            val idToken = getValidIdToken(session).getOrThrow()
            val url = "https://firestore.googleapis.com/v1/projects/$PROJECT_ID/databases/(default)/documents/users/${session.uid}"
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $idToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@runCatching null
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Cloud fetch failed (HTTP ${resp.code})")
                val root = json.parseToJsonElement(body).jsonObject
                val fields = root["fields"]?.jsonObject ?: return@runCatching null
                parseProfileFields(fields, session.email)
            }
        }
    }

    suspend fun pushProfile(session: CloudSession, profile: CloudProfile): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val idToken = getValidIdToken(session).getOrThrow()
            val url = "https://firestore.googleapis.com/v1/projects/$PROJECT_ID/databases/(default)/documents/users/${session.uid}"
            val docBody = buildFirestoreDocument(profile).toString()
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $idToken")
                .patch(docBody.toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    error("Cloud save failed (HTTP ${resp.code}): ${errBody.take(180)}")
                }
            }
        }
    }

    suspend fun pushChannelCatalog(
        session: CloudSession,
        channels: List<Channel>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val idToken = getValidIdToken(session).getOrThrow()
            val now = System.currentTimeMillis()

            // Deduplicate groups in provider order
            val groupList = ArrayList<String>()
            val groupIdxMap = HashMap<String, Int>()
            for (ch in channels) {
                val grp = ch.groupTitle.trim().ifBlank { "Other Channels" }
                if (grp !in groupIdxMap) {
                    groupIdxMap[grp] = groupList.size
                    groupList.add(grp)
                }
            }

            // Build compact JSON chunks (max 4,000 channels per chunk, max 25 chunks = 100,000 channels)
            val chunkSize = 4000
            val capped = if (channels.size > chunkSize * 25) channels.take(chunkSize * 25) else channels
            val chunkCount = if (capped.isEmpty()) 0 else ((capped.size + chunkSize - 1) / chunkSize)

            for (c in 0 until chunkCount) {
                val start = c * chunkSize
                val end = minOf(start + chunkSize, capped.size)
                val sb = StringBuilder((end - start) * 36)
                sb.append('[')
                for (i in start until end) {
                    if (i > start) sb.append(',')
                    val ch = capped[i]
                    val grp = ch.groupTitle.trim().ifBlank { "Other Channels" }
                    val gIdx = groupIdxMap[grp] ?: 0
                    sb.append("[\"")
                    appendJsonEscaped(sb, ch.id)
                    sb.append("\",\"")
                    appendJsonEscaped(sb, ch.name.take(120))
                    sb.append("\",")
                    sb.append(gIdx)
                    sb.append(']')
                }
                sb.append(']')

                val chunkDoc = buildJsonObject {
                    put("fields", buildJsonObject {
                        put("index", fsInt(c.toLong()))
                        put("updatedAtMs", fsInt(now))
                        put("itemsJson", fsString(sb.toString()))
                    })
                }.toString()

                val chunkUrl = "https://firestore.googleapis.com/v1/projects/$PROJECT_ID/databases/(default)/documents/users/${session.uid}/catalog/chunk_$c"
                val req = Request.Builder()
                    .url(chunkUrl)
                    .header("Authorization", "Bearer $idToken")
                    .patch(chunkDoc.toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("Catalog chunk_$c failed (HTTP ${resp.code})")
                    }
                }
            }

            // Upload groups metadata doc last so web portal loads chunks atomically once ready
            val groupsSb = StringBuilder(groupList.size * 24)
            groupsSb.append('[')
            groupList.forEachIndexed { idx, g ->
                if (idx > 0) groupsSb.append(',')
                groupsSb.append('"')
                appendJsonEscaped(groupsSb, g.take(100))
                groupsSb.append('"')
            }
            groupsSb.append(']')

            val metaDoc = buildJsonObject {
                put("fields", buildJsonObject {
                    put("updatedAtMs", fsInt(now))
                    put("totalChannels", fsInt(capped.size.toLong()))
                    put("chunkCount", fsInt(chunkCount.toLong()))
                    put("groupsJson", fsString(groupsSb.toString()))
                })
            }.toString()

            val metaUrl = "https://firestore.googleapis.com/v1/projects/$PROJECT_ID/databases/(default)/documents/users/${session.uid}/catalog/meta"
            val metaReq = Request.Builder()
                .url(metaUrl)
                .header("Authorization", "Bearer $idToken")
                .patch(metaDoc.toRequestBody(jsonMedia))
                .build()
            client.newCall(metaReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Catalog meta failed (HTTP ${resp.code})")
                }
            }
        }
    }

    private fun appendJsonEscaped(sb: StringBuilder, raw: String) {
        for (ch in raw) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n', '\r', '\t' -> sb.append(' ')
                else -> if (ch.code >= 0x20) sb.append(ch)
            }
        }
    }

    private fun getValidIdToken(session: CloudSession): Result<String> {
        val now = System.currentTimeMillis()
        val cached = cachedIdToken
        if (!cached.isNullOrBlank() && now < cachedIdTokenExpiresAtMs) {
            return Result.success(cached)
        }
        return runCatching {
            val encToken = URLEncoder.encode(session.refreshToken, "UTF-8")
            val req = Request.Builder()
                .url("https://securetoken.googleapis.com/v1/token?key=$API_KEY")
                .post("grant_type=refresh_token&refresh_token=$encToken".toRequestBody(formMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Session expired—please sign in again.")
                val root = json.parseToJsonElement(body).jsonObject
                val idToken = root["id_token"]?.jsonPrimitive?.contentOrNull ?: error("Missing id_token")
                val newRefresh = root["refresh_token"]?.jsonPrimitive?.contentOrNull
                val expiresInSec = root["expires_in"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 3600L
                cachedIdToken = idToken
                cachedIdTokenExpiresAtMs = now + (expiresInSec - 300L).coerceAtLeast(60L) * 1000L
                if (!newRefresh.isNullOrBlank() && newRefresh != session.refreshToken) {
                    sessionFile.writeText(json.encodeToString(session.copy(refreshToken = newRefresh)))
                }
                idToken
            }
        }
    }

    private fun buildFirestoreDocument(profile: CloudProfile): JsonObject {
        return buildJsonObject {
            put("fields", buildJsonObject {
                put("email", fsString(profile.email.take(256)))
                put("updatedAtMs", fsInt(profile.updatedAtMs.coerceAtLeast(0L)))
                put("sources", buildJsonObject {
                    put("arrayValue", buildJsonObject {
                        put("values", buildJsonArray {
                            profile.sources.take(25).forEach { src ->
                                add(buildJsonObject {
                                    put("mapValue", buildJsonObject {
                                        put("fields", buildJsonObject {
                                            put("id", fsString(src.id))
                                            put("name", fsString(src.name))
                                            put("type", fsString(src.type.name))
                                            put("serverUrl", fsString(src.serverUrl))
                                            put("username", fsString(src.username))
                                            put("password", fsString(src.password))
                                            put("m3uUrl", fsString(src.m3uUrl))
                                            put("lastSyncedMs", fsInt(src.lastSyncedMs))
                                            put("channelCount", fsInt(src.channelCount.toLong()))
                                        })
                                    })
                                })
                            }
                        })
                    })
                })
                put("favoriteLeagues", fsStringArray(profile.favoriteLeagues.sorted().take(200)))
                put("favoriteTeams", fsStringArray(profile.favoriteTeams.sorted().take(500)))
                put("favoriteChannels", fsStringArray(profile.favoriteChannels.take(500)))
                put("hiddenGroups", fsStringArray(profile.hiddenGroups.sorted().take(500)))
                put("favoriteChannelNames", buildJsonObject {
                    put("mapValue", buildJsonObject {
                        put("fields", buildJsonObject {
                            profile.favoriteChannelNames.entries.take(500).forEach { (k, v) ->
                                if (k.isNotBlank()) put(k, fsString(v.take(160)))
                            }
                        })
                    })
                })
            })
        }
    }

    private fun fsString(v: String): JsonObject = buildJsonObject { put("stringValue", v) }
    private fun fsInt(v: Long): JsonObject = buildJsonObject { put("integerValue", v.toString()) }
    private fun fsStringArray(list: List<String>): JsonObject = buildJsonObject {
        put("arrayValue", buildJsonObject {
            put("values", buildJsonArray {
                list.forEach { add(fsString(it)) }
            })
        })
    }

    private fun parseProfileFields(fields: JsonObject, fallbackEmail: String): CloudProfile {
        val email = fields.str("email").ifBlank { fallbackEmail }
        val updatedAtMs = fields.longVal("updatedAtMs")
        val favLeagues = fields.strList("favoriteLeagues").toSet()
        val favTeams = fields.strList("favoriteTeams").toSet()
        val favChannels = fields.strList("favoriteChannels").toSet()
        val hiddenGroups = fields.strList("hiddenGroups").toSet()

        val favChannelNames = mutableMapOf<String, String>()
        val nameFields = fields["favoriteChannelNames"]?.jsonObject?.get("mapValue")?.jsonObject?.get("fields")?.jsonObject
        if (nameFields != null) {
            for ((k, v) in nameFields) {
                val s = v.jsonObject["stringValue"]?.jsonPrimitive?.contentOrNull
                if (!s.isNullOrBlank()) favChannelNames[k] = s
            }
        }

        val sources = mutableListOf<PlaylistSource>()
        val srcValues = fields["sources"]?.jsonObject?.get("arrayValue")?.jsonObject?.get("values")?.jsonArray
        if (srcValues != null) {
            for (elem in srcValues) {
                val mf = elem.jsonObject["mapValue"]?.jsonObject?.get("fields")?.jsonObject ?: continue
                val id = mf.str("id")
                val typeStr = mf.str("type")
                val type = runCatching { SourceType.valueOf(typeStr) }.getOrDefault(SourceType.XTREAM)
                if (id.isBlank()) continue
                sources.add(
                    PlaylistSource(
                        id = id,
                        name = mf.str("name"),
                        type = type,
                        serverUrl = mf.str("serverUrl"),
                        username = mf.str("username"),
                        password = mf.str("password"),
                        m3uUrl = mf.str("m3uUrl"),
                        lastSyncedMs = mf.longVal("lastSyncedMs"),
                        channelCount = mf.longVal("channelCount").toInt()
                    )
                )
            }
        }

        return CloudProfile(
            email = email,
            updatedAtMs = updatedAtMs,
            sources = sources,
            favoriteLeagues = favLeagues,
            favoriteTeams = favTeams,
            favoriteChannels = favChannels,
            favoriteChannelNames = favChannelNames,
            hiddenGroups = hiddenGroups
        )
    }

    private fun JsonObject.str(key: String): String {
        return this[key]?.jsonObject?.get("stringValue")?.jsonPrimitive?.contentOrNull.orEmpty()
    }

    private fun JsonObject.longVal(key: String): Long {
        val obj = this[key]?.jsonObject ?: return 0L
        val intStr = obj["integerValue"]?.jsonPrimitive?.contentOrNull
        if (intStr != null) return intStr.toLongOrNull() ?: 0L
        val dbl = obj["doubleValue"]?.jsonPrimitive?.contentOrNull
        if (dbl != null) return dbl.toDoubleOrNull()?.toLong() ?: 0L
        return 0L
    }

    private fun JsonObject.strList(key: String): List<String> {
        val arr = this[key]?.jsonObject?.get("arrayValue")?.jsonObject?.get("values")?.jsonArray ?: return emptyList()
        return arr.mapNotNull { it.jsonObject["stringValue"]?.jsonPrimitive?.contentOrNull }
            .filter { it.isNotBlank() }
    }

    private fun parseFirebaseAuthError(body: String): String {
        val code = runCatching {
            json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
        }.getOrNull().orEmpty()
        return when {
            code.contains("INVALID_LOGIN_CREDENTIALS") || code.contains("INVALID_PASSWORD") || code.contains("EMAIL_NOT_FOUND") ->
                "Incorrect email or password."
            code.contains("EMAIL_EXISTS") ->
                "An account with this email already exists."
            code.contains("WEAK_PASSWORD") ->
                "Password must be at least 6 characters."
            code.contains("INVALID_EMAIL") ->
                "Please enter a valid email address."
            code.isNotBlank() -> code
            else -> "Authentication failed."
        }
    }
}
