package com.example.ai

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

class AudioRecorderHelper {
    companion object {
        private const val SAMPLE_RATE = 16000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val MAX_PCM_BYTES = SAMPLE_RATE * 2 * 30
    }

    private class Recording(val recorder: AudioRecord) {
        val active = AtomicBoolean(true)
        val pcm = ByteArrayOutputStream()
    }

    private var recording: Recording? = null

    @Synchronized
    @SuppressLint("MissingPermission")
    fun startRecording(): Boolean {
        if (recording != null) return true
        val minBufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        if (minBufferSize <= 0) return false
        val recorder = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT, minBufferSize * 2)
        } catch (_: Exception) {
            return false
        }
        try {
            check(recorder.state == AudioRecord.STATE_INITIALIZED)
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
        } catch (_: Exception) {
            runCatching { recorder.release() }
            return false
        }

        val session = Recording(recorder)
        recording = session
        Thread({
            val buffer = ByteArray(minBufferSize)
            try {
                while (session.active.get() && session.pcm.size() < MAX_PCM_BYTES) {
                    val read = recorder.read(buffer, 0, minOf(buffer.size, MAX_PCM_BYTES - session.pcm.size()))
                    if (read <= 0) break
                    synchronized(session.pcm) {
                        if (session.active.get()) session.pcm.write(buffer, 0, read)
                    }
                }
            } catch (_: IllegalStateException) {
                // Stop/disconnect can interrupt a pending AudioRecord.read.
            } finally {
                runCatching { recorder.stop() }
            }
        }, "VpnFlow microphone").start()
        return true
    }

    suspend fun stopAndGetWavBytes(): ByteArray = withContext(Dispatchers.IO) {
        val session = stopRecording()
        wrapPcmAsWav(session?.let { synchronized(it.pcm) { it.pcm.toByteArray() } } ?: ByteArray(0))
    }

    fun release() {
        stopRecording()
    }

    @Synchronized
    private fun stopRecording(): Recording? {
        val session = recording ?: return null
        recording = null
        session.active.set(false)
        runCatching { session.recorder.stop() }
        runCatching { session.recorder.release() }
        return session
    }

    private fun wrapPcmAsWav(pcmData: ByteArray): ByteArray {
        val totalDataLen = pcmData.size + 36
        val byteRate = SAMPLE_RATE * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1.toShort()) // PCM format
            putShort(1.toShort()) // Mono
            putInt(SAMPLE_RATE)
            putInt(byteRate)
            putShort(2.toShort()) // Block align
            putShort(16.toShort()) // Bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmData.size)
        }.array()
        return header + pcmData
    }
}
