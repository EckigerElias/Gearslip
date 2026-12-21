package app.seb3thehacker.gearslip.car

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.seb3thehacker.gearslip.AppSettings
import app.seb3thehacker.gearslip.R
import app.seb3thehacker.gearslip.car.theme.GsButton
import app.seb3thehacker.gearslip.car.theme.GsTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private fun stamp(ms: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ms))

@Composable
private fun Action(car: Boolean, label: String, modifier: Modifier = Modifier.fillMaxWidth(),
                   active: Boolean = false, enabled: Boolean = true, click: () -> Unit) {
    val padding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
    if (car) GsButton(click, modifier, if (active) GsTone.Primary else GsTone.Tonal,
        enabled = enabled, contentPadding = padding) { Text(label) }
    else if (active) Button(click, modifier, enabled = enabled, contentPadding = padding) { Text(label) }
    else OutlinedButton(click, modifier, enabled = enabled, contentPadding = padding) { Text(label) }
}

@Composable
private fun navigationAction(car: Boolean, onError: (Int) -> Unit): (String) -> Unit {
    val context = LocalContext.current
    val nav = if (car) LocalCarNavigator.current else null
    val apps = if (car) rememberAllEntries().filter { it.template?.isNavigation == true } else emptyList()

    fun open(uri: String) {
        if (runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }.isFailure) {
            onError(R.string.drive_no_map)
        }
    }

    fun navigate(query: String) {
        if (nav == null) {
            open("geo:0,0?q=${Uri.encode(query)}")
            return
        }
        val choice = apps.firstOrNull { it.componentId == CarSettings.lastNav.value } ?: apps.firstOrNull()
        val template = choice?.template
        if (template == null) onError(R.string.drive_no_map)
        else {
            CarServices.connectNav(template, CarEnvironment.frame.value, query)
            nav.home()
        }
    }

    return ::navigate
}

@Composable
internal fun DriveTools(car: Boolean) {
    val context = LocalContext.current
    val data by Trips.state.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    var message by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val navigate = navigationAction(car) { message = it }

    fun locate() {
        if (busy) return
        busy = true
        message = 0
        scope.launch {
            try {
                val point = currentSpot(context)
                if (point == null) message = R.string.drive_no_fix else Trips.park(point)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = R.string.drive_no_fix
            } finally {
                busy = false
            }
        }
    }

    val layout = if (car) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
    Column(layout.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(R.string.drive_park, R.string.drive_trips).forEachIndexed { index, id ->
                Action(car, stringResource(id), Modifier.weight(1f), active = tab == index, enabled = !busy) {
                    tab = index
                    message = 0
                }
            }
        }
        if (message != 0) Text(stringResource(message), color = MaterialTheme.colorScheme.error)
        key(tab) {
            val body = if (car) Modifier.weight(1f).verticalScroll(rememberScrollState()) else Modifier
            Column(body.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (tab) {
                    0 -> {
                        val spot = data.parking
                        if (spot == null) Text(stringResource(R.string.drive_park_empty))
                        else {
                            Text(stamp(spot.time), style = MaterialTheme.typography.titleLarge)
                            Text(spot.coordinates)
                            Action(car, stringResource(R.string.drive_map), active = true) { navigate(spot.coordinates) }
                        }
                        Action(car, stringResource(if (busy) R.string.drive_wait else R.string.drive_park_here),
                            enabled = !busy) { locate() }
                        Text(stringResource(R.string.drive_park_info))
                        if (!car && spot != null) TextButton({ Trips.park(null) }) { Text(stringResource(R.string.drive_park_clear)) }
                    }
                    1 -> {
                        data.live?.let {
                            Text(stringResource(R.string.drive_now), style = MaterialTheme.typography.titleMedium)
                            StatBlock(car) { TripRow(it) }
                        }
                        Text(stringResource(R.string.drive_history), style = MaterialTheme.typography.titleMedium)
                        var days by remember { mutableIntStateOf(0) }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(7 to R.string.drive_period_week, 30 to R.string.drive_period_month,
                                0 to R.string.drive_period_all).forEach { (period, label) ->
                                Action(car, stringResource(label), Modifier.weight(1f), active = days == period) {
                                    days = period
                                }
                            }
                        }
                        val zone = java.time.ZoneId.systemDefault()
                        val history = data.history.inPeriod(days, java.time.LocalDate.now(zone), zone)
                        if (history.isEmpty()) Text(stringResource(R.string.drive_empty))
                        else TripOverview(car, history)
                        Text(stringResource(R.string.drive_trip_note), style = MaterialTheme.typography.bodySmall)
                        if (!car && data.history.isNotEmpty()) {
                            var confirm by remember { mutableStateOf(false) }
                            TextButton({ confirm = true }) { Text(stringResource(R.string.drive_clear)) }
                            if (confirm) AlertDialog(
                                onDismissRequest = { confirm = false },
                                title = { Text(stringResource(R.string.drive_clear)) },
                                confirmButton = { TextButton({ Trips.clearHistory(); confirm = false }) { Text(stringResource(R.string.clear)) } },
                                dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } },
                            )
                        }
                        history.forEach { trip ->
                            HorizontalDivider()
                            StatBlock(car) { TripRow(trip) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FuelScreen(car: Boolean) {
    val context = LocalContext.current
    val selection = remember { FuelSelection.shared.also { it.init(context) } }
    val selected by selection.grade.collectAsState()
    var draft by remember { mutableStateOf<Fuel?>(null) }
    var result by remember { mutableStateOf<FuelPrices.Result?>(null) }
    var message by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val navigate = navigationAction(car) { message = it }

    fun locate() {
        if (busy) return
        if (!FuelPrices.valid(AppSettings.getString(context, FuelPrices.KEY, ""))) {
            message = R.string.drive_key_missing
            return
        }
        busy = true
        message = 0
        result = null
        scope.launch {
            try {
                val point = currentSpot(context)
                if (point == null) message = R.string.drive_no_fix
                else {
                    result = FuelPrices.load(context, point)
                    if (result == null) message = R.string.drive_error
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Transport errors may contain the request URL, including the private key.
                message = R.string.drive_error
            } finally {
                busy = false
            }
        }
    }

    val layout = if (car) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxWidth()
    Column(layout.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val fuel = selected
        if (fuel == null) {
            Text(stringResource(R.string.fuel_choose), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.fuel_once))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Fuel.entries.forEach { item ->
                    Action(car, item.label, Modifier.weight(1f), active = draft == item) { draft = item }
                }
            }
            draft?.let { choice ->
                Action(car, stringResource(R.string.fuel_lock, choice.label), active = true) {
                    selection.confirm(context, choice)
                }
            }
            return@Column
        }
        Text(stringResource(R.string.drive_fuel) + " · " + fuel.label, style = MaterialTheme.typography.titleMedium)
        if (!car) FuelKey({
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(FuelPrices.SITE))) }
                .onFailure { message = R.string.drive_error }
        }) { result = null; message = 0 }
        if (message != 0) Text(stringResource(message), color = MaterialTheme.colorScheme.error)
        Text(stringResource(R.string.drive_fuel_note), style = MaterialTheme.typography.bodySmall)
        Action(car, stringResource(if (busy) R.string.drive_wait else R.string.drive_lookup),
            active = true, enabled = !busy) { locate() }
        result?.let { prices ->
            Text(stamp(prices.time) + " · " + stringResource(R.string.drive_source))
            val stations = prices.stations.cheapest(fuel)
            if (stations.isEmpty()) Text(stringResource(R.string.drive_none))
            stations.forEach { station ->
                Action(car, stringResource(R.string.drive_station, station.prices.getValue(fuel),
                    station.name, station.km, station.address)) { navigate(station.address) }
            }
        }
    }
}

