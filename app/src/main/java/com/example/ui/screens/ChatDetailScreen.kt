package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.media.SoundStickerAudioEngine
import com.example.data.model.CallType
import com.example.data.model.Conversation
import com.example.data.model.ConversationKind
import com.example.data.model.DecryptedMessageItem
import com.example.data.model.InboxEntry
import com.example.data.model.MAX_STICKER_DURATION_MS
import com.example.data.model.MessageType
import com.example.data.model.SoundSticker
import com.example.data.model.StickerMotion
import com.example.data.model.StickerSoundType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.AnimatedSoundStickerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    inbox: InboxEntry,
    conversation: Conversation?,
    messagesState: UiState<List<DecryptedMessageItem>>,
    stickersState: UiState<List<SoundSticker>>,
    contactsState: UiState<List<UserProfile>>,
    currentUserId: String,
    safetyNumber: String,
    audioEngine: SoundStickerAudioEngine,
    onBack: () -> Unit,
    onSendText: (String) -> Unit,
    onSendSticker: (SoundSticker) -> Unit,
    onStartCall: (CallType) -> Unit,
    onAddGroupMember: (UserProfile) -> Unit,
    onOpenStickerCreator: () -> Unit
) {
    BackHandler {
        audioEngine.stopPlayback()
        onBack()
    }

    var messageText by remember { mutableStateOf("") }
    var showStickerSheet by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showGroupMembersDialog by remember { mutableStateOf(false) }

    val playingStickerId by audioEngine.playingStickerId.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val kind = ConversationKind.fromRaw(inbox.kind)

    LaunchedEffect(messagesState) {
        if (messagesState is UiState.Success && messagesState.data.isNotEmpty()) {
            listState.animateScrollToItem(messagesState.data.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable {
                            if (kind == ConversationKind.GROUP) showGroupMembersDialog = true
                            else showSecurityDialog = true
                        }
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (kind == ConversationKind.GROUP) {
                                    Icon(
                                        Icons.Rounded.Group,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Text(
                                        text = inbox.title.take(1).uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = inbox.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (kind == ConversationKind.GROUP) {
                                        "${inbox.memberUids.size} miembros • E2EE"
                                    } else {
                                        "Cifrado E2EE verificado"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        audioEngine.stopPlayback()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver a chats")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onStartCall(CallType.VOICE) },
                        modifier = Modifier.testTag("start_voice_call_button")
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = "Llamada de voz")
                    }
                    IconButton(
                        onClick = { onStartCall(CallType.VIDEO) },
                        modifier = Modifier.testTag("start_video_call_button")
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = "Videollamada")
                    }
                    IconButton(
                        onClick = {
                            if (kind == ConversationKind.GROUP) showGroupMembersDialog = true
                            else showSecurityDialog = true
                        }
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = "Detalles y cifrado")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { showStickerSheet = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_sticker_picker_button")
                    ) {
                        Icon(
                            Icons.Rounded.EmojiEmotions,
                            contentDescription = "Stickers con sonido",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    OutlinedTextField(
                        value = messageText,
                        onValueChange = { messageText = it.take(2000) },
                        placeholder = { Text("Mensaje cifrado...") },
                        singleLine = false,
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("message_input_field")
                    )

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (messageText.isNotBlank()) {
                                    onSendText(messageText)
                                    messageText = ""
                                }
                            }
                            .testTag("send_message_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Enviar mensaje",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            when (messagesState) {
                is UiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                is UiState.Error -> {
                    Text(
                        text = messagesState.message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                    )
                }
                is UiState.Success -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .align(Alignment.TopCenter)
                    ) {
                        item(key = "e2ee_banner") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showSecurityDialog = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Mensajes y llamadas cifrados E2EE (ECDH + AES-256-GCM)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        items(messagesState.data, key = { it.message.id }) { item ->
                            val msg = item.message
                            val isMine = msg.senderUid == currentUserId
                            val msgType = MessageType.fromRaw(msg.messageType)
                            val timeFormatted = remember(msg.createdAt) {
                                val date = msg.createdAt?.toDate() ?: Date()
                                SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                            ) {
                                if (!isMine && kind == ConversationKind.GROUP) {
                                    Text(
                                        text = msg.senderName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 6.dp, bottom = 2.dp)
                                    )
                                }

                                if (msgType == MessageType.STICKER) {
                                    Column(
                                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                                    ) {
                                        AnimatedSoundStickerView(
                                            stickerId = msg.id,
                                            title = msg.stickerTitle ?: "Sticker",
                                            emoji = msg.stickerEmoji ?: "🎵",
                                            imageBase64 = msg.stickerImageBase64 ?: "",
                                            bgHex = msg.stickerBgHex ?: "#00E676",
                                            motion = StickerMotion.fromRaw(msg.stickerMotion),
                                            durationMs = (msg.stickerDurationMs ?: 3000L)
                                                .coerceIn(500L, MAX_STICKER_DURATION_MS),
                                            isPlaying = playingStickerId == msg.id,
                                            onTogglePlay = {
                                                audioEngine.playStickerAudio(
                                                    stickerId = msg.id,
                                                    soundType = StickerSoundType.fromRaw(msg.stickerSoundType),
                                                    audioBase64 = msg.stickerAudioBase64 ?: "",
                                                    durationMs = (msg.stickerDurationMs ?: 3000L)
                                                        .coerceIn(500L, MAX_STICKER_DURATION_MS)
                                                )
                                            },
                                            sizeDp = 166.dp,
                                            alwaysAnimatePreview = true
                                        )
                                        Text(
                                            text = timeFormatted,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 3.dp, start = 4.dp, end = 4.dp)
                                        )
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(
                                            topStart = 18.dp,
                                            topEnd = 18.dp,
                                            bottomStart = if (isMine) 18.dp else 4.dp,
                                            bottomEnd = if (isMine) 4.dp else 18.dp
                                        ),
                                        color = if (isMine) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.widthIn(max = 310.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                        ) {
                                            Text(
                                                text = item.decryptedText,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = if (isMine) MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Row(
                                                modifier = Modifier.align(Alignment.End),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Lock,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                    modifier = Modifier.size(10.dp)
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = timeFormatted,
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

    if (showStickerSheet) {
        ModalBottomSheet(onDismissRequest = { showStickerSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Stickers animados con sonido", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Toca para enviar y reproducir (máx. 20s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedButton(onClick = {
                        showStickerSheet = false
                        onOpenStickerCreator()
                    }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Crear")
                    }
                }

                when (stickersState) {
                    is UiState.Success -> {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            items(stickersState.data, key = { it.id }) { sticker ->
                                AnimatedSoundStickerView(
                                    stickerId = "sheet_${sticker.id}",
                                    title = sticker.title,
                                    emoji = sticker.emoji,
                                    imageBase64 = sticker.imageBase64,
                                    bgHex = sticker.bgHex,
                                    motion = StickerMotion.fromRaw(sticker.motion),
                                    durationMs = sticker.durationMs,
                                    isPlaying = false,
                                    onTogglePlay = {
                                        showStickerSheet = false
                                        onSendSticker(sticker)
                                    },
                                    sizeDp = 142.dp
                                )
                            }
                        }
                    }
                    is UiState.Loading -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                    }
                    is UiState.Error -> {
                        Text(stickersState.message, color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showSecurityDialog) {
        AlertDialog(
            onDismissRequest = { showSecurityDialog = false },
            icon = {
                Icon(
                    Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Cifrado de extremo a extremo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Este chat utiliza intercambio de claves ECDH P-256 y cifrado autenticado AES-256-GCM en el dispositivo."
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Código de seguridad:\n$safetyNumber",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSecurityDialog = false }) {
                    Text("Entendido")
                }
            }
        )
    }

    if (showGroupMembersDialog) {
        val currentMembers = conversation?.memberUids ?: inbox.memberUids
        val allContacts = (contactsState as? UiState.Success)?.data ?: emptyList()
        val addableContacts = allContacts.filter { it.uid !in currentMembers }

        AlertDialog(
            onDismissRequest = { showGroupMembersDialog = false },
            icon = { Icon(Icons.Rounded.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(inbox.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Miembros actuales: ${currentMembers.size} (Cifrado grupal AES-256)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    currentMembers.forEach { mUid ->
                        val profile = allContacts.firstOrNull { it.uid == mUid }
                        Text("• ${profile?.displayName ?: mUid.take(12)}")
                    }
                    if (addableContacts.isNotEmpty() && conversation?.adminUids?.contains(currentUserId) == true) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Añadir al grupo:", style = MaterialTheme.typography.labelMedium)
                        addableContacts.take(5).forEach { candidate ->
                            OutlinedButton(
                                onClick = { onAddGroupMember(candidate) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(candidate.displayName)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showGroupMembersDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }
}
