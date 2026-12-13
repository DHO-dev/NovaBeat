package com.example.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlayerUiState(
    val trackId: String? = null,
    val title: String = "",
    val artistName: String = "",
    val genre: String = "",
    val coverStyle: String = "cyber",
    val bpm: Int = 120,
    val lyrics: String = "",
    val waveformPeaks: List<Float> = emptyList(),
    val wavPath: String? = null,
    val isPlaying: Boolean = false,
    val isLooping: Boolean = true,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

class AudioPlayerManager(private val scope: CoroutineScope) {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    fun playFile(
        trackId: String,
        title: String,
        artistName: String,
        genre: String,
        coverStyle: String,
        bpm: Int,
        lyrics: String,
        waveformPeaks: List<Float>,
        wavFile: File
    ) {
        if (!wavFile.exists()) {
            Log.e("AudioPlayer", "WAV file does not exist: ${wavFile.absolutePath}")
            return
        }

        // Toggle pause/resume if same track and already prepared
        if (_state.value.trackId == trackId && mediaPlayer != null && _state.value.wavPath == wavFile.absolutePath) {
            togglePlayPause()
            return
        }

        releasePlayer()
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(wavFile.absolutePath)
                isLooping = _state.value.isLooping
                prepare()
                start()
                setOnCompletionListener {
                    if (!isLooping) {
                        _state.value = _state.value.copy(isPlaying = false, positionMs = 0L)
                    }
                }
            }
            mediaPlayer = mp
            _state.value = _state.value.copy(
                trackId = trackId,
                title = title,
                artistName = artistName,
                genre = genre,
                coverStyle = coverStyle,
                bpm = bpm,
                lyrics = lyrics,
                waveformPeaks = waveformPeaks,
                wavPath = wavFile.absolutePath,
                isPlaying = true,
                positionMs = 0L,
                durationMs = mp.duration.toLong().coerceAtLeast(1000L)
            )
            startProgressLoop()
        } catch (e: Exception) {
            Log.e("AudioPlayer", "Failed to play WAV file", e)
            releasePlayer()
        }
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        try {
            if (mp.isPlaying) {
                mp.pause()
                _state.value = _state.value.copy(isPlaying = false)
            } else {
                mp.start()
                _state.value = _state.value.copy(isPlaying = true)
                startProgressLoop()
            }
        } catch (e: Exception) {
            Log.e("AudioPlayer", "Error toggling play/pause", e)
        }
    }

    fun seekTo(positionMs: Long) {
        val mp = mediaPlayer ?: return
        try {
            val clamped = positionMs.coerceIn(0L, _state.value.durationMs).toInt()
            mp.seekTo(clamped)
            _state.value = _state.value.copy(positionMs = clamped.toLong())
        } catch (e: Exception) {
            Log.e("AudioPlayer", "Error seeking", e)
        }
    }

    fun toggleLoop() {
        val nextLoop = !_state.value.isLooping
        mediaPlayer?.isLooping = nextLoop
        _state.value = _state.value.copy(isLooping = nextLoop)
    }

    fun stop() {
        releasePlayer()
        _state.value = PlayerUiState(isLooping = _state.value.isLooping)
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val mp = mediaPlayer
                if (mp != null && _state.value.isPlaying) {
                    try {
                        _state.value = _state.value.copy(
                            positionMs = mp.currentPosition.toLong(),
                            durationMs = mp.duration.toLong().coerceAtLeast(1000L)
                        )
                    } catch (_: Exception) {
                        break
                    }
                }
                delay(80L)
            }
        }
    }

    private fun releasePlayer() {
        progressJob?.cancel()
        progressJob = null
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }
}
