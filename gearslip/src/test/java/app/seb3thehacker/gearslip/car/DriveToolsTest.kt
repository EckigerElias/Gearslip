package app.seb3thehacker.gearslip.car

import org.junit.Assert.*
import org.junit.Test

class DriveToolsTest {
    private val start = Spot(52.0, 13.0, 1)
    private val end = Spot(52.001, 13.0, 2)

    @Test fun distanceAndAverageIncludeStops() {
        val meter = TripMeter(0, 123)
        meter.sample(start, 1000, 5f, 10f)
        meter.sample(end, 11000, 5f, 10f)
        assertNull(meter.parking(12000))
        meter.sample(end, 14000, 5f, 0f)
        assertEquals(end, meter.parking(20000))
        assertNull(meter.parking(75000))
        val trip = meter.summary(20000)
        assertEquals(111.2, trip.metres, 0.1)
        assertEquals(20.0, trip.average, 0.1)
        assertEquals(123L, trip.time)
    }

    @Test fun noiseJumpsAndLongGapsDoNotAddDistance() {
        val meter = TripMeter(0, 1)
        meter.sample(start, 1000, 4f, 0f)
        meter.sample(Spot(52.00001, 13.0, 2), 2000, 5f, null)
        meter.sample(Spot(40.0, 2.0, 3), 3000, 5f, null)
        meter.sample(end, 4000, 100f, 0f)
        meter.sample(end, 72000, 4f, null)
        assertEquals(0.0, meter.summary(75000).metres, 0.0)
        assertEquals(end, meter.parking(75000))
    }

    @Test fun historyKeepsNewestThirtyAndPreservesPreviousParkingOnDropout() {
        var data = DriveData(parking = start)
        repeat(40) { data = data.completed(Trip(it.toLong(), 500.0, 30), null) }
        data = data.completed(Trip(41, 90.0, 9), null)
        assertEquals(start, data.parking)
        assertEquals(30, data.history.size)
        assertEquals(39L, data.history.first().time)
        assertEquals(10L, data.history.last().time)
    }

    @Test fun repeatedDisconnectIsSafe() {
        Trips.begin()
        Trips.finish()
        val finished = Trips.state.value
        Trips.finish()
        assertNull(finished.live)
        assertEquals(finished, Trips.state.value)
    }

    @Test fun pricesIgnoreClosedAndMissingGradesAndSortByPriceThenDistance() {
        val stations = parseStations("""{"ok":true,"stations":[
            {"brand":"A","street":"Weg","place":"Ort","dist":1,"isOpen":true,"e10":1.79,"diesel":false},
            {"brand":"B","street":"Ring","place":"Ort","dist":4,"isOpen":true,"e10":1.69,"diesel":1.54},
            {"brand":"C","street":"Tor","place":"Ort","dist":2,"isOpen":true,"e10":1.69},
            {"brand":"D","street":"Tor","place":"Ort","dist":1,"isOpen":false,"e10":1.29}
        ]}""")
        assertEquals(listOf("C", "B", "A"), stations.cheapest(Fuel.E10).map { it.name })
        assertEquals("B", stations.cheapest(Fuel.DIESEL).single().name)
        assertTrue(stations.cheapest(Fuel.E5).isEmpty())
        assertFalse(FuelPrices.valid("00000000-0000-0000-0000-000000000002"))
        assertTrue(runCatching { parseStations("""{"ok":false}""") }.isFailure)
    }
}
