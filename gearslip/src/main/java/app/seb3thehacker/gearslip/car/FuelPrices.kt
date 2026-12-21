package app.seb3thehacker.gearslip.car

import android.content.Context
import android.os.SystemClock
import app.seb3thehacker.gearslip.AppSettings
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

internal enum class Fuel(val id: String, val label: String) {
    E5("e5", "Super E5"), E10("e10", "Super E10"), DIESEL("diesel", "Diesel")
}

/** The phone and car may both be showing setup when the first selection is made. */
internal class FuelSelection {
    companion object {
        val shared = FuelSelection()
        private const val KEY = "fuel_grade"
    }

    private val current = MutableStateFlow<Fuel?>(null)
    val grade = current.asStateFlow()

    @Synchronized fun init(context: Context) {
        val id = AppSettings.getString(context, KEY, "")
        current.value = Fuel.entries.firstOrNull { it.id == id }
    }

    @Synchronized fun confirm(context: Context, fuel: Fuel) {
        init(context)
        if (current.value != null) return
        AppSettings.putString(context, KEY, fuel.id)
        current.value = fuel
    }
}

internal data class Station(val name: String, val address: String, val km: Double, val prices: Map<Fuel, Double>)

internal fun parseStations(text: String): List<Station> {
    val root = JSONObject(text)
    require(root.optBoolean("ok"))
    val rows = root.getJSONArray("stations")
    return (0 until rows.length()).mapNotNull { i ->
        val s = rows.getJSONObject(i)
        if (!s.optBoolean("isOpen")) return@mapNotNull null
        val prices = Fuel.entries.mapNotNull { fuel ->
            val price = s.optDouble(fuel.id)
            if (price.isFinite() && price > 0) fuel to price else null
        }.toMap()
        val km = s.optDouble("dist")
        if (prices.isEmpty() || !km.isFinite() || km < 0) return@mapNotNull null
        val street = s.optString("street")
        val place = s.optString("place")
        if (street.isBlank() || place.isBlank()) return@mapNotNull null
        val number = if (s.isNull("houseNumber")) "" else s.optString("houseNumber")
        val address = listOf("$street $number".trim(), "${s.optString("postCode")} $place".trim()).joinToString(", ")
        Station(s.optString("brand").ifBlank { s.optString("name") }, address, km, prices)
    }
}

internal fun List<Station>.cheapest(fuel: Fuel) = filter { fuel in it.prices }
    .sortedWith(compareBy<Station> { it.prices.getValue(fuel) }.thenBy { it.km }).take(10)

internal suspend fun currentSpot(context: Context): Spot? = withContext(Dispatchers.IO) {
    val location = runCatching { SavedPlaces.locate(context) }.getOrNull() ?: return@withContext null
    val age = SystemClock.elapsedRealtime() - location.elapsedRealtimeNanos / 1_000_000
    Spot(location.latitude, location.longitude, location.time).takeIf {
        it.valid && age in 0..60_000 && location.hasAccuracy() && location.accuracy <= 100
    }
}

internal object FuelPrices {
    const val SITE = "https://creativecommons.tankerkoenig.de/"
    const val KEY = "tankerkoenig_key"
    private val format = Regex("[0-9a-fA-F]{8}-(?:[0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}")
    fun valid(key: String) = format.matches(key) && !key.startsWith("00000000-0000-0000-0000-")

    data class Result(val time: Long, val origin: Spot, val stations: List<Station>)
    private var nextRequest = 0L
    private val lock = Mutex()
    @Volatile private var cached: Result? = null

    /** One request covers all three grades. Reuse it for a minute across phone and car. */
    fun invalidate() { cached = null }

    private fun fetch(key: String, spot: Spot): Result? {
        val now = SystemClock.elapsedRealtime()
        if (now < nextRequest) return cached?.takeIf { it.origin.metresTo(spot) < 500 }
        nextRequest = now + 60_000
        cached = null
        val coords = "lat=%.3f&lng=%.3f".format(Locale.US, spot.lat, spot.lon)
        val url = URL("${SITE}json/list.php?$coords&rad=10&type=all&sort=dist&apikey=$key")
        val conn = url.openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            check(conn.responseCode == 200)
            val rows = conn.inputStream.bufferedReader().use { parseStations(it.readText()) }
            Result(System.currentTimeMillis(), spot, rows)
        } finally {
            conn.disconnect()
        }
    }

    suspend fun load(context: Context, spot: Spot) = withContext(Dispatchers.IO) {
        lock.withLock {
            val key = AppSettings.getString(context, KEY, "")
            require(valid(key))
            val response = fetch(key, spot)
            if (key != AppSettings.getString(context, KEY, "")) return@withLock null
            cached = response
            response
        }
    }
}
