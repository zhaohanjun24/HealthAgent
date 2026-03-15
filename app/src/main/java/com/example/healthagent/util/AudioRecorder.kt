package com.example.healthagent.util

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Records audio as 16-bit PCM WAV (16 kHz mono).
 * The server's speech_recognition library requires WAV — m4a/AAC won't work.
 */
class AudioRecorder(private val context: Context) {

    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private var outputFile: File? = null
    private val sampleRate = 16_000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    fun startRecording(): File {
        val file = File(context.cacheDir, "audio_${System.currentTimeMillis()}.wav")
        outputFile = file

        val bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            .coerceAtLeast(4096)

        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            channelConfig,
            audioFormat,
            bufferSize
        )

        audioRecord?.startRecording()

        recordingJob = CoroutineScope(Dispatchers.IO).launch {
            val buffer = ByteArray(bufferSize)
            FileOutputStream(file).use { fos ->
                writeWavHeader(fos, 0)
                while (audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: break
                    if (read > 0) fos.write(buffer, 0, read)
                }
            }
            updateWavHeader(file)
        }

        return file
    }

    fun stopRecording(): File? {
        return try {
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null
            recordingJob?.cancel()
            recordingJob = null
            // Small delay to let file writing finish
            Thread.sleep(100)
            outputFile?.let { updateWavHeader(it) }
            outputFile
        } catch (e: Exception) {
            null
        }
    }

    fun isRecording(): Boolean = audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING

    private fun writeWavHeader(fos: FileOutputStream, dataSize: Int) {
        val totalSize = 36 + dataSize
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            // RIFF header
            put("RIFF".toByteArray())
            putInt(totalSize)
            put("WAVE".toByteArray())
            // fmt chunk
            put("fmt ".toByteArray())
            putInt(16)           // chunk size
            putShort(1)          // PCM format
            putShort(1)          // mono
            putInt(sampleRate)
            putInt(sampleRate * 2) // byte rate (16-bit mono)
            putShort(2)          // block align
            putShort(16)         // bits per sample
            // data chunk
            put("data".toByteArray())
            putInt(dataSize)
        }
        fos.write(header.array())
    }

    private fun updateWavHeader(file: File) {
        try {
            val raf = RandomAccessFile(file, "rw")
            val fileSize = raf.length()
            val dataSize = (fileSize - 44).coerceAtLeast(0)
            raf.seek(4)
            raf.writeInt(Integer.reverseBytes((36 + dataSize).toInt()))
            raf.seek(40)
            raf.writeInt(Integer.reverseBytes(dataSize.toInt()))
            raf.close()
        } catch (_: Exception) { }
    }
}
