package com.myquest.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class PointerMotionTest {

    private val flat = floatArrayOf(0f, 0f, 9.81f)
    private val upright = floatArrayOf(0f, 9.81f, 0f)

    @Test
    fun turningLeftMovesLeftWhetherFlatOrUpright() {
        val (flatX, _) = PointerMotion.step(floatArrayOf(0f, 0f, 1f), flat, 0.02f, 1f)
        val (uprightX, _) = PointerMotion.step(floatArrayOf(0f, 1f, 0f), upright, 0.02f, 1f)
        assertEquals(-PointerMotion.COUNTS_PER_RADIAN * 0.02f, flatX, 0.001f)
        assertEquals(-PointerMotion.COUNTS_PER_RADIAN * 0.02f, uprightX, 0.001f)
    }

    @Test
    fun tiltingUpMovesUp() {
        val (_, dy) = PointerMotion.step(floatArrayOf(1f, 0f, 0f), flat, 0.02f, 1f)
        assertEquals(-PointerMotion.COUNTS_PER_RADIAN * 0.02f, dy, 0.001f)
    }

    @Test
    fun smallDriftIsIgnoredAndLongGapsAreCapped() {
        val (stillX, stillY) = PointerMotion.step(floatArrayOf(0.01f, 0f, 0.01f), flat, 0.02f, 1f)
        assertEquals(0f, stillX, 0f)
        assertEquals(0f, stillY, 0f)
        val (dx, _) = PointerMotion.step(floatArrayOf(0f, 0f, 1f), flat, 2f, 1f)
        assertEquals(-PointerMotion.COUNTS_PER_RADIAN * 0.05f, dx, 0.001f)
    }
}
