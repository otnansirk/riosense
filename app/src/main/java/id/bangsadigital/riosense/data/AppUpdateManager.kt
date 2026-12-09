package id.bangsadigital.riosense.data

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Xml
import androidx.core.content.FileProvider
import androidx.core.text.HtmlCompat
import id.bangsadigital.riosense.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL

data class AvailableRelease(
    val tag: String,
    val title: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val releasePageUrl: String
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersion: String, val checkedAtMs: Long) : UpdateState
    data class UpdateAvailable(val release: AvailableRelease) : UpdateState
    data class Downloading(
        val release: AvailableRelease,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateState
    data class ReadyToInstall(val release: AvailableRelease, val apkFile: File) : UpdateState
    data class Error(val messageId: String, val messageEn: String) : UpdateState
}

/**
 * In-app GitHub Releases OTA updater backed by the public Atom feed (`releases.atom`).
 * Requires zero authentication tokens or GitHub API rate-limit quota, streams APK downloads
 * directly to app cache, and installs seamlessly via [FileProvider].
 */
object AppUpdateManager {

    private const val OWNER = "otnansirk"
    private const val REPO = "riosense"
    private const val FEED_URL = "https://github.com/$OWNER/$REPO/releases.atom"
    private const val APK_ASSET_NAME = "RioSense-release.apk"
    private const val AUTO_CHECK_INTERVAL_MS = 6 * 60 * 60_000L
    private const val PREFS = "riosense_persistent_state"
    private const val KEY_LAST_CHECK_MS = "app_update_last_check_ms"

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    fun hasUpdate(state: UpdateState = _state.value): Boolean =
        state is UpdateState.UpdateAvailable || state is UpdateState.ReadyToInstall

    fun cleanupOldApks(context: Context) {
        val dir = File(context.applicationContext.cacheDir, "updates")
        if (!dir.exists()) return
        val activeFile = (_state.value as? UpdateState.ReadyToInstall)?.apkFile?.absolutePath
        dir.listFiles().orEmpty().forEach { file ->
            if (file.absolutePath != activeFile) {
                runCatching { file.delete() }
            }
        }
    }

    fun checkForUpdates(context: Context, force: Boolean = false) {
        val cur = _state.value
        if (cur is UpdateState.Checking || cur is UpdateState.Downloading) return

        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!force) {
            if (!isNetworkAvailable(appCtx)) return
            val lastCheck = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
            if (lastCheck > 0L && System.currentTimeMillis() - lastCheck < AUTO_CHECK_INTERVAL_MS) return
        }

        val previousState = cur
        checkJob?.cancel()
        checkJob = scope.launch {
            if (force) {
                _state.value = UpdateState.Checking
            }
            try {
                val xmlText = fetchAtomFeed()
                val entries = parseAtomEntries(xmlText)
                val best = entries
                    .filterNot { it.tag.contains("debug", ignoreCase = true) }
                    .maxWithOrNull { a, b -> compareSemVer(a.tag, b.tag) }

                val nowMs = System.currentTimeMillis()
                prefs.edit().putLong(KEY_LAST_CHECK_MS, nowMs).apply()

                if (best != null && compareSemVer(best.tag, BuildConfig.VERSION_NAME) > 0) {
                    val cachedApk = File(File(appCtx.cacheDir, "updates"), "RioSense-${best.tag}.apk")
                    if (cachedApk.exists() && cachedApk.length() > 10_000_000L) {
                        _state.value = UpdateState.ReadyToInstall(best, cachedApk)
                    } else {
                        _state.value = UpdateState.UpdateAvailable(best)
                    }
                } else {
                    cleanupOldApks(appCtx)
                    _state.value = UpdateState.UpToDate(BuildConfig.VERSION_NAME, nowMs)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (force) {
                    _state.value = UpdateState.Error(
                        messageId = "Gagal memeriksa pembaruan. Pastikan Head Unit terhubung ke internet.",
                        messageEn = "Failed to check updates. Check Head Unit internet connection."
                    )
                } else if (_state.value is UpdateState.Checking) {
                    _state.value = previousState
                }
            }
        }
    }

