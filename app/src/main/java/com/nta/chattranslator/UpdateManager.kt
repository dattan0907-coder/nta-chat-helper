package com.nta.chattranslator

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

object UpdateManager {

    private const val GITHUB_LATEST_RELEASE_API =
        "https://api.github.com/repos/dattan0907-coder/nta-chat-helper/releases/latest"

    data class UpdateCheckResult(
        val hasUpdate: Boolean,
        val latestVersion: String,
        val apkUrl: String?,
        val message: String
    )

    fun getCurrentVersionName(context: Context): String {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }
    }

    fun checkLatestRelease(context: Context): UpdateCheckResult {
        val currentVer = getCurrentVersionName(context)
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(GITHUB_LATEST_RELEASE_API)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12000
                readTimeout = 15000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "NTAChatAI-Android")
            }

            val code = conn.responseCode
            if (code == 404) {
                return UpdateCheckResult(false, currentVer, null, "Chưa có bản Release nào trên GitHub.")
            }
            if (code !in 200..299) {
                return UpdateCheckResult(false, currentVer, null, "Lỗi GitHub API: HTTP $code")
            }

            val raw = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
                it.readText()
            }
            val json = JSONObject(raw)
            val tagName = json.optString("tag_name", "").removePrefix("v").trim()
            val assets = json.optJSONArray("assets")
            var apkUrl: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        break
                    }
                }
            }

            if (tagName.isEmpty() || apkUrl.isNullOrBlank()) {
                return UpdateCheckResult(false, currentVer, null, "Release mới nhất không có file APK.")
            }

            if (isNewerVersion(tagName, currentVer)) {
                UpdateCheckResult(true, tagName, apkUrl, "Có bản mới v$tagName (hiện tại v$currentVer).")
            } else {
                UpdateCheckResult(false, tagName, null, "Bạn đang dùng bản mới nhất (v$currentVer).")
            }
        } catch (e: Exception) {
            UpdateCheckResult(false, currentVer, null, "Lỗi kiểm tra cập nhật: ${e.message ?: "network"}")
        } finally {
            conn?.disconnect()
        }
    }

    fun downloadApk(context: Context, apkUrl: String): File? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(apkUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("User-Agent", "NTAChatAI-Android")
            }
            if (conn.responseCode !in 200..299) return null

            val outFile = File(context.cacheDir, "nta_update.apk")
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            }
            outFile
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return true
    }

    private fun isNewerVersion(remote: String, local: String): Boolean {
        val rParts = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val lParts = local.split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }
}
