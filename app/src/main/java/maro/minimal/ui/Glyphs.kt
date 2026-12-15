package maro.minimal.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/*
 * The chrome uses drawn line glyphs rather than an icon font: one stroke weight, round
 * caps, nothing filled. It keeps the APK small and the shapes match the mockups.
 */

private fun stroke(w: Float) = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** Back chevron. Points to the start edge, so it mirrors in RTL. */
@Composable
fun ChevronGlyph(modifier: Modifier, color: Color) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val p = Path()
        if (rtl) {
            p.moveTo(w * 0.34f, h * 0.18f)
            p.lineTo(w * 0.66f, h * 0.5f)
            p.lineTo(w * 0.34f, h * 0.82f)
        } else {
            p.moveTo(w * 0.66f, h * 0.18f)
            p.lineTo(w * 0.34f, h * 0.5f)
            p.lineTo(w * 0.66f, h * 0.82f)
        }
        drawPath(p, color, style = stroke(w * 0.14f))
    }
}

@Composable
fun CloseGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val s = stroke(w * 0.13f)
        drawLine(color, Offset(w * 0.2f, h * 0.2f), Offset(w * 0.8f, h * 0.8f), s.width, StrokeCap.Round)
        drawLine(color, Offset(w * 0.8f, h * 0.2f), Offset(w * 0.2f, h * 0.8f), s.width, StrokeCap.Round)
    }
}

@Composable
fun PlusGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.13f
        drawLine(color, Offset(w * 0.5f, h * 0.15f), Offset(w * 0.5f, h * 0.85f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.15f, h * 0.5f), Offset(w * 0.85f, h * 0.5f), sw, StrokeCap.Round)
    }
}

@Composable
fun SearchGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val r = w * 0.31f
        drawCircle(color, radius = r, center = Offset(w * 0.44f, h * 0.42f), style = stroke(w * 0.12f))
        drawLine(color, Offset(w * 0.66f, h * 0.64f), Offset(w * 0.88f, h * 0.86f), w * 0.12f, StrokeCap.Round)
    }
}

@Composable
fun LockGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.13f
        // body
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.16f, h * 0.44f),
            size = Size(w * 0.68f, h * 0.46f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.12f),
            style = stroke(sw),
        )
        // shackle
        val p = Path()
        p.moveTo(w * 0.32f, h * 0.46f)
        p.lineTo(w * 0.32f, h * 0.3f)
        p.cubicTo(w * 0.32f, h * 0.1f, w * 0.68f, h * 0.1f, w * 0.68f, h * 0.3f)
        p.lineTo(w * 0.68f, h * 0.46f)
        drawPath(p, color, style = stroke(sw))
    }
}

/** Shield: the blocked counter's mark. */
@Composable
fun ShieldGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val p = Path()
        p.moveTo(w * 0.5f, h * 0.08f)
        p.lineTo(w * 0.86f, h * 0.24f)
        p.lineTo(w * 0.86f, h * 0.52f)
        p.cubicTo(w * 0.86f, h * 0.76f, w * 0.68f, h * 0.9f, w * 0.5f, h * 0.95f)
        p.cubicTo(w * 0.32f, h * 0.9f, w * 0.14f, h * 0.76f, w * 0.14f, h * 0.52f)
        p.lineTo(w * 0.14f, h * 0.24f)
        p.close()
        drawPath(p, color, style = stroke(w * 0.11f))
    }
}

/** Two stacked sheets: the tab counter's mark. */
@Composable
fun TabsGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.11f
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.05f, h * 0.2f),
            size = Size(w * 0.6f, h * 0.6f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.14f),
            style = stroke(sw),
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.33f, h * 0.05f),
            size = Size(w * 0.6f, h * 0.6f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.14f),
            style = stroke(sw),
        )
    }
}
