package com.myquest.data.remote

import kotlin.math.abs
import kotlin.math.sqrt

object PointerMotion {

    const val COUNTS_PER_RADIAN = 900f
    private const val DEADBAND_RADIANS_PER_SECOND = 0.03f
    private const val MAX_STEP_SECONDS = 0.05f
    private const val MIN_GRAVITY = 1f

    fun step(rates: FloatArray, gravity: FloatArray, seconds: Float, speed: Float): Pair<Float, Float> {
        val dt = seconds.coerceIn(0f, MAX_STEP_SECONDS)
        val length = sqrt(gravity[0] * gravity[0] + gravity[1] * gravity[1] + gravity[2] * gravity[2])
        val yaw = if (length < MIN_GRAVITY) {
            rates[2]
        } else {
            (rates[0] * gravity[0] + rates[1] * gravity[1] + rates[2] * gravity[2]) / length
        }
        val pitch = rates[0]
        val gain = COUNTS_PER_RADIAN * speed * dt
        return -deadband(yaw) * gain to -deadband(pitch) * gain
    }

    private fun deadband(rate: Float): Float = if (abs(rate) < DEADBAND_RADIANS_PER_SECOND) 0f else rate
}
