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
        time.format(DateTimeFormatter.ofPattern(pattern, locale()))

    fun date(time: LocalDateTime, pattern: String): String =
        time.format(DateTimeFormatter.ofPattern(pattern, locale()))
}
