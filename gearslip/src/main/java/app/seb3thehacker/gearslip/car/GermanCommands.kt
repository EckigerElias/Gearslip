package app.seb3thehacker.gearslip.car

import java.util.Locale

enum class VoiceLanguage(val locale: Locale, val label: String) {
    DE(Locale.GERMANY, "Deutsch"), EN(Locale.US, "English")
}

internal fun spoken(english: String, german: String) =
    if (CarSettings.voiceLanguage.value == VoiceLanguage.DE) german else english

/** Reuse the same action handlers, including the restrictions on commands from other apps. */
internal object GermanCommands {
    private val navigation = Regex("^(?:navigiere|navigier|fahre|fahr|bring mich|bringe mich|route|navigation) (?:nach|zu|zur|zum|in die|ins|in den) (.+)$")
    private val call = Regex("^(?:ruf|rufe) (.+) an$")
    private val play = Regex("^(?:spiel|spiele|höre) (.+)$")
    private val open = Regex("^(?:öffne|öffnen|oeffne|starte|zeig mir|zeige mir|zeige|zeig|wechsel zu|wechsle zu) (.+)$")

    fun canonical(text: String): String {
        val t = text.removePrefix("bitte ").removePrefix("kannst du ").removePrefix("bitte ")
            .removeSuffix(" bitte").trim()
        navigation.matchEntire(t)?.let {
            val destination = it.groupValues[1].removePrefix("der ")
                .replace(Regex("^hause?(?= mit |$)"), "home")
                .replace(Regex("^arbeit(?= mit |$)"), "work")
            return "navigate to $destination"
        }
        call.matchEntire(t)?.let { return "call " + it.groupValues[1] }
        val app = open.matchEntire(t)?.groupValues?.get(1) ?: t.removeSuffix(" öffnen")
        return when (app.removePrefix("die ").removePrefix("den ").removePrefix("das ")) {
            "hilfe", "sprachbefehle", "was kann ich sagen", "was kannst du" -> "help"
            "zurück", "zurueck", "geh zurück" -> "back"
            "startseite", "startbildschirm", "karte", "landkarte" -> "home screen"
            "apps", "alle apps", "app übersicht", "appübersicht" -> "open apps"
            "einstellungen" -> "settings"
            "fahrzeugdaten" -> "vehicle data"
            "telefon" -> "open phone"
            "bildschirmübertragung" -> "open screen sharing"
            "browser", "internet" -> "open browser"
            "tanken", "tankstellen", "tankpreise", "spritpreise" -> "open fuel"
            "parken", "parkplatz", "fahrten", "parken und fahrten", "fahrtenstatistik", "fahrstatistik" -> "open parking & trips"
            "beenden", "gearslip beenden" -> "exit"
            "wetter", "wie ist das wetter", "wie wird das wetter", "regnet es" -> "weather"
            "uhrzeit", "wie spät ist es", "wie viel uhr ist es", "wieviel uhr ist es" -> "time"
            "musik an", "musik weiter", "weiter", "fortsetzen", "wiedergabe fortsetzen", "musik abspielen",
            "spiel musik", "spiele musik", "wiedergabe starten" -> "resume"
            "pause", "stopp", "stop", "anhalten", "pausieren", "musik aus", "musik pausieren" -> "pause"
            "nächstes lied", "nächster titel", "nächster song", "nächster", "überspringen" -> "next"
            "vorheriges lied", "vorheriger titel", "vorheriger song", "letztes lied", "eins zurück" -> "previous"
            "was läuft", "was läuft gerade", "welches lied läuft", "wie heißt das lied" -> "what song"
            "nach hause", "navigiere heim", "fahr heim" -> "navigate to home"
            "zur arbeit" -> "navigate to work"
            "split-screen", "splitscreen", "split screen", "geteilter bildschirm" -> "toggle split"
            "split-screen an", "splitscreen an", "split screen an", "karte und musik" -> "show player panel"
            "split-screen aus", "splitscreen aus", "split screen aus", "nur karte" -> "hide split"
            "seiten tauschen" -> "swap sides"
            "nächste ansicht", "bereich wechseln" -> "cycle panel"
            "letzte ansicht" -> "previous screen"
            "dashboard" -> "show dashboard"
            else -> when {
                play.matches(t) -> "play " + t.substringAfter(' ').removePrefix("mir ").removeSuffix(" ab")
                open.matches(t) || t.endsWith(" öffnen") -> "open $app"
                else -> t
            }
        }
    }
}
