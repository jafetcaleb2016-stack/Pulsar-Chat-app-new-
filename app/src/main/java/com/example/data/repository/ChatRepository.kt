package com.example.data.repository

import android.content.Context
import android.util.Base64
import com.example.R
import com.example.data.crypto.E2eeCryptoManager
import com.example.data.model.CallSignal
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.ConversationKind
import com.example.data.model.DarkModeOption
import com.example.data.model.DecryptedInboxItem
import com.example.data.model.DecryptedMessageItem
import com.example.data.model.InboxEntry
import com.example.data.model.KeyEnvelope
import com.example.data.model.MAX_STICKER_DURATION_MS
import com.example.data.model.MessageType
import com.example.data.model.SoundSticker
import com.example.data.model.StatusUpdate
import com.example.data.model.StickerMotion
import com.example.data.model.StickerSoundType
import com.example.data.model.UserAccount
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

class ChatRepository(
    private val db: FirebaseFirestore,
    val crypto: E2eeCryptoManager,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        crypto = E2eeCryptoManager(context.applicationContext)
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("El usuario debe iniciar sesión con Google.")

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "id_${System.currentTimeMillis()}" }

    // --- BOOTSTRAP & PROFILE ---

    suspend fun ensureUserInitialized(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sin sesión"))
        val user = auth.currentUser!!
        val displayName = (user.displayName ?: "Usuario Pulsar").trim().take(60).ifBlank { "Usuario Pulsar" }
        val email = (user.email ?: "").trim().take(160)
        val publicKeyBase64 = crypto.getPublicKeyBase64(uid)

        return try {
            val accountRef = db.collection("users").document(uid)
            val accountSnap = accountRef.get().await()
            if (!accountSnap.exists()) {
                val accountPayload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "darkMode" to DarkModeOption.DARK.name,
                    "notificationsEnabled" to true,
                    "publicKeyBase64" to publicKeyBase64,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                accountRef.set(accountPayload).await()
            } else {
                accountRef.update(
                    mapOf(
                        "publicKeyBase64" to publicKeyBase64,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val profileRef = db.collection("user_profiles").document(uid)
            val profileSnap = profileRef.get().await()
            val handleBase = displayName.lowercase()
                .replace(Regex("[^a-z0-9]"), "")
                .take(16)
                .ifBlank { "pulsar" }
            val defaultHandle = "@${handleBase}_${uid.take(4).lowercase()}"

            if (!profileSnap.exists()) {
                val palette = listOf("#00E676", "#00BFA5", "#7C4DFF", "#FF6D00", "#00B0FF")
                val chosenColor = palette[kotlin.math.abs(uid.hashCode()) % palette.size]
                profileRef.set(
                    mapOf(
                        "uid" to uid,
                        "displayName" to displayName,
                        "handle" to defaultHandle,
                        "about" to "En línea en PulsarChat • Cifrado E2EE",
                        "avatarColorHex" to chosenColor,
                        "publicKeyBase64" to publicKeyBase64,
                        "discoverable" to true,
                        "online" to true,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                profileRef.update(
                    mapOf(
                        "publicKeyBase64" to publicKeyBase64,
                        "online" to true,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Ensure personal E2EE Vault conversation exists so first-launch inbox is immediately usable
            val selfConvId = sanitizeId("self_$uid")
            val selfConvRef = db.collection("conversations").document(selfConvId)
            val selfInboxRef = db.collection("users").document(uid).collection("inbox").document(selfConvId)
            if (!selfConvRef.get().await().exists()) {
                val selfKey = crypto.derivePairwiseAesKey(uid, publicKeyBase64)
                val welcomeCipher = crypto.encryptText("Bóveda cifrada lista. Tus notas están protegidas con AES-256-GCM.", selfKey)
                selfConvRef.set(
                    mapOf(
                        "kind" to ConversationKind.SELF.name,
                        "title" to "Notas Cifradas (Yo)",
                        "description" to "Espacio personal cifrado de extremo a extremo",
                        "creatorUid" to uid,
                        "adminUids" to listOf(uid),
                        "memberUids" to listOf(uid),
                        "encryptionAlgo" to "ECDH-P256+AES-256-GCM",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

                selfInboxRef.set(
                    mapOf(
                        "convId" to selfConvId,
                        "title" to "Notas Cifradas (Yo)",
                        "kind" to ConversationKind.SELF.name,
                        "memberUids" to listOf(uid),
                        "lastMessageCiphertext" to welcomeCipher.ciphertextBase64,
                        "lastMessageIv" to welcomeCipher.ivBase64,
                        "lastMessageType" to MessageType.TEXT.name,
                        "lastSenderUid" to uid,
                        "lastSenderName" to displayName,
                        "unreadCount" to 0L,
                        "e2eeVerified" to true,
                        "peerUid" to uid,
                        "peerPublicKeyBase64" to publicKeyBase64,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

                val msgId = sanitizeId("msg_welcome_${uid.take(8)}")
                selfConvRef.collection("messages").document(msgId).set(
                    mapOf(
                        "convId" to selfConvId,
                        "senderUid" to uid,
                        "senderName" to displayName,
                        "memberUids" to listOf(uid),
                        "messageType" to MessageType.TEXT.name,
                        "ciphertextBase64" to welcomeCipher.ciphertextBase64,
                        "ivBase64" to welcomeCipher.ivBase64,
                        "encryptionAlgo" to "ECDH-P256+AES-256-GCM",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            seedDefaultSoundStickersIfNeeded(uid, displayName)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    private suspend fun seedDefaultSoundStickersIfNeeded(uid: String, displayName: String) {
        val existing = db.collection("stickers")
            .whereEqualTo("creatorUid", uid)
            .limit(1)
            .get()
            .await()
        if (!existing.isEmpty) return

        val defaults = listOf(
            SoundSticker(
                creatorUid = uid,
                creatorName = displayName,
                title = "¡Hola Pulsar!",
                emoji = "👋",
                bgHex = "#00E676",
                motion = StickerMotion.BOUNCE.name,
                soundType = StickerSoundType.SYNTH_CHIME.name,
                durationMs = 3000L,
                publicPack = true
            ),
            SoundSticker(
                creatorUid = uid,
                creatorName = displayName,
                title = "Jajaja Turbo",
                emoji = "😂",
                bgHex = "#FFB300",
                motion = StickerMotion.SHAKE.name,
                soundType = StickerSoundType.SYNTH_LAUGH.name,
                durationMs = 4500L,
                publicPack = true
            ),
            SoundSticker(
                creatorUid = uid,
                creatorName = displayName,
                title = "Fuego Total",
                emoji = "🔥",
                bgHex = "#FF5722",
                motion = StickerMotion.PULSE.name,
                soundType = StickerSoundType.SYNTH_LASER.name,
                durationMs = 4000L,
                publicPack = true
            ),
            SoundSticker(
                creatorUid = uid,
                creatorName = displayName,
                title = "Festejo VIP",
                emoji = "🎉",
                bgHex = "#7C4DFF",
                motion = StickerMotion.SPIN.name,
                soundType = StickerSoundType.SYNTH_APPLAUSE.name,
                durationMs = 6000L,
                publicPack = true
            ),
            SoundSticker(
                creatorUid = uid,
                creatorName = displayName,
                title = "Alerta Máxima",
                emoji = "🚨",
                bgHex = "#FF1744",
                motion = StickerMotion.SHAKE.name,
                soundType = StickerSoundType.SYNTH_ALERT.name,
                durationMs = 5000L,
                publicPack = true
            ),
            SoundSticker(
                creatorUid = uid,
                creatorName = displayName,
                title = "Modo Chill 20s",
                emoji = "🎧",
                bgHex = "#00BFA5",
                motion = StickerMotion.NEON_WAVE.name,
                soundType = StickerSoundType.SYNTH_CHILL.name,
                durationMs = MAX_STICKER_DURATION_MS,
                publicPack = true
            )
        )

        defaults.forEachIndexed { idx, s ->
            val sid = sanitizeId("stk_${uid.take(8)}_$idx")
            db.collection("stickers").document(sid).set(
                mapOf(
                    "creatorUid" to uid,
                    "creatorName" to displayName,
                    "title" to s.title,
                    "emoji" to s.emoji,
                    "imageBase64" to "",
                    "bgHex" to s.bgHex,
                    "motion" to s.motion,
                    "soundType" to s.soundType,
                    "audioBase64" to "",
                    "durationMs" to s.durationMs.coerceIn(500L, MAX_STICKER_DURATION_MS),
                    "publicPack" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    // --- REALTIME STREAMS ---

    fun observeAccount(uid: String): Flow<UserAccount?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { it.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fe = unwrapFirestoreException(error)
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fe ?: error, OperationType.GET, "users/$uid")
                }
                throw error
            }

    fun observeContacts(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "user_profiles"
        emitAll(
            db.collection(path)
                .whereEqualTo("discoverable", true)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .catch { error ->
                    val fe = unwrapFirestoreException(error)
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeInbox(uid: String): Flow<List<DecryptedInboxItem>> {
        val path = "users/$uid/inbox"
        val myPub = crypto.getPublicKeyBase64(uid)
        return db.collection("users").document(uid).collection("inbox")
            .limit(50)
            .snapshots()
            .map { snap ->
                snap.toObjects(InboxEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    .map { entry ->
                        val preview = decryptInboxPreview(uid, entry)
                        val safety = if (entry.peerPublicKeyBase64.isNotBlank()) {
                            crypto.computeSharedSafetyNumber(myPub, entry.peerPublicKeyBase64)
                        } else {
                            crypto.computePublicKeyFingerprint(myPub)
                        }
                        DecryptedInboxItem(entry, preview, safety)
                    }
            }
            .catch { error ->
                val fe = unwrapFirestoreException(error)
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fe ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    private suspend fun decryptInboxPreview(uid: String, entry: InboxEntry): String {
        val msgType = MessageType.fromRaw(entry.lastMessageType)
        if (msgType == MessageType.STICKER) {
            return "🎵 Sticker animado con sonido"
        }
        if (entry.lastMessageCiphertext.isBlank()) return "Chat cifrado E2EE"
        val key = resolveConversationKey(uid, entry.convId, ConversationKind.fromRaw(entry.kind), entry.peerPublicKeyBase64)
        return if (key != null) {
            crypto.decryptText(entry.lastMessageCiphertext, entry.lastMessageIv, key)
                ?: "🔒 Mensaje cifrado"
        } else {
            "🔒 Mensaje cifrado"
        }
    }

    private suspend fun resolveConversationKey(
        uid: String,
        convId: String,
        kind: ConversationKind,
        peerPublicKeyBase64: String
    ): SecretKey? {
        if (kind == ConversationKind.GROUP) {
            crypto.getCachedGroupRoomKey(convId)?.let { return it }
            return try {
                val envSnap = db.collection("conversations").document(convId)
                    .collection("key_envelopes").document(uid)
                    .get()
                    .await()
                val env = envSnap.toObject(KeyEnvelope::class.java) ?: return null
                val rawKey = crypto.unwrapRoomKey(
                    myUid = uid,
                    senderPublicKeyBase64 = env.senderPublicKeyBase64,
                    wrappedKeyBase64 = env.wrappedKeyBase64,
                    ivBase64 = env.ivBase64
                ) ?: return null
                crypto.cacheGroupRoomKey(convId, rawKey)
                SecretKeySpec(rawKey, "AES")
            } catch (_: Exception) {
                null
            }
        }
        val targetPub = peerPublicKeyBase64.ifBlank { crypto.getPublicKeyBase64(uid) }
        return try {
            crypto.derivePairwiseAesKey(uid, targetPub)
        } catch (_: Exception) {
            null
        }
    }

    fun observeConversation(convId: String): Flow<Conversation?> =
        db.collection("conversations").document(convId)
            .snapshots()
            .map { it.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fe = unwrapFirestoreException(error)
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser != null) {
                    handleFirestoreError(fe ?: error, OperationType.GET, "conversations/$convId")
                }
                throw error
            }

    fun observeMessages(
        convId: String,
        uid: String,
        kind: ConversationKind,
        peerPublicKeyBase64: String
    ): Flow<List<DecryptedMessageItem>> {
        val path = "conversations/$convId/messages"
        return db.collection("conversations").document(convId)
            .collection("messages")
            .whereArrayContains("memberUids", uid)
            .limit(100)
            .snapshots()
            .map { snap ->
                val key = resolveConversationKey(uid, convId, kind, peerPublicKeyBase64)
                snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt ?: it.updatedAt ?: Timestamp(0, 0) }
                    .map { msg ->
                        val plain = if (key != null && msg.ciphertextBase64.isNotBlank()) {
                            crypto.decryptText(msg.ciphertextBase64, msg.ivBase64, key)
                                ?: "🔒 Contenido cifrado"
                        } else {
                            msg.stickerTitle ?: "🔒 Mensaje cifrado"
                        }
                        DecryptedMessageItem(msg, plain)
                    }
            }
            .catch { error ->
                val fe = unwrapFirestoreException(error)
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fe ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    fun observeStickers(uid: String): Flow<List<SoundSticker>> {
        val myFlow = db.collection("stickers")
            .whereEqualTo("creatorUid", uid)
            .limit(50)
            .snapshots()
            .map { it.toObjects(SoundSticker::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

        val publicFlow = db.collection("stickers")
            .whereEqualTo("publicPack", true)
            .limit(50)
            .snapshots()
            .map { it.toObjects(SoundSticker::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

        return combine(myFlow, publicFlow) { mine, pub ->
            (mine + pub)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt ?: it.updatedAt ?: Timestamp(0, 0) }
        }.catch { error ->
            val fe = unwrapFirestoreException(error)
            if (fe == null && error is CancellationException) throw error
            if (auth.currentUser?.uid == uid) {
                handleFirestoreError(fe ?: error, OperationType.LIST, "stickers")
            }
            throw error
        }
    }

    fun observeStatuses(uid: String): Flow<List<StatusUpdate>> =
        db.collection("statuses")
            .whereEqualTo("active", true)
            .limit(50)
            .snapshots()
            .map { snap ->
                snap.toObjects(StatusUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: it.updatedAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fe = unwrapFirestoreException(error)
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fe ?: error, OperationType.LIST, "statuses")
                }
                throw error
            }

    fun observeCalls(uid: String): Flow<List<CallSignal>> =
        db.collection("calls")
            .whereArrayContains("participantUids", uid)
            .limit(30)
            .snapshots()
            .map { snap ->
                snap.toObjects(CallSignal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: it.updatedAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fe = unwrapFirestoreException(error)
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fe ?: error, OperationType.LIST, "calls")
                }
                throw error
            }

    // --- CONVERSATIONS & MESSAGING ---

    suspend fun startDirectChat(peer: UserProfile): Result<InboxEntry> {
        var path = "conversations"
        return try {
            val uid = requireUserId()
            val myName = (auth.currentUser?.displayName ?: "Usuario Pulsar").trim().take(60).ifBlank { "Usuario Pulsar" }
            val myPub = crypto.getPublicKeyBase64(uid)
            val isSelf = peer.uid == uid
            val convId = if (isSelf) {
                sanitizeId("self_$uid")
            } else {
                val sorted = listOf(uid, peer.uid).sorted()
                sanitizeId("dm_${sorted[0].take(20)}_${sorted[1].take(20)}")
            }
            path = "conversations/$convId"

            val convRef = db.collection("conversations").document(convId)
            val convSnap = convRef.get().await()
            val kind = if (isSelf) ConversationKind.SELF else ConversationKind.DIRECT
            val memberUids = if (isSelf) listOf(uid) else listOf(uid, peer.uid)
            val titleForMe = if (isSelf) "Notas Cifradas (Yo)" else peer.displayName.take(80)

            if (!convSnap.exists()) {
                convRef.set(
                    mapOf(
                        "kind" to kind.name,
                        "title" to titleForMe,
                        "description" to "Chat cifrado ECDH + AES-256-GCM",
                        "creatorUid" to uid,
                        "adminUids" to listOf(uid),
                        "memberUids" to memberUids,
                        "encryptionAlgo" to "ECDH-P256+AES-256-GCM",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val key = crypto.derivePairwiseAesKey(uid, peer.publicKeyBase64.ifBlank { myPub })
            val introEnc = crypto.encryptText("Sesión cifrada de extremo a extremo iniciada.", key)

            val myInboxRef = db.collection("users").document(uid).collection("inbox").document(convId)
            if (!myInboxRef.get().await().exists()) {
                myInboxRef.set(
                    mapOf(
                        "convId" to convId,
                        "title" to titleForMe,
                        "kind" to kind.name,
                        "memberUids" to memberUids,
                        "lastMessageCiphertext" to introEnc.ciphertextBase64,
                        "lastMessageIv" to introEnc.ivBase64,
                        "lastMessageType" to MessageType.TEXT.name,
                        "lastSenderUid" to uid,
                        "lastSenderName" to myName,
                        "unreadCount" to 0L,
                        "e2eeVerified" to true,
                        "peerUid" to peer.uid,
                        "peerPublicKeyBase64" to peer.publicKeyBase64,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            if (!isSelf) {
                val peerInboxRef = db.collection("users").document(peer.uid).collection("inbox").document(convId)
                if (!peerInboxRef.get().await().exists()) {
                    peerInboxRef.set(
                        mapOf(
                            "convId" to convId,
                            "title" to myName.take(80),
                            "kind" to kind.name,
                            "memberUids" to memberUids,
                            "lastMessageCiphertext" to introEnc.ciphertextBase64,
                            "lastMessageIv" to introEnc.ivBase64,
                            "lastMessageType" to MessageType.TEXT.name,
                            "lastSenderUid" to uid,
                            "lastSenderName" to myName,
                            "unreadCount" to 1L,
                            "e2eeVerified" to true,
                            "peerUid" to uid,
                            "peerPublicKeyBase64" to myPub,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val finalEntry = myInboxRef.get().await()
                .toObject(InboxEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: InboxEntry(
                    convId = convId,
                    title = titleForMe,
                    kind = kind.name,
                    memberUids = memberUids,
                    peerUid = peer.uid,
                    peerPublicKeyBase64 = peer.publicKeyBase64
                )
            Result.success(finalEntry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(
        title: String,
        description: String,
        selectedMembers: List<UserProfile>
    ): Result<InboxEntry> {
        val cleanTitle = title.trim().take(80)
        require(cleanTitle.isNotEmpty()) { "El nombre del grupo es obligatorio" }
        var path = "conversations"
        return try {
            val uid = requireUserId()
            val myName = (auth.currentUser?.displayName ?: "Usuario Pulsar").trim().take(60).ifBlank { "Usuario Pulsar" }
            val myPub = crypto.getPublicKeyBase64(uid)
            val convId = sanitizeId("grp_${UUID.randomUUID().toString().replace("-", "").take(16)}")
            path = "conversations/$convId"

            val memberMap = linkedMapOf<String, String>()
            memberMap[uid] = myPub
            selectedMembers.take(49).forEach { profile ->
                if (profile.uid.isNotBlank() && profile.publicKeyBase64.isNotBlank()) {
                    memberMap[profile.uid] = profile.publicKeyBase64
                }
            }
            val memberUids = memberMap.keys.toList()

            val convRef = db.collection("conversations").document(convId)
            convRef.set(
                mapOf(
                    "kind" to ConversationKind.GROUP.name,
                    "title" to cleanTitle,
                    "description" to description.trim().take(200),
                    "creatorUid" to uid,
                    "adminUids" to listOf(uid),
                    "memberUids" to memberUids,
                    "encryptionAlgo" to "ECDH-P256+AES-256-GCM",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Generate AES-256 group room key and distribute ECDH-wrapped envelopes
            val roomKeyBytes = crypto.generateRandomRoomKey()
            crypto.cacheGroupRoomKey(convId, roomKeyBytes)
            val roomKey = SecretKeySpec(roomKeyBytes, "AES")

            for ((memberUid, memberPub) in memberMap) {
                val wrapped = crypto.wrapRoomKeyForPeer(uid, memberPub, roomKeyBytes)
                convRef.collection("key_envelopes").document(memberUid).set(
                    mapOf(
                        "convId" to convId,
                        "memberUid" to memberUid,
                        "senderUid" to uid,
                        "senderPublicKeyBase64" to myPub,
                        "wrappedKeyBase64" to wrapped.ciphertextBase64,
                        "ivBase64" to wrapped.ivBase64,
                        "memberUids" to memberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val welcomeEnc = crypto.encryptText("Grupo \"$cleanTitle\" creado con cifrado E2EE.", roomKey)
            val msgId = sanitizeId("msg_${System.currentTimeMillis()}")
            convRef.collection("messages").document(msgId).set(
                mapOf(
                    "convId" to convId,
                    "senderUid" to uid,
                    "senderName" to myName,
                    "memberUids" to memberUids,
                    "messageType" to MessageType.TEXT.name,
                    "ciphertextBase64" to welcomeEnc.ciphertextBase64,
                    "ivBase64" to welcomeEnc.ivBase64,
                    "encryptionAlgo" to "ECDH-P256+AES-256-GCM",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Fan-out to every member's inbox
            for (memberUid in memberUids) {
                db.collection("users").document(memberUid).collection("inbox").document(convId).set(
                    mapOf(
                        "convId" to convId,
                        "title" to cleanTitle,
                        "kind" to ConversationKind.GROUP.name,
                        "memberUids" to memberUids,
                        "lastMessageCiphertext" to welcomeEnc.ciphertextBase64,
                        "lastMessageIv" to welcomeEnc.ivBase64,
                        "lastMessageType" to MessageType.TEXT.name,
                        "lastSenderUid" to uid,
                        "lastSenderName" to myName,
                        "unreadCount" to if (memberUid == uid) 0L else 1L,
                        "e2eeVerified" to true,
                        "peerUid" to "",
                        "peerPublicKeyBase64" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val createdEntry = InboxEntry(
                convId = convId,
                title = cleanTitle,
                kind = ConversationKind.GROUP.name,
                memberUids = memberUids,
                lastMessageCiphertext = welcomeEnc.ciphertextBase64,
                lastMessageIv = welcomeEnc.ivBase64,
                lastSenderUid = uid,
                lastSenderName = myName
            )
            Result.success(createdEntry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMemberToGroup(convId: String, newMember: UserProfile): Result<Unit> {
        val path = "conversations/$convId"
        return try {
            val uid = requireUserId()
            val convRef = db.collection("conversations").document(convId)
            val conv = convRef.get().await().toObject(Conversation::class.java)
                ?: return Result.failure(IllegalStateException("Conversación no encontrada"))
            if (conv.memberUids.contains(newMember.uid)) return Result.success(Unit)
            if (conv.memberUids.size >= 50) return Result.failure(IllegalArgumentException("Máximo 50 miembros"))

            val updatedMembers = conv.memberUids + newMember.uid
            val myPub = crypto.getPublicKeyBase64(uid)
            val roomKey = resolveConversationKey(uid, convId, ConversationKind.GROUP, "")
                ?: SecretKeySpec(crypto.generateRandomRoomKey(), "AES")
            val wrapped = crypto.wrapRoomKeyForPeer(uid, newMember.publicKeyBase64, roomKey.encoded)

            convRef.update(
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            convRef.collection("key_envelopes").document(newMember.uid).set(
                mapOf(
                    "convId" to convId,
                    "memberUid" to newMember.uid,
                    "senderUid" to uid,
                    "senderPublicKeyBase64" to myPub,
                    "wrappedKeyBase64" to wrapped.ciphertextBase64,
                    "ivBase64" to wrapped.ivBase64,
                    "memberUids" to updatedMembers,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val myName = (auth.currentUser?.displayName ?: "Admin").take(60)
            val noticeEnc = crypto.encryptText("${newMember.displayName} se unió al grupo.", roomKey)
            db.collection("users").document(newMember.uid).collection("inbox").document(convId).set(
                mapOf(
                    "convId" to convId,
                    "title" to conv.title,
                    "kind" to ConversationKind.GROUP.name,
                    "memberUids" to updatedMembers,
                    "lastMessageCiphertext" to noticeEnc.ciphertextBase64,
                    "lastMessageIv" to noticeEnc.ivBase64,
                    "lastMessageType" to MessageType.TEXT.name,
                    "lastSenderUid" to uid,
                    "lastSenderName" to myName,
                    "unreadCount" to 1L,
                    "e2eeVerified" to true,
                    "peerUid" to "",
                    "peerPublicKeyBase64" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendTextMessage(
        inbox: InboxEntry,
        plaintext: String
    ): Result<Unit> {
        val cleanText = plaintext.trim()
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("Mensaje vacío"))
        val path = "conversations/${inbox.convId}/messages"
        return try {
            val uid = requireUserId()
            val myName = (auth.currentUser?.displayName ?: "Usuario Pulsar").trim().take(60).ifBlank { "Usuario Pulsar" }
            val kind = ConversationKind.fromRaw(inbox.kind)
            val key = resolveConversationKey(uid, inbox.convId, kind, inbox.peerPublicKeyBase64)
                ?: return Result.failure(IllegalStateException("Clave E2EE no disponible"))

            val encrypted = crypto.encryptText(cleanText.take(2000), key)
            val msgId = sanitizeId("msg_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}")
            val convRef = db.collection("conversations").document(inbox.convId)

            val convDoc = convRef.get().await().toObject(Conversation::class.java)
            val members = convDoc?.memberUids?.ifEmpty { inbox.memberUids } ?: inbox.memberUids

            convRef.collection("messages").document(msgId).set(
                mapOf(
                    "convId" to inbox.convId,
                    "senderUid" to uid,
                    "senderName" to myName,
                    "memberUids" to members,
                    "messageType" to MessageType.TEXT.name,
                    "ciphertextBase64" to encrypted.ciphertextBase64,
                    "ivBase64" to encrypted.ivBase64,
                    "encryptionAlgo" to "ECDH-P256+AES-256-GCM",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            convRef.update(mapOf("updatedAt" to FieldValue.serverTimestamp())).await()

            fanOutInboxUpdate(
                convId = inbox.convId,
                title = inbox.title,
                kind = kind,
                members = members,
                senderUid = uid,
                senderName = myName,
                ciphertext = encrypted.ciphertextBase64,
                iv = encrypted.ivBase64,
                msgType = MessageType.TEXT,
                peerPublicKeyBase64 = inbox.peerPublicKeyBase64
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendStickerMessage(
        inbox: InboxEntry,
        sticker: SoundSticker
    ): Result<Unit> {
        val cappedDuration = sticker.durationMs.coerceIn(500L, MAX_STICKER_DURATION_MS)
        val path = "conversations/${inbox.convId}/messages"
        return try {
            val uid = requireUserId()
            val myName = (auth.currentUser?.displayName ?: "Usuario Pulsar").trim().take(60).ifBlank { "Usuario Pulsar" }
            val kind = ConversationKind.fromRaw(inbox.kind)
            val key = resolveConversationKey(uid, inbox.convId, kind, inbox.peerPublicKeyBase64)
                ?: return Result.failure(IllegalStateException("Clave E2EE no disponible"))

            val encrypted = crypto.encryptText("🎵 ${sticker.title}", key)
            val msgId = sanitizeId("stk_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}")
            val convRef = db.collection("conversations").document(inbox.convId)
            val convDoc = convRef.get().await().toObject(Conversation::class.java)
            val members = convDoc?.memberUids?.ifEmpty { inbox.memberUids } ?: inbox.memberUids

            val payload = mapOf(
                "convId" to inbox.convId,
                "senderUid" to uid,
                "senderName" to myName,
                "memberUids" to members,
                "messageType" to MessageType.STICKER.name,
                "ciphertextBase64" to encrypted.ciphertextBase64,
                "ivBase64" to encrypted.ivBase64,
                "encryptionAlgo" to "ECDH-P256+AES-256-GCM",
                "stickerId" to sticker.id,
                "stickerTitle" to sticker.title.take(60),
                "stickerEmoji" to sticker.emoji.take(16),
                "stickerImageBase64" to sticker.imageBase64.take(120000),
                "stickerMotion" to sticker.motion.take(24),
                "stickerSoundType" to sticker.soundType.take(24),
                "stickerAudioBase64" to sticker.audioBase64.take(180000),
                "stickerDurationMs" to cappedDuration,
                "stickerBgHex" to sticker.bgHex.take(12),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            convRef.collection("messages").document(msgId).set(payload).await()
            convRef.update(mapOf("updatedAt" to FieldValue.serverTimestamp())).await()

            fanOutInboxUpdate(
                convId = inbox.convId,
                title = inbox.title,
                kind = kind,
                members = members,
                senderUid = uid,
                senderName = myName,
                ciphertext = encrypted.ciphertextBase64,
                iv = encrypted.ivBase64,
                msgType = MessageType.STICKER,
                peerPublicKeyBase64 = inbox.peerPublicKeyBase64
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun fanOutInboxUpdate(
        convId: String,
        title: String,
        kind: ConversationKind,
        members: List<String>,
        senderUid: String,
        senderName: String,
        ciphertext: String,
        iv: String,
        msgType: MessageType,
        peerPublicKeyBase64: String
    ) {
        val myPub = crypto.getPublicKeyBase64(senderUid)
        for (memberUid in members) {
            val ref = db.collection("users").document(memberUid).collection("inbox").document(convId)
            val snap = ref.get().await()
            if (snap.exists()) {
                val updateMap = mutableMapOf<String, Any>(
                    "lastMessageCiphertext" to ciphertext,
                    "lastMessageIv" to iv,
                    "lastMessageType" to msgType.name,
                    "lastSenderUid" to senderUid,
                    "lastSenderName" to senderName,
                    "unreadCount" to if (memberUid == senderUid) 0L else FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (memberUid != senderUid && kind == ConversationKind.DIRECT) {
                    updateMap["peerPublicKeyBase64"] = myPub
                }
                ref.update(updateMap).await()
            } else {
                val entryTitle = if (kind == ConversationKind.DIRECT && memberUid != senderUid) senderName else title
                ref.set(
                    mapOf(
                        "convId" to convId,
                        "title" to entryTitle.take(80),
                        "kind" to kind.name,
                        "memberUids" to members,
                        "lastMessageCiphertext" to ciphertext,
                        "lastMessageIv" to iv,
                        "lastMessageType" to msgType.name,
                        "lastSenderUid" to senderUid,
                        "lastSenderName" to senderName,
                        "unreadCount" to if (memberUid == senderUid) 0L else 1L,
                        "e2eeVerified" to true,
                        "peerUid" to if (kind == ConversationKind.DIRECT && memberUid != senderUid) senderUid else "",
                        "peerPublicKeyBase64" to if (kind == ConversationKind.DIRECT && memberUid != senderUid) myPub else peerPublicKeyBase64,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun markConversationRead(convId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid/inbox/$convId"
        return try {
            db.collection("users").document(uid).collection("inbox").document(convId)
                .update(
                    mapOf(
                        "unreadCount" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- SOUND STICKERS (MAX 20 SECONDS = 20000ms) ---

    suspend fun createSoundSticker(
        title: String,
        emoji: String,
        imageBase64: String,
        bgHex: String,
        motion: StickerMotion,
        soundType: StickerSoundType,
        audioBase64: String,
        durationMs: Long,
        publicPack: Boolean
    ): Result<SoundSticker> {
        val cleanTitle = title.trim().take(60)
        require(cleanTitle.isNotEmpty()) { "El nombre del sticker es obligatorio" }
        require(durationMs in 500L..MAX_STICKER_DURATION_MS) {
            "La duración del sticker con sonido debe ser entre 0.5s y 20s máximo"
        }
        var path = "stickers"
        return try {
            val uid = requireUserId()
            val creatorName = (auth.currentUser?.displayName ?: "Usuario Pulsar").trim().take(60).ifBlank { "Usuario Pulsar" }
            val stickerId = sanitizeId("stk_${uid.take(8)}_${System.currentTimeMillis()}")
            path = "stickers/$stickerId"

            val payload = mapOf(
                "creatorUid" to uid,
                "creatorName" to creatorName,
                "title" to cleanTitle,
                "emoji" to emoji.take(16),
                "imageBase64" to imageBase64.take(120000),
                "bgHex" to bgHex.take(12),
                "motion" to motion.name,
                "soundType" to soundType.name,
                "audioBase64" to audioBase64.take(180000),
                "durationMs" to durationMs.coerceIn(500L, MAX_STICKER_DURATION_MS),
                "publicPack" to publicPack,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("stickers").document(stickerId).set(payload).await()
            Result.success(
                SoundSticker(
                    id = stickerId,
                    creatorUid = uid,
                    creatorName = creatorName,
                    title = cleanTitle,
                    emoji = emoji,
                    imageBase64 = imageBase64,
                    bgHex = bgHex,
                    motion = motion.name,
                    soundType = soundType.name,
                    audioBase64 = audioBase64,
                    durationMs = durationMs.coerceIn(500L, MAX_STICKER_DURATION_MS),
                    publicPack = publicPack
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSoundSticker(stickerId: String): Result<Unit> {
        val path = "stickers/$stickerId"
        return try {
            requireUserId()
            db.collection("stickers").document(stickerId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- STATUSES (ESTADOS 24H) ---

    suspend fun publishStatus(
        caption: String,
        bgHex: String,
        imageBase64: String? = null,
        sticker: SoundSticker? = null
    ): Result<Unit> {
        val cleanCaption = caption.trim().take(280)
        require(cleanCaption.isNotEmpty()) { "Escribe un texto para tu estado" }
        var path = "statuses"
        return try {
            val uid = requireUserId()
            val name = (auth.currentUser?.displayName ?: "Usuario Pulsar").trim().take(60).ifBlank { "Usuario Pulsar" }
            val statusId = sanitizeId("st_${uid.take(8)}_${System.currentTimeMillis()}")
            path = "statuses/$statusId"

            val payload = mutableMapOf<String, Any?>(
                "authorUid" to uid,
                "authorName" to name,
                "authorColorHex" to bgHex.take(12),
                "caption" to cleanCaption,
                "bgHex" to bgHex.take(12),
                "imageBase64" to imageBase64?.take(150000),
                "stickerEmoji" to sticker?.emoji?.take(16),
                "stickerMotion" to sticker?.motion?.take(24),
                "stickerSoundType" to sticker?.soundType?.take(24),
                "stickerDurationMs" to sticker?.durationMs?.coerceIn(500L, MAX_STICKER_DURATION_MS),
                "viewCount" to 0L,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.collection("statuses").document(statusId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementStatusView(statusId: String): Result<Unit> {
        val path = "statuses/$statusId"
        return try {
            requireUserId()
            db.collection("statuses").document(statusId).update(
                mapOf(
                    "viewCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- VOICE & VIDEO CALL SIGNALING ---

    suspend fun startCall(
        convId: String,
        calleeUid: String,
        calleeName: String,
        callType: CallType,
        e2eeFingerprint: String
    ): Result<CallSignal> {
        var path = "calls"
        return try {
            val uid = requireUserId()
            val callerName = (auth.currentUser?.displayName ?: "Usuario Pulsar").trim().take(60).ifBlank { "Usuario Pulsar" }
            val callId = sanitizeId("call_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}")
            path = "calls/$callId"

            val participants = listOf(uid, calleeUid.ifBlank { uid }).distinct()
            val payload = mapOf(
                "callerUid" to uid,
                "callerName" to callerName,
                "calleeUid" to calleeUid.ifBlank { uid },
                "calleeName" to calleeName.trim().take(60).ifBlank { "Participante" },
                "participantUids" to participants,
                "convId" to sanitizeId(convId),
                "callType" to callType.name,
                "status" to CallStatus.RINGING.name,
                "e2eeFingerprint" to e2eeFingerprint.take(64).ifBlank { "E2EE-SRTP" },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("calls").document(callId).set(payload).await()
            Result.success(
                CallSignal(
                    id = callId,
                    callerUid = uid,
                    callerName = callerName,
                    calleeUid = calleeUid.ifBlank { uid },
                    calleeName = calleeName,
                    participantUids = participants,
                    convId = sanitizeId(convId),
                    callType = callType.name,
                    status = CallStatus.RINGING.name,
                    e2eeFingerprint = e2eeFingerprint.ifBlank { "E2EE-SRTP" }
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallStatus(callId: String, status: CallStatus): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            db.collection("calls").document(callId).update(
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- SETTINGS & PROFILE UPDATES ---

    suspend fun updateProfile(displayName: String, handle: String, about: String): Result<Unit> {
        val cleanName = displayName.trim().take(60)
        val cleanHandle = handle.trim().let { if (it.startsWith("@")) it else "@$it" }.take(40)
        require(cleanName.isNotEmpty() && cleanHandle.length >= 2) { "Nombre o usuario inválido" }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sin sesión"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("user_profiles").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "about" to about.trim().take(160),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "user_profiles/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateThemeAndNotificationPrefs(darkMode: DarkModeOption, notificationsEnabled: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "darkMode" to darkMode.name,
                    "notificationsEnabled" to notificationsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
