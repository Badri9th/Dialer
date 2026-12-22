package com.example.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.io.File

enum class ShizukuStatus(val label: String) {
    NOT_INSTALLED("Not installed"),
    NOT_RUNNING("Not running"),
    PERMISSION_REQUIRED("Permission needed"),
    READY("Ready"),
    BLOCKED_BY_OS("Blocked by OS"),
}

sealed class ShizukuStartResult {
    data class Started(val sourceLabel: String) : ShizukuStartResult()
    data class Blocked(val reason: String) : ShizukuStartResult()
    data class Failed(val reason: String) : ShizukuStartResult()
}

/**
 * App-side bridge to the optional Shizuku UserService for privileged VOICE_CALL recording.
 * Gracefully degrades when Shizuku is missing, stopped, denied, or blocked by OEM firmware.
 */
class ShizukuManager(private val context: Context) {

    private val _status = MutableStateFlow(ShizukuStatus.NOT_INSTALLED)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    @Volatile
    private var remoteService: IShizukuRecorderService? = null

    @Volatile
    private var osBlockedDetected = false

    private var listenersRegistered = false
    private var bindDeferred: CompletableDeferred<IShizukuRecorderService?>? = null
    private val bindLock = Any()

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        synchronized(bindLock) {
            remoteService = null
            bindDeferred?.complete(null)
            bindDeferred = null
        }
        refreshStatus()
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                osBlockedDetected = false
                _lastError.value = null
            }
            refreshStatus()
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val stub = service?.let { IShizukuRecorderService.Stub.asInterface(it) }
            synchronized(bindLock) {
                remoteService = stub
                bindDeferred?.complete(stub)
                bindDeferred = null
            }
            Log.i(TAG, "Connected to ShizukuCallRecorderService")
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            synchronized(bindLock) {
                remoteService = null
                bindDeferred?.complete(null)
                bindDeferred = null
            }
            Log.i(TAG, "Disconnected from ShizukuCallRecorderService")
        }
    }

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShizukuCallRecorderService::class.java.name),
        )
            .daemon(false)
            .processNameSuffix("shizuku_rec")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    fun initialize() {
        if (listenersRegistered) return
        listenersRegistered = true
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }.onFailure {
            Log.w(TAG, "Shizuku listeners could not register: ${it.message}")
        }
        refreshStatus()
    }

    fun isShizukuInstalled(): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun refreshStatus(): ShizukuStatus {
        val next = computeStatus()
        _status.value = next
        return next
    }

    private fun computeStatus(): ShizukuStatus {
        if (!isShizukuInstalled()) return ShizukuStatus.NOT_INSTALLED
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) return ShizukuStatus.NOT_RUNNING
        val isPreV11 = runCatching { Shizuku.isPreV11() }.getOrDefault(false)
        if (isPreV11) return ShizukuStatus.NOT_RUNNING
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (!granted) return ShizukuStatus.PERMISSION_REQUIRED
        if (osBlockedDetected) return ShizukuStatus.BLOCKED_BY_OS
        return ShizukuStatus.READY
    }

    fun isReady(): Boolean {
        val s = refreshStatus()
        return s == ShizukuStatus.READY
    }

    fun requestPermission() {
        runCatching {
            if (!Shizuku.pingBinder()) {
                refreshStatus()
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                osBlockedDetected = false
                refreshStatus()
                return
            }
            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
        }.onFailure {
            _lastError.value = it.message
            refreshStatus()
        }
    }

    fun resetBlockedState() {
        osBlockedDetected = false
        _lastError.value = null
        refreshStatus()
    }

    fun buildOpenOrDownloadIntent(): Intent {
        val launch = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (launch != null) {
            return launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_RELEASES_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Binds to the Shizuku UserService synchronously (with timeout) from a background thread.
     */
    suspend fun ensureBound(timeoutMs: Long = 3500L): IShizukuRecorderService? {
        if (!isReady()) return null
        remoteService?.let { existing ->
            if (runCatching { existing.asBinder().pingBinder() }.getOrDefault(false)) {
                return existing
            }
            remoteService = null
        }

        val deferred = synchronized(bindLock) {
            bindDeferred ?: CompletableDeferred<IShizukuRecorderService?>().also { created ->
                bindDeferred = created
                runCatching {
                    Shizuku.bindUserService(userServiceArgs, serviceConnection)
                }.onFailure { e ->
                    Log.w(TAG, "bindUserService failed: ${e.message}")
                    bindDeferred = null
                    created.complete(null)
                }
            }
        }
        return withTimeoutOrNull(timeoutMs) { deferred.await() }
    }

    /**
     * Attempts to start privileged VOICE_CALL recording straight into [outputFile].
     * Never throws; returns [ShizukuStartResult.Blocked] or [ShizukuStartResult.Failed] on fallback.
     */
    fun startVoiceCallRecordingSync(
        outputFile: File,
        sampleRate: Int,
        bitRate: Int,
    ): ShizukuStartResult {
        if (refreshStatus() != ShizukuStatus.READY) {
            return ShizukuStartResult.Failed("Shizuku status is ${_status.value.label}")
        }

        val svc = remoteService ?: run {
            // Trigger async bind so next attempt is instant; also briefly wait on binder lock.
            val startedBind = startBindAndWaitSync(timeoutMs = 2500L)
            startedBind ?: return ShizukuStartResult.Failed("Shizuku service did not bind in time")
        }

        var pfd: ParcelFileDescriptor? = null
        return try {
            pfd = ParcelFileDescriptor.open(
                outputFile,
                ParcelFileDescriptor.MODE_CREATE or
                    ParcelFileDescriptor.MODE_TRUNCATE or
                    ParcelFileDescriptor.MODE_READ_WRITE,
            )
            val result = svc.startRecording(
                pfd,
                MediaRecorder.AudioSource.VOICE_CALL,
                sampleRate,
                bitRate,
            ) ?: "ERROR:Empty response"

            when {
                result.startsWith("OK:") -> {
                    val label = result.removePrefix("OK:").ifBlank { "SHIZUKU_VOICE_CALL" }
                    _lastError.value = null
                    ShizukuStartResult.Started(label)
                }
                result.startsWith("BLOCKED:") -> {
                    val reason = result.removePrefix("BLOCKED:")
                    osBlockedDetected = true
                    _lastError.value = reason
                    _status.value = ShizukuStatus.BLOCKED_BY_OS
                    ShizukuStartResult.Blocked(reason)
                }
                else -> {
                    val reason = result.removePrefix("ERROR:")
                    _lastError.value = reason
                    ShizukuStartResult.Failed(reason)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Shizuku startVoiceCallRecording failed: ${e.message}")
            _lastError.value = e.message
            ShizukuStartResult.Failed(e.message ?: "Binder call failed")
        } finally {
            // Remote process holds its own dup'd FD; close our local copy safely.
            runCatching { pfd?.close() }
        }
    }

    private fun startBindAndWaitSync(timeoutMs: Long): IShizukuRecorderService? {
        val lockObj = Object()
        var done = false

        val deferred = synchronized(bindLock) {
            remoteService?.let {
                if (runCatching { it.asBinder().pingBinder() }.getOrDefault(false)) return it
            }
            bindDeferred ?: CompletableDeferred<IShizukuRecorderService?>().also { created ->
                bindDeferred = created
                runCatching {
                    Shizuku.bindUserService(userServiceArgs, serviceConnection)
                }.onFailure {
                    bindDeferred = null
                    created.complete(null)
                }
            }
        }

        deferred.invokeOnCompletion {
            synchronized(lockObj) {
                done = true
                lockObj.notifyAll()
            }
        }

        synchronized(lockObj) {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (!done) {
                val remain = deadline - System.currentTimeMillis()
                if (remain <= 0L) break
                runCatching { lockObj.wait(remain) }
            }
        }
        return remoteService
    }

    fun pollPeakAmplitude(): Int {
        val svc = remoteService ?: return 0
        return runCatching { svc.peakAmplitude }.getOrDefault(0)
    }

    fun stopVoiceCallRecording(): Boolean {
        val svc = remoteService ?: return false
        return runCatching { svc.stopRecording() }.getOrDefault(false)
    }

    fun unbind() {
        runCatching {
            if (remoteService != null) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
            }
        }
        synchronized(bindLock) {
            remoteService = null
            bindDeferred?.complete(null)
            bindDeferred = null
        }
    }

    companion object {
        private const val TAG = "ShizukuManager"
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val SHIZUKU_RELEASES_URL = "https://github.com/RikkaApps/Shizuku/releases/latest"
        private const val SHIZUKU_PERMISSION_REQUEST_CODE = 2042
    }
}
