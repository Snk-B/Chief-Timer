package com.snkb.chieftimer.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.pm.PackageInfoCompat
import com.snkb.chieftimer.core.ReleaseInfo
import com.snkb.chieftimer.core.UpdateCheck
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * In-app update from GitHub releases: looks up the latest release, downloads and verifies its APK
 * (URL prefix, canonical path, size cap, optional SHA-256, packageName, versionCode and signing
 * certificate), then hands it to Android's installer.
 */
object AppUpdater {
    private const val API_URL = "https://api.github.com/repos/Snk-B/Chief-Timer/releases/latest"
    private const val ALLOWED_DOWNLOAD_PREFIX = "https://github.com/Snk-B/Chief-Timer/releases/download/"
    private const val MAX_JSON_BYTES = 1_024 * 1_024
    private const val MAX_APK_BYTES = 150L * 1024L * 1024L
    private const val USER_AGENT = "ChiefTimer-update-check"

    /** The latest release, or null when the repository has no release with an APK yet. Throws [IOException] on network problems. */
    suspend fun fetchLatest(): ReleaseInfo? = withContext(Dispatchers.IO) {
        val c = URL(API_URL).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", USER_AGENT)
            when (val code = c.responseCode) {
                200 -> {
                    val bytes = c.inputStream.use { it.readBounded(MAX_JSON_BYTES) }
                        ?: throw IOException("GitHub release metadata is too large")
                    UpdateCheck.parseLatest(bytes.toString(Charsets.UTF_8))
                }
                404 -> null
                else -> throw IOException("GitHub answered $code")
            }
        } finally {
            c.disconnect()
        }
    }

    /** Downloads the APK to the app's cache and returns it; [onProgress] gets 0..1 (or -1 when the size is unknown). */
    suspend fun download(context: Context, info: ReleaseInfo, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        if (!info.apkUrl.startsWith(ALLOWED_DOWNLOAD_PREFIX, ignoreCase = true)) {
            throw IOException("Refused update URL outside official releases")
        }
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val safeName = info.apkName.replace(Regex("""[^A-Za-z0-9._-]"""), "_").ifBlank { "update.apk" }
        val out = File(dir, safeName)
        if (!out.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
            throw IOException("Invalid APK filename")
        }
        val c = URL(info.apkUrl).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", USER_AGENT)
            if (c.responseCode != 200) throw IOException("Download answered ${c.responseCode}")
            if (c.contentLengthLong > MAX_APK_BYTES) throw IOException("APK exceeds maximum allowed size")
            val total = if (c.contentLengthLong > 0) c.contentLengthLong else info.apkSize
            var done = 0L
            val digest = if (info.apkSha256 != null) MessageDigest.getInstance("SHA-256") else null
            c.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        done += n
                        if (done > MAX_APK_BYTES) {
                            throw IOException("APK exceeds maximum allowed size")
                        }
                        output.write(buffer, 0, n)
                        digest?.update(buffer, 0, n)
                        onProgress(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else -1f)
                    }
                }
            }
            if (info.apkSize > 0 && out.length() != info.apkSize) {
                out.delete()
                throw IOException("The download is incomplete. Try again.")
            }
            val expectedSha = info.apkSha256
            if (expectedSha != null && digest != null) {
                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                    out.delete()
                    throw IOException("Downloaded APK failed SHA-256 verification.")
                }
            }
            out
        } catch (t: Throwable) {
            out.delete()
            throw t
        } finally {
            c.disconnect()
        }
    }

    /** A few lines on why the connection fails: permission, active network, DNS answer and whether HTTPS works. */
    suspend fun diagnose(context: Context): String = withContext(Dispatchers.IO) {
        val lines = mutableListOf<String>()
        val granted = context.checkSelfPermission(android.Manifest.permission.INTERNET) == android.content.pm.PackageManager.PERMISSION_GRANTED
        lines += "Internet permission: ${if (granted) "granted" else "MISSING"}"
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val net = cm.activeNetwork
            val caps = net?.let { cm.getNetworkCapabilities(it) }
            lines += "Active network: " + when {
                caps == null -> "none"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
                else -> "other"
            } + if (caps != null) ", validated=${caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)}" else ""
            lines += "Data saver: " + when (cm.restrictBackgroundStatus) {
                android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> "on, this app is restricted"
                android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED -> "on, this app is allowed"
                else -> "off"
            }
        }
        for (host in listOf("api.github.com", "github.com", "example.com")) {
            lines += runCatching { "DNS $host: " + java.net.InetAddress.getAllByName(host).joinToString { it.hostAddress ?: "?" } }
                .getOrElse { "DNS $host: failed (${it.message})" }
        }
        lines.joinToString("\n")
    }

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Opens the "Install unknown apps" screen for this app. */
    fun openInstallSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    @Suppress("DEPRECATION")
    private fun verifyApkMatchesInstalled(context: Context, apk: File) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: throw SecurityException("Downloaded file is not a valid APK")
        if (archive.packageName != context.packageName) {
            throw SecurityException("APK package mismatch: ${archive.packageName}")
        }
        val installed = pm.getPackageInfo(context.packageName, flags)
        if (PackageInfoCompat.getLongVersionCode(archive) <= PackageInfoCompat.getLongVersionCode(installed)) {
            throw SecurityException("APK version is not newer than the installed app")
        }
        fun certSet(info: android.content.pm.PackageInfo): Set<String> {
            val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
            } else {
                info.signatures
            }.orEmpty()
            val md = MessageDigest.getInstance("SHA-256")
            return sigs.map { s -> md.digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
        }
        val installedCerts = certSet(installed)
        val archiveCerts = certSet(archive)
        if (installedCerts.isEmpty() || archiveCerts.none { it in installedCerts }) {
            throw SecurityException("APK signing certificate does not match the installed app")
        }
    }

    /** Hands [apk] to the system installer after verifying package, version, and signing certificate. */
    suspend fun install(context: Context, apk: File) = withContext(Dispatchers.IO) {
        verifyApkMatchesInstalled(context, apk)
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("update.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val callback = PendingIntent.getBroadcast(
                context, id,
                Intent(context, UpdateInstallReceiver::class.java).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(callback.intentSender)
        }
    }
}
