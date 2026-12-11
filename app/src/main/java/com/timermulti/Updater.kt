package com.timermulti

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Update dari dalam aplikasi lewat GitHub Releases. */
object Updater {
    private const val API = "https://api.github.com/repos/adedanerni-lgtm/timer-multi/releases/latest"

    data class Info(val build: Int, val name: String, val url: String, val size: Long)

    @Suppress("DEPRECATION")
    fun currentBuild(ctx: Context): Long =
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionCode.toLong()
        } catch (e: Exception) {
            0L
        }

    /** Blocking: panggil dari thread IO. */
    fun check(): Info? {
        val c = URL(API).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 15000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "TimerMulti")
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val o = JSONObject(c.inputStream.bufferedReader().readText())
            val n = o.getString("tag_name").filter { it.isDigit() }.toIntOrNull() ?: return null
            val assets = o.getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) {
                    return Info(n, o.optString("name"), a.getString("browser_download_url"), a.optLong("size"))
                }
            }
            return null
        } finally {
            c.disconnect()
        }
    }

    /** Blocking: panggil dari thread IO. */
    fun download(ctx: Context, info: Info, onProgress: (Float) -> Unit): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, "update.apk")
        val c = URL(info.url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "TimerMulti")
        try {
            c.connect()
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val total = if (c.contentLengthLong > 0) c.contentLengthLong else info.size
            c.inputStream.use { input ->
                out.outputStream().use { os ->
                    val buf = ByteArray(32768)
                    var read = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        os.write(buf, 0, n)
                        read += n
                        if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        return out
    }

    /** @return false kalau izin "pasang aplikasi tak dikenal" belum diberikan (halaman izin dibuka). */
    fun install(ctx: Context, file: File): Boolean {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return true
    }
}

/** Pengaturan chip status bar (Android 16+ "Pembaruan langsung"). */
object Promo {
    /** null = tidak diketahui / Android lama. */
    fun canPost(ctx: Context): Boolean? {
        if (Build.VERSION.SDK_INT < 36) return null
        return try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.javaClass.getMethod("canPostPromotedNotifications").invoke(nm) as Boolean
        } catch (e: Exception) {
            null
        }
    }

    fun openSettings(ctx: Context) {
        val attempts = listOf(
            Intent("android.settings.MANAGE_APP_PROMOTED_NOTIFICATIONS", Uri.fromParts("package", ctx.packageName, null)),
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        )
        for (i in attempts) {
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: Exception) {
            }
        }
    }
}
