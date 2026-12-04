package com.groupb.scpd.domain.common

import org.junit.Assert.assertEquals
import org.junit.Test

class HashingTest {

    @Test
    fun `sha256Hex hashes abc to standard vector`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Hashing.sha256Hex("abc")
        )
    }

    @Test
    fun `sha256Hex hashes empty string to standard vector`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Hashing.sha256Hex("")
        )
    }
}