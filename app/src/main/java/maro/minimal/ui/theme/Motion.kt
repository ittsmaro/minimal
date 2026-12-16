package maro.minimal.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * One motion language, measured from the approved clip rather than guessed.
 *
 * The clip (780x1688, 60fps) was read frame by frame: the per-frame change gives the
 * progress curve of each movement, and a curve was fitted to it. What the clip does not
 * do is spring — its curves are symmetric or ease-out, with no overshoot anywhere, and a
 * spring's exponential tail is visibly different from that. So the two movements that the
 * clip actually shows are explicit interpolations on the fitted curves, and springs are
 * kept only for gestures, where nothing was specified.
 *
 *   pill morph   333ms   cubic-bezier(0.35, 0.20, 0.75, 0.95)   fit error 0.7%
 *   tab card     550ms   cubic-bezier(0.05, 0.30, 0.75, 0.95)   fit error 1.8%
 *   card stagger 133ms   between one card and the next
 */
object Motion {

    const val MORPH_MS = 333
    val morphEasing = CubicBezierEasing(0.35f, 0.20f, 0.75f, 0.95f)

    /** The pill growing into the address bar. The page's scale and dim ride this too. */
    fun <T> morph(): FiniteAnimationSpec<T> = tween(MORPH_MS, easing = morphEasing)

    const val CARD_MS = 550
    const val CARD_STAGGER_MS = 133
    val cardEasing = CubicBezierEasing(0.05f, 0.30f, 0.75f, 0.95f)

    /** A tab card arriving. */
    fun <T> card(): FiniteAnimationSpec<T> = tween(CARD_MS, easing = cardEasing)

    /** Taps and small state changes. Not in the clip, so a short spring is fine. */
    fun <T> snappy(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium)

    /** A dismissed card flying away: quick, no bounce at the end. */
    fun <T> fly(): FiniteAnimationSpec<T> =
        tween(220, easing = CubicBezierEasing(0.4f, 0.0f, 1.0f, 0.6f))

    /** A dragged object returning to rest. */
    fun <T> settle(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)

    /** Anything else that appears or leaves: the grid and the downloads screen. */
    fun <T> surface(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
}
