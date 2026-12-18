package com.tmwrath.evokb.keyboard

import com.tmwrath.evokb.KeyboardPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Product contract for the Web Panel URL tool:
 *  - it is opt-in: with "Web Panel on hold" off for the '.' key nothing opens it, so the
 *    period key keeps its ordinary hold popup,
 *  - once enabled, it opens only from a long press on the period key of the main keyboard,
 *  - a URI/URL-oriented editor never opens it (no automatic panel takeover),
 *  - ordinary short-tap period entry is untouched,
 *  - its tokens are the practical URL syntax pieces, in a stable order.
 *
 * The default for [shouldOpen] here is enabled, so each test states the interesting condition
 * rather than repeating the opt-in; the disabled cases are called out explicitly below.
 */
class WebPanelPolicyTest {

    private fun shouldOpen(
        key: Char?,
        periodHoldEnabled: Boolean = true,
        uriOrientedEditor: Boolean = false,
        symbolMode: Boolean = false,
        numberPadMode: Boolean = false,
        restrictedMode: Boolean = false
    ) = WebPanelPolicy.shouldOpenOnLongPress(
        longPressedKey = key,
        periodHoldEnabled = periodHoldEnabled,
        uriOrientedEditor = uriOrientedEditor,
        symbolMode = symbolMode,
        numberPadMode = numberPadMode,
        restrictedMode = restrictedMode
    )

    @Test
    fun periodLongPressOpensThePanelWhenTheHoldIsEnabled() {
        assertEquals('.', WebPanelPolicy.TRIGGER_KEY)
        assertTrue(shouldOpen('.', periodHoldEnabled = true))
    }

    // --- Opt-in toggle ----------------------------------------------------------

    @Test
    fun theWebPanelHoldIsOffByDefault() {
        // Existing users must keep the period key's ordinary hold behavior until they opt in.
        assertFalse(KeyboardPrefs.DEFAULT_WEB_PANEL_PERIOD_HOLD_ENABLED)
    }

    @Test
    fun disabledPeriodLongPressDoesNotOpenThePanel() {
        // The whole point of the toggle: '.' must fall through to its normal hold popup.
        assertFalse(shouldOpen('.', periodHoldEnabled = false))
    }

    @Test
    fun nothingOpensThePanelWhileTheHoldIsDisabled() {
        listOf('.', 'a', ',', '/', '0', ' ', null).forEach { key ->
            assertFalse("$key must not open the Web Panel while the hold is off", shouldOpen(key, periodHoldEnabled = false))
        }
        assertFalse(shouldOpen('.', periodHoldEnabled = false, uriOrientedEditor = true))
    }

    @Test
    fun noOtherKeyOpensThePanel() {
        listOf('a', ',', '/', '0', ' ', KeyboardView.KEY_ENTER, KeyboardView.KEY_BACKSPACE, KeyboardView.KEY_SYM)
            .forEach { assertFalse("$it must not open the Web Panel", shouldOpen(it)) }
    }

    @Test
    fun pressLandingOnNoKeyNeverOpensThePanel() {
        assertFalse(shouldOpen(null))
    }

    // --- No automatic takeover in URL fields ---------------------------------

    @Test
    fun uriOrientedEditorAloneNeverOpensThePanel() {
        // The whole point of the rule: focusing a browser/URL field must leave the ordinary
        // keyboard in place. Nothing but the period long press may open the panel.
        assertFalse(shouldOpen(null, uriOrientedEditor = true))
        assertFalse(shouldOpen('a', uriOrientedEditor = true))
        assertFalse(shouldOpen('/', uriOrientedEditor = true))
        assertFalse(shouldOpen(' ', uriOrientedEditor = true))
    }

    @Test
    fun uriMetadataNeverChangesTheTriggerDecision() {
        listOf(true, false).forEach { enabled ->
            listOf('.', 'a', ',', null).forEach { key ->
                assertEquals(
                    "URI metadata must not change the decision for $key (hold enabled=$enabled)",
                    shouldOpen(key, periodHoldEnabled = enabled, uriOrientedEditor = false),
                    shouldOpen(key, periodHoldEnabled = enabled, uriOrientedEditor = true)
                )
            }
        }
    }

