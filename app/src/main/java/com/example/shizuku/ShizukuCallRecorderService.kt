package com.example.shizuku

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import android.util.Log
import androidx.annotation.Keep
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.max
import kotlin.system.exitProcess

/**
 * Remote UserService loaded by Shizuku inside Android's shell (UID 2000) process.
 *
 * Attempts internal two-way capture via [MediaRecorder.AudioSource.VOICE_CALL] (4) and streams
 * encoded AAC-LC (.m4a) straight into the ParcelFileDescriptor provided by SwiftDial, avoiding
 * temp files in /data/local/tmp or broad storage permissions.
 *
 * Note: Must retain a public zero-argument constructor for Shizuku reflection instantiation.
 */
@Keep
class ShizukuCallRecorderService() : IShizukuRecorderService.Stub() {

    private val lock = Any()
    private val isRunning = AtomicBoolean(false)
    private val latestPeakAmp = AtomicInteger(0)

    private var workerThread: Thread? = null
    private var activePfd: ParcelFileDescriptor? = null
    private var mediaRecorder: MediaRecorder? = null
    private var muxerStarted = false
    private var muxerTrackIndex = -1

    @Volatile
    private var lastErrorMessage: String = ""

    @SuppressLint("MissingPermission")
    override fun startRecording(
        pfd: ParcelFileDescriptor?,
        audioSource: Int,
        sampleRate: Int,
        bitRate: Int,
    ): String {
        if (pfd == null) {
            return setError("ERROR:Missing output file descriptor")
        }

        synchronized(lock) {
            if (isRunning.get() || mediaRecorder != null) {
                return "OK:ALREADY_RUNNING"
            }
            lastErrorMessage = ""
            latestPeakAmp.set(0)

            val safeSource = if (audioSource >= 0) audioSource else MediaRecorder.AudioSource.VOICE_CALL
            val sourceLabel = sourceName(safeSource)

            // API 26+: Prefer AudioRecord + MediaCodec + MediaMuxer(FileDescriptor) for true peak metering.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val result = startRawAacCaptureLocked(pfd, safeSource, sourceLabel, sampleRate, bitRate)
                if (result.startsWith("OK:")) return result
                // If AudioRecord was explicitly denied by OS/UID policy, report BLOCKED immediately.
                if (result.startsWith("BLOCKED:")) {
                    closeQuietly(pfd)
                    return result
                }
                // Otherwise fall through to MediaRecorder (some OEM HALs accept MediaRecorder VOICE_CALL).
                Log.w(TAG, "AudioRecord path failed ($result); trying MediaRecorder fallback")
            }

            return startMediaRecorderCaptureLocked(pfd, safeSource, sourceLabel, sampleRate, bitRate)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startRawAacCaptureLocked(
        pfd: ParcelFileDescriptor,
        audioSource: Int,
        sourceLabel: String,
        requestedSampleRate: Int,
        bitRate: Int,
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return setError("ERROR:MediaMuxer FD requires API 26+")
        }

        val sampleRate = pickSampleRate(requestedSampleRate)
            ?: return setError("ERROR:No supported AudioRecord sample rate")
        val minBufBytes = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBufBytes <= 0) {
            return setError("ERROR:Invalid AudioRecord buffer size ($minBufBytes)")
        }
        val bufferSizeBytes = max(minBufBytes * 2, sampleRate / 10 * 2)

        var record: AudioRecord? = null
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null

        return try {
            record = AudioRecord(
                audioSource,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSizeBytes,
            )
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                return setError("BLOCKED:OS denied $sourceLabel for UID ${Process.myUid()}")
            }

