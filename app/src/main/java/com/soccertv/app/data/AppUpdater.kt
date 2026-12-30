package com.soccertv.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionTag: String,
    val downloadUrl: String,
    val releaseNotes: String
)

class AppUpdater(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun checkForUpdate(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://api.github.com/repos/karimaelo/jogatv/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "JogaTV-Updater/1.0")
                .build()

            val body = client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                resp.body?.string() ?: return@withContext null
            }

            val root = json.parseToJsonElement(body).jsonObject
            val tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@withContext null
            val releaseNotes = root["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val assets = root["assets"]?.jsonArray ?: return@withContext null

            val apkUrl = assets
                .map { it.jsonObject }
                .firstOrNull {
                    it["name"]?.jsonPrimitive?.contentOrNull?.endsWith(".apk", ignoreCase = true) == true
                }
                ?.get("browser_download_url")?.jsonPrimitive?.contentOrNull
                ?: return@withContext null

            val currentVersion = getCurrentVersionName()
            if (isNewerVersion(tagName, currentVersion)) {
                AppUpdateInfo(
                    versionTag = tagName,
                    downloadUrl = apkUrl,
                    releaseNotes = releaseNotes
                )
            } else {
                null
            }
        }.getOrNull()
    }

    suspend fun downloadApk(
        downloadUrl: String,
        versionTag: String = "",
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val safeTag = versionTag.replace(Regex("[^a-zA-Z0-9._-]"), "").ifBlank { "latest" }
            val outFile = File(context.cacheDir, "jogatv-update-$safeTag.apk")
            val partFile = File(context.cacheDir, "jogatv-update-$safeTag.apk.part")

            // Clean up older cached APKs
            context.cacheDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("jogatv-update") && f.name != outFile.name) {
                    runCatching { f.delete() }
                }
            }

            val request = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "JogaTV-Updater/1.0")
                .build()

            if (outFile.exists()) outFile.delete()
            if (partFile.exists()) partFile.delete()

            var expectedTotal = -1L
            var downloaded = 0L
            var lastReportedPct = -1

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("Empty download")
                expectedTotal = body.contentLength()
                val buf = ByteArray(32 * 1024)

                body.byteStream().use { input ->
                    partFile.outputStream().use { output ->
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            downloaded += n
                            if (expectedTotal > 0) {
                                val pct = ((downloaded * 100) / expectedTotal).toInt().coerceIn(0, 100)
                                if (pct != lastReportedPct) {
                                    lastReportedPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                        output.flush()
                        runCatching { output.fd.sync() }
                    }
                }
            }

            if (downloaded < 500_000L || (expectedTotal > 0 && downloaded < expectedTotal)) {
                partFile.delete()
                error("Incomplete download ($downloaded bytes)")
            }
            if (!partFile.renameTo(outFile)) {
                partFile.copyTo(outFile, overwrite = true)
                partFile.delete()
            }
            onProgress(100)
            outFile
        }
    }

    fun installApk(apkFile: File, launcherContext: Context = context): String? {
        if (!apkFile.exists() || apkFile.length() < 500_000L) {
            return "Downloaded update file is missing or incomplete. Please try again."
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val openedSettings = runCatching {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    if (launcherContext !is android.app.Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                launcherContext.startActivity(permIntent)
            }.isSuccess
            return if (openedSettings) {
                "Enable 'Install unknown apps' for JogaTV, then click Update Now again."
            } else {
                "Please enable 'Install unknown apps' for JogaTV in device Settings."
            }
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

        val isActivity = launcherContext is android.app.Activity

        // Primary: modern ACTION_VIEW with explicit URI permission grants (most reliable on Android 12-15 / Google TV / Fire TV)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (!isActivity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching {
            val handlers = context.packageManager.queryIntentActivities(viewIntent, 0)
            for (info in handlers) {
                context.grantUriPermission(
                    info.activityInfo.packageName,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        val viewPkg = runCatching {
            launcherContext.startActivity(viewIntent)
        }.isSuccess
        if (viewPkg) return null

        // Fallback: legacy ACTION_INSTALL_PACKAGE
        val installPkg = runCatching {
            @Suppress("DEPRECATION")
            val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                data = uri
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (!isActivity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            }
            launcherContext.startActivity(intent)
        }.isSuccess

        return if (installPkg) null else "Could not open Android package installer on this device."
    }

    fun getCurrentVersionName(): String {
        return runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
    }

    private fun isNewerVersion(remoteTag: String, localVersion: String): Boolean {
        val remoteParts = parseSemver(remoteTag)
        val localParts = parseSemver(localVersion)
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun parseSemver(raw: String): List<Int> {
        return raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .split(".")
            .mapNotNull { it.toIntOrNull() }
    }
}
