package com.whytshadow.rootine.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.app.NotificationCompat
import com.whytshadow.rootine.R
import com.whytshadow.rootine.data.Repo
import com.whytshadow.rootine.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

@Serializable
private data class GhAsset(val name: String, val browser_download_url: String)

@Serializable
private data class GhRelease(val tag_name: String, val body: String? = null, val html_url: String = "", val assets: List<GhAsset> = emptyList())

data class Release(val version: String, val notes: String, val apkUrl: String, val pageUrl: String)

/** Parses "v1.2.3" / "1.2.3" into comparable parts; non-numeric parts count as 0. */
fun versionParts(v: String): List<Int> = v.removePrefix("v").split('.', '-').take(3).map { it.toIntOrNull() ?: 0 }
    .let { it + List(3 - it.size) { 0 } }

fun isNewer(candidate: String, installed: String): Boolean {
    val a = versionParts(candidate); val b = versionParts(installed)
    for (i in 0 until 3) if (a[i] != b[i]) return a[i] > b[i]
    return false
}

/** GitHub release notes are markdown; keep them readable as plain text. */
fun plainNotes(md: String): String = md.lines()
    .map { it.trim().removePrefix("### ").removePrefix("## ").replace("**", "").replace(Regex("^[*-] "), "• ") }
    .filter { it.isNotBlank() && !it.startsWith("Full changelog", ignoreCase = true) }
    .joinToString("\n")

/** Checks GitHub Releases for a newer signed APK, notifies about it, and installs it via PackageInstaller. */
object Updater {
    private const val REPO = "MD-1909/Rootine"
    private const val CHANNEL = "updates"
    private const val NOTIF_ID = 7001
    private const val DAY_MS = 24 * 60 * 60_000L
    private val json = Json { ignoreUnknownKeys = true }

    sealed interface Status {
        data object Idle : Status
        data object Checking : Status
        data class UpToDate(val version: String) : Status
        data class Available(val release: Release) : Status
        data class Downloading(val release: Release, val percent: Int) : Status
        data class Installing(val release: Release) : Status
        data class Failed(val message: String) : Status
    }

    val status = MutableStateFlow<Status>(Status.Idle)

    fun installedVersion(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.0.0"

    private fun prefs(context: Context) = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT))
    }

    suspend fun fetchLatest(): Release? = withContext(Dispatchers.IO) {
        val conn = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 15_000; conn.readTimeout = 15_000
        try {
            if (conn.responseCode != 200) return@withContext null
            val r = json.decodeFromString(GhRelease.serializer(), conn.inputStream.bufferedReader().readText())
            val apk = r.assets.firstOrNull { it.name.endsWith(".apk") } ?: return@withContext null
            Release(r.tag_name.removePrefix("v"), plainNotes(r.body.orEmpty()), apk.browser_download_url, r.html_url)
        } finally { conn.disconnect() }
    }

    /** Manual check from Settings (or the update notification): always hits the network, result goes to [status]. */
    suspend fun checkNow(context: Context) {
        status.value = Status.Checking
        status.value = runCatching { fetchLatest() }.fold(
            onSuccess = { r ->
                prefs(context).edit().putLong("lastCheck", System.currentTimeMillis()).apply()
                if (r != null && isNewer(r.version, installedVersion(context))) Status.Available(r)
                else Status.UpToDate(installedVersion(context))
            },
            onFailure = { Status.Failed("Couldn't reach GitHub. Check your connection and try again.") },
        )
    }

    /** Background check, at most once a day; notifies once per new version. */
    suspend fun dailyCheck(context: Context) {
        if (!Repo.state.value.autoCheckUpdates) return
        val p = prefs(context)
        val now = System.currentTimeMillis()
        if (now - p.getLong("lastCheck", 0) < DAY_MS) return
        p.edit().putLong("lastCheck", now).apply()
        val r = runCatching { fetchLatest() }.getOrNull() ?: return
        if (!isNewer(r.version, installedVersion(context)) || p.getString("notified", null) == r.version) return
        p.edit().putString("notified", r.version).apply()
        notify(context, r)
    }

    private fun notify(context: Context, r: Release) {
        val open = PendingIntent.getActivity(
            context, NOTIF_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_UPDATE, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_root)
            .setColor(0xFF3794FF.toInt())
            .setContentTitle("Rootine v${r.version} is available")
            .setContentText("Tap to see what's new and install")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.areNotificationsEnabled()) nm.notify(NOTIF_ID, n)
    }

    /** Removes a leftover "update available" notification once that version (or newer) is installed. */
    fun clearStaleNotification(context: Context) {
        val notified = prefs(context).getString("notified", null) ?: return
        if (!isNewer(notified, installedVersion(context))) {
            context.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
        }
    }

    /** Android requires "Install unknown apps" to be allowed for Rootine before it can install its own update. */
    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(context: Context) =
        Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:${context.packageName}"))

    fun downloadAndInstall(context: Context, r: Release) {
        val app = context.applicationContext
        Repo.scope.launch {
            try {
                val apk = withContext(Dispatchers.IO) { download(app, r) }
                status.value = Status.Installing(r)
                withContext(Dispatchers.IO) { install(app, apk) }
            } catch (e: Exception) {
                status.value = Status.Failed("Download failed. Try again in a moment.")
            }
        }
    }

    private fun download(context: Context, r: Release): File {
        status.value = Status.Downloading(r, 0)
        val out = File(context.cacheDir, "update.apk")
        // GitHub asset links redirect to a different host, which HttpURLConnection won't follow on its own.
        var conn = URL(r.apkUrl).openConnection() as HttpURLConnection
        var hops = 0
        while (conn.responseCode in 300..399 && hops++ < 5) {
            val next = conn.getHeaderField("Location"); conn.disconnect()
            conn = URL(next).openConnection() as HttpURLConnection
        }
        conn.connectTimeout = 20_000; conn.readTimeout = 30_000
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        output.write(buf, 0, n); read += n
                        if (total > 0) status.value = Status.Downloading(r, (read * 100 / total).toInt())
                    }
                }
            }
        } finally { conn.disconnect() }
        return out
    }

    private fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            // Once Rootine is its own installer, Android 12+ can apply later updates without a prompt.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("rootine.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; session.fsync(out) }
            val callback = PendingIntent.getBroadcast(
                context, id, Intent(context, InstallResultReceiver::class.java).setPackage(context.packageName),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session.commit(callback.intentSender)
        }
    }
}

/** Receives PackageInstaller results: shows Android's confirmation screen when needed, reports failures. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Updater.status.value = Updater.Status.Idle
                Updater.clearStaleNotification(context)
            }
            else -> Updater.status.value = Updater.Status.Failed(
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install was cancelled or failed."
            )
        }
    }
}
