package app.seb3thehacker.gearslip.car

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskbarFocusTest {
    @Test fun `one down press leaves app content and up returns from the bar`() {
        assertTrue(switchZone(Key.DirectionDown, KeyEventType.KeyDown, inContent = true))
        assertTrue(switchZone(Key.DirectionUp, KeyEventType.KeyDown, inContent = false))
        assertFalse(switchZone(Key.DirectionUp, KeyEventType.KeyDown, inContent = true))
        assertFalse(switchZone(Key.DirectionDown, KeyEventType.KeyDown, inContent = false))
    }

    @Test fun `typing keeps the direction keys when the bar is hidden`() {
        assertFalse(switchZone(Key.DirectionDown, KeyEventType.KeyDown, inContent = true, keyboardVisible = true))
    }

    @Test fun `rotation activation horizontal nudges and releases stay with Compose`() {
        for (inContent in listOf(true, false)) {
            for (key in listOf(Key.Tab, Key.Enter, Key.DirectionCenter, Key.DirectionLeft, Key.DirectionRight)) {
                assertFalse(switchZone(key, KeyEventType.KeyDown, inContent))
            }
            assertFalse(switchZone(Key.DirectionDown, KeyEventType.KeyUp, inContent))
            assertFalse(switchZone(Key.DirectionUp, KeyEventType.KeyUp, inContent))
        }
    }
}
