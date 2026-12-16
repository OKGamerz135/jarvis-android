package dev.jarvis.assistant.chat.drafts

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import dev.jarvis.assistant.settings.KeyProvisioner
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-GCM with a non-exportable Android Keystore key under its OWN alias, [ALIAS] (PD-1 part 3, A4). It does not touch
 * the API-key alias or any of its code. The draft id is the authenticated data, so an encrypted text cannot be swapped
 * between records. Same parameters as the API-key store: AES/GCM/NoPadding, 256-bit key, 12-byte IV, 128-bit tag.
 *
 * Failure rule (not the API-key rule): a key that can't be used is reported, never repaired by deleting anything, and
 * there is no plain-text fallback. Not verified on a device.
 */
class AndroidDraftCrypto : DraftCrypto {
    private val provisioner = KeyProvisioner(find = ::findKey, create = ::createKey)

    override fun encrypt(plain: ByteArray, aad: ByteArray): ByteArray {
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, provisioner.getOrCreate())
            cipher.updateAAD(aad)
            return cipher.iv + cipher.doFinal(plain)
        } catch (e: Exception) {
            throw DraftKeyUnavailableException("The draft key could not be used to encrypt", e)
        }
    }

    override fun decrypt(packed: ByteArray, aad: ByteArray): ByteArray {
        if (packed.size < IV_BYTES + TAG_BITS / 8) throw DraftUnreadableException("The encrypted text is too short")
        val key = try {
            provisioner.getOrCreate()
        } catch (e: Exception) {
            throw DraftKeyUnavailableException("The draft key could not be opened", e)
        }
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, packed, 0, IV_BYTES))
            cipher.updateAAD(aad)
            return cipher.doFinal(packed, IV_BYTES, packed.size - IV_BYTES)
        } catch (e: AEADBadTagException) {
            throw DraftUnreadableException("The encrypted text does not match this record or key", e)
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw DraftUnreadableException("The draft key was invalidated", e)
        } catch (e: UnrecoverableKeyException) {
            throw DraftUnreadableException("The draft key can't be recovered", e)
        } catch (e: Exception) {
            throw DraftKeyUnavailableException("The draft key is not available right now", e)
        }
    }

    private fun findKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        return keyStore.getKey(ALIAS, null) as? SecretKey
    }

    private fun createKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    companion object {
        const val ALIAS = "jarvis_drafts"
        private const val PROVIDER = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
    }
}
