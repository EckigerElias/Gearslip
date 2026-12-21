package app.seb3thehacker.gearslip.car

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrowserFocusTest {
    private fun move(key: Key, header: Boolean, start: Boolean = false, keyboard: Boolean = false) =
        browserFocusMove(key, KeyEventType.KeyDown, header, start, keyboard)

    @Test fun verticalNavigation() {
        assertEquals(BrowserFocusMove.TOOLBAR, move(Key.DirectionUp, false))
        assertEquals(BrowserFocusMove.PAGE, move(Key.DirectionDown, true))
        assertNull(move(Key.DirectionDown, false))
        assertNull(move(Key.DirectionUp, true))
    }

    @Test fun leavesKeyboardStartAndOtherKeysAlone() {
        for (header in listOf(true, false)) {
            val direction = if (header) Key.DirectionDown else Key.DirectionUp
            assertNull(move(direction, header, keyboard = true))
            assertNull(move(direction, header, start = true))
            assertNull(browserFocusMove(direction, KeyEventType.KeyUp, header, false, false))
            for (key in listOf(Key.Tab, Key.Enter, Key.DirectionCenter, Key.DirectionLeft, Key.DirectionRight)) {
                assertNull(move(key, header))
            }
        }
    }
}
