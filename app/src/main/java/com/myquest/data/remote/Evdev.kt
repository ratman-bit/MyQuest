package com.myquest.data.remote

object Evdev {
    const val EV_SYN = 0
    const val EV_KEY = 1
    const val EV_REL = 2
    const val EV_ABS = 3
    const val SYN_REPORT = 0

    const val REL_X = 0
    const val REL_Y = 1
    const val REL_HWHEEL = 6
    const val REL_WHEEL = 8

    const val ABS_X = 0
    const val ABS_Y = 1
    const val ABS_Z = 2
    const val ABS_RZ = 5
    const val ABS_GAS = 9
    const val ABS_BRAKE = 10

    const val BTN_LEFT = 272
    const val BTN_RIGHT = 273
    const val BTN_MIDDLE = 274

    const val BTN_A = 304
    const val BTN_B = 305
    const val BTN_X = 307
    const val BTN_Y = 308
    const val BTN_TL = 310
    const val BTN_TR = 311
    const val BTN_TL2 = 312
    const val BTN_TR2 = 313
    const val BTN_SELECT = 314
    const val BTN_START = 315
    const val BTN_THUMBL = 317
    const val BTN_THUMBR = 318

    const val KEY_ESC = 1
    const val KEY_BACKSPACE = 14
    const val KEY_TAB = 15
    const val KEY_ENTER = 28
    const val KEY_LEFTSHIFT = 42
    const val KEY_SPACE = 57
    const val KEY_HOME = 102
    const val KEY_UP = 103
    const val KEY_PAGEUP = 104
    const val KEY_LEFT = 105
    const val KEY_RIGHT = 106
    const val KEY_END = 107
    const val KEY_DOWN = 108
    const val KEY_PAGEDOWN = 109
    const val KEY_DELETE = 111
    const val KEY_VOLUMEDOWN = 114
    const val KEY_VOLUMEUP = 115
    const val KEY_BACK = 158

    val KEYBOARD_KEYS: List<Int> = (1..88).toList() + (102..111).toList() + listOf(113, KEY_VOLUMEDOWN, KEY_VOLUMEUP, KEY_BACK)
}
