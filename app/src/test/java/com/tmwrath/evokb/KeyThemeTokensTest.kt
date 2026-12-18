package com.tmwrath.evokb

import com.tmwrath.evokb.theme.KeyThemeTokens
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyThemeTokensTest {
    @Test
    fun rowManagedTokensCoverAllDigitsAndArrowKeys() {
        ('0'..'9').forEach { digit ->
            assertTrue("digit_$digit", KeyThemeTokens.isRowManagedKeyToken(KeyThemeTokens.digit(digit)))
        }
        assertTrue(KeyThemeTokens.isRowManagedKeyToken(KeyThemeTokens.ARROW_LEFT))
        assertTrue(KeyThemeTokens.isRowManagedKeyToken(KeyThemeTokens.ARROW_UP))
        assertTrue(KeyThemeTokens.isRowManagedKeyToken(KeyThemeTokens.ARROW_DOWN))
        assertTrue(KeyThemeTokens.isRowManagedKeyToken(KeyThemeTokens.ARROW_RIGHT))
    }

    @Test
    fun rowAndLetterTokensStayIndividuallyStylable() {
        assertFalse(KeyThemeTokens.isRowManagedKeyToken(KeyThemeTokens.NUMBER_ROW))
        assertFalse(KeyThemeTokens.isRowManagedKeyToken(KeyThemeTokens.NUMBER_ROW_BACKGROUND))
        assertFalse(KeyThemeTokens.isRowManagedKeyToken(KeyThemeTokens.ARROW_ROW))
        assertFalse(KeyThemeTokens.isRowManagedKeyToken(KeyThemeTokens.ARROW_ROW_BACKGROUND))
        assertFalse(KeyThemeTokens.isRowManagedKeyToken(KeyThemeTokens.letter('a')))
        assertFalse(KeyThemeTokens.isRowManagedKeyToken(KeyThemeTokens.symbol("5")))
        assertFalse(KeyThemeTokens.isRowManagedKeyToken(KeyThemeTokens.holdSymbol('e')))
        assertFalse(KeyThemeTokens.isRowManagedKeyToken("digit_55"))
        assertFalse(KeyThemeTokens.isRowManagedKeyToken("digit_x"))
    }
}
