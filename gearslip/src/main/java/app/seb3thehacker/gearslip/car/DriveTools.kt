package app.seb3thehacker.gearslip.car

import android.content.Intent
import android.net.Uri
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
internal fun DriveTools(car: Boolean) {
    val context = LocalContext.current
    val data by Trips.state.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    var fuel by remember { mutableStateOf(Fuel.E10) }
    var result by remember { mutableStateOf<FuelPrices.Result?>(null) }
    var message by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val nav = if (car) LocalCarNavigator.current else null
    val apps = if (car) rememberAllEntries().filter { it.template?.isNavigation == true } else emptyList()

    fun open(uri: String) {
        if (runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }.isFailure) {
            message = R.string.drive_no_map
        }
    }

    fun navigate(query: String) {
        if (nav == null) {
            open("geo:0,0?q=${Uri.encode(query)}")
            return
        }
        val choice = apps.firstOrNull { it.componentId == CarSettings.lastNav.value } ?: apps.firstOrNull()
        val template = choice?.template
        if (template == null) message = R.string.drive_no_map
        else {
            CarServices.connectNav(template, CarEnvironment.frame.value, query)
            nav.home()
        }
    }

    fun locate(forPrices: Boolean) {
        if (busy) return
        if (forPrices && !FuelPrices.valid(AppSettings.getString(context, FuelPrices.KEY, ""))) {
            message = R.string.drive_key_missing
            return
        }
        busy = true
        message = 0
        if (forPrices) result = null
        scope.launch {
            try {
                val point = currentSpot(context)
                if (point == null) message = R.string.drive_no_fix
                else if (forPrices) {
                    result = FuelPrices.load(context, point)
                    if (result == null) message = R.string.drive_error
                } else Trips.park(point)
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

    val layout = if (car) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
    Column(layout.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(R.string.drive_park, R.string.drive_trips, R.string.drive_fuel).forEachIndexed { index, id ->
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
                            enabled = !busy) { locate(false) }
                        Text(stringResource(R.string.drive_park_info))
                        if (!car && spot != null) TextButton({ Trips.park(null) }) { Text(stringResource(R.string.drive_park_clear)) }
                    }
                    1 -> {
                        data.live?.let {
                            Text(stringResource(R.string.drive_now), style = MaterialTheme.typography.titleMedium)
                            TripRow(it)
                        }
                        Text(stringResource(R.string.drive_history), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.drive_total, data.history.size, data.history.sumOf { it.metres } / 1000))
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
                        data.history.forEach { HorizontalDivider(); TripRow(it) }
                    }
                    2 -> {
                        if (!car) FuelKey({ open(FuelPrices.SITE) }) { result = null; message = 0 }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Fuel.entries.forEach { item ->
                                Action(car, item.label, Modifier.weight(1f), active = fuel == item) { fuel = item }
                            }
                        }
                        Text(stringResource(R.string.drive_fuel_note), style = MaterialTheme.typography.bodySmall)
                        Action(car, stringResource(if (busy) R.string.drive_wait else R.string.drive_lookup),
                            active = true, enabled = !busy) { locate(true) }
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
            }
        }
    }
}

@Composable
private fun TripRow(trip: Trip) {
    val duration = "%d:%02d:%02d".format(trip.seconds / 3600, trip.seconds / 60 % 60, trip.seconds % 60)
    Text(stamp(trip.time))
    Text(stringResource(R.string.drive_stats, trip.metres / 1000, duration, trip.average),
        style = MaterialTheme.typography.titleMedium)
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