            val format = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                1,
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate.coerceIn(32_000, 192_000))
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, bufferSizeBytes)
            }

            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }

            muxer = MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw SecurityException("AudioRecord could not enter RECORDSTATE_RECORDING for $sourceLabel")
            }

            activePfd = pfd
            muxerStarted = false
            muxerTrackIndex = -1
            isRunning.set(true)

            val capturedRecord = record
            val capturedCodec = codec
            val capturedMuxer = muxer
            val capturedPfd = pfd

            workerThread = Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                runEncodeLoop(
                    record = capturedRecord,
                    codec = capturedCodec,
                    muxer = capturedMuxer,
                    pfd = capturedPfd,
                    sampleRate = sampleRate,
                    bufferSizeBytes = bufferSizeBytes,
                )
            }, "Shizuku-VoiceCall").apply { start() }

            Log.i(TAG, "Shizuku VOICE_CALL started via AudioRecord (uid=${Process.myUid()}, rate=$sampleRate)")
            "OK:$sourceLabel"
        } catch (e: SecurityException) {
            isRunning.set(false)
            runCatching { record?.stop() }
            runCatching { record?.release() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { muxer?.release() }
            setError("BLOCKED:${e.message ?: "SecurityException for $sourceLabel"}")
        } catch (e: Exception) {
            isRunning.set(false)
            runCatching { record?.stop() }
            runCatching { record?.release() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { muxer?.release() }
            val msg = e.message.orEmpty()
            val prefix = if (looksBlocked(msg)) "BLOCKED:" else "ERROR:"
            setError("$prefix${msg.ifBlank { e.javaClass.simpleName }}")
        }
    }

    private fun startMediaRecorderCaptureLocked(
        pfd: ParcelFileDescriptor,
        audioSource: Int,
        sourceLabel: String,
        sampleRate: Int,
        bitRate: Int,
    ): String {
        val recorder = MediaRecorder()
        return try {
            recorder.apply {
                setAudioSource(audioSource)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(bitRate.coerceIn(32_000, 192_000))
                setAudioSamplingRate(sampleRate.coerceIn(8_000, 48_000))
                setOutputFile(pfd.fileDescriptor)
                prepare()
                start()
            }
            mediaRecorder = recorder
            activePfd = pfd
            isRunning.set(true)
            Log.i(TAG, "Shizuku VOICE_CALL started via MediaRecorder (uid=${Process.myUid()})")
            "OK:${sourceLabel}_MR"
        } catch (e: Exception) {
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
            closeQuietly(pfd)
            val msg = e.message.orEmpty()
            val prefix = if (e is SecurityException || looksBlocked(msg)) "BLOCKED:" else "ERROR:"
            setError("$prefix${msg.ifBlank { "MediaRecorder failed for $sourceLabel" }}")
        }
    }

    override fun getPeakAmplitude(): Int {
        synchronized(lock) {
            val mr = mediaRecorder
            if (mr != null) {
                return runCatching { mr.maxAmplitude }.getOrDefault(0)
            }
        }
        return latestPeakAmp.getAndSet(0)
    }

    override fun getLastError(): String = lastErrorMessage

    override fun stopRecording(): Boolean {
        val wasRunning = isRunning.getAndSet(false)
        val thread: Thread?
        val mr: MediaRecorder?
        val pfdToClose: ParcelFileDescriptor?

        synchronized(lock) {
            thread = workerThread
            workerThread = null
            mr = mediaRecorder
            mediaRecorder = null
            pfdToClose = if (mr != null) {
                activePfd.also { activePfd = null }
            } else {
                null
            }
        }

        if (mr != null) {
            val ok = try {
                mr.stop()
                true
            } catch (e: Exception) {
                Log.w(TAG, "Shizuku MediaRecorder stop warning: ${e.message}")
                false
            } finally {
                runCatching { mr.reset() }
                runCatching { mr.release() }
                closeQuietly(pfdToClose)
            }
            return ok
        }

        if (wasRunning && thread != null) {
            runCatching { thread.join(2500L) }
            return true
        }
        return wasRunning
    }

    override fun destroy() {
        runCatching { stopRecording() }
        exitProcess(0)
    }

    private fun runEncodeLoop(
        record: AudioRecord,
        codec: MediaCodec,
        muxer: MediaMuxer,
        pfd: ParcelFileDescriptor,
        sampleRate: Int,
        bufferSizeBytes: Int,
    ) {
        val readShorts = ShortArray(bufferSizeBytes / 2)
        val pcmBytes = ByteArray(bufferSizeBytes)
        val bufferInfo = MediaCodec.BufferInfo()
        var totalFramesEncoded = 0L
        var eosQueued = false

        try {
            while (isRunning.get() || !eosQueued) {
                val readCount = if (isRunning.get()) {
                    record.read(readShorts, 0, readShorts.size)
                } else {
                    0
                }

                if (readCount > 0) {
                    var chunkPeak = 0
                    val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
                    bb.clear()
                    for (i in 0 until readCount) {
                        val s = readShorts[i]
                        val absVal = abs(s.toInt())
                        if (absVal > chunkPeak) chunkPeak = absVal
                        bb.putShort(s)
                    }
                    latestPeakAmp.accumulateAndGet(chunkPeak) { prev, next -> max(prev, next) }

                    val bytesToWrite = readCount * 2
                    val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuf = codec.getInputBuffer(inputIndex)
                        if (inputBuf != null) {
                            inputBuf.clear()
                            val chunk = bytesToWrite.coerceAtMost(inputBuf.remaining())
                            inputBuf.put(pcmBytes, 0, chunk)
                            val ptsUs = (totalFramesEncoded * 1_000_000L) / sampleRate
                            codec.queueInputBuffer(inputIndex, 0, chunk, ptsUs, 0)
                            totalFramesEncoded += (chunk / 2)
                        }
                    }
                } else if (readCount < 0 && isRunning.get()) {
                    setError("ERROR:AudioRecord read returned $readCount")
                    isRunning.set(false)
                } else if (!isRunning.get() && !eosQueued) {
                    val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val ptsUs = (totalFramesEncoded * 1_000_000L) / sampleRate
                        codec.queueInputBuffer(
                            inputIndex,
                            0,
                            0,
                            ptsUs,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                        )
                        eosQueued = true
                    }
                }

                drainCodec(codec, muxer, bufferInfo, endOfStream = !isRunning.get() && eosQueued)
            }
        } catch (e: Exception) {
            setError("ERROR:${e.message ?: e.javaClass.simpleName}")
            Log.w(TAG, "Shizuku encode loop warning: ${e.message}")
        } finally {
            runCatching { record.stop() }
            runCatching { record.release() }
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
            muxerStarted = false
            muxerTrackIndex = -1
            synchronized(lock) {
                if (activePfd === pfd) activePfd = null
            }
            closeQuietly(pfd)
        }
    }

    private fun drainCodec(
        codec: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
    ) {
        var loops = 0
        while (loops < 32) {
            loops++
            val outputIndex = codec.dequeueOutputBuffer(bufferInfo, if (endOfStream) TIMEOUT_US else 0L)
            when {
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> return
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        muxerTrackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                }
                outputIndex >= 0 -> {
                    val encoded = codec.getOutputBuffer(outputIndex)
                    if (encoded != null &&
                        muxerStarted &&
                        bufferInfo.size > 0 &&
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                    ) {
                        encoded.position(bufferInfo.offset)
                        encoded.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(muxerTrackIndex, encoded, bufferInfo)
                    }
                    codec.releaseOutputBuffer(outputIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                }
            }
        }
    }

    private fun pickSampleRate(preferred: Int): Int? {
        // Telephony VOICE_CALL streams are often 16 kHz / 8 kHz / 44.1 kHz / 48 kHz.
        val candidates = listOf(16_000, preferred, 44_100, 32_000, 8_000).distinct()
        for (rate in candidates) {
            val minSize = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minSize > 0) return rate
        }
        return null
    }

    private fun looksBlocked(message: String): Boolean {
        val m = message.lowercase()
        return m.contains("not allowed") ||
            m.contains("denied") ||
            m.contains("permission") ||
            m.contains("security") ||
            m.contains("uid ") ||
            m.contains("op_record")
    }

    private fun setError(msg: String): String {
        lastErrorMessage = msg
        return msg
    }

    private fun closeQuietly(pfd: ParcelFileDescriptor?) {
        if (pfd != null) {
            runCatching { pfd.close() }
        }
    }

    private fun sourceName(source: Int): String = when (source) {
        MediaRecorder.AudioSource.VOICE_CALL -> "SHIZUKU_VOICE_CALL"
        MediaRecorder.AudioSource.VOICE_DOWNLINK -> "SHIZUKU_DOWNLINK"
        MediaRecorder.AudioSource.VOICE_UPLINK -> "SHIZUKU_UPLINK"
        else -> "SHIZUKU_$source"
    }

    companion object {
        private const val TAG = "ShizukuCallRecService"
        private const val TIMEOUT_US = 10_000L
    }
}
