package com.example.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CallSignal
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.SoundSticker
import com.example.data.model.StatusUpdate
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.parseHexColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StatusesTab(
    statusesState: UiState<List<StatusUpdate>>,
    stickersState: UiState<List<SoundSticker>>,
    onPublishStatus: (String, String, String?, SoundSticker?) -> Unit,
    onViewStatus: (StatusUpdate) -> Unit
) {
    var showCreateStatus by remember { mutableStateOf(false) }
    var viewingStatus by remember { mutableStateOf<StatusUpdate?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        when (statusesState) {
            is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            is UiState.Error -> Text(
                statusesState.message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.align(Alignment.Center).padding(24.dp)
            )
            is UiState.Success -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .align(Alignment.TopCenter)
                ) {
                    item(key = "add_status_card") {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            ),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showCreateStatus = true }
                                .testTag("create_status_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Add,
                                            contentDescription = "Publicar estado",
                                            tint = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(
                                        "Publicar nuevo Estado (24h)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Comparte una foto, texto o sticker con tu red",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (statusesState.data.isEmpty()) {
                        item(key = "empty_statuses") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Aún no hay estados activos. ¡Publica el primero!",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(statusesState.data, key = { it.id }) { status ->
                            val bg = parseHexColor(status.bgHex, MaterialTheme.colorScheme.primary)
                            val timeStr = remember(status.createdAt) {
                                val d = status.createdAt?.toDate() ?: Date()
                                SimpleDateFormat("HH:mm", Locale.getDefault()).format(d)
                            }
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewingStatus = status
                                        onViewStatus(status)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .border(2.5.dp, bg, CircleShape)
                                            .padding(4.dp)
                                            .clip(CircleShape)
                                            .background(bg.copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = status.stickerEmoji?.ifBlank { null }
                                                ?: status.authorName.take(1).uppercase(),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = status.authorName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = status.caption,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = timeStr,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Rounded.Visibility,
                                                contentDescription = "Vistas",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "${status.viewCount}",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateStatus) {
        CreateStatusDialog(
            stickers = (stickersState as? UiState.Success)?.data ?: emptyList(),
            onDismiss = { showCreateStatus = false },
            onPublish = { caption, bgHex, imgB64, sticker ->
                onPublishStatus(caption, bgHex, imgB64, sticker)
                showCreateStatus = false
            }
        )
    }

    viewingStatus?.let { status ->
        val bg = parseHexColor(status.bgHex, MaterialTheme.colorScheme.primary)
        val bitmap = remember(status.imageBase64) {
            status.imageBase64?.takeIf { it.isNotBlank() }?.let { b64 ->
                try {
                    val bytes = Base64.decode(b64, Base64.NO_WRAP)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                } catch (_: Exception) {
                    null
                }
            }
        }
        AlertDialog(
            onDismissRequest = { viewingStatus = null },
            title = { Text("Estado de ${status.authorName}") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.verticalGradient(listOf(bg.copy(alpha = 0.85f), Color(0xFF0B141A)))
                        )
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = status.caption,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    if (!status.stickerEmoji.isNullOrBlank()) {
                        Text(status.stickerEmoji, style = MaterialTheme.typography.displayLarge)
                    }
                    Text(
                        text = status.caption,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Text(
                        text = "${status.viewCount + 1} visualizaciones",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewingStatus = null }) {
                    Text("Cerrar")
                }
            }
        )
    }
}

@Composable
private fun CreateStatusDialog(
    stickers: List<SoundSticker>,
    onDismiss: () -> Unit,
    onPublish: (String, String, String?, SoundSticker?) -> Unit
) {
    val context = LocalContext.current
    var caption by remember { mutableStateOf("") }
    var bgHex by remember { mutableStateOf("#00875A") }
    var imageBase64 by remember { mutableStateOf<String?>(null) }
    var selectedSticker by remember { mutableStateOf<SoundSticker?>(null) }

    val colorChoices = listOf("#00875A", "#7C4DFF", "#00BFA5", "#FF6D00", "#1E88E5")
    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                imageBase64 = encodeResizedImageUri(context, uri, maxPx = 320, quality = 70)
            }
        }
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo Estado 24h") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(280) },
                    label = { Text("¿Qué estás pensando?") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    colorChoices.forEach { hex ->
                        val c = parseHexColor(hex, MaterialTheme.colorScheme.primary)
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    if (bgHex == hex) 2.5.dp else 0.dp,
                                    MaterialTheme.colorScheme.onSurface,
                                    CircleShape
                                )
                                .clickable { bgHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (bgHex == hex) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        photoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (imageBase64 == null) "Añadir foto (opcional)" else "Foto adjuntada ✓")
                }
                if (stickers.isNotEmpty()) {
                    Text("Adjuntar sticker:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        stickers.take(5).forEach { stk ->
                            val isSel = selectedSticker?.id == stk.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .clickable { selectedSticker = if (isSel) null else stk }
                                    .padding(2.dp)
                            ) {
                                Text(
                                    text = stk.emoji.ifBlank { "🎵" },
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (caption.isNotBlank()) onPublish(caption, bgHex, imageBase64, selectedSticker) },
                enabled = caption.isNotBlank()
            ) {
                Text("Publicar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun CallsTab(
    callsState: UiState<List<CallSignal>>,
    contactsState: UiState<List<UserProfile>>,
    currentUserId: String,
    onStartDirectCall: (UserProfile, CallType) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        when (callsState) {
            is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            is UiState.Error -> Text(
                callsState.message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.align(Alignment.Center).padding(24.dp)
            )
            is UiState.Success -> {
                val contacts = (contactsState as? UiState.Success)?.data ?: emptyList()
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .align(Alignment.TopCenter)
                ) {
                    item(key = "quick_call_header") {
                        Text(
                            text = "Iniciar llamada cifrada E2EE",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (contacts.isNotEmpty()) {
                        items(contacts.take(6), key = { "qc_${it.uid}" }) { peer ->
                            val label = if (peer.uid == currentUserId) "${peer.displayName} (Prueba propia)" else peer.displayName
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(label, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            peer.handle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onStartDirectCall(peer, CallType.VOICE) }) {
                                        Icon(
                                            Icons.Rounded.Call,
                                            contentDescription = "Llamada de voz",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = { onStartDirectCall(peer, CallType.VIDEO) }) {
                                        Icon(
                                            Icons.Rounded.Videocam,
                                            contentDescription = "Videollamada",
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "history_header") {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Historial reciente",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (callsState.data.isEmpty()) {
                        item(key = "empty_calls") {
                            Text(
                                "Sin llamadas registradas todavía.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(callsState.data, key = { it.id }) { call ->
                            val isOutgoing = call.callerUid == currentUserId
                            val peerName = if (isOutgoing) call.calleeName else call.callerName
                            val callType = CallType.fromRaw(call.callType)
                            val status = CallStatus.fromRaw(call.status)
                            val timeStr = remember(call.createdAt) {
                                val d = call.createdAt?.toDate() ?: Date()
                                SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(d)
                            }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isOutgoing) Icons.AutoMirrored.Rounded.CallMade
                                        else Icons.AutoMirrored.Rounded.CallReceived,
                                        contentDescription = null,
                                        tint = if (status == CallStatus.DECLINED) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(peerName, style = MaterialTheme.typography.titleMedium)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Rounded.Lock,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                "${if (callType == CallType.VIDEO) "Video" else "Voz"} • ${status.name} • $timeStr",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NewChatAndGroupDialog(
    contacts: List<UserProfile>,
    currentUserId: String,
    onDismiss: () -> Unit,
    onStartDirectChat: (UserProfile) -> Unit,
    onCreateGroup: (String, String, List<UserProfile>) -> Unit
) {
    var createGroupMode by remember { mutableStateOf(false) }
    var groupTitle by remember { mutableStateOf("") }
    var groupDesc by remember { mutableStateOf("") }
    val selectedMembers = remember { mutableStateListOf<UserProfile>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.GroupAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(if (createGroupMode) "Nuevo Grupo Cifrado" else "Nuevo Chat E2EE") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { createGroupMode = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Chat 1:1")
                    }
                    Button(
                        onClick = { createGroupMode = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Grupo")
                    }
                }

                if (createGroupMode) {
                    OutlinedTextField(
                        value = groupTitle,
                        onValueChange = { groupTitle = it.take(80) },
                        label = { Text("Nombre del grupo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = groupDesc,
                        onValueChange = { groupDesc = it.take(200) },
                        label = { Text("Descripción (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Selecciona miembros:", style = MaterialTheme.typography.labelMedium)
                } else {
                    Text("Selecciona un contacto:", style = MaterialTheme.typography.labelMedium)
                }

                if (contacts.isEmpty()) {
                    Text("No hay usuarios disponibles todavía.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    contacts.forEach { profile ->
                        val isMe = profile.uid == currentUserId
                        val label = if (isMe) "${profile.displayName} (Notas personales)" else profile.displayName
                        if (createGroupMode) {
                            val checked = selectedMembers.any { it.uid == profile.uid }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (checked) selectedMembers.removeAll { it.uid == profile.uid }
                                        else selectedMembers.add(profile)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        if (isChecked) {
                                            if (!selectedMembers.any { it.uid == profile.uid }) selectedMembers.add(profile)
                                        } else {
                                            selectedMembers.removeAll { it.uid == profile.uid }
                                        }
                                    }
                                )
                                Column {
                                    Text(label, style = MaterialTheme.typography.bodyLarge)
                                    Text(profile.handle, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        } else {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onStartDirectChat(profile) }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(label, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${profile.handle} • Clave E2EE activa",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (createGroupMode) {
                Button(
                    onClick = { onCreateGroup(groupTitle, groupDesc, selectedMembers.toList()) },
                    enabled = groupTitle.isNotBlank()
                ) {
                    Text("Crear Grupo")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}
