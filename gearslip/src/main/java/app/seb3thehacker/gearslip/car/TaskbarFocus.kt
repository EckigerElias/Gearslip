package app.seb3thehacker.gearslip.car

import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import app.seb3thehacker.gearslip.GearslipLog

/** One return destination per screen. Home remains mounted underneath other screens. */
internal class TaskbarFocus(val screen: CarScreen) {
    var browserHeaderFocused = false
    val content = FocusRequester()
    var apps: FocusRequester? = null
    var lastTile: FocusRequester? = null
    var pending by mutableStateOf(false)
    private val label = screen.javaClass.simpleName

    fun toBar(): Boolean {
        val moved = apps?.requestFocus() == true
        GearslipLog.i("MMI: $label -> taskbar success=$moved")
        return moved
    }

    fun fromBar(event: KeyEvent): Boolean {
        if (!switchZone(event.key, event.type, inContent = false)) return false
        val moved = lastTile?.requestFocus() == true || content.requestFocus()
        GearslipLog.i("MMI: taskbar -> $label success=$moved")
        return moved
    }
}

internal fun switchZone(key: Key, type: KeyEventType, inContent: Boolean, keyboardVisible: Boolean = false): Boolean =
    !keyboardVisible && type == KeyEventType.KeyDown &&
        key == (if (inContent) Key.DirectionDown else Key.DirectionUp)

/** Scope the shortcut to screen content so popups and the bar keep their own key handling. */
@Composable
internal fun Modifier.taskbarNavigation(focus: TaskbarFocus, keyboardVisible: Boolean): Modifier {
    val wake = LocalMapControlsWake.current
    return onPreviewKeyEvent { event ->
        // The browser has an intermediate stop between the toolbar and the taskbar.
        if (focus.browserHeaderFocused) return@onPreviewKeyEvent false
        if (!switchZone(event.key, event.type, inContent = true, keyboardVisible = keyboardVisible)) {
            return@onPreviewKeyEvent false
        }
        wake.touch()
        CarFullscreen.reveal()
        if (focus.apps != null) return@onPreviewKeyEvent focus.toBar()
        // The bar may be composed only after the wake/reveal above.
        focus.pending = true
        true
    }.focusRequester(focus.content).focusRestorer().focusGroup()
}

@Composable
internal fun Modifier.launcherTile(focus: TaskbarFocus, index: Int): Modifier {
    val tile = remember { FocusRequester() }
    DisposableEffect(tile, focus) {
        onDispose { if (focus.lastTile === tile) focus.lastTile = null }
    }
    return focusRequester(tile)
        .onFocusChanged {
            if (it.isFocused) {
                focus.lastTile = tile
                GearslipLog.i("MMI: grid focused index=$index")
            }
        }
}