    // --- Layers and non-typing surfaces ---------------------------------------

    @Test
    fun symbolLayerKeepsItsOwnPeriodBehaviorEvenWhenEnabled() {
        assertFalse(shouldOpen('.', periodHoldEnabled = true, symbolMode = true))
    }

    @Test
    fun numberPadDecimalPointIsNotTheTriggerEvenWhenEnabled() {
        assertFalse(shouldOpen('.', periodHoldEnabled = true, numberPadMode = true))
    }

    @Test
    fun configurationSurfacesNeverOpenThePanelEvenWhenEnabled() {
        // Theme editor, calibration, layout block editor, and action preview reuse the
        // keyboard view for configuration; a panel takeover there would break them.
        assertFalse(shouldOpen('.', periodHoldEnabled = true, restrictedMode = true))
    }

    // --- Tokens ---------------------------------------------------------------

    @Test
    fun tokensCoverTheRequiredUrlSyntax() {
        val required = listOf("http://", "https://", "www.", ".com", ".net", ".org", ".io", "/", "_", "-", "@")
        assertEquals(required.toSet(), WebPanelPolicy.TOKENS.toSet())
    }

    @Test
    fun webPanelUsesHttpAndHttpsTokensAndOmitsQuerySyntaxTokens() {
        assertTrue(WebPanelPolicy.TOKENS.contains("http://"))
        assertTrue(WebPanelPolicy.TOKENS.contains("https://"))
        assertFalse(WebPanelPolicy.TOKENS.contains("?"))
        assertFalse(WebPanelPolicy.TOKENS.contains("&"))
        assertFalse(WebPanelPolicy.TOKENS.contains("="))
        assertFalse(WebPanelPolicy.TOKENS.contains("://"))
    }

    @Test
    fun tokenRowsFlattenToTheTokenListWithoutDuplicates() {
        assertEquals(WebPanelPolicy.TOKEN_ROWS.flatten(), WebPanelPolicy.TOKENS)
        assertEquals(WebPanelPolicy.TOKENS.size, WebPanelPolicy.TOKENS.toSet().size)
        assertTrue(WebPanelPolicy.TOKENS.none { it.isBlank() })
    }

    @Test
    fun rowsStayThumbSizedAndNonEmpty() {
        assertTrue(WebPanelPolicy.TOKEN_ROWS.isNotEmpty())
        WebPanelPolicy.TOKEN_ROWS.forEach {
            assertTrue("a row must hold 1..5 buttons to stay tappable", it.size in 1..5)
        }
    }

    @Test
    fun plainPeriodIsNotAPanelToken() {
        // Typing "." stays a keyboard key. If it were also a token, the panel would look
        // like a replacement for the period key rather than a URL helper.
        assertFalse(WebPanelPolicy.TOKENS.contains("."))
    }

    // --- Close / return path ---------------------------------------------------

    @Test
    fun controlRowAlwaysOffersAReturnPathAndOrdinaryEditingKeys() {
        assertTrue(WebPanelPolicy.CONTROL_KEYS.contains(KeyboardView.KEY_SYM))
        assertTrue(WebPanelPolicy.CONTROL_KEYS.contains(' '))
        assertTrue(WebPanelPolicy.CONTROL_KEYS.contains(KeyboardView.KEY_BACKSPACE))
        assertTrue(WebPanelPolicy.CONTROL_KEYS.contains(KeyboardView.KEY_ENTER))
    }

    @Test
    fun controlKeysShareThePanelKeyDispatchRules() {
        // The panel's ⌫/↵ are the shared panel twins, not a parallel dispatch path.
        assertTrue(
            PanelKeyDispatch.shouldArmBackspaceRepeat(
                WebPanelPolicy.CONTROL_KEYS.first { it == KeyboardView.KEY_BACKSPACE },
                holdDeleteEnabled = true
            )
        )
        assertTrue(
            PanelKeyDispatch.shouldSuppressTapAfterEnterLongPress(
                WebPanelPolicy.CONTROL_KEYS.first { it == KeyboardView.KEY_ENTER },
                enterLongPressFired = true
            )
        )
    }
}
