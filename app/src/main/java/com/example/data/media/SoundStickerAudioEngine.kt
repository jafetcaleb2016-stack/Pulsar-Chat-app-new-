package com.example.data.media

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import android.util.Log
import com.example.data.model.MAX_STICKER_DURATION_MS
import com.example.data.model.StickerSoundType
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

data class RecordingState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitude: Float = 0f,
    val recordedAudioBase64: String = "",
    val recordedDurationMs: Long = 0L
)

class SoundStickerAudioEngine(private val context: Context) {
    private val appContext = context.applicationContext
    private val engineScope = CoroutineScope(Dispatchers.IO)

    private var mediaRecorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordingTimerJob: Job? = null
    private var recordingStartMs: Long = 0L

    private var mediaPlayer: MediaPlayer? = null
    private var synthJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var callMeterJob: Job? = null

    private val _recordingState = MutableStateFlow(RecordingState())
    val recordingState: StateFlow<RecordingState> = _recordingState.asStateFlow()

    private val _playingStickerId = MutableStateFlow<String?>(null)
    val playingStickerId: StateFlow<String?> = _playingStickerId.asStateFlow()

    private val _callMicLevel = MutableStateFlow(0f)
    val callMicLevel: StateFlow<Float> = _callMicLevel.asStateFlow()

