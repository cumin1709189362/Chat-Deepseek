package com.teosinte.chatdeepseek.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApiKeyInputValidatorTest {

    @Test
    fun blankKeyIsRejected() {
        assertEquals(ApiKeyInputError.BLANK, ApiKeyInputValidator.validate(""))
        assertEquals(ApiKeyInputError.BLANK, ApiKeyInputValidator.validate("   "))
    }

    @Test
    fun printableAsciiKeyIsAcceptedRegardlessOfPrefix() {
        assertNull(ApiKeyInputValidator.validate("  sk-abc_123-XYZ  "))
        assertNull(ApiKeyInputValidator.validate("local-test-key"))
    }

    @Test
    fun whitespaceInsideKeyOrNonAsciiCharactersAreRejected() {
        assertEquals(ApiKeyInputError.INVALID_CHARACTERS, ApiKeyInputValidator.validate("sk-abc 123"))
        assertEquals(ApiKeyInputError.INVALID_CHARACTERS, ApiKeyInputValidator.validate("sk-abc\n123"))
        assertEquals(ApiKeyInputError.INVALID_CHARACTERS, ApiKeyInputValidator.validate("sk-密钥"))
    }
}
