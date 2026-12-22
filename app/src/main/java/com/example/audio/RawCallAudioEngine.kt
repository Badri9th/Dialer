package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Process
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Low-level PCM call audio capture engine using AudioRecord + MediaCodec (AAC-LC) + MediaMuxer.
 *
 * Advantages over MediaRecorder on stock Android 12/13 (ColorOS / OxygenOS / Realme UI):
 * 1. Exposes audioSessionId so AcousticEchoCanceler (AEC), NoiseSuppressor (NS), and AGC
 *    can be explicitly turned OFF (preventing hardware echo filters from erasing the other caller).
 * 2. Applies real-time PCM gain boosting (1x–4x) with soft limiting to lift quiet remote voices
 *    coming through speakerphone or earpiece without harsh clipping.
 * 3. Measures true instantaneous peak amplitude directly from raw PCM frames.
 */
class RawCallAudioEngine {

    private var audioRecord: AudioRecord? = null
    private var mediaCodec: MediaCodec? = null
    private var mediaMuxer: MediaMuxer? = null
    private var muxerTrackIndex: Int = -1
    private var muxerStarted: Boolean = false
    private var outputFile: File? = null

    private var aec: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var agc: AutomaticGainControl? = null

    private val isRunning = AtomicBoolean(false)
    private val latestPeakAmp = AtomicInteger(0)
    private var workerThread: Thread? = null

    @Volatile
    var dspBypassApplied: Boolean = false
        private set

    @Volatile
    var actualSampleRate: Int = 44_100
        private set

    val currentPeakAmplitude: Int
        get() = latestPeakAmp.getAndSet(0)

    @SuppressLint("MissingPermission")
    fun start(
        audioSource: Int,
        requestedSampleRate: Int,
        bitRate: Int,
        output: File,
        bypassAudioEffects: Boolean,
        gainBoost: Float,
    ): Boolean {
        if (isRunning.get()) return true

        val sampleRate = pickWorkingSampleRate(audioSource, requestedSampleRate) ?: return false
        val minBufBytes = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBufBytes <= 0) return false
        val bufferSizeBytes = max(minBufBytes * 2, sampleRate / 10 * 2) // ~100ms cushion

        var record: AudioRecord? = null
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null

        try {
            record = AudioRecord(
                audioSource,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSizeBytes,
            )
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                Log.w(TAG, "AudioRecord failed to initialize for source=$audioSource rate=$sampleRate")
                record.release()
                return false
            }

            // Explicitly bypass OEM/OS echo cancellation, noise suppression & AGC when requested.
            dspBypassApplied = false
            if (bypassAudioEffects) {
                dspBypassApplied = disableAudioEffects(record.audioSessionId)
            }

            val format = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                1,
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, bufferSizeBytes)
            }

            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }

            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            audioRecord = record
            mediaCodec = codec
            mediaMuxer = muxer
            outputFile = output
            muxerTrackIndex = -1
            muxerStarted = false
            actualSampleRate = sampleRate
            latestPeakAmp.set(0)

            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw IllegalStateException("AudioRecord did not enter RECORDSTATE_RECORDING")
            }

            isRunning.set(true)
            val safeGain = gainBoost.coerceIn(1.0f, 4.0f)

            workerThread = Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                runEncodeLoop(record, codec, muxer, sampleRate, bufferSizeBytes, safeGain)
            }, "SwiftDial-RawAudio").apply { start() }

            Log.i(
                TAG,
                "RawCallAudioEngine started: source=$audioSource rate=$sampleRate dspBypass=$dspBypassApplied gain=${safeGain}x",
            )
            return true
        } catch (e: Exception) {
            Log.w(TAG, "RawCallAudioEngine init failed for source=$audioSource: ${e.message}")
            isRunning.set(false)
            releaseEffects()
            runCatching { record?.stop() }
            runCatching { record?.release() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { muxer?.release() }
            audioRecord = null
            mediaCodec = null
            mediaMuxer = null
            if (output.exists()) runCatching { output.delete() }
            return false
        }
    }

    /**
     * Stops recording cleanly, flushes remaining AAC frames, finalizes the .m4a container,
     * and returns true if a valid non-empty file was written.
     */
    fun stop(): Boolean {
        val wasRunning = isRunning.getAndSet(false)
        val thread = workerThread
        workerThread = null
        if (wasRunning && thread != null) {
            runCatching { thread.join(2500L) }
        }
        val file = outputFile
        outputFile = null
        releaseEffects()
        return file != null && file.exists() && file.length() > 1024L
    }

    @SuppressLint("MissingPermission")
    private fun pickWorkingSampleRate(audioSource: Int, preferred: Int): Int? {
        val candidates = listOf(preferred, 44_100, 32_000, 16_000).distinct()
        for (rate in candidates) {
            val minSize = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minSize > 0) return rate
        }
        Log.w(TAG, "No supported AudioRecord sample rate for source=$audioSource")
        return null
    }

    private fun disableAudioEffects(sessionId: Int): Boolean {
        var bypassedAny = false
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(sessionId)?.apply {
                    enabled = false
                    bypassedAny = true
                }
            }
        }
        runCatching {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply {
                    enabled = false
                    bypassedAny = true
                }
            }
        }
        runCatching {
            if (AutomaticGainControl.isAvailable()) {
                agc = AutomaticGainControl.create(sessionId)?.apply {
                    enabled = false
                    bypassedAny = true
                }
            }
        }
        return bypassedAny
    }

    private fun releaseEffects() {
        runCatching { aec?.release() }
        runCatching { noiseSuppressor?.release() }
        runCatching { agc?.release() }
        aec = null
        noiseSuppressor = null
        agc = null
    }

    private fun runEncodeLoop(
        record: AudioRecord,
        codec: MediaCodec,
        muxer: MediaMuxer,
        sampleRate: Int,
        bufferSizeBytes: Int,
        gainBoost: Float,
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
                        val rawSample = readShorts[i].toInt()
                        val processed = if (gainBoost > 1.01f) {
                            applyGainWithSoftLimiter(rawSample, gainBoost)
                        } else {
                            rawSample
                        }
                        val absVal = abs(processed)
                        if (absVal > chunkPeak) chunkPeak = absVal
                        bb.putShort(processed.toShort())
                    }

                    // Keep the highest amplitude seen since the UI last polled.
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
            Log.w(TAG, "RawCallAudioEngine encode loop warning: ${e.message}")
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
            audioRecord = null
            mediaCodec = null
            mediaMuxer = null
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
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) return
                    return
                }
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
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        return
                    }
                }
            }
        }
    }

    /**
     * Lifts quiet remote caller audio with a smooth tanh soft-knee limiter above 70% headroom
     * so your own nearby voice stays crisp without harsh digital clipping.
     */
    private fun applyGainWithSoftLimiter(sample: Int, gain: Float): Int {
        val norm = (sample / 32768.0) * gain
        val absNorm = abs(norm)
        val limited = if (absNorm <= 0.70) {
            norm
        } else {
            val sign = if (norm >= 0) 1.0 else -1.0
            val excess = absNorm - 0.70
            sign * (0.70 + 0.29 * tanh(excess / 0.29))
        }
        return (limited * 32767.0).roundToInt().coerceIn(-32767, 32767)
    }

    companion object {
        private const val TAG = "RawCallAudioEngine"
        private const val TIMEOUT_US = 10_000L
    }
}
