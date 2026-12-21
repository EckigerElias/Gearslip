package app.seb3thehacker.gearslip

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import app.seb3thehacker.gearslip.car.DashboardLayout
import app.seb3thehacker.gearslip.car.Dashboards
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class DriveLink(val label: Int) {
    ANY(R.string.auto_any), WIRELESS(R.string.auto_wifi), USB(R.string.auto_usb);

    fun matches(wireless: Boolean) = this == ANY || wireless == (this == WIRELESS)
}

internal data class DriveRules(
    val link: DriveLink = DriveLink.ANY,
    val startBlitzer: Boolean = false,
    val stopBlitzer: Boolean = false,
    val restoreProfile: Boolean = false,
    val profile: Int = -1,
) {
    fun encode() = listOf(link.name, startBlitzer, stopBlitzer, restoreProfile, profile).joinToString(",")

    companion object {
        fun decode(raw: String): DriveRules {
            val parts = raw.split(',')
            val link = DriveLink.entries.find { it.name == parts.first() } ?: return DriveRules()
            if (parts.size != 5) return DriveRules()
            return DriveRules(link, parts[1] == "true", parts[2] == "true", parts[3] == "true",
                parts[4].toIntOrNull()?.takeIf { it in 0 until DashboardLayout.COUNT } ?: -1)
        }
    }
}

/** Ignore repeated video setup and failure followed by disconnect. */
internal class DriveSession {
    private var active: Boolean? = null
    private var previousProfile = -1
    private var appliedProfile = -1

    fun start(wireless: Boolean, rules: DriveRules, currentProfile: Int = -1): Boolean {
        if (active != null) return false
        active = rules.link.matches(wireless)
        previousProfile = currentProfile
        appliedProfile = rules.profile
        return active == true
    }

    fun restore(currentProfile: Int): Int? =
        previousProfile.takeIf { active == true && it >= 0 && currentProfile == appliedProfile }

    fun finish(): Boolean {
        val matched = active == true
        active = null
        return matched
    }
}

internal object DriveAutomations {
    private const val KEY = "drive_rules"
    private val receiver = ComponentName("de.blitzer.plus", "de.blitzer.service.BlitzerBroadcastReceiver")
    private val session = DriveSession()
    private var app: Context? = null
    private val settings = MutableStateFlow(DriveRules())
    val rules = settings.asStateFlow()
    private val last = MutableStateFlow<Int?>(null)
    val status = last.asStateFlow()

    @Synchronized fun init(context: Context) {
        app = context.applicationContext
        settings.value = DriveRules.decode(AppSettings.getString(context, KEY, ""))
    }

    fun save(context: Context, rules: DriveRules) {
        AppSettings.putString(context, KEY, rules.encode())
        settings.value = rules
    }

    @Synchronized fun start(wireless: Boolean) {
        val context = app ?: return
        val rules = settings.value
        if (!session.start(wireless, rules, Dashboards.profile.value)) return
        if (rules.profile >= 0) Dashboards.select(context, rules.profile)
        if (rules.startBlitzer) send(context, true)
    }

    @Synchronized fun finish() {
        val context = app ?: return
        val previous = session.restore(Dashboards.profile.value)
        if (!session.finish()) return
        val rules = settings.value
        if (rules.stopBlitzer) send(context, false)
        if (rules.restoreProfile && previous != null) Dashboards.select(context, previous)
    }

    // Blitzer.de PRO's documented Tasker interface. Delivery is not an acknowledgement.
    private fun send(context: Context, start: Boolean) {
        last.value = runCatching {
            val info = context.packageManager.getReceiverInfo(receiver, 0)
            if (!info.enabled || !info.exported || !info.applicationInfo.enabled) return@runCatching R.string.auto_missing
            val intent = if (start) Intent("de.blitzer.APP_MODE").putExtra("mode", "START")
                else Intent("de.blitzer.KILL_APP")
            context.sendBroadcast(intent.setComponent(receiver))
            if (start) R.string.auto_start_sent else R.string.auto_stop_sent
        }.getOrElse { R.string.auto_missing }
    }
}
