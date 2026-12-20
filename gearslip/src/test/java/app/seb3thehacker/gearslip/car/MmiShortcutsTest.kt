package app.seb3thehacker.gearslip.car

import android.view.KeyEvent
import app.seb3thehacker.gearslip.car.MmiShortcuts.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MmiShortcutsTest {
    private val router = MmiShortcuts()
    private val bindings = mapOf(MmiButton.HOLD to MmiAction.APPS, MmiButton.LEFT to MmiAction.PREVIOUS)
    private fun send(button: MmiButton, down: Boolean, ms: Long, long: Boolean = false, enabled: Boolean = true) =
        router.key(button.code, down, long, ms, bindings, enabled)

    @Test fun overlappingAudiKeysHaveIndependentActions() {
        // Raw key codes and relative timings from the Audi session at 16:03:29.
        assertEquals(Result.Run(MmiAction.SPLIT), router.key(2, true, false, 0, emptyMap(), true))
        assertEquals(Result.Run(MmiAction.APPS), router.key(1, true, false, 130, emptyMap(), true))
        assertEquals(Result.Consumed, router.key(2, false, false, 163, emptyMap(), true))
        assertEquals(Result.Consumed, router.key(1, false, false, 290, emptyMap(), true))
        val custom = mapOf(MmiButton.SOFT_1 to MmiAction.NEXT_PANEL, MmiButton.SOFT_2 to MmiAction.OFF)
        assertEquals(Result.Run(MmiAction.NEXT_PANEL), router.key(1, true, false, 400, custom, true))
        assertEquals(Result.Run(MmiAction.OFF), router.key(2, true, false, 430, custom, true))
    }

    @Test fun defaultsAndTypingPassThrough() {
        assertEquals(Result.Pass, send(MmiButton.DOWN, true, 0))
        assertEquals(Result.Pass, send(MmiButton.LEFT, true, 1, enabled = false))
        assertEquals(Result.Pass, router.key(KeyEvent.KEYCODE_ENTER, true, false, 0, emptyMap(), true))
    }

    @Test fun repeatsAndReleaseDoNotRunTwice() {
        assertEquals(Result.Run(MmiAction.PREVIOUS), send(MmiButton.LEFT, true, 0))
        assertEquals(Result.Consumed, send(MmiButton.LEFT, true, 290))
        assertEquals(Result.Consumed, send(MmiButton.LEFT, false, 301))
    }

    @Test fun centreClickAndHoldAreExclusive() {
        assertEquals(Result.Consumed, send(MmiButton.HOLD, true, 0))
        assertEquals(Result.Click, send(MmiButton.HOLD, false, 200))
        send(MmiButton.HOLD, true, 500)
        assertEquals(Result.Run(MmiAction.APPS), send(MmiButton.HOLD, false, 1100))
        send(MmiButton.HOLD, true, 1200)
        send(MmiButton.HOLD, true, 1600, long = true)
        assertEquals(Result.Run(MmiAction.APPS), send(MmiButton.HOLD, false, 1620))
    }

    @Test fun bindingsSurviveReinitialisationAndReset() {
        val context = InMemoryContext()
        CarSettings.init(context)
        try {
            CarSettings.bindMmi(MmiButton.HOLD, MmiAction.SPLIT)
            CarSettings.init(context)
            assertEquals(MmiAction.SPLIT, CarSettings.mmiBindings.value[MmiButton.HOLD])
            CarSettings.bindMmi(MmiButton.HOLD, null)
            CarSettings.init(context)
            assertTrue(CarSettings.mmiBindings.value.isEmpty())
        } finally {
            CarSettings.init(InMemoryContext())
        }
    }

    @Test fun previousScreenSkipsLauncherBetweenMapAndApp() {
        val navigator = CarNavigator(CarSettings.HOME)
        navigator.apps()
        navigator.weather()
        navigator.previousScreen()
        assertEquals(CarScreen.Home, navigator.current)
        assertEquals(1, navigator.trail.size)
        navigator.previousScreen()
        assertEquals(CarScreen.Weather, navigator.current)
        assertEquals(2, navigator.trail.size)
    }

    @Test fun previousScreenDoesNotGrowHistory() {
        val navigator = CarNavigator(CarSettings.HOME)
        navigator.media()
        navigator.weather()
        repeat(10) {
            navigator.previousScreen()
            assertEquals(CarScreen.Media, navigator.current)
            navigator.previousScreen()
            assertEquals(CarScreen.Weather, navigator.current)
        }
        assertEquals(3, navigator.trail.size)
    }
}
