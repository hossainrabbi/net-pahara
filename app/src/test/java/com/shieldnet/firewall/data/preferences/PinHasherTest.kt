package com.shieldnet.firewall.data.preferences

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun pinFormatValidation_acceptsFourToSixDigitsOnly() {
        assertFalse(PinHasher.isValidPinFormat("123"))
        assertFalse(PinHasher.isValidPinFormat("1234567"))
        assertFalse(PinHasher.isValidPinFormat("12a4"))
        assertTrue(PinHasher.isValidPinFormat("1234"))
        assertTrue(PinHasher.isValidPinFormat("59201"))
        assertTrue(PinHasher.isValidPinFormat("908172"))
    }

    @Test
    fun saltedSha256Hashing_verifiesMatchingPinAndRejectsWrongPin() {
        val salt = PinHasher.generateSaltBase64()
        val hash = PinHasher.hashPinSha256("4829", salt)

        assertTrue(PinHasher.verifyPin("4829", salt, hash))
        assertFalse(PinHasher.verifyPin("4828", salt, hash))
        assertFalse(PinHasher.verifyPin("48290", salt, hash))
    }
}
