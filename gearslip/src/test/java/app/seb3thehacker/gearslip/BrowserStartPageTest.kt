package app.seb3thehacker.gearslip

import app.seb3thehacker.gearslip.browser.BrowserSettings
import app.seb3thehacker.gearslip.car.InMemoryContext
import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserStartPageTest {
    private val context = InMemoryContext()

    @Test fun `YouTube preset persists and opens the mobile site`() {
        AppSettings.setStartupUrl(context, BrowserSettings.YOUTUBE_HOME)
        assertEquals("https://m.youtube.com", ProjectedContent.resolve(context))
    }

    @Test fun `bookmark keeps its path and custom addresses still accept bare hosts`() {
        val bookmark = "https://example.org/feed?q=abc"
        AppSettings.setStartupUrl(context, bookmark)
        assertEquals(bookmark, ProjectedContent.resolve(context))
        AppSettings.setStartupUrl(context, " example.org ")
        assertEquals("https://example.org", ProjectedContent.resolve(context))
    }

    @Test fun `selecting Gearslip clears a previous startup URL`() {
        AppSettings.setStartupUrl(context, BrowserSettings.YOUTUBE_HOME)
        AppSettings.setStartupUrl(context, "")
        assertEquals("", ProjectedContent.resolve(context))
    }
}
