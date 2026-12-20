package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class RemoteAppVersion(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String,
    val publishedAt: String,
    val mandatory: Boolean = false,
)

sealed class UpdateCheckState {
    data object Idle : UpdateCheckState()
    data object Checking : UpdateCheckState()
    data class UpToDate(val currentVersionName: String) : UpdateCheckState()
    data class UpdateAvailable(val remote: RemoteAppVersion) : UpdateCheckState()
    data class Downloading(val remote: RemoteAppVersion, val progressPercent: Int) : UpdateCheckState()
    data class ReadyToInstall(val remote: RemoteAppVersion, val apkFile: File) : UpdateCheckState()
    data class Error(val message: String) : UpdateCheckState()
}

class AppUpdateManager(private val context: Context) {

    private val _state = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val state: StateFlow<UpdateCheckState> = _state.asStateFlow()

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildInstallPermissionIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun dismissDialog() {
        val current = _state.value
        if (current !is UpdateCheckState.Downloading) {
            _state.value = UpdateCheckState.Idle
        }
    }

    suspend fun checkForUpdates(
        versionJsonUrl: String = DEFAULT_VERSION_JSON_URL,
        silentIfNoUrl: Boolean = false,
    ) {
        val url = versionJsonUrl.trim().ifEmpty { DEFAULT_VERSION_JSON_URL }
        if (!url.startsWith("https://")) {
            _state.value = UpdateCheckState.Error("Update URL must start with https:// for security.")
            return
        }

        _state.value = UpdateCheckState.Checking
        val result = withContext(Dispatchers.IO) {
            fetchRemoteVersion(url)
        }
        result.onSuccess { remote ->
            if (remote.versionCode > BuildConfig.VERSION_CODE) {
                _state.value = UpdateCheckState.UpdateAvailable(remote)
            } else {
                _state.value = UpdateCheckState.UpToDate(BuildConfig.VERSION_NAME)
            }
        }.onFailure { err ->
            if (!silentIfNoUrl) {
                _state.value = UpdateCheckState.Error(
                    err.message ?: "Unable to check GitHub for updates.",
                )
            } else {
                _state.value = UpdateCheckState.Idle
            }
        }
    }

    suspend fun downloadUpdate(remote: RemoteAppVersion) {
        if (!remote.apkUrl.startsWith("https://")) {
            _state.value = UpdateCheckState.Error("APK download URL must use https://")
            return
        }

        _state.value = UpdateCheckState.Downloading(remote, 0)
        val result = withContext(Dispatchers.IO) {
            downloadApkFile(remote) { pct ->
                _state.value = UpdateCheckState.Downloading(remote, pct)
            }
        }
        result.onSuccess { apkFile ->
            _state.value = UpdateCheckState.ReadyToInstall(remote, apkFile)
        }.onFailure { err ->
            _state.value = UpdateCheckState.Error(err.message ?: "APK download failed.")
        }
    }

    fun launchInstaller(apkFile: File): Boolean {
        if (!apkFile.exists()) {
            _state.value = UpdateCheckState.Error("Downloaded APK file was not found.")
            return false
        }
        if (!canRequestPackageInstalls()) {
            return false
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrElse { err ->
            _state.value = UpdateCheckState.Error("Could not launch installer: ${err.message}")
            false
        }
    }

    private fun fetchRemoteVersion(urlString: String): Result<RemoteAppVersion> = runCatching {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Server returned HTTP $code")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            RemoteAppVersion(
                versionCode = json.getInt("versionCode"),
                versionName = json.optString("versionName", "New Version"),
                apkUrl = json.optString("apkUrl", ""),
                releaseNotes = json.optString("releaseNotes", "Bug fixes and improvements."),
                publishedAt = json.optString("publishedAt", ""),
                mandatory = json.optBoolean("mandatory", false),
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadApkFile(
        remote: RemoteAppVersion,
        onProgress: (Int) -> Unit,
    ): Result<File> = runCatching {
        val updatesDir = File(context.cacheDir, "updates").apply { if (!exists()) mkdirs() }
        val targetFile = File(updatesDir, "swiftdial-update-${remote.versionCode}.apk")
        if (targetFile.exists()) targetFile.delete()

        val conn = (URL(remote.apkUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 12000
            readTimeout = 30000
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Download failed (HTTP $code)")
            }
            val totalBytes = conn.contentLengthLong
            var downloaded = 0L
            var lastReported = -1

            conn.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReported) {
                                lastReported = pct
                                onProgress(pct)
                            }
                        }
                    }
                    output.flush()
                }
            }
            onProgress(100)
            targetFile
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val DEFAULT_VERSION_JSON_URL =
            "https://raw.githubusercontent.com/Badri9th/Dialer/main/version.json"
    }
}
