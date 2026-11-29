package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val MAX_STICKER_DURATION_MS = 20_000L

enum class DarkModeOption(val labelEs: String) {
    DARK("Oscuro"),
    LIGHT("Claro"),
    SYSTEM("Sistema");

    companion object {
        fun fromRaw(raw: String?): DarkModeOption =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}

enum class ConversationKind {
    DIRECT, GROUP, SELF;

    companion object {
        fun fromRaw(raw: String?): ConversationKind =
            entries.firstOrNull { it.name == raw } ?: DIRECT
    }
}

enum class MessageType {
    TEXT, STICKER, VOICE_NOTE, SYSTEM;

    companion object {
        fun fromRaw(raw: String?): MessageType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class StickerMotion(val labelEs: String) {
    BOUNCE("Rebote"),
    PULSE("Pulso"),
    SPIN("Giro"),
    SHAKE("Vibración"),
    FLOAT("Flotar"),
    NEON_WAVE("Onda Neón");

    companion object {
        fun fromRaw(raw: String?): StickerMotion =
            entries.firstOrNull { it.name == raw } ?: BOUNCE
    }
}

enum class StickerSoundType(val labelEs: String, val defaultDurationMs: Int) {
    RECORDED_AUDIO("Voz Grabada", 4000),
    SYNTH_CHIME("Pulso Cristal", 3000),
    SYNTH_LAUGH("Risa Arcade", 4000),
    SYNTH_ALERT("Alerta Turbo", 5000),
    SYNTH_APPLAUSE("Festejo", 6000),
    SYNTH_CHILL("Ambiente Chill", 12000),
    SYNTH_LASER("Láser Neon", 3500);

    companion object {
        fun fromRaw(raw: String?): StickerSoundType =
            entries.firstOrNull { it.name == raw } ?: SYNTH_CHIME
    }
}

enum class CallType {
    VOICE, VIDEO;

    companion object {
        fun fromRaw(raw: String?): CallType =
            entries.firstOrNull { it.name == raw } ?: VOICE
    }
}

enum class CallStatus {
    RINGING, CONNECTED, ENDED, DECLINED;

    companion object {
        fun fromRaw(raw: String?): CallStatus =
            entries.firstOrNull { it.name == raw } ?: ENDED
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val darkMode: String = DarkModeOption.DARK.name,
    val notificationsEnabled: Boolean = true,
    val publicKeyBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val handle: String = "",
    val about: String = "",
    val avatarColorHex: String = "#00E676",
    val publicKeyBase64: String = "",
    val discoverable: Boolean = true,
    val online: Boolean = true,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InboxEntry(
    @DocumentId val id: String = "",
    val convId: String = "",
    val title: String = "",
    val kind: String = ConversationKind.DIRECT.name,
    val memberUids: List<String> = emptyList(),
    val lastMessageCiphertext: String = "",
    val lastMessageIv: String = "",
    val lastMessageType: String = MessageType.TEXT.name,
    val lastSenderUid: String = "",
    val lastSenderName: String = "",
    val unreadCount: Long = 0L,
    val e2eeVerified: Boolean = true,
    val peerUid: String = "",
    val peerPublicKeyBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val kind: String = ConversationKind.DIRECT.name,
    val title: String = "",
    val description: String = "",
    val creatorUid: String = "",
    val adminUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val encryptionAlgo: String = "ECDH-P256+AES-256-GCM",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class KeyEnvelope(
    @DocumentId val id: String = "",
    val convId: String = "",
    val memberUid: String = "",
    val senderUid: String = "",
    val senderPublicKeyBase64: String = "",
    val wrappedKeyBase64: String = "",
    val ivBase64: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val convId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = MessageType.TEXT.name,
    val ciphertextBase64: String = "",
    val ivBase64: String = "",
    val encryptionAlgo: String = "ECDH-P256+AES-256-GCM",
    val stickerId: String? = null,
    val stickerTitle: String? = null,
    val stickerEmoji: String? = null,
    val stickerImageBase64: String? = null,
    val stickerMotion: String? = null,
    val stickerSoundType: String? = null,
    val stickerAudioBase64: String? = null,
    val stickerDurationMs: Long? = null,
    val stickerBgHex: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SoundSticker(
    @DocumentId val id: String = "",
    val creatorUid: String = "",
    val creatorName: String = "",
    val title: String = "",
    val emoji: String = "",
    val imageBase64: String = "",
    val bgHex: String = "#00E676",
    val motion: String = StickerMotion.BOUNCE.name,
    val soundType: String = StickerSoundType.SYNTH_CHIME.name,
    val audioBase64: String = "",
    val durationMs: Long = 3000L,
    val publicPack: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StatusUpdate(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorColorHex: String = "#00E676",
    val caption: String = "",
    val bgHex: String = "#0D3B2E",
    val imageBase64: String? = null,
    val stickerEmoji: String? = null,
    val stickerMotion: String? = null,
    val stickerSoundType: String? = null,
    val stickerDurationMs: Long? = null,
    val viewCount: Long = 0L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSignal(
    @DocumentId val id: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val calleeUid: String = "",
    val calleeName: String = "",
    val participantUids: List<String> = emptyList(),
    val convId: String = "",
    val callType: String = CallType.VOICE.name,
    val status: String = CallStatus.RINGING.name,
    val e2eeFingerprint: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class DecryptedInboxItem(
    val entry: InboxEntry,
    val decryptedPreview: String,
    val safetyNumber: String
)

data class DecryptedMessageItem(
    val message: ChatMessage,
    val decryptedText: String
)
