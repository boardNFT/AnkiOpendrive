package de.schwen.openoverdrive

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * App language. German for Germany, Austria and Switzerland, English everywhere else,
 * unless the player picks one in the settings. Texts live next to the code as tr("Deutsch", "English").
 */
object Lang {
    enum class Mode { AUTO, DE, EN }

    // Must be declared before [english], which reads it while the object initializes.
    private val GERMAN_COUNTRIES = setOf("DE", "AT", "CH")

    /** Read during composition, so screens redraw when the language changes. */
    var english by mutableStateOf(autoEnglish())
        private set

    fun apply(mode: Mode) {
        english = when (mode) {
            Mode.DE -> false
            Mode.EN -> true
            Mode.AUTO -> autoEnglish()
        }
    }

    fun autoEnglish(): Boolean {
        val l = Locale.getDefault()
        val country = l.country.uppercase(Locale.ROOT)
        return if (country.isNotEmpty()) country !in GERMAN_COUNTRIES else l.language != "de"
    }

}

/** Picks the German or English text for the current language. */
fun tr(de: String, en: String): String = if (Lang.english) en else de

/** For texts stored in German (enum labels): looks up the English version. */
fun trKey(de: String): String = if (Lang.english) I18nDict.en[de] ?: de else de
