package com.inkwell.notes.util

import java.security.MessageDigest
import java.security.SecureRandom

/** The PIN is never stored: only a random salt and the SHA-256 of salt + PIN. */
object PinLock {
    fun newSalt(): String {
        val b = ByteArray(16)
        SecureRandom().nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }

    fun hash(salt: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + ":" + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    fun verify(salt: String, hash: String, pin: String): Boolean =
        MessageDigest.isEqual(hash(salt, pin).toByteArray(), hash.toByteArray())
}
