package com.rvh.vpn.core

import android.content.Context
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores a single VPN profile encrypted with an Android Keystore AES-256 key.
 *
 * The IV is stored alongside the ciphertext; the authentication tag is
 * included by GCM in the ciphertext output. The key itself never leaves
 * Android Keystore.
 */
class ProfileVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    fun save(profile: VpnProfile) {
        val validation = profile.validate()
        require(validation.isValid) {
            validation.errors.firstOrNull() ?: "Invalid VPN profile."
        }

        val plaintext = encode(profile).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val ciphertext = cipher.doFinal(plaintext)
        val iv = cipher.iv ?: error("Encryption did not produce an IV.")

        val committed = prefs.edit()
            .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .putString(KEY_CIPHERTEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .commit()

        check(committed) { "Could not save the encrypted profile." }
    }

    @Synchronized
    fun load(): VpnProfile? {
        val encodedIv = prefs.getString(KEY_IV, null) ?: return null
        val encodedCiphertext = prefs.getString(KEY_CIPHERTEXT, null)
            ?: throw IllegalStateException("Saved profile data is incomplete.")

        return try {
            val iv = Base64.decode(encodedIv, Base64.NO_WRAP)
            val ciphertext = Base64.decode(encodedCiphertext, Base64.NO_WRAP)
            require(iv.size == GCM_IV_BYTES) { "Saved profile IV is invalid." }

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getExistingKey() ?: throw IllegalStateException("Encryption key is missing."),
                GCMParameterSpec(GCM_TAG_BITS, iv)
            )
            val plaintext = cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
            decode(plaintext)
        } catch (error: Exception) {
            throw IllegalStateException(
                "Could not decrypt the saved profile. It may be damaged or its key may have been invalidated.",
                error
            )
        }
    }

    @Synchronized
    fun clear() {
        val committed = prefs.edit().clear().commit()
        check(committed) { "Could not clear the saved profile." }
    }

    private fun getExistingKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        return (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }

        val generator = KeyGenerator.getInstance(
            android.security.keystore.KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER
        )
        val spec = android.security.keystore.KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                android.security.keystore.KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        generator.init(spec)
        return generator.generateKey()
    }

    private fun encode(profile: VpnProfile): String = JSONObject()
        .put("serverAddress", profile.serverAddress)
        .put("port", profile.port)
        .put("userId", profile.userId)
        .put("serverName", profile.serverName)
        .put("publicKey", profile.publicKey)
        .put("shortId", profile.shortId)
        .toString()

    private fun decode(json: String): VpnProfile {
        val objectValue = JSONObject(json)
        val profile = VpnProfile(
            serverAddress = objectValue.getString("serverAddress"),
            port = objectValue.getString("port"),
            userId = objectValue.getString("userId"),
            serverName = objectValue.getString("serverName"),
            publicKey = objectValue.getString("publicKey"),
            shortId = objectValue.getString("shortId")
        )
        val validation = profile.validate()
        check(validation.isValid) {
            validation.errors.firstOrNull() ?: "Saved profile is invalid."
        }
        return profile
    }

    private companion object {
        const val PREFS_NAME = "rvh_vpn_secure_profile"
        const val KEY_ALIAS = "rvh_vpn_profile_aes_gcm_v1"
        const val KEY_IV = "profile_iv"
        const val KEY_CIPHERTEXT = "profile_ciphertext"
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_BYTES = 12
        const val GCM_TAG_BITS = 128
    }
}
