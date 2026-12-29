package com.popcorn.live.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.content.edit
import com.popcorn.live.BuildConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private const val LATEST = "https://github.com/fbaudry/popcorn/releases/latest/download/update.json"
private const val MAX_MANIFEST = 64 * 1024L
private val apkLink = Regex("""https://github\.com/fbaudry/popcorn/releases/download/[\w.-]+/[\w.-]+\.apk""")

@Serializable
internal data class AppRelease(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val sha256: String,
    val notes: String,
) {
    init {
        require(versionCode > 0 && versionName.isNotBlank() && notes.isNotBlank())
        require(apkLink.matches(apkUrl) && "/../" !in apkUrl && "/./" !in apkUrl)
        require(sizeBytes in 1..256L * 1024 * 1024)
        require(sha256.matches(Regex("[0-9a-fA-F]{64}")))
    }
}

internal class AppUpdates(
    private val context: Context,
    client: OkHttpClient,
    private val io: CoroutineDispatcher,
) {
    private val http = client.newBuilder().followSslRedirects(false).build()
    private val json = Json { ignoreUnknownKeys = true }
    private val checks = Mutex()
    private val downloads = Mutex()

    suspend fun check(manual: Boolean): AppRelease? = withContext(io) {
        checks.withLock {
            val prefs = context.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val elapsed = now - prefs.getLong("checked", 0)
            val cached = !manual && elapsed in 0 until TimeUnit.DAYS.toMillis(1)
            val manifest = if (cached) {
                prefs.getString("release", null) ?: return@withLock null
            } else {
                // A failed automatic check must not retry on every cold start.
                prefs.edit {
                    putLong("checked", now)
                    remove("release")
                }
                val call = http.newCall(Request.Builder().url(LATEST).build())
                call.timeout().timeout(12, TimeUnit.SECONDS)
                call.execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Release unavailable")
                    val source = response.body.source()
                    require(!source.request(MAX_MANIFEST + 1))
                    source.readUtf8()
                }
            }
            val release = json.decodeFromString<AppRelease>(manifest)
            if (!cached) prefs.edit { putString("release", manifest) }
            release.takeIf { it.versionCode > BuildConfig.VERSION_CODE }
        }
    }

    suspend fun download(release: AppRelease, progress: (Long) -> Unit): File = withContext(io) {
        downloads.withLock {
            require(release.versionCode > BuildConfig.VERSION_CODE)
            val directory = File(context.cacheDir, "updates")
            directory.mkdirs()
            val apk = File(directory, "popcorn.apk")
            val digest = MessageDigest.getInstance("SHA-256")
            try {
                val call = http.newCall(Request.Builder().url(release.apkUrl).build())
                call.timeout().timeout(5, TimeUnit.MINUTES)
                call.execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Download failed")
                    val input = response.body.byteStream()
                    val buffer = ByteArray(64 * 1024)
                    var size = 0L
                    apk.outputStream().use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            size += count
                            require(size <= release.sizeBytes)
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            progress(size)
                        }
                    }
                    require(size == release.sizeBytes)
                }
                val sha = digest.digest().joinToString("") { "%02x".format(it) }
                require(sha.equals(release.sha256, ignoreCase = true))
                verifyPackage(apk, release)
                apk
            } catch (error: Exception) {
                apk.delete()
                throw error
            }
        }
    }

    suspend fun install(apk: File, confirm: (Intent) -> Unit): Boolean = withContext(io) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        }
        val id = installer.createSession(params)
        val action = "${context.packageName}.install.$id"
        val results = Channel<Intent>(Channel.UNLIMITED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) == id) results.trySend(intent)
            }
        }
        var registered = false
        var callback: PendingIntent? = null
        var completed = false
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { output ->
                    apk.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                currentCoroutineContext().ensureActive()
                ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
                registered = true
                // The installer fills in the status and the system confirmation intent.
                val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val status = PendingIntent.getBroadcast(context, id, Intent(action).setPackage(context.packageName), flags)
                callback = status
                session.commit(status.intentSender)
            }
            for (result in results) {
                when (result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        val intent = checkNotNull(IntentCompat.getParcelableExtra(result, Intent.EXTRA_INTENT, Intent::class.java))
                        withContext(Dispatchers.Main.immediate) { confirm(intent) }
                    }
                    PackageInstaller.STATUS_SUCCESS -> {
                        completed = true
                        return@withContext true
                    }
                    PackageInstaller.STATUS_FAILURE_ABORTED -> return@withContext false
                    else -> throw IOException("Installation failed")
                }
            }
            error("Missing installation result")
        } finally {
            callback?.cancel()
            if (registered) context.unregisterReceiver(receiver)
            results.close()
            if (!completed) runCatching { installer.abandonSession(id) }
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyPackage(apk: File, release: AppRelease) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val candidate = requireNotNull(pm.getPackageArchiveInfo(apk.path, flags))
        val installed = pm.getPackageInfo(context.packageName, flags)
        require(candidate.packageName == "com.popcorn.live" && candidate.packageName == installed.packageName)
        require(PackageInfoCompat.getLongVersionCode(candidate) == release.versionCode.toLong())
        require(release.versionCode > PackageInfoCompat.getLongVersionCode(installed))
        require(candidate.versionName == release.versionName)
        requireMatchingUpdateSigners(pm, apk, candidate, installed)
    }
}
