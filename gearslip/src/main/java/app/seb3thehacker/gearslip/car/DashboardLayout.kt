package app.seb3thehacker.gearslip.car

import android.content.Context
import app.seb3thehacker.gearslip.AppSettings
import app.seb3thehacker.gearslip.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class DashWidget(val label: Int) {
    CLOCK(R.string.widget_clock), SPEED(R.string.widget_speed), MEDIA(R.string.crumb_media),
    WEATHER(R.string.widget_weather), TRIP(R.string.drive_trips), FUEL(R.string.drive_fuel),
    BATTERY(R.string.widget_battery), MAP(R.string.widget_map),
    AGENDA(R.string.widget_calendar), NOTICES(R.string.notif_title)
}

internal data class DashTile(val widget: DashWidget, val wide: Boolean = false)

internal data class DashboardLayout(val tiles: List<DashTile>) {
    fun rows(singleColumn: Boolean = false): List<List<DashTile>> = buildList {
        var index = 0
        while (index < tiles.size) {
            val a = tiles[index++]
            val b = tiles.getOrNull(index)
            if (!singleColumn && !a.wide && b != null && !b.wide) {
                add(listOf(a, b))
                index++
            } else add(listOf(a))
        }
    }

    fun move(from: Int, to: Int): DashboardLayout {
        if (from !in tiles.indices || to !in tiles.indices || from == to) return this
        return DashboardLayout(tiles.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun encode() = tiles.joinToString(",") { it.widget.name + if (it.wide) "+" else "" }

    companion object {
        const val COUNT = 3
        fun preset(index: Int) = DashboardLayout(when (index) {
            1 -> listOf(DashWidget.SPEED, DashWidget.CLOCK, DashWidget.MEDIA, DashWidget.TRIP,
                DashWidget.MAP, DashWidget.FUEL)
            2 -> listOf(DashWidget.WEATHER, DashWidget.BATTERY, DashWidget.CLOCK, DashWidget.AGENDA)
            else -> listOf(DashWidget.WEATHER, DashWidget.AGENDA, DashWidget.NOTICES)
        }.map { DashTile(it, index == 0) })

        fun decode(raw: String, index: Int): DashboardLayout {
            val tiles = raw.split(',').mapNotNull { item ->
                DashWidget.entries.find { it.name == item.removeSuffix("+") }?.let {
                    DashTile(it, item.endsWith("+"))
                }
            }.distinctBy { it.widget }
            return if (tiles.isEmpty()) preset(index) else DashboardLayout(tiles)
        }
    }
}

internal object Dashboards {
    private const val ACTIVE = "dashboard_active"
    private val current = MutableStateFlow(0)
    val profile = current.asStateFlow()
    private val layout = MutableStateFlow(DashboardLayout.preset(0))
    val active = layout.asStateFlow()

    fun init(context: Context) {
        select(context, AppSettings.getString(context, ACTIVE, "0").toIntOrNull() ?: 0, false)
    }

    @Synchronized fun select(context: Context, index: Int, save: Boolean = true) {
        val slot = index.coerceIn(0, DashboardLayout.COUNT - 1)
        if (save) AppSettings.putString(context, ACTIVE, slot.toString())
        current.value = slot
        layout.value = DashboardLayout.decode(AppSettings.getString(context, "dashboard_$slot", ""), slot)
    }

    @Synchronized fun update(context: Context, next: DashboardLayout) {
        if (next.tiles.isEmpty()) return
        AppSettings.putString(context, "dashboard_${current.value}", next.encode())
        layout.value = next
    }
}
