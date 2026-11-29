package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.media.SoundStickerAudioEngine
import com.example.data.model.CallSignal
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import kotlinx.coroutines.delay

@Composable
fun CallOverlayScreen(
    call: CallSignal,
    currentUserId: String,
    audioEngine: SoundStickerAudioEngine,
    onAccept: () -> Unit,
    onDeclineOrEnd: (Boolean) -> Unit
) {
    BackHandler {
        onDeclineOrEnd(false)
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val callType = CallType.fromRaw(call.callType)
    val callStatus = CallStatus.fromRaw(call.status)
    val isIncomingRinging = callStatus == CallStatus.RINGING && call.callerUid != currentUserId
    val peerName = if (call.callerUid == currentUserId) call.calleeName else call.callerName

    var isMuted by remember { mutableStateOf(false) }
    var isSpeaker by remember { mutableStateOf(callType == CallType.VIDEO) }
    var isVideoEnabled by remember { mutableStateOf(callType == CallType.VIDEO) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var elapsedSec by remember { mutableLongStateOf(0L) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { result ->
            hasCameraPermission = result[Manifest.permission.CAMERA] ?: hasCameraPermission
            hasMicPermission = result[Manifest.permission.RECORD_AUDIO] ?: hasMicPermission
        }
    )

    LaunchedEffect(call.id, callType) {
        val needed = buildList {
            if (!hasMicPermission) add(Manifest.permission.RECORD_AUDIO)
            if (callType == CallType.VIDEO && !hasCameraPermission) add(Manifest.permission.CAMERA)
        }
        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        }
    }

    LaunchedEffect(hasMicPermission, isMuted, callStatus) {
        if (hasMicPermission && !isMuted && (callStatus == CallStatus.CONNECTED || callStatus == CallStatus.RINGING)) {
            audioEngine.startCallMicMetering()
        } else {
            audioEngine.stopCallMicMetering()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            audioEngine.stopCallMicMetering()
        }
    }

    LaunchedEffect(callStatus) {
        if (callStatus == CallStatus.CONNECTED) {
            while (true) {
                delay(1000L)
                elapsedSec++
            }
        }
    }

    val micLevel by audioEngine.callMicLevel.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF071318), Color(0xFF0E242E), Color(0xFF071014))
                )
            )
            .safeDrawingPadding()
    ) {
        // Real CameraX Video Preview when video is active and permission granted
        if (callType == CallType.VIDEO && isVideoEnabled && hasCameraPermission) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                },
                update = { previewView ->
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    cameraProviderFuture.addListener({
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val selector = if (useFrontCamera) {
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            } else {
                                CameraSelector.DEFAULT_BACK_CAMERA
                            }
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                        } catch (_: Exception) {
                        }
                    }, ContextCompat.getMainExecutor(context))
                },
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Cifrado E2EE • ${call.e2eeFingerprint}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = peerName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                val statusLabel = when {
                    isIncomingRinging -> if (callType == CallType.VIDEO) "Videollamada entrante..." else "Llamada de voz entrante..."
                    callStatus == CallStatus.RINGING -> "Llamando (señalización en tiempo real)..."
                    callStatus == CallStatus.CONNECTED -> String.format("%02d:%02d", elapsedSec / 60, elapsedSec % 60)
                    callStatus == CallStatus.DECLINED -> "Llamada rechazada"
                    else -> "Llamada finalizada"
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }

            // Center Avatar & Live Mic Equalizer
            if (callType == CallType.VOICE || !isVideoEnabled || !hasCameraPermission) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                        modifier = Modifier.size(132.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = peerName.take(1).uppercase(),
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    // Real microphone RMS meter bars
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.height(38.dp)
                    ) {
                        val multipliers = listOf(0.5f, 0.9f, 1.2f, 0.8f, 1.0f, 0.6f)
                        multipliers.forEach { mult ->
                            val barHeight by animateFloatAsState(
                                targetValue = if (isMuted) 6f else (8f + micLevel * 28f * mult).coerceIn(6f, 36f),
                                label = "mic_bar"
                            )
                            Box(
                                modifier = Modifier
                                    .width(6.dp)
                                    .height(barHeight.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Bottom Controls
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF132028).copy(alpha = 0.9f),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isIncomingRinging) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FloatingActionButton(
                            onClick = { onDeclineOrEnd(true) },
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White,
                            modifier = Modifier.testTag("decline_call_button")
                        ) {
                            Icon(Icons.Rounded.CallEnd, contentDescription = "Rechazar llamada")
                        }
                        FloatingActionButton(
                            onClick = onAccept,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.Black,
                            modifier = Modifier.testTag("accept_call_button")
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = "Aceptar llamada")
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { isMuted = !isMuted }) {
                            Icon(
                                imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = "Silenciar micrófono",
                                tint = if (isMuted) MaterialTheme.colorScheme.error else Color.White
                            )
                        }
                        IconButton(onClick = { isSpeaker = !isSpeaker }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Altavoz",
                                tint = if (isSpeaker) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                        if (callType == CallType.VIDEO) {
                            IconButton(onClick = { isVideoEnabled = !isVideoEnabled }) {
                                Icon(
                                    imageVector = if (isVideoEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                    contentDescription = "Cámara",
                                    tint = if (isVideoEnabled) Color.White else MaterialTheme.colorScheme.error
                                )
                            }
                            IconButton(onClick = { useFrontCamera = !useFrontCamera }) {
                                Icon(
                                    imageVector = Icons.Rounded.Cameraswitch,
                                    contentDescription = "Cambiar cámara",
                                    tint = Color.White
                                )
                            }
                        }
                        FloatingActionButton(
                            onClick = { onDeclineOrEnd(false) },
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White,
                            modifier = Modifier.testTag("end_call_button")
                        ) {
                            Icon(Icons.Rounded.CallEnd, contentDescription = "Finalizar llamada")
                        }
                    }
                }
            }
        }
    }
}
