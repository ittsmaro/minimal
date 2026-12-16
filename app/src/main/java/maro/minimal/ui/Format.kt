package maro.minimal.ui

import java.text.NumberFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Digits and dates follow the app language, so Arabic gets ٢٣:٤٠ and English gets 23:40. */
object Fmt {

    fun locale(): Locale =
        if (Locale.getDefault().language == "ar") Locale.forLanguageTag("ar-EG-u-nu-arab") else Locale.getDefault()

    fun number(n: Int): String = NumberFormat.getIntegerInstance(locale()).format(n.toLong())

    fun clock(time: LocalDateTime, pattern: String): String =
        arabicDigits(time.format(DateTimeFormatter.ofPattern(pattern, locale())))

    fun date(time: LocalDateTime, pattern: String): String =
        arabicDigits(time.format(DateTimeFormatter.ofPattern(pattern, locale())))

    /** File sizes, in the app's digits. */
    fun bytes(n: Long): String {
        if (n <= 0) return "0"
        // Arabic names the units in Arabic, and puts the number first, which is how the
        // size reads in Arabic. An isolated Latin "MB" in the middle of it does not.
        val arabic = Locale.getDefault().language == "ar"
        val units = if (arabic) listOf("بايت", "ك.ب", "م.ب", "ج.ب") else listOf("B", "KB", "MB", "GB")
        var value = n.toDouble()
        var unit = 0
        while (value >= 1024 && unit < units.lastIndex) {
            value /= 1024
            unit++
        }
        val text = if (unit == 0) {
            NumberFormat.getIntegerInstance(locale()).format(value.toLong())
        } else {
            String.format(locale(), "%.1f", value)
        }
        return arabicDigits(text) + " " + units[unit]
    }

    /**
     * Arabic-Indic digits, done by hand. Asking the locale for them depends on the platform
     * carrying the ICU numbering data, and where it does not the clock quietly renders
     * 23:40 instead of ٢٣:٤٠ — which is not the mockup.
     */
    fun arabicDigits(text: String): String {
        if (Locale.getDefault().language != "ar") return text
        val out = StringBuilder(text.length)
        for (c in text) {
            out.append(if (c in '0'..'9') ('\u0660' + (c - '0')) else c)
        }
        return out.toString()
    }
}
