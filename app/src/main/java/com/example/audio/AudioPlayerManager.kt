package com.example.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.util.Log
import com.example.data.model.RecordingUiItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackState(
    val activeRecordingId: Long? = null,
    val activeTitle: String = "",
    val activeSubtitle: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
    val errorMessage: String? = null,
)

class AudioPlayerManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun togglePlay(recording: RecordingUiItem) {
        val current = _state.value
        if (current.activeRecordingId == recording.id) {
            if (current.isPlaying) {
                pause()
            } else {
                resume()
            }
            return
        }
        startNew(recording)
    }

    private fun startNew(recording: RecordingUiItem) {
        releasePlayer()

        val file = File(recording.filePath)
        if (!file.exists()) {
            _state.value = PlaybackState(
                activeRecordingId = recording.id,
                activeTitle = recording.contactName,
                errorMessage = "Audio file was removed from device storage.",
            )
            return
        }

        val player = MediaPlayer()
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build(),
            )
            player.setDataSource(file.absolutePath)
            player.prepare()
            val actualDuration = player.duration.toLong().coerceAtLeast(recording.durationMs)
            val currentSpeed = _state.value.speed
            applySpeed(player, currentSpeed)
            player.setOnCompletionListener {
                progressJob?.cancel()
                _state.value = _state.value.copy(
                    isPlaying = false,
                    positionMs = actualDuration,
                )
            }
            player.start()
            mediaPlayer = player
            _state.value = PlaybackState(
                activeRecordingId = recording.id,
                activeTitle = recording.contactName.ifBlank { recording.phoneNumber },
                activeSubtitle = recording.phoneNumber,
                isPlaying = true,
                positionMs = 0L,
                durationMs = actualDuration,
                speed = currentSpeed,
                errorMessage = null,
            )
            startProgressTicker()
        } catch (e: Exception) {
            Log.e("AudioPlayerManager", "Unable to play recording: ${e.message}")
            runCatching { player.release() }
            _state.value = PlaybackState(
                activeRecordingId = recording.id,
                errorMessage = "Could not play audio file.",
            )
        }
    }

    fun pause() {
        val player = mediaPlayer ?: return
        runCatching {
            if (player.isPlaying) {
                player.pause()
            }
        }
        progressJob?.cancel()
        _state.value = _state.value.copy(
            isPlaying = false,
            positionMs = runCatching { player.currentPosition.toLong() }.getOrDefault(_state.value.positionMs),
        )
    }

    fun resume() {
        val player = mediaPlayer ?: return
        runCatching {
            if (_state.value.positionMs >= _state.value.durationMs - 150L) {
                player.seekTo(0)
            }
            applySpeed(player, _state.value.speed)
            player.start()
            _state.value = _state.value.copy(isPlaying = true, errorMessage = null)
            startProgressTicker()
        }
    }

    fun seekTo(positionMs: Long) {
        val player = mediaPlayer ?: return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1L))
        runCatching {
            player.seekTo(clamped.toInt())
            _state.value = _state.value.copy(positionMs = clamped)
        }
    }

    fun cycleSpeed() {
        val nextSpeed = when (_state.value.speed) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        _state.value = _state.value.copy(speed = nextSpeed)
        mediaPlayer?.let { player ->
            if (player.isPlaying) {
                applySpeed(player, nextSpeed)
            }
        }
    }

    fun stopIfPlaying(recordingId: Long) {
        if (_state.value.activeRecordingId == recordingId) {
            releasePlayer()
            _state.value = PlaybackState()
        }
    }

    fun stopAll() {
        releasePlayer()
        _state.value = PlaybackState()
    }

    fun clearError() {
        if (_state.value.errorMessage != null) {
            _state.value = _state.value.copy(errorMessage = null)
        }
    }

    private fun applySpeed(player: MediaPlayer, speed: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val params: PlaybackParams = player.playbackParams
                params.speed = speed
                player.playbackParams = params
            }
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (_state.value.isPlaying) {
                val pos = runCatching { mediaPlayer?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
                _state.value = _state.value.copy(positionMs = pos)
                delay(80L)
            }
        }
    }

    private fun releasePlayer() {
        progressJob?.cancel()
        progressJob = null
        mediaPlayer?.let { player ->
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
        mediaPlayer = null
    }
}
