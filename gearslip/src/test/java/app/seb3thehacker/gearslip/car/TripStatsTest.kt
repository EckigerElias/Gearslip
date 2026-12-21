package app.seb3thehacker.gearslip.car

import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class TripStatsTest {
    @Test fun gradeIsFixedAcrossScreensAndRestarts() {
        val ctx = InMemoryContext()
        for (fuel in Fuel.entries) {
            val phone = FuelSelection()
            val car = FuelSelection()
            ctx.stored.clear()
            phone.init(ctx)
            car.init(ctx)
            assertNull(phone.grade.value)
            phone.confirm(ctx, fuel)
            car.confirm(ctx, if (fuel == Fuel.E5) Fuel.DIESEL else Fuel.E5)
            assertEquals(fuel, car.grade.value)
            val restored = FuelSelection()
            restored.init(ctx)
            assertEquals(fuel, restored.grade.value)
        }
    }

    @Test fun oldAndNewRecordsCanCoexist() {
        val old = Trip.fromJson(JSONArray("[1000,1200,120]"))
        assertNull(old.peakKmh)
        assertEquals(old, Trip.fromJson(old.toJson()))
        val recent = Trip(2000, 3600.0, 180, 90.0, 140000, 32000)
        assertEquals(recent, Trip.fromJson(recent.toJson()))
        val stats = TripStats(listOf(old, recent))
        assertEquals(57.6, stats.average, 0.001)
        assertEquals(2.4, stats.meanKm, 0.001)
        assertEquals(150L, stats.meanSeconds)
        assertEquals(3600.0, stats.longestMetres, 0.001)
        assertEquals(180L, stats.longestSeconds)
        assertEquals(32000L, stats.stoppedMs)
        assertEquals(90.0, stats.peakKmh!!, 0.001)
    }

    @Test fun motionDoesNotIncludeSignalLossOrInvalidSpeeds() {
        val meter = TripMeter(0, 1)
        fun sample(at: Long, speed: Float?) = meter.sample(Spot(52.0, 13.0, at), at, 4f, speed)
        sample(1000, 10f)
        sample(3000, 10f)
        sample(5000, 0f)
        sample(7000, 0f)
        sample(30000, 0f)
        sample(32000, null)
        sample(34000, 200f)
        val trip = meter.summary(40000)
        assertEquals(3000L, trip.movingMs)
        assertEquals(3000L, trip.stoppedMs)
        assertEquals(36.0, trip.peakKmh!!, 0.001)
    }

    @Test fun filterUsesLocalCalendarDaysAcrossClockChange() {
        val today = LocalDate.of(2026, 3, 30)
        val zone = ZoneId.of("Europe/Berlin")
        fun trip(daysAgo: Long) = Trip(today.minusDays(daysAgo).atStartOfDay(zone).toInstant().toEpochMilli(), 500.0, 60)
        val history = listOf(0L, 6L, 7L, 29L, 30L).map(::trip)
        assertEquals(history.take(2), history.inPeriod(7, today, zone))
        assertEquals(history.take(4), history.inPeriod(30, today, zone))
        assertEquals(history, history.inPeriod(0, today, zone))
    }

    @Test fun voiceCommandsOpenSeparateApps() {
        assertEquals("open fuel", GermanCommands.canonical("öffne tanken"))
        assertEquals("open parking & trips", GermanCommands.canonical("öffne parken und fahrten"))
    }
}
