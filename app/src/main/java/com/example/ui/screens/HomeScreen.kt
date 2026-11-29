package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CallType
import com.example.data.model.ConversationKind
import com.example.data.model.DarkModeOption
import com.example.data.model.DecryptedInboxItem
import com.example.data.model.SoundSticker
import com.example.data.model.StickerMotion
import com.example.data.model.StickerSoundType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.AnimatedSoundStickerView
import com.example.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppHost(
    viewModel: MainViewModel
) {
    val inboxState by viewModel.inboxState.collectAsStateWithLifecycle()
    val contactsState by viewModel.contactsState.collectAsStateWithLifecycle()
    val stickersState by viewModel.stickersState.collectAsStateWithLifecycle()
    val statusesState by viewModel.statusesState.collectAsStateWithLifecycle()
    val callsState by viewModel.callsState.collectAsStateWithLifecycle()
    val selectedInbox by viewModel.selectedInbox.collectAsStateWithLifecycle()
    val activeConversation by viewModel.activeConversationState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val activeCallId by viewModel.activeCallId.collectAsStateWithLifecycle()
    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()

    var showStickerCreator by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showNewChatDialog by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val callsList = (callsState as? UiState.Success)?.data ?: emptyList()
    val activeCall = activeCallId?.let { id -> callsList.firstOrNull { it.id == id } }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            showStickerCreator -> {
                StickerCreatorScreen(
                    audioEngine = viewModel.audioEngine,
                    onBack = { showStickerCreator = false },
                    onSaveSticker = { title, emoji, img, bg, motion, sound, audio, dur, pub ->
                        viewModel.createSoundSticker(
                            title = title,
                            emoji = emoji,
                            imageBase64 = img,
                            bgHex = bg,
                            motion = motion,
                            soundType = sound,
                            audioBase64 = audio,
                            durationMs = dur,
                            publicPack = pub,
                            onSaved = { showStickerCreator = false }
                        )
                    }
                )
            }
            selectedInbox != null -> {
                val entry = selectedInbox!!
                val safety = (inboxState as? UiState.Success)?.data
                    ?.firstOrNull { it.entry.convId == entry.convId }
                    ?.safetyNumber
                    ?: viewModel.getSafetyFingerprint()

                ChatDetailScreen(
                    inbox = entry,
                    conversation = activeConversation,
                    messagesState = messagesState,
                    stickersState = stickersState,
                    contactsState = contactsState,
                    currentUserId = viewModel.currentUserId,
                    safetyNumber = safety,
                    audioEngine = viewModel.audioEngine,
                    onBack = { viewModel.selectConversation(null) },
                    onSendText = { text -> viewModel.sendTextMessage(text) },
                    onSendSticker = { sticker -> viewModel.sendStickerMessage(sticker) },
                    onStartCall = { type ->
                        val peerUid = entry.peerUid.ifBlank {
                            entry.memberUids.firstOrNull { it != viewModel.currentUserId }
                                ?: viewModel.currentUserId
                        }
                        viewModel.startCall(entry.convId, peerUid, entry.title, type)
                    },
                    onAddGroupMember = { member ->
                        viewModel.addMemberToGroup(entry.convId, member)
                    },
                    onOpenStickerCreator = { showStickerCreator = true }
                )
            }
            else -> {
                HomeScaffold(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                    darkMode = darkMode,
                    onToggleDarkMode = {
                        val next = if (darkMode == DarkModeOption.DARK) DarkModeOption.LIGHT else DarkModeOption.DARK
                        viewModel.setDarkMode(next)
                    },
                    onOpenSettings = { showSettings = true },
                    onOpenNewChat = { showNewChatDialog = true },
                    onOpenStickerCreator = { showStickerCreator = true },
                    snackbarHostState = snackbarHostState,
                    inboxState = inboxState,
                    contactsState = contactsState,
                    stickersState = stickersState,
                    statusesState = statusesState,
                    callsState = callsState,
                    viewModel = viewModel
                )
            }
        }

        if (activeCall != null) {
            CallOverlayScreen(
                call = activeCall,
                currentUserId = viewModel.currentUserId,
                audioEngine = viewModel.audioEngine,
                onAccept = { viewModel.acceptCall(activeCall.id) },
                onDeclineOrEnd = { decline -> viewModel.endOrDeclineCall(activeCall.id, decline) }
            )
        }
    }

    if (showNewChatDialog) {
        val contacts = (contactsState as? UiState.Success)?.data ?: emptyList()
        NewChatAndGroupDialog(
            contacts = contacts,
            currentUserId = viewModel.currentUserId,
            onDismiss = { showNewChatDialog = false },
            onStartDirectChat = { peer ->
                showNewChatDialog = false
                viewModel.startDirectChat(peer)
            },
            onCreateGroup = { title, desc, members ->
                showNewChatDialog = false
                viewModel.createGroupChat(title, desc, members)
            }
        )
    }

    if (showSettings) {
        val contacts = (contactsState as? UiState.Success)?.data ?: emptyList()
        val myProfile = contacts.firstOrNull { it.uid == viewModel.currentUserId }
        SettingsDialog(
            currentProfile = myProfile,
            darkMode = darkMode,
            notificationsEnabled = notificationsEnabled,
            safetyFingerprint = viewModel.getSafetyFingerprint(),
            onSetDarkMode = { viewModel.setDarkMode(it) },
            onSetNotifications = { viewModel.setNotificationsEnabled(it) },
            onUpdateProfile = { name, handle, about -> viewModel.updateProfile(name, handle, about) },
            onDismiss = { showSettings = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScaffold(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    darkMode: DarkModeOption,
    onToggleDarkMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNewChat: () -> Unit,
    onOpenStickerCreator: () -> Unit,
    snackbarHostState: SnackbarHostState,
    inboxState: UiState<List<DecryptedInboxItem>>,
    contactsState: UiState<List<UserProfile>>,
    stickersState: UiState<List<SoundSticker>>,
    statusesState: UiState<List<com.example.data.model.StatusUpdate>>,
    callsState: UiState<List<com.example.data.model.CallSignal>>,
    viewModel: MainViewModel
) {
    val tabItems = listOf(
        Triple(stringResource(R.string.tab_chats), Icons.AutoMirrored.Rounded.Chat, "tab_chats"),
        Triple(stringResource(R.string.tab_statuses), Icons.Rounded.RadioButtonChecked, "tab_statuses"),
        Triple(stringResource(R.string.tab_stickers), Icons.Rounded.EmojiEmotions, "tab_stickers"),
        Triple(stringResource(R.string.tab_calls), Icons.Rounded.Call, "tab_calls")
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (isWide) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(modifier = Modifier.height(16.dp))
                    tabItems.forEachIndexed { idx, (label, icon, tag) ->
                        NavigationRailItem(
                            selected = selectedTab == idx,
                            onClick = { onSelectTab(idx) },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) },
                            modifier = Modifier.testTag(tag)
                        )
                    }
                }
            }

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            "E2EE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = onToggleDarkMode,
                                modifier = Modifier.testTag("quick_theme_toggle")
                            ) {
                                Icon(
                                    imageVector = if (darkMode == DarkModeOption.DARK) Icons.Rounded.LightMode
                                    else Icons.Rounded.DarkMode,
                                    contentDescription = "Cambiar modo claro/oscuro"
                                )
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("settings_button")
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Ajustes")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                },
                bottomBar = {
                    if (!isWide) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            tabItems.forEachIndexed { idx, (label, icon, tag) ->
                                NavigationBarItem(
                                    selected = selectedTab == idx,
                                    onClick = { onSelectTab(idx) },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag(tag)
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    when (selectedTab) {
                        0 -> FloatingActionButton(
                            onClick = onOpenNewChat,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("new_chat_fab")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Nuevo chat o grupo")
                        }
                        2 -> FloatingActionButton(
                            onClick = onOpenStickerCreator,
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = Color.White,
                            modifier = Modifier.testTag("create_sticker_fab")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Crear sticker con sonido")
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
                    when (selectedTab) {
                        0 -> ChatsListTab(
                            inboxState = inboxState,
                            onSelectChat = { viewModel.selectConversation(it) },
                            onOpenNewChat = onOpenNewChat
                        )
                        1 -> StatusesTab(
                            statusesState = statusesState,
                            stickersState = stickersState,
                            onPublishStatus = { cap, bg, img, stk ->
                                viewModel.publishStatus(cap, bg, img, stk)
                            },
                            onViewStatus = { viewModel.markStatusViewed(it.id) }
                        )
                        2 -> StickersGalleryTab(
                            stickersState = stickersState,
                            currentUserId = viewModel.currentUserId,
                            viewModel = viewModel,
                            onOpenCreator = onOpenStickerCreator
                        )
                        3 -> CallsTab(
                            callsState = callsState,
                            contactsState = contactsState,
                            currentUserId = viewModel.currentUserId,
                            onStartDirectCall = { peer, callType ->
                                viewModel.startDirectChat(peer) { entry ->
                                    viewModel.startCall(entry.convId, peer.uid, peer.displayName, callType)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatsListTab(
    inboxState: UiState<List<DecryptedInboxItem>>,
    onSelectChat: (com.example.data.model.InboxEntry) -> Unit,
    onOpenNewChat: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 14.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Buscar chats o grupos cifrados...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))

        when (inboxState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(inboxState.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is UiState.Success -> {
                val filtered = inboxState.data.filter {
                    searchQuery.isBlank() ||
                        it.entry.title.contains(searchQuery, ignoreCase = true) ||
                        it.decryptedPreview.contains(searchQuery, ignoreCase = true)
                }
                if (filtered.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Inicia un chat directo o un grupo cifrado",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(onClick = onOpenNewChat) {
                            Text("Nuevo Chat / Grupo")
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 88.dp)
                    ) {
                        items(filtered, key = { it.entry.convId }) { item ->
                            val entry = item.entry
                            val kind = ConversationKind.fromRaw(entry.kind)
                            val timeStr = remember(entry.updatedAt, entry.createdAt) {
                                val d = (entry.updatedAt ?: entry.createdAt)?.toDate() ?: Date()
                                SimpleDateFormat("HH:mm", Locale.getDefault()).format(d)
                            }
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectChat(entry) }
                                    .testTag("chat_item_${entry.convId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                        modifier = Modifier.size(50.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (kind == ConversationKind.GROUP) {
                                                Icon(
                                                    Icons.Rounded.Group,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            } else {
                                                Text(
                                                    entry.title.take(1).uppercase(),
                                                    style = MaterialTheme.typography.titleLarge,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = entry.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = timeStr,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (entry.unreadCount > 0L) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Lock,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = item.decryptedPreview,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (entry.unreadCount > 0L) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(start = 8.dp)
                                                ) {
                                                    Text(
                                                        text = entry.unreadCount.toString(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onPrimary,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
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
    }
}

@Composable
private fun StickersGalleryTab(
    stickersState: UiState<List<SoundSticker>>,
    currentUserId: String,
    viewModel: MainViewModel,
    onOpenCreator: () -> Unit
) {
    val playingId by viewModel.audioEngine.playingStickerId.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .padding(horizontal = 14.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenCreator() }
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Estudio de Stickers con Sonido",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Crea stickers animados con tu voz o audio de hasta 20 segundos máx.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = onOpenCreator) {
                    Text("Crear")
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        when (stickersState) {
            is UiState.Loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is UiState.Error -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stickersState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 152.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(stickersState.data, key = { it.id }) { sticker ->
                        Box {
                            AnimatedSoundStickerView(
                                stickerId = sticker.id,
                                title = sticker.title,
                                emoji = sticker.emoji,
                                imageBase64 = sticker.imageBase64,
                                bgHex = sticker.bgHex,
                                motion = StickerMotion.fromRaw(sticker.motion),
                                durationMs = sticker.durationMs,
                                isPlaying = playingId == sticker.id,
                                onTogglePlay = {
                                    viewModel.audioEngine.playStickerAudio(
                                        stickerId = sticker.id,
                                        soundType = StickerSoundType.fromRaw(sticker.soundType),
                                        audioBase64 = sticker.audioBase64,
                                        durationMs = sticker.durationMs
                                    )
                                },
                                sizeDp = 168.dp,
                                alwaysAnimatePreview = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (sticker.creatorUid == currentUserId) {
                                IconButton(
                                    onClick = { viewModel.deleteSticker(sticker.id) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Eliminar sticker",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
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
