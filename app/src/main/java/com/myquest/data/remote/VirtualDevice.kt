package com.myquest.data.remote

data class AbsoluteAxis(val code: Int, val minimum: Int, val maximum: Int, val flat: Int = 0)

enum class VirtualDevice(
    val id: Int,
    val deviceName: String,
    val eventTypes: List<Int>,
    val keys: List<Int>,
    val relativeAxes: List<Int> = emptyList(),
    val absoluteAxes: List<AbsoluteAxis> = emptyList(),
) {
    Controller(
        id = 1,
        deviceName = "MyQuest Controller",
        eventTypes = listOf(Evdev.EV_KEY, Evdev.EV_ABS),
        keys = RemoteButton.entries.map { it.code },
        absoluteAxes = listOf(
            AbsoluteAxis(Evdev.ABS_X, -STICK_RANGE, STICK_RANGE, STICK_FLAT),
            AbsoluteAxis(Evdev.ABS_Y, -STICK_RANGE, STICK_RANGE, STICK_FLAT),
            AbsoluteAxis(Evdev.ABS_Z, -STICK_RANGE, STICK_RANGE, STICK_FLAT),
            AbsoluteAxis(Evdev.ABS_RZ, -STICK_RANGE, STICK_RANGE, STICK_FLAT),
            AbsoluteAxis(Evdev.ABS_GAS, 0, TRIGGER_RANGE),
            AbsoluteAxis(Evdev.ABS_BRAKE, 0, TRIGGER_RANGE),
        ),
    ),
    Pointer(
        id = 2,
        deviceName = "MyQuest Pointer",
        eventTypes = listOf(Evdev.EV_KEY, Evdev.EV_REL),
        keys = MouseButton.entries.map { it.code },
        relativeAxes = listOf(Evdev.REL_X, Evdev.REL_Y, Evdev.REL_HWHEEL, Evdev.REL_WHEEL),
    ),
    Keyboard(
        id = 3,
        deviceName = "MyQuest Keyboard",
        eventTypes = listOf(Evdev.EV_KEY),
        keys = Evdev.KEYBOARD_KEYS,
    ),
}

const val STICK_RANGE = 32_767
const val STICK_FLAT = 1_024
const val TRIGGER_RANGE = 255
