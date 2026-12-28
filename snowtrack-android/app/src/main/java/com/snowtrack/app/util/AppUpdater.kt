package com.snowtrack.app.util

import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object AppUpdater {
    // ÍRD ÁT A SAJÁT GITHUB NEVEDRE ÉS REPÓNEVEDRE (pl. "andris007/snowtrack"):
    private const val GITHUB_REPO = "Child-net/snowtrack"

    suspend fun checkForUpdates(context: Context) {
        if (GITHUB_REPO.contains("FELHASZNALONEV")) return
        try {
            val releaseInfo = withContext(Dispatchers.IO) {
                val apiUrl = "https://api.github.com/repos/" + GITHUB_REPO + "/releases/latest"
                val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github.v3+json")
                    connectTimeout = 6_000
                    readTimeout = 6_000
                }
                if (conn.responseCode != 200) return@withContext null
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val tagName = json.optString("tag_name", "")
                val assets = json.optJSONArray("assets")
                val apkUrl = if (assets != null && assets.length() > 0) {
                    assets.getJSONObject(0).optString("browser_download_url", "")
                } else ""
                if (tagName.isNotBlank() && apkUrl.isNotBlank()) Pair(tagName, apkUrl) else null
            } ?: return

            val (latestTag, downloadUrl) = releaseInfo
            val prefs = context.getSharedPreferences("updater_prefs", Context.MODE_PRIVATE)
            val installedTag = prefs.getString("installed_tag", "") ?: ""

            if (latestTag != installedTag) {
                withContext(Dispatchers.Main) {
                    AlertDialog.Builder(context)
                        .setTitle("Új frissítés érhető el ($latestTag)")
                        .setMessage("Szeretnéd letölteni és telepíteni az új verziót?")
                        .setPositiveButton("Frissítés") { _, _ ->
                            prefs.edit().putString("installed_tag", latestTag).apply()
                            downloadAndInstall(context, downloadUrl, "SnowTrack-$latestTag.apk")
                        }
                        .setNegativeButton("Később", null)
                        .show()
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun downloadAndInstall(context: Context, url: String, fileName: String) {
        val destFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
        if (destFile.exists()) destFile.delete()

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("SnowTrack frissítés")
            .setDescription("Új verzió letöltése...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationUri(Uri.fromFile(destFile))

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = dm.enqueue(request)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                if (id == downloadId) {
                    ctx.unregisterReceiver(this)
                    val apkUri = FileProvider.getUriForFile(
                        ctx,
                        "${ctx.packageName}.fileprovider",
                        destFile
                    )
                    val installIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(apkUri, "application/vnd.android.package-archive")
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
                    }
                    ctx.startActivity(installIntent)
                }
            }
        }

        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
    }
}
