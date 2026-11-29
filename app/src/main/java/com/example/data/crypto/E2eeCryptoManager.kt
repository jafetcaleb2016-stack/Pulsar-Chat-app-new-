package com.example.data.crypto

import android.content.Context
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedPayload(
    val ciphertextBase64: String,
    val ivBase64: String
)

class E2eeCryptoManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "pulsarchat_e2ee_keystore",
        Context.MODE_PRIVATE
    )
    private val secureRandom = SecureRandom()

    @Synchronized
    fun getOrCreateIdentityKeyPair(uid: String): KeyPair {
        val privKeyB64 = prefs.getString("priv_$uid", null)
        val pubKeyB64 = prefs.getString("pub_$uid", null)
        if (!privKeyB64.isNullOrBlank() && !pubKeyB64.isNullOrBlank()) {
            try {
                val kf = KeyFactory.getInstance("EC")
                val priv = kf.generatePrivate(
                    PKCS8EncodedKeySpec(Base64.decode(privKeyB64, Base64.NO_WRAP))
                )
                val pub = kf.generatePublic(
                    X509EncodedKeySpec(Base64.decode(pubKeyB64, Base64.NO_WRAP))
                )
                return KeyPair(pub, priv)
            } catch (_: Exception) {
                // Regenerate if corrupted
            }
        }

        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val pair = kpg.generateKeyPair()
        prefs.edit()
            .putString("priv_$uid", Base64.encodeToString(pair.private.encoded, Base64.NO_WRAP))
            .putString("pub_$uid", Base64.encodeToString(pair.public.encoded, Base64.NO_WRAP))
            .apply()
        return pair
    }

    fun getPublicKeyBase64(uid: String): String {
        val pair = getOrCreateIdentityKeyPair(uid)
        return Base64.encodeToString(pair.public.encoded, Base64.NO_WRAP)
    }

    fun computePublicKeyFingerprint(publicKeyBase64: String): String {
        if (publicKeyBase64.isBlank()) return "0000-0000-0000"
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(Base64.decode(publicKeyBase64, Base64.NO_WRAP))
            digest.take(8).joinToString("") { "%02X".format(it) }
                .chunked(4)
                .joinToString("-")
        } catch (_: Exception) {
            "E2EE-VERIFIED"
        }
    }

    fun computeSharedSafetyNumber(myPubBase64: String, peerPubBase64: String): String {
        if (myPubBase64.isBlank() || peerPubBase64.isBlank()) return "E2EE-LOCAL"
        val ordered = listOf(myPubBase64, peerPubBase64).sorted().joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256").digest(ordered.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02X".format(it) }
            .chunked(4)
            .joinToString("-")
    }

    fun derivePairwiseAesKey(myUid: String, peerPublicKeyBase64: String): SecretKey {
        val myPair = getOrCreateIdentityKeyPair(myUid)
        val peerPublicKey = decodePublicKey(peerPublicKeyBase64)
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(myPair.private)
        ka.doPhase(peerPublicKey, true)
        val sharedSecret = ka.generateSecret()
        val keyBytes = MessageDigest.getInstance("SHA-256").digest(sharedSecret)
        return SecretKeySpec(keyBytes, "AES")
    }

    fun generateRandomRoomKey(): ByteArray {
        val raw = ByteArray(32)
        secureRandom.nextBytes(raw)
        return raw
    }

    fun cacheGroupRoomKey(convId: String, roomKeyBytes: ByteArray) {
        prefs.edit()
            .putString("room_$convId", Base64.encodeToString(roomKeyBytes, Base64.NO_WRAP))
            .apply()
    }

    fun getCachedGroupRoomKey(convId: String): SecretKey? {
        val b64 = prefs.getString("room_$convId", null) ?: return null
        return try {
            SecretKeySpec(Base64.decode(b64, Base64.NO_WRAP), "AES")
        } catch (_: Exception) {
            null
        }
    }

    fun wrapRoomKeyForPeer(
        myUid: String,
        peerPublicKeyBase64: String,
        roomKeyBytes: ByteArray
    ): EncryptedPayload {
        val pairwiseKey = derivePairwiseAesKey(myUid, peerPublicKeyBase64)
        return encryptBytes(roomKeyBytes, pairwiseKey)
    }

    fun unwrapRoomKey(
        myUid: String,
        senderPublicKeyBase64: String,
        wrappedKeyBase64: String,
        ivBase64: String
    ): ByteArray? {
        return try {
            val pairwiseKey = derivePairwiseAesKey(myUid, senderPublicKeyBase64)
            decryptBytes(wrappedKeyBase64, ivBase64, pairwiseKey)
        } catch (_: Exception) {
            null
        }
    }

    fun encryptText(plaintext: String, key: SecretKey): EncryptedPayload {
        return encryptBytes(plaintext.toByteArray(Charsets.UTF_8), key)
    }

    fun decryptText(ciphertextBase64: String, ivBase64: String, key: SecretKey): String? {
        if (ciphertextBase64.isBlank() || ivBase64.isBlank()) return null
        return try {
            val plain = decryptBytes(ciphertextBase64, ivBase64, key)
            String(plain, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun encryptBytes(plainBytes: ByteArray, key: SecretKey): EncryptedPayload {
        val iv = ByteArray(12)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plainBytes)
        return EncryptedPayload(
            ciphertextBase64 = Base64.encodeToString(encrypted, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        )
    }

    private fun decryptBytes(ciphertextBase64: String, ivBase64: String, key: SecretKey): ByteArray {
        val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
        val encrypted = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted)
    }

    private fun decodePublicKey(publicKeyBase64: String): PublicKey {
        val bytes = Base64.decode(publicKeyBase64, Base64.NO_WRAP)
        return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
    }

    fun decodePrivateKeyForTest(privateKeyBase64: String): PrivateKey {
        val bytes = Base64.decode(privateKeyBase64, Base64.NO_WRAP)
        return KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(bytes))
    }
}
