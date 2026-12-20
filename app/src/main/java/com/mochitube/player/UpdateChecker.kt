package com.mochitube.player

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object UpdateChecker {

    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/zero-one-lab/MochiTube/releases/latest"

    private val executor = Executors.newSingleThreadExecutor()

    @Volatile
    private var isChecking = false

    @Volatile
    private var pendingApkFile: File? = null

    fun checkForUpdate(activity: AppCompatActivity, manual: Boolean = false) {
        if (isChecking) return
        isChecking = true

        if (manual) {
            Toast.makeText(activity, "Đang kiểm tra bản cập nhật...", Toast.LENGTH_SHORT).show()
        }

        executor.execute {
            try {
                val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "MochiTube-Android")
                }

                if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                    conn.disconnect()
                    if (manual) {
                        showToast(activity, "Chưa tìm thấy bản cập nhật mới.")
                    }
                    return@execute
                }

                val responseText = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val json = JSONObject(responseText)
                val latestTag = json.optString("tag_name", "").trim()
                val releaseNotes = json.optString("body", "").trim()
                val assets = json.optJSONArray("assets")

                var apkDownloadUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkDownloadUrl = asset.optString("browser_download_url", "")
                            break
                        }
                    }
                }

                if (latestTag.isNotEmpty() &&
                    !apkDownloadUrl.isNullOrBlank() &&
                    isNewerVersion(latestTag, BuildConfig.VERSION_NAME)
                ) {
                    val downloadUrl = apkDownloadUrl
                    activity.runOnUiThread {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            showUpdateDialog(activity, latestTag, releaseNotes, downloadUrl)
                        }
                    }
                } else if (manual) {
                    showToast(activity, "Bạn đang dùng bản mới nhất (v${BuildConfig.VERSION_NAME}).")
                }
            } catch (_: Exception) {
                if (manual) {
                    showToast(activity, "Không thể kết nối GitHub để kiểm tra cập nhật.")
                }
            } finally {
                isChecking = false
            }
        }
    }

    private fun showToast(activity: AppCompatActivity, message: String) {
        activity.runOnUiThread {
            if (!activity.isFinishing && !activity.isDestroyed) {
                Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun resumePendingInstallIfAllowed(activity: AppCompatActivity) {
        val file = pendingApkFile ?: return
        if (!file.exists()) {
            pendingApkFile = null
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            activity.packageManager.canRequestPackageInstalls()
        ) {
            installApk(activity, file)
        }
    }

    private fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
        val latestParts = parseVersionParts(latestTag)
        val currentParts = parseVersionParts(currentVersion)
        val maxLen = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    private fun parseVersionParts(version: String): List<Int> {
        return version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .split(".")
            .map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
    }

    private fun showUpdateDialog(
        activity: AppCompatActivity,
        latestTag: String,
        notes: String,
        downloadUrl: String
    ) {
        val displayNotes = if (notes.isNotBlank()) notes else "Bản cập nhật mới cho MochiTube."
        AlertDialog.Builder(activity)
            .setTitle("Có bản cập nhật mới ($latestTag)")
            .setMessage("Phiên bản hiện tại: v${BuildConfig.VERSION_NAME}\n\n$displayNotes")
            .setPositiveButton("Cập nhật ngay") { _, _ ->
                downloadAndInstall(activity, downloadUrl, latestTag)
            }
            .setNegativeButton("Để sau", null)
            .show()
    }

    private fun downloadAndInstall(
        activity: AppCompatActivity,
        downloadUrl: String,
        latestTag: String
    ) {
        val density = activity.resources.displayMetrics.density
        val padding = (22 * density).toInt()
        val theme = AppPrefs.getTheme(activity)
        val isLight = AppPrefs.getAppearanceMode(activity) == AppearanceMode.LIGHT
        val accent = theme.accentColor(isLight)

        val statusText = TextView(activity).apply {
            text = "Đang tải MochiTube $latestTag..."
            textSize = 14.5f
            setTextColor(if (isLight) Color.parseColor("#14141C") else Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, (12 * density).toInt())
        }
        val progressBar = ProgressBar(
            activity,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            isIndeterminate = true
            max = 100
            progressTintList = ColorStateList.valueOf(accent)
            indeterminateTintList = ColorStateList.valueOf(accent)
        }

        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
            addView(statusText)
            addView(progressBar)
        }

        val progressDialog = AlertDialog.Builder(activity)
            .setTitle("Cập nhật MochiTube")
            .setView(container)
            .setCancelable(false)
            .create()
        progressDialog.show()

        executor.execute {
            try {
                val conn = openConnectionFollowingRedirects(downloadUrl)
                val totalBytes = conn.contentLengthLong
                val updatesDir = File(activity.cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(updatesDir, "MochiTube-update.apk")

                conn.inputStream.use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(8192)
                        var downloaded = 0L
                        var lastPercent = -1
                        var bytesRead: Int

                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            downloaded += bytesRead
                            if (totalBytes > 0) {
                                val percent = ((downloaded * 100) / totalBytes).toInt()
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    activity.runOnUiThread {
                                        progressBar.isIndeterminate = false
                                        progressBar.progress = percent
                                        statusText.text = "Đang tải MochiTube $latestTag... $percent%"
                                    }
                                }
                            }
                        }
                    }
                }
                conn.disconnect()

                activity.runOnUiThread {
                    if (progressDialog.isShowing) progressDialog.dismiss()
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        installApk(activity, apkFile)
                    }
                }
            } catch (_: Exception) {
                activity.runOnUiThread {
                    if (progressDialog.isShowing) progressDialog.dismiss()
                    Toast.makeText(
                        activity,
                        "Tải bản cập nhật thất bại. Vui lòng thử lại sau.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun openConnectionFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "MochiTube-Android")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect without Location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else if (code == HttpURLConnection.HTTP_OK) {
                return conn
            } else {
                conn.disconnect()
                throw IllegalStateException("HTTP error $code")
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun installApk(activity: AppCompatActivity, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !activity.packageManager.canRequestPackageInstalls()
        ) {
            pendingApkFile = apkFile
            AlertDialog.Builder(activity)
                .setTitle("Cần cấp quyền cập nhật")
                .setMessage(
                    "Hãy bật mục 'Cho phép từ nguồn này' cho MochiTube, sau đó bấm Quay lại để tiếp tục cài bản cập nhật."
                )
                .setPositiveButton("Mở Cài đặt") { _, _ ->
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}")
                    )
                    activity.startActivity(settingsIntent)
                }
                .setNegativeButton("Hủy") { _, _ ->
                    pendingApkFile = null
                }
                .show()
            return
        }

        pendingApkFile = null
        val apkUri = FileProvider.getUriForFile(
            activity,
            "${activity.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activity.startActivity(installIntent)
    }
}
