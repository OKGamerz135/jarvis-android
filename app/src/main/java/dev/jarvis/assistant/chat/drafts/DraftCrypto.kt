package dev.jarvis.assistant.chat.drafts

/**
 * Encrypts and decrypts a draft's text. [aad] is the draft id, so an encrypted text cannot be swapped into another
 * record. There is deliberately no implementation that returns plain text: if this cannot encrypt, nothing is written.
 */
interface DraftCrypto {
    /** Throws [DraftKeyUnavailableException] if the key can't be used right now. */
    fun encrypt(plain: ByteArray, aad: ByteArray): ByteArray

    /** Throws [DraftKeyUnavailableException] (temporary) or [DraftUnreadableException] (permanent). */
    fun decrypt(packed: ByteArray, aad: ByteArray): ByteArray
}

/** The key is only unavailable for now; trying again later may work. */
class DraftKeyUnavailableException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** This text can never be decrypted (wrong key, invalidated key, tampered or swapped data). The record is still kept. */
class DraftUnreadableException(message: String, cause: Throwable? = null) : Exception(message, cause)
