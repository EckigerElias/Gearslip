package app.seb3thehacker.gearslip.car

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.seb3thehacker.gearslip.car.theme.CarAccent
import app.seb3thehacker.gearslip.car.theme.GsThemes
import app.seb3thehacker.gearslip.car.theme.withAccent
import org.junit.Assert.*
import org.junit.Test

class GermanCommandsTest {
    @Test fun destinationsAndNames() {
        assertEquals("navigate to home", GermanCommands.canonical("bitte navigiere nach hause"))
        assertEquals("navigate to work mit organic maps", GermanCommands.canonical("fahr zur arbeit mit organic maps"))
        assertEquals("navigate to münchen", GermanCommands.canonical("bring mich nach münchen"))
        assertEquals("call jürgen", GermanCommands.canonical("rufe jürgen an"))
        assertEquals("open spotify", GermanCommands.canonical("öffne spotify"))
        assertEquals("play morgen anrufen", GermanCommands.canonical("spiel morgen anrufen"))
    }

    @Test fun controlsAndEnglishFallback() {
        assertEquals("help", GermanCommands.canonical("hilfe"))
        assertEquals("next", GermanCommands.canonical("nächster titel"))
        assertEquals("show player panel", GermanCommands.canonical("karte und musik"))
        assertEquals("hide split", GermanCommands.canonical("nur karte"))
        assertEquals("swap sides", GermanCommands.canonical("seiten tauschen"))
        assertEquals("play daft punk", GermanCommands.canonical("play daft punk"))
    }

    @Test fun remembersLanguageAndAppearance() {
        val ctx = InMemoryContext()
        CarSettings.init(ctx)
        CarSettings.setVoiceLanguage(VoiceLanguage.DE)
        CarSettings.setAccent(CarAccent.RED)
        CarSettings.setUiTheme("sport")
        CarSettings.init(InMemoryContext())
        assertEquals(CarAccent.SYSTEM, CarSettings.accent.value)
        CarSettings.init(ctx)
        assertEquals("Hallo", spoken("Hello", "Hallo"))
        assertEquals(CarAccent.RED, CarSettings.accent.value)
        assertEquals(GsThemes.Sport, GsThemes.byId(CarSettings.uiTheme.value))
        CarSettings.init(InMemoryContext())
    }

    @Test fun accentContrast() {
        fun checkPair(a: Color, b: Color) {
            val x = a.luminance()
            val y = b.luminance()
            assertTrue((maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f) >= 4.5f)
        }
        for (dark in listOf(false, true)) {
            val base = if (dark) darkColorScheme() else lightColorScheme()
            assertSame(base, base.withAccent(CarAccent.SYSTEM, dark))
            for (accent in CarAccent.entries) {
                val scheme = base.withAccent(accent, dark)
                checkPair(scheme.primary, scheme.onPrimary)
                checkPair(scheme.primaryContainer, scheme.onPrimaryContainer)
            }
        }
    }
}
