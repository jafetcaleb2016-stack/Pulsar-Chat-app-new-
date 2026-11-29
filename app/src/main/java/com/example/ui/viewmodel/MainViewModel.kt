package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.media.SoundStickerAudioEngine
import com.example.data.model.CallSignal
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.Conversation
import com.example.data.model.ConversationKind
import com.example.data.model.DarkModeOption
import com.example.data.model.DecryptedInboxItem
import com.example.data.model.DecryptedMessageItem
import com.example.data.model.InboxEntry
import com.example.data.model.MAX_STICKER_DURATION_MS
import com.example.data.model.SoundSticker
import com.example.data.model.StatusUpdate
import com.example.data.model.StickerMotion
import com.example.data.model.StickerSoundType
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.data.model.UserProfile
import com.example.data.notifications.PulsarNotificationManager
import com.example.data.preferences.ThemePreferences
import com.example.data.repository.ChatRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: ChatRepository,
    val audioEngine: SoundStickerAudioEngine,
    private val notificationManager: PulsarNotificationManager,
    private val themePreferences: ThemePreferences,
    val currentUserId: String
) : ViewModel() {

    private companion object {
        const val TAG = "MainViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }

    private val _selectedInbox = MutableStateFlow<InboxEntry?>(null)
    val selectedInbox: StateFlow<InboxEntry?> = _selectedInbox.asStateFlow()

    private val _activeCallId = MutableStateFlow<String?>(null)
    val activeCallId: StateFlow<String?> = _activeCallId.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage = _toastMessage.asSharedFlow()

    private val seenUnreadMap = mutableMapOf<String, Long>()
    private val seenIncomingCallIds = mutableSetOf<String>()
    private var initialInboxLoaded = false
    private var initialCallsLoaded = false

    val notificationsEnabled: StateFlow<Boolean> = themePreferences.notificationsEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), true)

    val darkMode: StateFlow<DarkModeOption> = themePreferences.darkModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DarkModeOption.DARK)

    val accountState: StateFlow<UserAccount?> = repository.observeAccount(currentUserId)
        .catch { error ->
            if (unwrapFirestoreException(error) == null && error is CancellationException) throw error
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val inboxState: StateFlow<UiState<List<DecryptedInboxItem>>> = repository.observeInbox(currentUserId)
        .onEach { items ->
            if (!initialInboxLoaded) {
                items.forEach { seenUnreadMap[it.entry.convId] = it.entry.unreadCount }
                initialInboxLoaded = true
            } else if (notificationsEnabled.value) {
                items.forEach { item ->
                    val prev = seenUnreadMap[item.entry.convId] ?: 0L
                    if (item.entry.unreadCount > prev &&
                        item.entry.lastSenderUid != currentUserId &&
                        _selectedInbox.value?.convId != item.entry.convId
                    ) {
                        notificationManager.notifyNewMessage(
                            convId = item.entry.convId,
                            senderName = item.entry.lastSenderName,
                            preview = item.decryptedPreview
                        )
                    }
                    seenUnreadMap[item.entry.convId] = item.entry.unreadCount
                }
            }
        }
        .map<List<DecryptedInboxItem>, UiState<List<DecryptedInboxItem>>> { UiState.Success(it) }
        .catch { error ->
            val fe = unwrapFirestoreException(error)
            if (fe == null && error is CancellationException) throw error
            val root = fe ?: error
            Log.w(TAG, "Error observing inbox", root)
            emit(UiState.Error(root.message ?: "Error al cargar chats"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val contactsState: StateFlow<UiState<List<UserProfile>>> = repository.observeContacts()
        .map<List<UserProfile>, UiState<List<UserProfile>>> { UiState.Success(it) }
        .catch { error ->
            val fe = unwrapFirestoreException(error)
            if (fe == null && error is CancellationException) throw error
            emit(UiState.Error((fe ?: error).message ?: "Error al cargar contactos"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val stickersState: StateFlow<UiState<List<SoundSticker>>> = repository.observeStickers(currentUserId)
        .map<List<SoundSticker>, UiState<List<SoundSticker>>> { UiState.Success(it) }
        .catch { error ->
            val fe = unwrapFirestoreException(error)
            if (fe == null && error is CancellationException) throw error
            emit(UiState.Error((fe ?: error).message ?: "Error al cargar stickers"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val statusesState: StateFlow<UiState<List<StatusUpdate>>> = repository.observeStatuses(currentUserId)
        .map<List<StatusUpdate>, UiState<List<StatusUpdate>>> { UiState.Success(it) }
        .catch { error ->
            val fe = unwrapFirestoreException(error)
            if (fe == null && error is CancellationException) throw error
            emit(UiState.Error((fe ?: error).message ?: "Error al cargar estados"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val callsState: StateFlow<UiState<List<CallSignal>>> = repository.observeCalls(currentUserId)
        .onEach { calls ->
            val incomingRinging = calls.firstOrNull {
                it.calleeUid == currentUserId &&
                    it.callerUid != currentUserId &&
                    CallStatus.fromRaw(it.status) == CallStatus.RINGING
            }
            if (!initialCallsLoaded) {
                calls.forEach { seenIncomingCallIds.add(it.id) }
                initialCallsLoaded = true
            } else if (incomingRinging != null && seenIncomingCallIds.add(incomingRinging.id)) {
                if (notificationsEnabled.value) {
                    notificationManager.notifyIncomingCall(
                        callId = incomingRinging.id,
                        callerName = incomingRinging.callerName,
                        callType = CallType.fromRaw(incomingRinging.callType)
                    )
                }
            }
            if (incomingRinging != null && _activeCallId.value == null) {
                _activeCallId.value = incomingRinging.id
            }
        }
        .map<List<CallSignal>, UiState<List<CallSignal>>> { UiState.Success(it) }
        .catch { error ->
            val fe = unwrapFirestoreException(error)
            if (fe == null && error is CancellationException) throw error
            emit(UiState.Error((fe ?: error).message ?: "Error al cargar llamadas"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val activeConversationState: StateFlow<Conversation?> = _selectedInbox
        .flatMapLatest { inbox ->
            if (inbox == null) flowOf(null)
            else repository.observeConversation(inbox.convId)
                .catch { error ->
                    if (unwrapFirestoreException(error) == null && error is CancellationException) throw error
                    emit(null)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val messagesState: StateFlow<UiState<List<DecryptedMessageItem>>> = _selectedInbox
        .flatMapLatest { inbox ->
            if (inbox == null) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(
                    convId = inbox.convId,
                    uid = currentUserId,
                    kind = ConversationKind.fromRaw(inbox.kind),
                    peerPublicKeyBase64 = inbox.peerPublicKeyBase64
                )
                    .map<List<DecryptedMessageItem>, UiState<List<DecryptedMessageItem>>> { UiState.Success(it) }
                    .catch { error ->
                        val fe = unwrapFirestoreException(error)
                        if (fe == null && error is CancellationException) throw error
                        emit(UiState.Error((fe ?: error).message ?: "Error al cargar mensajes"))
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    init {
        viewModelScope.launch {
            repository.ensureUserInitialized()
                .onFailure { _toastMessage.tryEmit("Error inicializando perfil: ${it.localizedMessage}") }
        }
    }

    fun selectConversation(entry: InboxEntry?) {
        _selectedInbox.value = entry
        if (entry != null && entry.unreadCount > 0L) {
            viewModelScope.launch { repository.markConversationRead(entry.convId) }
        }
    }

    fun startDirectChat(peer: UserProfile, onOpened: (InboxEntry) -> Unit = {}) {
        viewModelScope.launch {
            repository.startDirectChat(peer)
                .onSuccess { entry ->
                    _selectedInbox.value = entry
                    onOpened(entry)
                }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "No se pudo abrir el chat") }
        }
    }

    fun createGroupChat(title: String, description: String, members: List<UserProfile>, onCreated: () -> Unit = {}) {
        viewModelScope.launch {
            repository.createGroupChat(title, description, members)
                .onSuccess { entry ->
                    _selectedInbox.value = entry
                    _toastMessage.tryEmit("Grupo cifrado \"${entry.title}\" creado")
                    onCreated()
                }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Error creando grupo") }
        }
    }

    fun addMemberToGroup(convId: String, member: UserProfile) {
        viewModelScope.launch {
            repository.addMemberToGroup(convId, member)
                .onSuccess { _toastMessage.tryEmit("${member.displayName} añadido al grupo") }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "No se pudo añadir") }
        }
    }

    fun sendTextMessage(text: String) {
        val inbox = _selectedInbox.value ?: return
        viewModelScope.launch {
            repository.sendTextMessage(inbox, text)
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Error enviando mensaje") }
        }
    }

    fun sendStickerMessage(sticker: SoundSticker) {
        val inbox = _selectedInbox.value ?: return
        viewModelScope.launch {
            repository.sendStickerMessage(inbox, sticker)
                .onSuccess {
                    audioEngine.playStickerAudio(
                        stickerId = "sent_${sticker.id}",
                        soundType = StickerSoundType.fromRaw(sticker.soundType),
                        audioBase64 = sticker.audioBase64,
                        durationMs = sticker.durationMs.coerceIn(500L, MAX_STICKER_DURATION_MS)
                    )
                }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Error enviando sticker") }
        }
    }

    fun createSoundSticker(
        title: String,
        emoji: String,
        imageBase64: String,
        bgHex: String,
        motion: StickerMotion,
        soundType: StickerSoundType,
        audioBase64: String,
        durationMs: Long,
        publicPack: Boolean,
        onSaved: () -> Unit
    ) {
        viewModelScope.launch {
            val capped = durationMs.coerceIn(500L, MAX_STICKER_DURATION_MS)
            repository.createSoundSticker(
                title = title,
                emoji = emoji,
                imageBase64 = imageBase64,
                bgHex = bgHex,
                motion = motion,
                soundType = soundType,
                audioBase64 = audioBase64,
                durationMs = capped,
                publicPack = publicPack
            )
                .onSuccess {
                    _toastMessage.tryEmit("Sticker con sonido (${capped / 1000}s) guardado")
                    onSaved()
                }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Error guardando sticker") }
        }
    }

    fun deleteSticker(stickerId: String) {
        viewModelScope.launch {
            repository.deleteSoundSticker(stickerId)
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "No se pudo eliminar") }
        }
    }

    fun publishStatus(caption: String, bgHex: String, imageBase64: String? = null, sticker: SoundSticker? = null) {
        viewModelScope.launch {
            repository.publishStatus(caption, bgHex, imageBase64, sticker)
                .onSuccess { _toastMessage.tryEmit("Estado publicado por 24 horas") }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Error al publicar estado") }
        }
    }

    fun markStatusViewed(statusId: String) {
        viewModelScope.launch {
            repository.incrementStatusView(statusId)
        }
    }

    fun startCall(convId: String, calleeUid: String, calleeName: String, callType: CallType) {
        viewModelScope.launch {
            val myPub = repository.crypto.getPublicKeyBase64(currentUserId)
            val fp = repository.crypto.computePublicKeyFingerprint(myPub)
            repository.startCall(convId, calleeUid, calleeName, callType, fp)
                .onSuccess { signal ->
                    _activeCallId.value = signal.id
                }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "No se pudo iniciar la llamada") }
        }
    }

    fun acceptCall(callId: String) {
        viewModelScope.launch {
            repository.updateCallStatus(callId, CallStatus.CONNECTED)
        }
    }

    fun endOrDeclineCall(callId: String, decline: Boolean = false) {
        viewModelScope.launch {
            audioEngine.stopCallMicMetering()
            val target = if (decline) CallStatus.DECLINED else CallStatus.ENDED
            repository.updateCallStatus(callId, target)
            _activeCallId.value = null
        }
    }

    fun dismissActiveCallOverlay() {
        audioEngine.stopCallMicMetering()
        _activeCallId.value = null
    }

    fun setDarkMode(option: DarkModeOption) {
        viewModelScope.launch {
            themePreferences.setDarkMode(option)
            repository.updateThemeAndNotificationPrefs(option, notificationsEnabled.value)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            themePreferences.setNotificationsEnabled(enabled)
            repository.updateThemeAndNotificationPrefs(darkMode.value, enabled)
        }
    }

    fun updateProfile(displayName: String, handle: String, about: String) {
        viewModelScope.launch {
            repository.updateProfile(displayName, handle, about)
                .onSuccess { _toastMessage.tryEmit("Perfil actualizado") }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Error actualizando perfil") }
        }
    }

    fun getSafetyFingerprint(): String {
        val pub = repository.crypto.getPublicKeyBase64(currentUserId)
        return repository.crypto.computePublicKeyFingerprint(pub)
    }

    fun showToast(msg: String) {
        _toastMessage.tryEmit(msg)
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
