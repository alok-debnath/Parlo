package io.github.alokdebnath.parlo.navigation

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Test

class CrossActivityBackMotionTest {
    private val bounds = Size(1000f, 2000f)
    private val margin = 20f
    private val offset = 240f
    private val full = Rect(0f, 0f, 1000f, 2000f)

    @Test
    fun `nothing moves before the gesture has progressed`() {
        val frame = CrossActivityBackMotion.gesture(bounds, false, 0f, 0f, margin, offset)
        assertRect(full, frame.closing)
        assertRect(Rect(-240f, 0f, 760f, 2000f), frame.entering)
        assertEquals(1f, frame.closingAlpha)
        assertEquals(1f, frame.scrim)
    }

    @Test
    fun `swiped from the left, the screen left shrinks against the right edge`() {
        val frame = CrossActivityBackMotion.gesture(bounds, false, 1f, 0f, margin, offset)
        // 90 % of the screen, its right edge the margin inside the screen's, centred vertically.
        assertRect(Rect(80f, 100f, 980f, 1900f), frame.closing)
        // The screen beneath shrinks about its own centre, still offset to the left.
        assertRect(Rect(-190f, 100f, 710f, 1900f), frame.entering)
    }

    @Test
    fun `swiped from the right, the screen left shrinks in the middle`() {
        val frame = CrossActivityBackMotion.gesture(bounds, true, 1f, 0f, margin, offset)
        assertRect(Rect(50f, 100f, 950f, 1900f), frame.closing)
    }

    @Test
    fun `both screens follow the finger, never past the margin`() {
        val halfway = CrossActivityBackMotion.gesture(bounds, false, 1f, 500f, margin, offset)
        // Half of the most they can move (80 px of room) eased: 1 - 0.5².
        assertEquals(100f + 80f * 0.75f, halfway.closing.top, EPSILON)
        assertEquals(100f + 80f * 0.75f, halfway.entering.top, EPSILON)
        val far = CrossActivityBackMotion.gesture(bounds, false, 1f, -5000f, margin, offset)
        assertEquals(margin, far.closing.top, EPSILON)
    }

    @Test
    fun `letting go slides the screen left away and settles the one beneath`() {
        val start = CrossActivityBackMotion.committed(bounds, false, 1f, 0f, margin, offset, 0f, 1f)
        assertRect(Rect(80f, 100f, 980f, 1900f), start.closing)
        assertEquals(1f, start.closingAlpha)
        val end = CrossActivityBackMotion.committed(bounds, false, 1f, 0f, margin, offset, 1f, 1f)
        assertRect(full, end.entering)
        assertRect(Rect(80f + offset, 0f, 1080f + offset, 2000f), end.closing)
        assertEquals(0f, end.scrim)
        // The screen left is gone a fifth of the way in.
        val fifth = CrossActivityBackMotion.committed(bounds, false, 1f, 0f, margin, offset, 0.2f, 1f)
        assertEquals(0f, fifth.closingAlpha, EPSILON)
    }

    @Test
    fun `a flick shrinks both screens about their centres`() {
        val frame = CrossActivityBackMotion.committed(bounds, false, 0f, 0f, margin, offset, 1f, 0.5f)
        assertRect(Rect(250f, 500f, 750f, 1500f), frame.entering)
    }

    @Test
    fun `the emphasized curve runs from 0 to 1 through the joint of its two parts`() {
        val easing = CrossActivityBackMotion.emphasizedEasing
        assertEquals(0f, easing.transform(0f), EPSILON)
        assertEquals(0.4f, easing.transform(0.166666f), EPSILON)
        assertEquals(1f, easing.transform(1f), EPSILON)
    }

    @Test
    fun `the release animation speeds up and slows down like a plain ValueAnimator`() {
        val easing = CrossActivityBackMotion.postCommitEasing
        assertEquals(0f, easing.transform(0f), EPSILON)
        assertEquals(0.5f, easing.transform(0.5f), EPSILON)
        assertEquals(1f, easing.transform(1f), EPSILON)
        // Slow at the start: a tenth of the time covers under a fortieth of the way.
        assertEquals(0.0245f, easing.transform(0.1f), 0.001f)
    }

    private fun assertRect(expected: Rect, actual: Rect) {
        assertEquals("left", expected.left, actual.left, EPSILON)
        assertEquals("top", expected.top, actual.top, EPSILON)
        assertEquals("right", expected.right, actual.right, EPSILON)
        assertEquals("bottom", expected.bottom, actual.bottom, EPSILON)
    }

    private companion object {
        const val EPSILON = 0.01f
    }
}
