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
