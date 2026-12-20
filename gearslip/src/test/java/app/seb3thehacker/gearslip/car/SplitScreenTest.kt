package app.seb3thehacker.gearslip.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitScreenTest {
    @Test fun panelReservesMapSpaceOnShortAndWideDisplays() {
        for (total in listOf(400f, 600f, 800f, 1200f, 1920f)) {
            for (width in SplitWidth.entries) {
                val panel = width.panelDp(total)
                assertTrue(panel <= total / 2)
                assertTrue(panel >= minOf(total / 2, 240f))
            }
        }
        assertEquals(320f, SplitWidth.TWO_FIFTHS.panelDp(800f), 0.1f)
        assertEquals(400f, SplitWidth.THIRD.panelDp(1200f), 0.1f)
        assertEquals(340f, SplitWidth.AUTO.panelDp(1920f), 0.1f)
    }

    @Test fun toggleFromAnAppReturnsToTheChosenPanel() {
        val navigator = CarNavigator(CarSettings.HOME)
        navigator.selectPanel(SidePanel.TODAY)
        navigator.media()
        navigator.toggleSplit()
        assertEquals(CarScreen.Home, navigator.current)
        assertEquals(SidePanel.TODAY, navigator.sidePanel)
        navigator.toggleSplit()
        assertEquals(SidePanel.NONE, navigator.sidePanel)
        navigator.toggleSplit()
        assertEquals(SidePanel.TODAY, navigator.sidePanel)
        navigator.nextPanel()
        assertEquals(SidePanel.PINNED, navigator.sidePanel)
        navigator.nextPanel()
        assertEquals(SidePanel.CONTROLS, navigator.sidePanel)
    }

    @Test fun savedLayoutSurvivesReconnection() {
        val context = InMemoryContext()
        CarSettings.init(context)
        try {
            assertEquals(SidePanel.NONE, CarSettings.startPanel.value)
            CarSettings.setPlayerLeft(true)
            CarSettings.setStartPanel(SidePanel.PINNED)
            CarSettings.setSplitWidth(SplitWidth.HALF)
            CarSettings.init(context)
            assertEquals(SidePanel.PINNED, CarSettings.startPanel.value)
            assertEquals(SplitWidth.HALF, CarSettings.splitWidth.value)
            assertTrue(CarSettings.playerLeft.value)
        } finally {
            CarSettings.init(InMemoryContext())
        }
    }
}
