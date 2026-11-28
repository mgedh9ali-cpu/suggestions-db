package com.example.ai

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

class PcmAudioPlayer {
    companion object {
        private const val SAMPLE_RATE = 24000
    }

    private var audioTrack: AudioTrack? = null
    private val isPlayingFlag = AtomicBoolean(false)

    suspend fun playPcm(pcmBytes: ByteArray, onFinished: () -> Unit = {}) = withContext(Dispatchers.IO) {
        stop()
        if (pcmBytes.isEmpty()) {
            onFinished()
            return@withContext
        }

        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        isPlayingFlag.set(true)

        try {
            track.play()
            var offset = 0
            val chunkSize = minBuf
            while (offset < pcmBytes.size && isPlayingFlag.get()) {
                val toWrite = minOf(chunkSize, pcmBytes.size - offset)
                val written = track.write(pcmBytes, offset, toWrite)
                if (written <= 0) break
                offset += written
            }
        } finally {
            isPlayingFlag.set(false)
            runCatching {
                track.stop()
                track.release()
            }
            if (audioTrack === track) {
                audioTrack = null
            }
            withContext(Dispatchers.Main) {
                onFinished()
            }
        }
    }

    fun stop() {
        isPlayingFlag.set(false)
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }
}
