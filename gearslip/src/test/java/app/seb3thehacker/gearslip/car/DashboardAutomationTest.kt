package app.seb3thehacker.gearslip.car

import app.seb3thehacker.gearslip.DriveLink
import app.seb3thehacker.gearslip.DriveRules
import app.seb3thehacker.gearslip.DriveSession
import org.junit.Assert.*
import org.junit.Test

class DashboardAutomationTest {
    @Test fun reorderAndWidthsRoundTrip() {
        val layout = DashboardLayout.decode("MEDIA,FUEL,TRIP+,CLOCK", 0)
        assertEquals(listOf(2, 1, 1), layout.rows().map { it.size })
        assertEquals(4, layout.rows(singleColumn = true).size)
        val moved = layout.move(0, 3)
        assertEquals("FUEL,TRIP+,CLOCK,MEDIA", moved.encode())
        assertEquals(moved, DashboardLayout.decode(moved.encode(), 1))
        assertEquals(moved, moved.move(2, -1))
        assertEquals("MEDIA", DashboardLayout.decode("MEDIA,MEDIA+,UNKNOWN", 0).encode())
        assertEquals(DashboardLayout.preset(2), DashboardLayout.decode("INVALID", 2))
    }

    @Test fun profilesRemainIndependent() {
        val context = InMemoryContext()
        Dashboards.init(context)
        val layout = DashboardLayout.decode("SPEED+,TRIP,BATTERY", 0)
        Dashboards.update(context, layout)
        Dashboards.select(context, 1)
        assertEquals(DashboardLayout.preset(1), Dashboards.active.value)
        Dashboards.init(context)
        assertEquals(1, Dashboards.profile.value)
        Dashboards.select(context, 0)
        assertEquals(layout, Dashboards.active.value)
        Dashboards.init(InMemoryContext())
    }

    @Test fun repeatedHandshakeAndShutdownOnlyActOnce() {
        val session = DriveSession()
        val rules = DriveRules(DriveLink.WIRELESS, true, true, true, 1)
        assertFalse(session.finish())
        assertTrue(session.start(true, rules))
        assertFalse(session.start(true, rules))
        assertTrue(session.finish())
        assertFalse(session.finish())
        assertFalse(session.start(false, rules))
        assertFalse(session.finish())
        assertTrue(session.start(true, rules))
    }

    @Test fun restoreOnlyWhenAutomaticProfileIsStillActive() {
        val session = DriveSession()
        val rules = DriveRules(profile = 1, restoreProfile = true)
        assertTrue(session.start(true, rules, 0))
        assertEquals(0, session.restore(1))
        assertNull(session.restore(2))
        session.finish()
        assertNull(session.restore(1))
        assertTrue(session.start(true, DriveRules(), 0))
        assertNull(session.restore(0))
    }

    @Test fun ruleRoundTripAndDefaults() {
        val rules = DriveRules(DriveLink.USB, true, false, true, 2)
        assertEquals(rules, DriveRules.decode(rules.encode()))
        assertEquals(DriveRules(), DriveRules.decode(""))
        assertEquals(DriveRules(), DriveRules.decode("invalid,true,true,true,0"))
        assertEquals(-1, DriveRules.decode("ANY,false,false,false,8").profile)
        assertFalse(DriveLink.USB.matches(true))
        assertTrue(DriveLink.USB.matches(false))
        assertTrue(DriveLink.ANY.matches(true))
        assertTrue(DriveLink.ANY.matches(false))
    }
}