    fun startRecording(onMaxReached: () -> Unit = {}) {
        stopRecording()
        stopPlayback()
        try {
            val outFile = File(appContext.cacheDir, "sticker_rec_${System.currentTimeMillis()}.m4a")
            recordingFile = outFile
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(16000)
                setMaxDuration(MAX_STICKER_DURATION_MS.toInt())
                setOutputFile(outFile.absolutePath)
                setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                        stopRecording()
                        onMaxReached()
                    }
                }
                prepare()
                start()
            }
            mediaRecorder = recorder
            recordingStartMs = System.currentTimeMillis()
            _recordingState.value = RecordingState(isRecording = true, elapsedMs = 0L)

            recordingTimerJob = engineScope.launch {
                while (isActive) {
                    val elapsed = (System.currentTimeMillis() - recordingStartMs)
                        .coerceAtMost(MAX_STICKER_DURATION_MS)
                    val amp = try {
                        ((mediaRecorder?.maxAmplitude ?: 0) / 32767f).coerceIn(0f, 1f)
                    } catch (_: Exception) {
                        0f
                    }
                    _recordingState.value = _recordingState.value.copy(
                        isRecording = true,
                        elapsedMs = elapsed,
                        amplitude = amp
                    )
                    if (elapsed >= MAX_STICKER_DURATION_MS) {
                        stopRecording()
                        onMaxReached()
                        break
                    }
                    delay(80L)
                }
            }
        } catch (e: Exception) {
            Log.e("StickerAudio", "Failed to start recording", e)
            stopRecording()
        }
    }

    fun stopRecording() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        val recorder = mediaRecorder
        mediaRecorder = null
        if (recorder != null) {
            val elapsed = (System.currentTimeMillis() - recordingStartMs)
                .coerceIn(500L, MAX_STICKER_DURATION_MS)
            try {
                recorder.stop()
            } catch (e: Exception) {
                Log.w("StickerAudio", "Recorder stop warning: ${e.message}")
            } finally {
                try {
                    recorder.release()
                } catch (_: Exception) {
                }
            }

            val file = recordingFile
            if (file != null && file.exists() && file.length() > 0L) {
                val bytes = file.readBytes()
                // Keep well inside Firestore document bounds
                val b64 = if (bytes.size <= 130_000) {
                    Base64.encodeToString(bytes, Base64.NO_WRAP)
                } else {
                    ""
                }
                _recordingState.value = RecordingState(
                    isRecording = false,
                    elapsedMs = elapsed,
                    amplitude = 0f,
                    recordedAudioBase64 = b64,
                    recordedDurationMs = elapsed
                )
                file.delete()
            } else {
                _recordingState.value = RecordingState(isRecording = false)
            }
        } else {
            _recordingState.value = _recordingState.value.copy(isRecording = false)
        }
    }

    fun clearRecording() {
        stopRecording()
        _recordingState.value = RecordingState()
    }

    fun playStickerAudio(
        stickerId: String,
        soundType: StickerSoundType,
        audioBase64: String,
        durationMs: Long
    ) {
        val cappedDurationMs = durationMs.coerceIn(500L, MAX_STICKER_DURATION_MS)
        if (_playingStickerId.value == stickerId) {
            stopPlayback()
            return
        }
        stopPlayback()
        _playingStickerId.value = stickerId

        if (soundType == StickerSoundType.RECORDED_AUDIO && audioBase64.isNotBlank()) {
            playRecordedBase64(stickerId, audioBase64, cappedDurationMs)
        } else {
            playSynthesizedSound(stickerId, soundType, cappedDurationMs)
        }
    }

    private fun playRecordedBase64(stickerId: String, audioBase64: String, maxDurationMs: Long) {
        engineScope.launch {
            try {
                val bytes = Base64.decode(audioBase64, Base64.NO_WRAP)
                val tempFile = File(appContext.cacheDir, "play_${stickerId.hashCode()}.m4a")
                tempFile.writeBytes(bytes)
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(tempFile.absolutePath)
                    prepare()
                    setOnCompletionListener {
                        if (_playingStickerId.value == stickerId) {
                            _playingStickerId.value = null
                        }
                        tempFile.delete()
                    }
                    start()
                }
                mediaPlayer = player
                delay(maxDurationMs + 250L)
                if (_playingStickerId.value == stickerId) {
                    stopPlayback()
                }
            } catch (e: Exception) {
                Log.w("StickerAudio", "Fallback synth playback due to: ${e.message}")
                playSynthesizedSound(stickerId, StickerSoundType.SYNTH_CHIME, maxDurationMs)
            }
        }
    }

    private fun playSynthesizedSound(
        stickerId: String,
        soundType: StickerSoundType,
        durationMs: Long
    ) {
        synthJob = engineScope.launch {
            val sampleRate = 16000
            val totalSamples = ((sampleRate * durationMs) / 1000L).toInt().coerceAtLeast(1600)
            val pcm = ShortArray(totalSamples)

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate
                val progress = i.toDouble() / totalSamples
                val envelope = when {
                    progress < 0.04 -> progress / 0.04
                    progress > 0.90 -> ((1.0 - progress) / 0.10).coerceAtLeast(0.0)
                    else -> 1.0
                }
                val sampleVal = when (soundType) {
                    StickerSoundType.SYNTH_CHIME -> {
                        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.50)
                        val freq = notes[((t * 3.0).toInt()) % notes.size]
                        sin(2.0 * PI * freq * t) * 0.65 + sin(4.0 * PI * freq * t) * 0.2
                    }
                    StickerSoundType.SYNTH_LAUGH -> {
                        val pulse = (t * 6.0) % 1.0
                        val envPulse = if (pulse < 0.6) sin(PI * (pulse / 0.6)) else 0.0
                        val freq = 340.0 + 180.0 * sin(2.0 * PI * 3.0 * t)
                        sin(2.0 * PI * freq * t) * envPulse * 0.75
                    }
                    StickerSoundType.SYNTH_ALERT -> {
                        val freq = if (((t * 4.0).toInt() % 2) == 0) 880.0 else 660.0
                        sin(2.0 * PI * freq * t) * 0.7
                    }
                    StickerSoundType.SYNTH_APPLAUSE -> {
                        val burst = sin(2.0 * PI * (240.0 + (i % 7) * 53.0) * t)
                        val beat = abs(sin(PI * 5.0 * t))
                        burst * beat * 0.55
                    }
                    StickerSoundType.SYNTH_CHILL -> {
                        val pad1 = sin(2.0 * PI * 261.63 * t)
                        val pad2 = sin(2.0 * PI * 329.63 * t)
                        val pad3 = sin(2.0 * PI * 392.00 * t)
                        (pad1 + pad2 * 0.7 + pad3 * 0.5) * 0.35
                    }
                    StickerSoundType.SYNTH_LASER, StickerSoundType.RECORDED_AUDIO -> {
                        val sweep = 1200.0 - (900.0 * ((t * 2.5) % 1.0))
                        sin(2.0 * PI * sweep * t) * 0.65
                    }
                }
                pcm[i] = (sampleVal * envelope * Short.MAX_VALUE * 0.6).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }

            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                audioTrack = track
                track.write(pcm, 0, pcm.size)
                track.play()
                delay(durationMs)
            } catch (e: Exception) {
                Log.w("StickerAudio", "AudioTrack playback error: ${e.message}")
            } finally {
                if (_playingStickerId.value == stickerId) {
                    _playingStickerId.value = null
                }
                releaseAudioTrack()
            }
        }
    }

    fun stopPlayback() {
        synthJob?.cancel()
        synthJob = null
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        releaseAudioTrack()
        _playingStickerId.value = null
    }

    private fun releaseAudioTrack() {
        try {
            audioTrack?.stop()
        } catch (_: Exception) {
        }
        try {
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null
    }

    @SuppressLint("MissingPermission")
    fun startCallMicMetering() {
        stopCallMicMetering()
        callMeterJob = engineScope.launch {
            var recorder: AudioRecord? = null
            try {
                val sampleRate = 16000
                val minBuf = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(2048)

                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                if (recorder.state == AudioRecord.STATE_INITIALIZED) {
                    recorder.startRecording()
                    val buffer = ShortArray(minBuf / 2)
                    while (isActive) {
                        val read = recorder.read(buffer, 0, buffer.size)
                        if (read > 0) {
                            var sumSq = 0.0
                            for (i in 0 until read) {
                                val s = buffer[i].toDouble()
                                sumSq += s * s
                            }
                            val rms = sqrt(sumSq / read)
                            _callMicLevel.value = (rms / 6000.0).toFloat().coerceIn(0.05f, 1f)
                        }
                        delay(70L)
                    }
                }
            } catch (e: Exception) {
                Log.w("CallAudio", "Mic metering unavailable: ${e.message}")
            } finally {
                try {
                    recorder?.stop()
                } catch (_: Exception) {
                }
                try {
                    recorder?.release()
                } catch (_: Exception) {
                }
                _callMicLevel.value = 0f
            }
        }
    }

    fun stopCallMicMetering() {
        callMeterJob?.cancel()
        callMeterJob = null
        _callMicLevel.value = 0f
    }

    fun release() {
        stopRecording()
        stopPlayback()
        stopCallMicMetering()
    }
}
