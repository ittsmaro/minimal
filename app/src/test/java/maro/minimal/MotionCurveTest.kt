package maro.minimal

import maro.minimal.ui.theme.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The motion is copied from the approved clip, so it is checked against numbers read out
 * of that clip rather than against a feeling. Each pair is (progress through the
 * movement, how far it had moved), measured frame by frame from the 60fps video.
 */
class MotionCurveTest {

    private val morph = listOf(
        0.05 to 0.02, 0.10 to 0.06, 0.15 to 0.12, 0.20 to 0.17, 0.25 to 0.22,
        0.30 to 0.28, 0.35 to 0.33, 0.40 to 0.38, 0.45 to 0.44, 0.50 to 0.51,
        0.55 to 0.57, 0.60 to 0.63, 0.65 to 0.69, 0.70 to 0.76, 0.75 to 0.81,
        0.80 to 0.86, 0.85 to 0.90, 0.90 to 0.94, 0.95 to 0.98,
    )

    private val card = listOf(
        0.09 to 0.19, 0.18 to 0.36, 0.27 to 0.45, 0.36 to 0.51, 0.45 to 0.61,
        0.55 to 0.71, 0.64 to 0.80, 0.73 to 0.87, 0.82 to 0.93, 0.91 to 0.96,
    )

    @Test
    fun thePillMorphFollowsTheClip() {
        var worst = 0.0
        for ((t, expected) in morph) {
            val actual = Motion.morphEasing.transform(t.toFloat()).toDouble()
            worst = maxOf(worst, kotlin.math.abs(actual - expected))
        }
        assertTrue("worst deviation " + worst, worst < 0.03)
    }

    @Test
    fun theTabCardFollowsTheClip() {
        var worst = 0.0
        for ((t, expected) in card) {
            val actual = Motion.cardEasing.transform(t.toFloat()).toDouble()
            worst = maxOf(worst, kotlin.math.abs(actual - expected))
        }
        assertTrue("worst deviation " + worst, worst < 0.04)
    }

    @Test
    fun theTimingsAreTheClipsTimings() {
        assertEquals(333, Motion.MORPH_MS)
        assertEquals(550, Motion.CARD_MS)
        assertEquals(133, Motion.CARD_STAGGER_MS)
    }
}
