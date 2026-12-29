package com.popcorn.live.licv3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class LicV3DecryptionTest {
    private val key = "K".repeat(32)
    private val iv = "I".repeat(16)

    // Independent OpenSSL fixture for a UTF-8 message spanning two blocks.
    private val encrypted = "3dc12f4ad8c93c6f484fe3b012a626d9233c2b62985bfd3852015812d7a90029"

    @Test
    fun decryptsHexToUtf8() {
        assertEquals("""{"message":"Séance locale"}""", decryptLicV3(encrypted, key, iv))
    }

    @Test
    fun trimsWhitespaceAndIgnoresTheLastUnpairedHexDigit() {
        assertEquals("""{"message":"Séance locale"}""", decryptLicV3(" \n${encrypted}f\r\n", key, iv))
    }

    @Test
    fun rejectsMissingConfigurationAndInvalidCiphertext() {
        assertThrows(IllegalStateException::class.java) { decryptLicV3(encrypted, "", iv) }
        assertThrows(IllegalStateException::class.java) { decryptLicV3(encrypted, key, "") }
        assertThrows(IllegalStateException::class.java) { decryptLicV3("", key, iv) }
        assertThrows(IllegalStateException::class.java) { decryptLicV3("01", key, iv) }
    }

    @Test
    fun doesNotExposeThePayloadOrKeyInErrors() {
        val error = assertThrows(IllegalStateException::class.java) {
            decryptLicV3("invalid-hexadecimal-input", key, iv)
        }
        assertEquals("Réponse hexadécimale ou clé licV3 invalide", error.message)
        assertNull(error.cause)
    }
}
