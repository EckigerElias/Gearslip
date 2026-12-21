package app.seb3thehacker.gearslip.car

import android.content.Context
import android.os.SystemClock
import app.seb3thehacker.gearslip.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

internal data class Spot(val lat: Double, val lon: Double, val time: Long) {
    val valid get() = lat in -90.0..90.0 && lon in -180.0..180.0 && (lat != 0.0 || lon != 0.0)
    val coordinates get() = "%.6f,%.6f".format(java.util.Locale.US, lat, lon)

    fun metresTo(other: Spot): Double {
        val a = sin(Math.toRadians(other.lat - lat) / 2).pow(2) +
            cos(Math.toRadians(lat)) * cos(Math.toRadians(other.lat)) *
            sin(Math.toRadians(other.lon - lon) / 2).pow(2)
        return 12_742_000 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}

internal data class Trip(
    val time: Long,
    val metres: Double,
    val seconds: Long,
    val peakKmh: Double? = null,
    val movingMs: Long = 0,
    val stoppedMs: Long = 0,
) {
    fun toJson(): JSONArray = JSONArray().put(time).put(metres).put(seconds)
        .put(peakKmh ?: JSONObject.NULL).put(movingMs).put(stoppedMs)

    companion object {
        // Older summaries only stored the first three fields.
        fun fromJson(t: JSONArray) = Trip(
            t.getLong(0), t.getDouble(1), t.getLong(2),
            t.optDouble(3).takeIf { it.isFinite() && it >= 0 }, t.optLong(4), t.optLong(5),
        )
    }

    val average get() = 3.6 * metres / seconds.coerceAtLeast(1)
}

internal fun List<Trip>.inPeriod(days: Int, today: java.time.LocalDate, zone: java.time.ZoneId): List<Trip> {
    if (days == 0) return this
    val start = today.minusDays(days - 1L).atStartOfDay(zone).toInstant().toEpochMilli()
    val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return filter { it.time in start until end }
}

internal class TripStats(trips: List<Trip>) {
    val metres = trips.sumOf { it.metres }
    val seconds = trips.sumOf { it.seconds }
    val meanKm = metres / 1000 / trips.size.coerceAtLeast(1)
    val meanSeconds = seconds / trips.size.coerceAtLeast(1)
    val longestMetres = trips.maxOfOrNull { it.metres } ?: 0.0
    val longestSeconds = trips.maxOfOrNull { it.seconds } ?: 0L
    val peakKmh = trips.mapNotNull { it.peakKmh }.maxOrNull()
    val movingMs = trips.sumOf { it.movingMs }
    val stoppedMs = trips.sumOf { it.stoppedMs }
    val average get() = 3.6 * metres / seconds.coerceAtLeast(1)
}

/** The anchor is kept until the phone has moved beyond the GPS noise floor. */
internal class TripMeter(private val start: Long, private val wallTime: Long) {
    private var anchor: Spot? = null
    private var anchorAt = 0L
    private var latest: Spot? = null
    private var latestAt = 0L
    private var moving = false
    private var distance = 0.0
    private var lastSpeed: Float? = null
    private var peakKmh: Double? = null
    private var movingMs = 0L
    private var stoppedMs = 0L

    fun sample(point: Spot, at: Long, accuracy: Float, speed: Float?) {
        if (!point.valid || accuracy !in 0f..40f || at < start || at <= latestAt) return
        val from = anchor
        if (from != null && at - anchorAt <= 60_000) {
            val metres = from.metresTo(point)
            if (metres > 100.0 * (at - anchorAt) / 1000 + 15) return
            if (speed != null && speed < 0.8f) {
                anchor = point
                anchorAt = at
            } else if (metres >= max(6.0, accuracy.toDouble())) {
                distance += metres
                anchor = point
                anchorAt = at
            }
        } else {
            anchor = point
            anchorAt = at
        }
        // Split each short interval between its endpoints. Never count lost GPS as a stop.
        val current = speed?.takeIf { it in 0f..100f }
        val previousSpeed = lastSpeed
        val dt = at - latestAt
        if (current != null) {
            peakKmh = max(peakKmh ?: 0.0, current * 3.6)
            if (previousSpeed != null && dt in 1..10_000) {
                val rolling = (if (previousSpeed >= 0.8f) dt / 2 else 0L) +
                    (if (current >= 0.8f) dt - dt / 2 else 0L)
                movingMs += rolling
                stoppedMs += dt - rolling
            }
        }
        lastSpeed = current
        val previous = latest
        moving = if (speed != null) speed > 3f else previous != null &&
            previous.metresTo(point) > max(accuracy.toDouble(), 3.0 * (at - latestAt) / 1000)
        latest = point
        latestAt = at
    }

    fun parking(end: Long) = latest?.takeIf { !moving && end - latestAt in 0..60_000 }
    fun summary(end: Long) = Trip(
        wallTime, distance, ((end - start) / 1000).coerceAtLeast(0), peakKmh, movingMs, stoppedMs,
    )
}

internal data class DriveData(
    val parking: Spot? = null,
    val history: List<Trip> = emptyList(),
    val live: Trip? = null,
) {
    fun completed(trip: Trip, spot: Spot?): DriveData {
        val recent = if (trip.metres >= 100) (listOf(trip) + history).take(30) else history
        return DriveData(spot ?: parking, recent)
    }
}

internal object Trips {
    private const val KEY = "drive_data"
    private val flow = MutableStateFlow(DriveData())
    val state = flow.asStateFlow()
    private var context: Context? = null
    private var meter: TripMeter? = null

    @Synchronized fun init(app: Context) {
        if (context != null) return
        context = app.applicationContext
        val json = AppSettings.getString(app, KEY, "")
        if (json.isEmpty()) return
        flow.value = runCatching {
            val root = JSONObject(json)
            val spot = root.optJSONArray("park")?.let { Spot(it.getDouble(0), it.getDouble(1), it.getLong(2)) }
            val list = root.getJSONArray("trips")
            DriveData(spot, List(list.length()) { i ->
                val t = list.getJSONArray(i)
                Trip.fromJson(t)
            })
        }.getOrDefault(DriveData())
    }

    @Synchronized fun begin() {
        if (meter != null) return
        val now = SystemClock.elapsedRealtime()
        meter = TripMeter(now, System.currentTimeMillis())
        flow.value = flow.value.copy(live = meter?.summary(now))
    }

    @Synchronized fun sample(location: android.location.Location) {
        val active = meter ?: return
        if (!location.hasAccuracy()) return
        active.sample(Spot(location.latitude, location.longitude, location.time),
            location.elapsedRealtimeNanos / 1_000_000, location.accuracy, location.speed.takeIf { location.hasSpeed() })
        flow.value = flow.value.copy(live = active.summary(SystemClock.elapsedRealtime()))
    }

    @Synchronized fun finish() {
        val active = meter ?: return
        meter = null
        val end = SystemClock.elapsedRealtime()
        save(flow.value.completed(active.summary(end), active.parking(end)))
    }

    @Synchronized fun park(spot: Spot?) = save(flow.value.copy(parking = spot))
    @Synchronized fun clearHistory() = save(flow.value.copy(history = emptyList()))

    private fun save(data: DriveData) {
        flow.value = data
        val root = JSONObject()
        data.parking?.let { root.put("park", JSONArray().put(it.lat).put(it.lon).put(it.time)) }
        val list = JSONArray()
        data.history.forEach { list.put(it.toJson()) }
        root.put("trips", list)
        context?.let { AppSettings.putString(it, KEY, root.toString()) }
    }
}