    fun downloadAndInstall(context: Context, release: AvailableRelease) {
        val appCtx = context.applicationContext
        downloadJob?.cancel()
        downloadJob = scope.launch {
            val dir = File(appCtx.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(dir, "RioSense-${release.tag}.apk")
            val partFile = File(dir, "RioSense-${release.tag}.apk.part")
            var conn: HttpURLConnection? = null
            try {
                _state.value = UpdateState.Downloading(release, downloadedBytes = 0L, totalBytes = -1L)
                conn = openUrlFollowingRedirects(
                    url = release.downloadUrl,
                    connectTimeoutMs = 15_000,
                    readTimeoutMs = 30_000
                )
                val status = conn.responseCode
                if (status !in 200..299) {
                    throw IllegalStateException("HTTP $status")
                }

                val totalBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    conn.contentLengthLong
                } else {
                    conn.contentLength.toLong()
                }
                if (partFile.exists()) partFile.delete()

                var downloaded = 0L
                var lastEmitElapsedMs = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            if (!isActive) throw CancellationException("Download cancelled")
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            downloaded += n
                            val nowElapsed = SystemClock.elapsedRealtime()
                            if (nowElapsed - lastEmitElapsedMs >= 250L) {
                                lastEmitElapsedMs = nowElapsed
                                _state.value = UpdateState.Downloading(release, downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }

                if (downloaded < 5_000_000L || (totalBytes > 0L && downloaded != totalBytes)) {
                    throw IllegalStateException("Incomplete APK download ($downloaded / $totalBytes)")
                }

                dir.listFiles().orEmpty().forEach { f ->
                    if (f.absolutePath != partFile.absolutePath) runCatching { f.delete() }
                }
                if (!partFile.renameTo(apkFile)) {
                    partFile.copyTo(apkFile, overwrite = true)
                    partFile.delete()
                }

                _state.value = UpdateState.ReadyToInstall(release, apkFile)
                withContext(Dispatchers.Main) {
                    triggerInstall(appCtx, apkFile)
                }
            } catch (e: CancellationException) {
                runCatching { partFile.delete() }
                _state.value = UpdateState.UpdateAvailable(release)
                throw e
            } catch (_: Throwable) {
                runCatching { partFile.delete() }
                _state.value = UpdateState.Error(
                    messageId = "Gagal mengunduh pembaruan. Coba lagi saat sinyal stabil.",
                    messageEn = "Update download failed. Please retry on a stable connection."
                )
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    fun triggerInstall(context: Context, apkFile: File) {
        if (!apkFile.exists()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(permIntent) }
            return
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(installIntent) }
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun fetchAtomFeed(): String {
        val conn = openUrlFollowingRedirects(FEED_URL, connectTimeoutMs = 10_000, readTimeoutMs = 15_000)
        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("Feed HTTP ${conn.responseCode}")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun openUrlFollowingRedirects(
        url: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): HttpURLConnection {
        var current = url
        repeat(6) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("User-Agent", "RioSense-Updater/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect without Location header")
                }
                current = URL(URL(current), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun parseAtomEntries(xmlText: String): List<AvailableRelease> {
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(StringReader(xmlText))
        }
        val releases = mutableListOf<AvailableRelease>()
        var inEntry = false
        var entryId = ""
        var title = ""
        var linkHref = ""
        var rawContent = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "entry" -> {
                            inEntry = true
                            entryId = ""
                            title = ""
                            linkHref = ""
                            rawContent = ""
                        }
                        "id" -> if (inEntry) entryId = parser.nextText().trim()
                        "title" -> if (inEntry) title = parser.nextText().trim()
                        "link" -> if (inEntry) {
                            val href = parser.getAttributeValue(null, "href").orEmpty().trim()
                            if (href.isNotBlank()) linkHref = href
                        }
                        "content" -> if (inEntry) rawContent = parser.nextText().trim()
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "entry" && inEntry) {
                        inEntry = false
                        val tagFromLink = linkHref.substringAfter("/releases/tag/", "").substringBefore('?')
                        val tagFromId = entryId.substringAfterLast('/')
                        val tag = tagFromLink.ifBlank { tagFromId }.trim()
                        if (tag.isNotBlank()) {
                            val pageUrl = linkHref.ifBlank { "https://github.com/$OWNER/$REPO/releases/tag/$tag" }
                            val notes = HtmlCompat.fromHtml(rawContent, HtmlCompat.FROM_HTML_MODE_COMPACT)
                                .toString()
                                .replace(Regex("\\n{3,}"), "\n\n")
                                .trim()
                                .take(420)
                            releases.add(
                                AvailableRelease(
                                    tag = tag,
                                    title = title.ifBlank { tag },
                                    releaseNotes = notes,
                                    downloadUrl = "https://github.com/$OWNER/$REPO/releases/download/$tag/$APK_ASSET_NAME",
                                    releasePageUrl = pageUrl
                                )
                            )
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return releases
    }

    private data class ParsedSemVer(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val isStable: Boolean,
        val preTier: Int,
        val preNum: Int
    )

    private fun parseSemVer(version: String): ParsedSemVer {
        val clean = version.trim().removePrefix("v").removePrefix("V")
        val corePart = clean.substringBefore('-')
        val prePart = if ('-' in clean) clean.substringAfter('-').lowercase() else ""
        val nums = corePart.split('.').map { it.toIntOrNull() ?: 0 }
        val major = nums.getOrElse(0) { 0 }
        val minor = nums.getOrElse(1) { 0 }
        val patch = nums.getOrElse(2) { 0 }

        if (prePart.isBlank()) {
            return ParsedSemVer(major, minor, patch, isStable = true, preTier = Int.MAX_VALUE, preNum = 0)
        }
        val tier = when {
            prePart.contains("rc") -> 3
            prePart.contains("beta") -> 2
            prePart.contains("alpha") -> 1
            else -> 0
        }
        val preNum = Regex("(\\d+)").findAll(prePart).lastOrNull()?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return ParsedSemVer(major, minor, patch, isStable = false, preTier = tier, preNum = preNum)
    }

    fun compareSemVer(a: String, b: String): Int {
        val va = parseSemVer(a)
        val vb = parseSemVer(b)
        if (va.major != vb.major) return va.major.compareTo(vb.major)
        if (va.minor != vb.minor) return va.minor.compareTo(vb.minor)
        if (va.patch != vb.patch) return va.patch.compareTo(vb.patch)
        if (va.isStable != vb.isStable) return if (va.isStable) 1 else -1
        if (va.preTier != vb.preTier) return va.preTier.compareTo(vb.preTier)
        return va.preNum.compareTo(vb.preNum)
    }
}
