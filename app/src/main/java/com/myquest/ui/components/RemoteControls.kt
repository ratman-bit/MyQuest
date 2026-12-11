package com.myquest.ui.components

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.myquest.data.remote.PointerMotion
import kotlin.math.max

private const val STICK_TRAVEL = 0.6f
private const val SCROLL_STEP_DP = 28f
private const val LONG_PRESS_MS = 350L

@Composable
fun PadButton(
    label: String,
    onPress: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    showLabel: Boolean = icon == null,
    round: Boolean = true,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    val view = LocalView.current
    val currentOnPress by rememberUpdatedState(onPress)
    var pressed by remember { mutableStateOf(false) }
    val corner by animateIntAsState(if (pressed) (if (round) 32 else 22) else (if (round) 50 else 40), label = "corner")
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, label = "scale")
    val background by animateColorAsState(
        if (pressed) MaterialTheme.colorScheme.primary else container,
        label = "background",
    )
    val foreground by animateColorAsState(
        if (pressed) MaterialTheme.colorScheme.onPrimary else content,
        label = "foreground",
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(percent = corner))
            .background(background)
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    currentOnPress(true)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                            if (event.changes.none { it.pressed }) break
                        }
                    } finally {
                        pressed = false
                        currentOnPress(false)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (icon != null) Icon(icon, contentDescription = null, tint = foreground)
            if (showLabel) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = foreground,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
        }
    }
}

@Composable
fun Joystick(onMove: (Float, Float) -> Unit, modifier: Modifier = Modifier, size: Dp = 132.dp) {
    val view = LocalView.current
    val currentOnMove by rememberUpdatedState(onMove)
    var knob by remember { mutableStateOf(Offset.Zero) }
    val base = MaterialTheme.colorScheme.surfaceContainerHighest
    val ring = MaterialTheme.colorScheme.outlineVariant
    val knobColor = MaterialTheme.colorScheme.primary
    val knobCenter = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f)

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Thumbstick" }
            .pointerInput(Unit) {
                val travel = this.size.width / 2f * STICK_TRAVEL
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    val origin = down.position
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            var vector = (change.position - origin) / travel
                            val length = vector.getDistance()
                            if (length > 1f) vector /= length
                            knob = vector
                            currentOnMove(vector.x, vector.y)
                        }
                    } finally {
                        knob = Offset.Zero
                        currentOnMove(0f, 0f)
                    }
                }
            },
    ) {
        val radius = this.size.minDimension / 2f
        drawCircle(base, radius)
        drawCircle(ring, radius - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
        val knobRadius = radius * 0.44f
        val position = center + knob * (radius - knobRadius)
        drawCircle(knobColor, knobRadius, position)
        drawCircle(knobCenter, knobRadius * 0.45f, position)
    }
}

@Composable
fun Touchpad(
    onMove: (Float, Float) -> Unit,
    onScroll: (Int) -> Unit,
    onButton: (primary: Boolean, down: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    hint: String,
) {
    val view = LocalView.current
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnScroll by rememberUpdatedState(onScroll)
    val currentOnButton by rememberUpdatedState(onButton)
    var active by remember { mutableStateOf(false) }
    val background by animateColorAsState(
        if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "touchpad",
    )

    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .background(background)
            .semantics { contentDescription = "Touchpad" }
            .pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                val scrollStep = SCROLL_STEP_DP * density
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false)
                    first.consume()
                    active = true
                    val startedAt = SystemClock.uptimeMillis()
                    var moved = false
                    var dragging = false
                    var mostFingers = 1
                    var scrollRemainder = 0f
                    var twoFingerTravel = 0f
                    try {
                        while (true) {
                            val waitingForHold = !moved && !dragging && mostFingers == 1
                            val event = if (waitingForHold) {
                                val remaining = LONG_PRESS_MS - (SystemClock.uptimeMillis() - startedAt)
                                if (remaining <= 0) null else withTimeoutOrNull(remaining) { awaitPointerEvent() }
                            } else {
                                awaitPointerEvent()
                            }
                            if (event == null) {
                                dragging = true
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                currentOnButton(true, true)
                                continue
                            }
                            val held = event.changes.filter { it.pressed }
                            event.changes.forEach { it.consume() }
                            if (held.isEmpty()) break
                            mostFingers = max(mostFingers, held.size)
                            if (held.size == 1 && mostFingers == 1) {
                                val change = held.first()
                                if (!moved && (change.position - first.position).getDistance() > slop) moved = true
                                if (moved || dragging) {
                                    val delta = change.position - change.previousPosition
                                    currentOnMove(delta.x, delta.y)
                                }
                            } else if (held.size >= 2) {
                                val delta = held.fold(Offset.Zero) { sum, change ->
                                    sum + (change.position - change.previousPosition)
                                } / held.size.toFloat()
                                twoFingerTravel += delta.getDistance()
                                if (twoFingerTravel > slop) moved = true
                                scrollRemainder += delta.y
                                val notches = (scrollRemainder / scrollStep).toInt()
                                if (notches != 0) {
                                    scrollRemainder -= notches * scrollStep
                                    currentOnScroll(notches)
                                }
                            }
                        }
                    } finally {
                        active = false
                        if (dragging) {
                            currentOnButton(true, false)
                        } else if (!moved) {
                            val primary = mostFingers == 1
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            currentOnButton(primary, true)
                            currentOnButton(primary, false)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            hint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(24.dp),
        )
    }
}

fun hasGyroscope(context: android.content.Context): Boolean =
    context.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null

@Composable
fun MotionPointerEffect(enabled: Boolean, speed: Float, onMove: (Float, Float) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnMove by rememberUpdatedState(onMove)
    val currentSpeed by rememberUpdatedState(speed)

    DisposableEffect(enabled, lifecycle) {
        val sensors = context.getSystemService(SensorManager::class.java)
        val gyroscope = sensors?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (!enabled || sensors == null || gyroscope == null) return@DisposableEffect onDispose {}
        val gravitySensor = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val gravity = floatArrayOf(0f, 0f, 0f)
        var lastTimestamp = 0L

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_GRAVITY -> event.values.copyInto(gravity, endIndex = 3)
                    Sensor.TYPE_GYROSCOPE -> {
                        if (lastTimestamp != 0L) {
                            val seconds = (event.timestamp - lastTimestamp) / 1_000_000_000f
                            val (dx, dy) = PointerMotion.step(event.values, gravity, seconds, currentSpeed)
                            if (dx != 0f || dy != 0f) currentOnMove(dx, dy)
                        }
                        lastTimestamp = event.timestamp
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun register() {
            lastTimestamp = 0L
            sensors.registerListener(listener, gyroscope, SensorManager.SENSOR_DELAY_GAME)
            gravitySensor?.let { sensors.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> sensors.unregisterListener(listener)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            sensors.unregisterListener(listener)
        }
    }
}
