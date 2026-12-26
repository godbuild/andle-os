package com.andle.launcher

import com.andle.core.designsystem.theme.AndleMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndleMotionTest {

    @Test
    fun `durations follow the motion scale`() {
        assertEquals(200, AndleMotion.millis(200, 1f))
        assertEquals(100, AndleMotion.millis(200, 0.5f))
        assertEquals(0, AndleMotion.millis(200, 0f))
    }

    @Test
    fun `scale is clamped to the valid range`() {
        assertEquals(200, AndleMotion.millis(200, 3f))
        assertEquals(0, AndleMotion.millis(200, -1f))
    }

    @Test
    fun `reduced motion snaps at zero scale`() {
        assertTrue(AndleMotion.isReduced(0f))
        assertFalse(AndleMotion.isReduced(1f))
    }
}
