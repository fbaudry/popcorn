package com.popcorn.live.licv3

import com.popcorn.live.BuildConfig
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

internal fun decryptLicV3(
    body: String,
    key: String = BuildConfig.ENCRYPTION_KEY_PHP,
    iv: String = BuildConfig.ENCRYPTION_IV_PHP,
): String {
    check(key.isNotBlank() && iv.isNotBlank()) { "Configuration licV3 manquante" }
    val hex = body.trim()
    try {
        // The Kotlin client ignores a final unpaired hex digit.
        val bytes = hex.dropLast(hex.length % 2).hexToByteArray()
        require(bytes.isNotEmpty())
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key.toByteArray(), "AES"), IvParameterSpec(iv.toByteArray()))
        return cipher.doFinal(bytes).decodeToString()
    } catch (_: GeneralSecurityException) {
        error("Déchiffrement licV3 impossible")
    } catch (_: IllegalArgumentException) {
        error("Réponse hexadécimale ou clé licV3 invalide")
    }
}
