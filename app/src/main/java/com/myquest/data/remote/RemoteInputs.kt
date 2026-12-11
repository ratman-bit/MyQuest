package com.myquest.data.remote

enum class RemoteButton(val code: Int, val axis: Int? = null) {
    A(Evdev.BTN_A),
    B(Evdev.BTN_B),
    X(Evdev.BTN_X),
    Y(Evdev.BTN_Y),
    LeftGrip(Evdev.BTN_TL),
    RightGrip(Evdev.BTN_TR),
    LeftTrigger(Evdev.BTN_TL2, Evdev.ABS_BRAKE),
    RightTrigger(Evdev.BTN_TR2, Evdev.ABS_GAS),
    LeftStickClick(Evdev.BTN_THUMBL),
    RightStickClick(Evdev.BTN_THUMBR),
    Menu(Evdev.BTN_START),
    Options(Evdev.BTN_SELECT),
    Back(Evdev.KEY_BACK),
    VolumeUp(Evdev.KEY_VOLUMEUP),
    VolumeDown(Evdev.KEY_VOLUMEDOWN),
    DpadUp(Evdev.KEY_UP),
    DpadDown(Evdev.KEY_DOWN),
    DpadLeft(Evdev.KEY_LEFT),
    DpadRight(Evdev.KEY_RIGHT),
}

enum class Stick(val xAxis: Int, val yAxis: Int) {
    Left(Evdev.ABS_X, Evdev.ABS_Y),
    Right(Evdev.ABS_Z, Evdev.ABS_RZ),
}

enum class MouseButton(val code: Int) {
    Left(Evdev.BTN_LEFT),
    Right(Evdev.BTN_RIGHT),
    Middle(Evdev.BTN_MIDDLE),
}

enum class KeyboardKey(val code: Int) {
    Escape(Evdev.KEY_ESC),
    Tab(Evdev.KEY_TAB),
    Backspace(Evdev.KEY_BACKSPACE),
    Delete(Evdev.KEY_DELETE),
    Enter(Evdev.KEY_ENTER),
    Space(Evdev.KEY_SPACE),
    Up(Evdev.KEY_UP),
    Down(Evdev.KEY_DOWN),
    Left(Evdev.KEY_LEFT),
    Right(Evdev.KEY_RIGHT),
    Home(Evdev.KEY_HOME),
    End(Evdev.KEY_END),
    PageUp(Evdev.KEY_PAGEUP),
    PageDown(Evdev.KEY_PAGEDOWN),
}
