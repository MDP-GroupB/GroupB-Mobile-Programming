package com.groupb.scpd.domain.common

import java.security.MessageDigest

/** Shared cryptographic hashing utilities used across pass generation and scanner verification. */
object Hashing {
    fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}