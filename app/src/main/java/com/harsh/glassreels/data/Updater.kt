package com.harsh.glassreels.data

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val tag: String, val build: Long, val notes: String, val apkUrl: String, val size: Long)

/**
 * In-app updater for GitHub Releases. The only network use in the app: it asks the public GitHub API for the
 * latest release of this repository and, when you tap "Update now", downloads that release's APK.
 * Nothing about you or your videos is ever sent.
 */
object Updater {
    const val OWNER = "harsh96483517-code"
    const val REPO = "Glass-reel"

    fun installedBuild(ctx: Context): Long = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode
    fun installedName(ctx: Context): String = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""

    /** null = up to date (or no release published yet). Throws on network problems. */
    suspend fun check(ctx: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        val conn = URL("https://api.github.com/repos/$OWNER/$REPO/releases/latest").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "GlassReels-Updater")
            if (conn.responseCode == 404) return@withContext null
            if (conn.responseCode !in 200..299) throw IOException("GitHub answered ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.getString("tag_name")
            // Tags look like v0.4.17: the last number is the build number (= the app's versionCode).
            val build = tag.trimStart('v', 'V').split('.', '-', '_').lastOrNull { it.isNotEmpty() && it.all(Char::isDigit) }?.toLongOrNull()
                ?: return@withContext null
            val assets = json.optJSONArray("assets") ?: return@withContext null
            var url: String? = null
            var size = 0L
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk", ignoreCase = true)) {
                    url = a.getString("browser_download_url"); size = a.optLong("size"); break
                }
            }
            if (url == null || build <= installedBuild(ctx)) return@withContext null
            UpdateInfo(tag, build, json.optString("body").trim(), url, size)
        } finally { conn.disconnect() }
    }

    private fun apkFile(ctx: Context, info: UpdateInfo) =
        File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "GlassReels-${info.tag}.apk")

    fun enqueue(ctx: Context, info: UpdateInfo): Long {
        apkFile(ctx, info).delete()
        val req = DownloadManager.Request(Uri.parse(info.apkUrl))
            .setTitle("Glass Reels ${info.tag}")
            .setDescription("Downloading update")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(ctx, Environment.DIRECTORY_DOWNLOADS, apkFile(ctx, info).name)
        return (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
    }

    /** Returns (status, bytesSoFar, totalBytes). */
    fun progress(ctx: Context, id: Long): Triple<Int, Long, Long> {
        val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.query(DownloadManager.Query().setFilterById(id))?.use {
            if (it.moveToFirst()) return Triple(
                it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
            )
        }
        return Triple(DownloadManager.STATUS_FAILED, 0L, 0L)
    }

    /** Opens the system installer. Returns a message when the user must allow installs from this app first. */
    fun install(ctx: Context, info: UpdateInfo): String? {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return "Allow \"Install unknown apps\" for Glass Reels, then tap Update now again."
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apkFile(ctx, info))
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return null
    }
}
