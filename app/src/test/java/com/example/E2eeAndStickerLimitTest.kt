package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.crypto.E2eeCryptoManager
import com.example.data.model.MAX_STICKER_DURATION_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class E2eeAndStickerLimitTest {

    @Test
    fun e2eePairwiseAndGroupKeyWrappingRoundTrip() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val crypto = E2eeCryptoManager(context)

        val alicePub = crypto.getPublicKeyBase64("alice_test")
        val bobPub = crypto.getPublicKeyBase64("bob_test")

        val aliceKey = crypto.derivePairwiseAesKey("alice_test", bobPub)
        val bobKey = crypto.derivePairwiseAesKey("bob_test", alicePub)

        val secretMessage = "Hola Bob, este mensaje está cifrado con ECDH + AES-256-GCM"
        val encrypted = crypto.encryptText(secretMessage, aliceKey)
        val decrypted = crypto.decryptText(encrypted.ciphertextBase64, encrypted.ivBase64, bobKey)

        assertEquals(secretMessage, decrypted)

        // Group room key wrapping test
        val roomKey = crypto.generateRandomRoomKey()
        val wrapped = crypto.wrapRoomKeyForPeer("alice_test", bobPub, roomKey)
        val unwrapped = crypto.unwrapRoomKey("bob_test", alicePub, wrapped.ciphertextBase64, wrapped.ivBase64)
        assertNotNull(unwrapped)
        assertTrue(roomKey.contentEquals(unwrapped))
    }

    @Test
    fun stickerMaxDurationIsStrictly20Seconds() {
        assertEquals(20_000L, MAX_STICKER_DURATION_MS)
    }
}
