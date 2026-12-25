package com.example.data.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class VoiceRecordingState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitude: Float = 0f,
    val outputFile: File? = null,
)

data class VoicePlaybackState(
    val activeMessageId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

class VoiceAudioManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var recorder: MediaRecorder? = null
    private var recordJob: Job? = null
    private var recordStartMs: Long = 0L

    private val _recordingState = MutableStateFlow(VoiceRecordingState())
    val recordingState: StateFlow<VoiceRecordingState> = _recordingState.asStateFlow()

    private var player: MediaPlayer? = null
    private var playJob: Job? = null

    private val _playbackState = MutableStateFlow(VoicePlaybackState())
    val playbackState: StateFlow<VoicePlaybackState> = _playbackState.asStateFlow()

    fun startRecording(outputFile: File): Boolean {
        stopRecordingInternal(deleteFile = true)
        return runCatching {
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioSamplingRate(16000)
            rec.setAudioEncodingBitRate(24000)
            rec.setOutputFile(outputFile.absolutePath)
            rec.prepare()
            rec.start()
            recorder = rec
            recordStartMs = System.currentTimeMillis()
            _recordingState.value = VoiceRecordingState(
                isRecording = true,
                elapsedMs = 0L,
                amplitude = 0f,
                outputFile = outputFile,
            )
            recordJob = scope.launch {
                while (isActive && recorder != null) {
                    val amp = runCatching { (recorder?.maxAmplitude ?: 0) / 32767f }
                        .getOrDefault(0f)
                        .coerceIn(0f, 1f)
                    val elapsed = System.currentTimeMillis() - recordStartMs
                    _recordingState.value = _recordingState.value.copy(
                        elapsedMs = elapsed,
                        amplitude = amp,
                    )
                    if (elapsed >= 60_000L) {
                        // Auto-cap at 60s to keep compressed voice payload within free WSS limits
                        break
                    }
                    delay(80L)
                }
            }
            true
        }.getOrElse {
            stopRecordingInternal(deleteFile = true)
            false
        }
    }

    fun finishRecording(): Pair<File, Long>? {
        val current = _recordingState.value
        val file = current.outputFile ?: return null
        val duration = (System.currentTimeMillis() - recordStartMs).coerceAtLeast(300L)
        stopRecordingInternal(deleteFile = false)
        return if (file.exists() && file.length() > 0L) file to duration else null
    }

    fun cancelRecording() {
        stopRecordingInternal(deleteFile = true)
    }

    private fun stopRecordingInternal(deleteFile: Boolean) {
        recordJob?.cancel()
        recordJob = null
        val file = _recordingState.value.outputFile
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        if (deleteFile) {
            runCatching { file?.delete() }
        }
        _recordingState.value = VoiceRecordingState()
    }

    fun togglePlayback(messageId: String, localPath: String) {
        val current = _playbackState.value
        if (current.activeMessageId == messageId && player != null) {
            if (current.isPlaying) {
                runCatching { player?.pause() }
                _playbackState.value = current.copy(isPlaying = false)
            } else {
                runCatching { player?.start() }
                _playbackState.value = current.copy(isPlaying = true)
                startProgressLoop()
            }
            return
        }

        stopPlayback()
        val file = File(localPath)
        if (!file.exists()) return
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    stopPlayback()
                }
                start()
            }
            player = mp
            _playbackState.value = VoicePlaybackState(
                activeMessageId = messageId,
                isPlaying = true,
                positionMs = 0L,
                durationMs = mp.duration.toLong().coerceAtLeast(1L),
            )
            startProgressLoop()
        }.onFailure {
            stopPlayback()
        }
    }

    private fun startProgressLoop() {
        playJob?.cancel()
        playJob = scope.launch {
            while (isActive && player != null && _playbackState.value.isPlaying) {
                val pos = runCatching { player?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
                _playbackState.value = _playbackState.value.copy(positionMs = pos)
                delay(100L)
            }
        }
    }

    fun stopPlayback() {
        playJob?.cancel()
        playJob = null
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        _playbackState.value = VoicePlaybackState()
    }
}