private fun duration(seconds: Long) = "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)

@Composable
private fun StatBlock(car: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    val modifier = if (car) Modifier.indication(source, FocusRingIndication).focusable(interactionSource = source)
        .padding(8.dp) else Modifier
    Column(Modifier.fillMaxWidth().then(modifier), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

@Composable
private fun TripOverview(car: Boolean, history: List<Trip>) {
    val stats = remember(history) { TripStats(history) }
    StatBlock(car) {
        Text(stringResource(R.string.drive_total, history.size, stats.metres / 1000),
            style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.drive_time_total, duration(stats.seconds), stats.average))
        Text(stringResource(R.string.drive_average_trip, stats.meanKm, duration(stats.meanSeconds)))
    }
    StatBlock(car) {
        Text(stringResource(R.string.drive_records, stats.longestMetres / 1000, duration(stats.longestSeconds)))
        MotionStats(stats.peakKmh, stats.movingMs, stats.stoppedMs)
        if (stats.movingMs + stats.stoppedMs > 0) {
            Text(stringResource(R.string.drive_motion_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun MotionStats(peak: Double?, moving: Long, stopped: Long) {
    if (peak != null) Text(stringResource(R.string.drive_peak, peak))
    if (moving + stopped > 0) {
        Text(stringResource(R.string.drive_motion, duration(moving / 1000), duration(stopped / 1000)))
    }
}

@Composable
private fun TripRow(trip: Trip) {
    val duration = duration(trip.seconds)
    Text(stamp(trip.time))
    Text(stringResource(R.string.drive_stats, trip.metres / 1000, duration, trip.average),
        style = MaterialTheme.typography.titleMedium)
    MotionStats(trip.peakKmh, trip.movingMs, trip.stoppedMs)
}

@Composable
private fun FuelKey(register: () -> Unit, changed: () -> Unit) {
    val context = LocalContext.current
    var saved by remember { mutableStateOf(AppSettings.getString(context, FuelPrices.KEY, "")) }
    var draft by remember { mutableStateOf(saved) }
    fun save(value: String) {
        AppSettings.putString(context, FuelPrices.KEY, value)
        saved = value
        draft = value
        FuelPrices.invalidate()
        changed()
    }
    OutlinedTextField(
        draft, { draft = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(stringResource(R.string.drive_key)) },
        visualTransformation = PasswordVisualTransformation(),
        isError = draft.isNotEmpty() && !FuelPrices.valid(draft),
    )
    Row {
        TextButton({ save(draft) }, enabled = draft != saved && FuelPrices.valid(draft)) {
            Text(stringResource(if (saved.isNotEmpty() && saved == draft) R.string.drive_saved else R.string.save))
        }
        if (saved.isNotEmpty()) TextButton({ save("") }) { Text(stringResource(R.string.drive_clear_key)) }
    }
    TextButton(register) { Text(stringResource(R.string.drive_key_link)) }
}
