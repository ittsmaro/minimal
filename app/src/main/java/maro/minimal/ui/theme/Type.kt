package maro.minimal.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import maro.minimal.R

/**
 * One family for the whole app: IBM Plex Sans Arabic. Its own Latin and digit glyphs are
 * used, so a mixed string like "Google 2026" or "متصفح Chrome" stays in one family and
 * never drops to the system font mid-sentence.
 *
 * Three weights, not seven: Regular for the body and the clock, Medium for actions,
 * SemiBold for the screen titles that the mockups draw bold. The four dropped weights
 * shipped and were never drawn by anything, at about 240 KB each.
 */
val PlexArabic = FontFamily(
    Font(R.font.plex_arabic_regular, FontWeight.Normal),
    Font(R.font.plex_arabic_medium, FontWeight.Medium),
    Font(R.font.plex_arabic_semibold, FontWeight.SemiBold),
)

/**
 * One scale. Sizes carry the hierarchy, weight only confirms it: the steps between
 * 11.5 / 13 / 15 / 20 / 60 are large enough to read without leaning on bold.
 */
object T {
    /** The clock on the new tab page: big, light, quiet. */
    val clock = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Normal, fontSize = 58.sp, letterSpacing = (-0.5).sp, lineHeight = 66.sp)
    val date = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Normal, fontSize = 13.5.sp)
    /** Screen titles, e.g. "Tabs 4". */
    val header = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
    /** Body and the address field. */
    val body = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Normal, fontSize = 15.sp)
    /** Pill label: the page title. */
    val pillTitle = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Medium, fontSize = 13.sp)
    /** Counts and other small metadata. */
    val meta = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Normal, fontSize = 11.5.sp)
    val action = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Medium, fontSize = 14.sp)
    val cardTitle = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Normal, fontSize = 12.5.sp)
    val hint = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Normal, fontSize = 16.sp)
    val link = TextStyle(fontFamily = PlexArabic, fontWeight = FontWeight.Normal, fontSize = 15.sp)
}
