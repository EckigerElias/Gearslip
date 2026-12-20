package app.seb3thehacker.gearslip.car

import android.view.KeyEvent
import androidx.annotation.StringRes
import app.seb3thehacker.gearslip.R

enum class MmiButton(val code: Int, @param:StringRes val label: Int, val defaultAction: MmiAction? = null) {
    // Audi via Ottocast reports two extra keys as 1 and 2, without physical labels.
    SOFT_1(KeyEvent.KEYCODE_SOFT_LEFT, R.string.mmi_soft_1, MmiAction.APPS),
    SOFT_2(KeyEvent.KEYCODE_SOFT_RIGHT, R.string.mmi_soft_2, MmiAction.SPLIT),
    UP(KeyEvent.KEYCODE_DPAD_UP, R.string.mmi_up),
    DOWN(KeyEvent.KEYCODE_DPAD_DOWN, R.string.mmi_down),
    LEFT(KeyEvent.KEYCODE_DPAD_LEFT, R.string.mmi_left),
    RIGHT(KeyEvent.KEYCODE_DPAD_RIGHT, R.string.mmi_right),
    HOLD(KeyEvent.KEYCODE_DPAD_CENTER, R.string.mmi_hold),
    NAV(CarKeys.KEYCODE_NAVIGATION, R.string.mmi_nav),
    MEDIA(CarKeys.KEYCODE_MEDIA, R.string.mmi_media),
    TEL(CarKeys.KEYCODE_TEL, R.string.mmi_tel),
}

enum class MmiAction(@param:StringRes val label: Int) {
    APPS(R.string.crumb_apps),
    MAP(R.string.mmi_map),
    MEDIA(R.string.crumb_media),
    PREVIOUS_SCREEN(R.string.mmi_previous),
    BACK(R.string.back),
    SPLIT(R.string.mmi_split),
    NEXT_PANEL(R.string.mmi_panel),
    SWAP_SIDE(R.string.mmi_swap),
    PLAY_PAUSE(R.string.mmi_play),
    NEXT(R.string.player_next),
    PREVIOUS(R.string.player_previous),
    HOME(R.string.crumb_dashboard),
    WEATHER(R.string.crumb_weather),
    PHONE(R.string.carset_phone),
    BROWSER(R.string.app_browser),
    SETTINGS(R.string.settings_title),
    OFF(R.string.mmi_off),
}

/** A custom hold defers the ordinary click until release. Some cars only send the
 * two edges, others also mark a long press on a repeat or on the release itself. */
internal class MmiShortcuts {
    sealed interface Result {
        data object Pass : Result
        data object Consumed : Result
        data object Click : Result
        data class Run(val action: MmiAction) : Result
    }

    private data class Press(val action: MmiAction, val start: Long, var long: Boolean)
    private val held = mutableMapOf<Int, Press>()

    @Synchronized fun reset() = held.clear()

    @Synchronized
    fun key(
        code: Int, down: Boolean, longPress: Boolean, time: Long,
        bindings: Map<MmiButton, MmiAction>, enabled: Boolean,
    ): Result {
        val button = if (code == KeyEvent.KEYCODE_ENTER) MmiButton.HOLD
            else MmiButton.entries.firstOrNull { it.code == code } ?: return Result.Pass
        val press = held[code]
        if (press != null) {
            if (longPress) press.long = true
            if (down) return Result.Consumed
            held.remove(code)
            if (button != MmiButton.HOLD || !enabled) return Result.Consumed
            return if (press.long || time - press.start >= 600L) Result.Run(press.action) else Result.Click
        }
        if (!enabled || !down) return Result.Pass
        val action = bindings[button] ?: button.defaultAction ?: return Result.Pass
        held[code] = Press(action, time, longPress)
        return if (button == MmiButton.HOLD) Result.Consumed else Result.Run(action)
    }
}
