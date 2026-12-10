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
        private const val MAX_PCM_BYTES = SAMPLE_RATE * 2 * 30
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
    }

    private var audioRecord: AudioRecord? = null
    private val isRecording = AtomicBoolean(false)
    private val pcmBuffer = ByteArrayOutputStream()
    private var recordingThread: Thread? = null

    @SuppressLint("MissingPermission")
    fun startRecording(): Boolean {
        if (isRecording.get()) return true
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        if (minBuf <= 0) return false

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            CHANNEL_CONFIG,
            AUDIO_FORMAT,
            minBuf * 2
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        pcmBuffer.reset()
        audioRecord = recorder
        isRecording.set(true)
        recorder.startRecording()

        recordingThread = Thread {
            val buffer = ByteArray(minBuf)
            while (isRecording.get()) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    synchronized(pcmBuffer) {
                        val remaining = MAX_PCM_BYTES - pcmBuffer.size()
                        if (remaining > 0) pcmBuffer.write(buffer, 0, minOf(read, remaining))
                        if (pcmBuffer.size() >= MAX_PCM_BYTES) isRecording.set(false)
                    }
                } else if (read < 0) {
                    isRecording.set(false)
                }
            }
        }.apply { start() }

        return true
    }

    suspend fun stopAndGetWavBytes(): ByteArray = withContext(Dispatchers.IO) {
        isRecording.set(false)
        runCatching { audioRecord?.stop() }
        runCatching { recordingThread?.join(500) }
        recordingThread = null
        runCatching {
            audioRecord?.release()
        }
        audioRecord = null

        val pcmData = synchronized(pcmBuffer) { pcmBuffer.toByteArray() }
        wrapPcmAsWav(pcmData)
    }

    fun release() {
        isRecording.set(false)
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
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
