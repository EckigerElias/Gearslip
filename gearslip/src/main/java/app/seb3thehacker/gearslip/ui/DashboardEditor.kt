package app.seb3thehacker.gearslip.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.seb3thehacker.gearslip.R
import app.seb3thehacker.gearslip.car.*

@Composable
internal fun DashboardEditor() {
    val context = LocalContext.current
    val profile by Dashboards.profile.collectAsState()
    val layout by Dashboards.active.collectAsState()
    val tiles = layout.tiles
    val bounds = remember(layout) { mutableMapOf<DashWidget, Rect>() }
    var selected by remember(profile) { mutableStateOf(tiles.first().widget) }
    var target by remember(layout) { mutableStateOf<DashWidget?>(null) }
    var adding by remember { mutableStateOf(false) }
    val index = tiles.indexOfFirst { it.widget == selected }.coerceAtLeast(0)
    val tile = tiles[index]
    fun save(next: List<DashTile>) = Dashboards.update(context, DashboardLayout(next))

    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(DashboardLayout.COUNT) { i ->
                FilterChip(profile == i, { Dashboards.select(context, i) },
                    label = { Text(stringResource(R.string.widget_profile, i + 1)) })
            }
        }
        Text(stringResource(R.string.widget_hint), style = MaterialTheme.typography.bodyMedium)
        layout.rows().forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { item ->
                    val id = item.widget
                    Surface(
                        onClick = { selected = id },
                        color = when (id) {
                            target -> MaterialTheme.colorScheme.tertiaryContainer
                            tile.widget -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f).onGloballyPositioned { bounds[id] = it.boundsInRoot() }
                            .pointerInput(layout, id) {
                                var point = Offset.Zero
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        selected = id
                                        point = (bounds[id]?.topLeft ?: Offset.Zero) + it
                                    },
                                    onDragCancel = { target = null },
                                    onDragEnd = {
                                        val to = tiles.indexOfFirst { it.widget == target }
                                        target = null
                                        Dashboards.update(context, layout.move(tiles.indexOf(item), to))
                                    },
                                    onDrag = { change, delta ->
                                        change.consume()
                                        point += delta
                                        target = bounds.entries.firstOrNull { it.value.contains(point) }?.key
                                    },
                                )
                            },
                    ) { Text(stringResource(id.label), Modifier.padding(12.dp)) }
                }
                if (row.size == 1 && !row.first().wide) Spacer(Modifier.weight(1f))
            }
        }
        Text(stringResource(tile.widget.label), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton({ Dashboards.update(context, layout.move(index, index - 1)) }, enabled = index > 0) { Text("↑") }
            OutlinedButton({ Dashboards.update(context, layout.move(index, index + 1)) }, enabled = index < tiles.lastIndex) { Text("↓") }
            TextButton({
                val next = tiles - tile
                selected = next.first().widget
                save(next)
            }, enabled = tiles.size > 1) { Text(stringResource(R.string.widget_remove)) }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(stringResource(R.string.widget_wide), Modifier.weight(1f))
            Switch(tile.wide, { wide -> save(tiles.map { if (it == tile) it.copy(wide = wide) else it }) })
        }
        Box {
            Button({ adding = true }, enabled = tiles.size < DashWidget.entries.size) {
                Text(stringResource(R.string.widget_add))
            }
            DropdownMenu(adding, { adding = false }) {
                DashWidget.entries.filter { id -> tiles.none { it.widget == id } }.forEach { id ->
                    DropdownMenuItem(text = { Text(stringResource(id.label)) }, onClick = {
                        adding = false
                        selected = id
                        save(tiles + DashTile(id))
                    })
                }
            }
        }
        TextButton({
            val preset = DashboardLayout.preset(profile)
            selected = preset.tiles.first().widget
            Dashboards.update(context, preset)
        }) { Text(stringResource(R.string.widget_reset)) }
    }
}
