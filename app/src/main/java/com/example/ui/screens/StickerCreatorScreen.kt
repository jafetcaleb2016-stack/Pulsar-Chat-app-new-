package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.media.SoundStickerAudioEngine
import com.example.data.model.MAX_STICKER_DURATION_MS
import com.example.data.model.StickerMotion
import com.example.data.model.StickerSoundType
import com.example.ui.components.AnimatedSoundStickerView
import com.example.ui.components.parseHexColor
import java.io.ByteArrayOutputStream
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StickerCreatorScreen(
    audioEngine: SoundStickerAudioEngine,
    onBack: () -> Unit,
    onSaveSticker: (
        title: String,
        emoji: String,
        imageBase64: String,
        bgHex: String,
        motion: StickerMotion,
        soundType: StickerSoundType,
        audioBase64: String,
        durationMs: Long,
        publicPack: Boolean
    ) -> Unit
) {
    BackHandler {
        audioEngine.stopRecording()
        audioEngine.stopPlayback()
        onBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            audioEngine.stopRecording()
            audioEngine.stopPlayback()
        }
    }

    val context = LocalContext.current
    val recordingState by audioEngine.recordingState.collectAsStateWithLifecycle()
    val playingId by audioEngine.playingStickerId.collectAsStateWithLifecycle()

    var title by remember { mutableStateOf("Mi Sticker Pulsar") }
    var selectedEmoji by remember { mutableStateOf("🚀") }
    var imageBase64 by remember { mutableStateOf("") }
    var selectedBgHex by remember { mutableStateOf("#00E676") }
    var selectedMotion by remember { mutableStateOf(StickerMotion.BOUNCE) }
    var selectedSoundType by remember { mutableStateOf(StickerSoundType.SYNTH_CHIME) }
    var durationSeconds by remember { mutableFloatStateOf(4f) }
    var publicPack by remember { mutableStateOf(true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val emojiChoices = listOf("🚀", "🔥", "😂", "❤️", "🎧", "⚡", "🎉", "😎", "🥳", "👀", "💎", "🌮")
    val colorChoices = listOf("#00E676", "#00BFA5", "#7C4DFF", "#FF6D00", "#FF1744", "#00B0FF")

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                val encoded = encodeResizedImageUri(context, uri)
                if (encoded != null) {
                    imageBase64 = encoded
                } else {
                    validationError = "No se pudo procesar la imagen seleccionada"
                }
            }
        }
    )

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                selectedSoundType = StickerSoundType.RECORDED_AUDIO
                audioEngine.startRecording {
                    durationSeconds = (MAX_STICKER_DURATION_MS / 1000f)
                }
            } else {
                validationError = "Permiso de micrófono necesario para grabar tu voz."
            }
        }
    )

    val effectiveDurationMs: Long = if (selectedSoundType == StickerSoundType.RECORDED_AUDIO &&
        recordingState.recordedDurationMs > 0L
    ) {
        recordingState.recordedDurationMs.coerceIn(500L, MAX_STICKER_DURATION_MS)
    } else {
        (durationSeconds * 1000f).roundToLong().coerceIn(500L, MAX_STICKER_DURATION_MS)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Estudio de Stickers", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Animación + sonido hasta 20 segundos",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        audioEngine.stopRecording()
                        audioEngine.stopPlayback()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
                    .widthIn(max = 600.dp)
                    .align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Live Preview Card
                AnimatedSoundStickerView(
                    stickerId = "preview_studio",
                    title = title.ifBlank { "Mi Sticker" },
                    emoji = selectedEmoji,
                    imageBase64 = imageBase64,
                    bgHex = selectedBgHex,
                    motion = selectedMotion,
                    durationMs = effectiveDurationMs,
                    isPlaying = playingId == "preview_studio",
                    onTogglePlay = {
                        audioEngine.playStickerAudio(
                            stickerId = "preview_studio",
                            soundType = selectedSoundType,
                            audioBase64 = recordingState.recordedAudioBase64,
                            durationMs = effectiveDurationMs
                        )
                    },
                    sizeDp = 180.dp,
                    alwaysAnimatePreview = true
                )

                // Title & Photo Picker
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(60) },
                    label = { Text("Nombre del sticker") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sticker_title_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_sticker_photo_button")
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (imageBase64.isBlank()) "Usar foto propia" else "Cambiar foto")
                    }
                    if (imageBase64.isNotBlank()) {
                        OutlinedButton(
                            onClick = { imageBase64 = "" }
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Quitar foto")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Emoji")
                        }
                    }
                }

                // Emoji Picker
                if (imageBase64.isBlank()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text("Ícono / Emoji", style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            emojiChoices.forEach { emoji ->
                                val selected = emoji == selectedEmoji
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .border(
                                            width = if (selected) 2.dp else 0.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable { selectedEmoji = emoji }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(emoji, fontSize = 24.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // Accent Color Picker
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Color del sticker", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        colorChoices.forEach { hex ->
                            val c = parseHexColor(hex, MaterialTheme.colorScheme.primary)
                            val isSel = hex == selectedBgHex
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (isSel) 3.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedBgHex = hex },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSel) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Motion Animation Picker
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Animación en movimiento", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StickerMotion.entries.forEach { motion ->
                            FilterChip(
                                selected = selectedMotion == motion,
                                onClick = { selectedMotion = motion },
                                label = { Text(motion.labelEs) }
                            )
                        }
                    }
                }

                // Sound Studio Card (Strict 20s Max)
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Audio del sticker (máx. 20s)",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Text(
                                text = String.format("%.1fs / 20s", effectiveDurationMs / 1000.0),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Record Microphone Audio Button + Progress
                        val micGranted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED

                        Button(
                            onClick = {
                                if (recordingState.isRecording) {
                                    audioEngine.stopRecording()
                                    selectedSoundType = StickerSoundType.RECORDED_AUDIO
                                } else if (micGranted) {
                                    selectedSoundType = StickerSoundType.RECORDED_AUDIO
                                    audioEngine.startRecording {
                                        durationSeconds = (MAX_STICKER_DURATION_MS / 1000f)
                                    }
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (recordingState.isRecording) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.tertiary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("record_sticker_audio_button")
                        ) {
                            Icon(
                                imageVector = if (recordingState.isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (recordingState.isRecording) {
                                    val sec = recordingState.elapsedMs / 1000.0
                                    String.format("Detener grabación (%.1fs / 20.0s)", sec)
                                } else if (recordingState.recordedAudioBase64.isNotBlank()) {
                                    String.format(
                                        "Re-grabar voz (actual: %.1fs)",
                                        recordingState.recordedDurationMs / 1000.0
                                    )
                                } else {
                                    "Grabar voz o sonido real (máx. 20s)"
                                }
                            )
                        }

                        if (recordingState.isRecording) {
                            LinearProgressIndicator(
                                progress = {
                                    (recordingState.elapsedMs.toFloat() / MAX_STICKER_DURATION_MS.toFloat())
                                        .coerceIn(0f, 1f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }

                        Text("O elige un sonido sintetizado:", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StickerSoundType.entries
                                .filter { it != StickerSoundType.RECORDED_AUDIO }
                                .forEach { sound ->
                                    FilterChip(
                                        selected = selectedSoundType == sound,
                                        onClick = {
                                            selectedSoundType = sound
                                            durationSeconds = (sound.defaultDurationMs / 1000f).coerceIn(1f, 20f)
                                        },
                                        label = { Text(sound.labelEs) }
                                    )
                                }
                        }

                        if (selectedSoundType != StickerSoundType.RECORDED_AUDIO ||
                            recordingState.recordedAudioBase64.isBlank()
                        ) {
                            Column {
                                Text(
                                    "Duración del sonido y animación: ${String.format("%.1f", durationSeconds)} seg (máximo 20s)",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Slider(
                                    value = durationSeconds,
                                    onValueChange = { durationSeconds = it.coerceIn(0.5f, 20f) },
                                    valueRange = 0.5f..20f,
                                    steps = 38,
                                    modifier = Modifier.testTag("sticker_duration_slider")
                                )
                            }
                        }
                    }
                }

                // Public Pack Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Compartir en Pack Comunitario", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Otros usuarios podrán descubrir y enviar tu sticker con sonido.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = publicPack, onCheckedChange = { publicPack = it })
                }

                if (validationError != null) {
                    Text(
                        text = validationError ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            audioEngine.playStickerAudio(
                                stickerId = "preview_studio",
                                soundType = selectedSoundType,
                                audioBase64 = recordingState.recordedAudioBase64,
                                durationMs = effectiveDurationMs
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Icon(
                            if (playingId == "preview_studio") Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (playingId == "preview_studio") "Detener" else "Probar")
                    }

                    Button(
                        onClick = {
                            val cleanTitle = title.trim()
                            if (cleanTitle.isEmpty()) {
                                validationError = "Escribe un nombre para el sticker."
                                return@Button
                            }
                            if (selectedSoundType == StickerSoundType.RECORDED_AUDIO &&
                                recordingState.recordedAudioBase64.isBlank()
                            ) {
                                validationError = "Graba un audio o elige un efecto sintetizado."
                                return@Button
                            }
                            validationError = null
                            audioEngine.stopRecording()
                            audioEngine.stopPlayback()
                            onSaveSticker(
                                cleanTitle,
                                selectedEmoji,
                                imageBase64,
                                selectedBgHex,
                                selectedMotion,
                                selectedSoundType,
                                if (selectedSoundType == StickerSoundType.RECORDED_AUDIO) recordingState.recordedAudioBase64 else "",
                                effectiveDurationMs.coerceIn(500L, MAX_STICKER_DURATION_MS),
                                publicPack
                            )
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .height(50.dp)
                            .testTag("save_sticker_button")
                    ) {
                        Text("Guardar Sticker", fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

fun encodeResizedImageUri(context: Context, uri: Uri, maxPx: Int = 192, quality: Int = 72): String? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val original = BitmapFactory.decodeStream(stream) ?: return null
            val scale = minOf(maxPx.toFloat() / original.width, maxPx.toFloat() / original.height, 1f)
            val w = (original.width * scale).toInt().coerceAtLeast(1)
            val h = (original.height * scale).toInt().coerceAtLeast(1)
            val resized = Bitmap.createScaledBitmap(original, w, h, true)
            val out = ByteArrayOutputStream()
            resized.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val bytes = out.toByteArray()
            if (bytes.size > 90_000) return null
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        }
    } catch (_: Exception) {
        null
    }
}
