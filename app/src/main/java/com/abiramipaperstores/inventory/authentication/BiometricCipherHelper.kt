package com.abiramipaperstores.inventory.authentication

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Helper class to manage Android Keystore keys and Ciphers for Biometric authentication.
 * Ensures that the cryptographic key is only accessible after a successful biometric prompt.
 */
object BiometricCipherHelper {
    private const val KEY_ALIAS_PREFIX = "aps_stock_bio_key_"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "${KeyProperties.KEY_ALGORITHM_AES}/${KeyProperties.BLOCK_MODE_GCM}/${KeyProperties.ENCRYPTION_PADDING_NONE}"

    private fun getKeyAlias(uid: String): String = "$KEY_ALIAS_PREFIX$uid"

    private fun getSecretKey(uid: String): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val alias = getKeyAlias(uid)
        
        return if (keyStore.containsAlias(alias)) {
            keyStore.getKey(alias, null) as SecretKey
        } else {
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true) // CRITICAL: Requires biometric
                .setInvalidatedByBiometricEnrollment(true) // Invalidate if new fingerprints added
                .build()
            
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        }
    }

    fun getEncryptCipher(uid: String): Cipher {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getSecretKey(uid))
        return cipher
    }

    fun getDecryptCipher(uid: String, iv: ByteArray): Cipher {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.DECRYPT_MODE, getSecretKey(uid), spec)
        return cipher
    }
    
    fun deleteKey(uid: String) {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        keyStore.deleteEntry(getKeyAlias(uid))
    }
}
