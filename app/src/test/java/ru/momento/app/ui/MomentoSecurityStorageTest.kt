package ru.momento.app.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MomentoSecurityStorageTest {
    @Test
    fun encryptedRoomPayloadRoundTripsWithTheSamePassphrase() {
        val source = "MOMENTO private room payload".toByteArray(Charsets.UTF_8)
        val encrypted = MomentoCrypto.encrypt(source, "correct horse battery staple")
        assertArrayEquals(source, MomentoCrypto.decrypt(encrypted, "correct horse battery staple"))
    }

    @Test
    fun encryptedPayloadCannotBeReadWithAnotherPassphrase() {
        val source = ByteArray(256) { it.toByte() }
        val encrypted = MomentoCrypto.encrypt(source, "first-passphrase")
        assertNull(MomentoCrypto.decrypt(encrypted, "second-passphrase"))
    }

    @Test
    fun authenticatedEncryptionRejectsCiphertextTampering() {
        val encrypted = MomentoCrypto.encrypt("shared room notes".toByteArray(), "room-secret")
        val damagedCiphertext = encrypted.first.copyOf().also { it[it.lastIndex / 2] = (it[it.lastIndex / 2].toInt() xor 1).toByte() }
        assertNull(MomentoCrypto.decrypt(damagedCiphertext to encrypted.second, "room-secret"))
    }

    @Test
    fun keyDerivationUsesSaltAndProduces256BitKeys() {
        val saltA = ByteArray(16) { it.toByte() }
        val saltB = ByteArray(16) { (it + 1).toByte() }
        val keyA = MomentoCrypto.deriveKey("same-passphrase", saltA)
        val keyB = MomentoCrypto.deriveKey("same-passphrase", saltB)
        assertEquals(32, keyA.size)
        assertNotEquals(keyA.toList(), keyB.toList())
    }
}
