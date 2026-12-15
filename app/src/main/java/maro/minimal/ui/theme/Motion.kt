package maro.minimal.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring

/**
 * One motion language for the whole app.
 *
 * Every animation picks one of these and nothing else: no tween, no linear, no default
 * easing. They are integrated damped springs (zeta 0.62 to 0.9), which is what makes
 * things accelerate and settle instead of easing in and out symmetrically.
 */
object Motion {

    /** Taps and small state changes: fast, barely any overshoot. */
    fun <T> snappy(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium)

    /** Surfaces that grow or move: the pill morph, sheets, dialogs. */
    fun <T> surface(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)

    /** Things arriving: grid cards, list rows, the downloads screen. */
    fun <T> entrance(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)

    /** Things leaving the screen. */
    fun <T> exit(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium)

    /** A dismissed object flying away. */
    fun <T> fly(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)

    /** A dragged object returning to rest. */
    fun <T> settle(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)
}
