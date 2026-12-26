package com.example

import com.example.core.PinSecurityManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PinSecurityManagerTest {

    @Test
    fun pinFormatValidation_enforcesLengthAndDigits() {
        assertFalse(PinSecurityManager.isValidPinFormat(""))
        assertFalse(PinSecurityManager.isValidPinFormat("123"))
        assertFalse(PinSecurityManager.isValidPinFormat("12ab"))
        assertFalse(PinSecurityManager.isValidPinFormat("1234567890123"))
        assertTrue(PinSecurityManager.isValidPinFormat("1234"))
        assertTrue(PinSecurityManager.isValidPinFormat("908172"))
        assertTrue(PinSecurityManager.isValidPinFormat("123456789012"))
    }

    @Test
    fun hashAndVerify_usesUniqueSaltAndRejectsWrongPin() {
        val record1 = PinSecurityManager.hashPin("4829")
        val record2 = PinSecurityManager.hashPin("4829")

        assertNotEquals(record1.saltBase64, record2.saltBase64)
        assertNotEquals(record1.hashBase64, record2.hashBase64)
        assertFalse(record1.hashBase64.contains("4829"))

        assertTrue(PinSecurityManager.verifyPin("4829", record1))
        assertTrue(PinSecurityManager.verifyPin("4829", record2))
        assertFalse(PinSecurityManager.verifyPin("4820", record1))
        assertFalse(PinSecurityManager.verifyPin("12345", record1))
    }

    @Test
    fun cooldownLogic_escalatesAt5_8_10Attempts() {
        assertEquals(0L, PinSecurityManager.computeCooldownAfterFailure(0).cooldownDurationMs)
        assertEquals(0L, PinSecurityManager.computeCooldownAfterFailure(3).cooldownDurationMs)
        assertEquals(30_000L, PinSecurityManager.computeCooldownAfterFailure(4).cooldownDurationMs)
        assertEquals(60_000L, PinSecurityManager.computeCooldownAfterFailure(7).cooldownDurationMs)
        assertEquals(120_000L, PinSecurityManager.computeCooldownAfterFailure(9).cooldownDurationMs)
        assertEquals(120_000L, PinSecurityManager.computeCooldownAfterFailure(12).cooldownDurationMs)
    }
}
