package com.myquest.data.remote

data class KeyStroke(val code: Int, val shift: Boolean)

object TextKeys {

    private val strokes: Map<Char, KeyStroke> = buildMap {
        fun row(plain: String, shifted: String, codes: List<Int>) {
            plain.forEachIndexed { index, char -> put(char, KeyStroke(codes[index], false)) }
            shifted.forEachIndexed { index, char -> put(char, KeyStroke(codes[index], true)) }
        }
        row("1234567890-=", "!@#$%^&*()_+", (2..13).toList())
        row("qwertyuiop[]", "QWERTYUIOP{}", (16..27).toList())
        row("asdfghjkl;'`", "ASDFGHJKL:\"~", (30..41).toList())
        row("\\zxcvbnm,./", "|ZXCVBNM<>?", (43..53).toList())
        put(' ', KeyStroke(Evdev.KEY_SPACE, false))
        put('\n', KeyStroke(Evdev.KEY_ENTER, false))
        put('\t', KeyStroke(Evdev.KEY_TAB, false))
    }

    fun strokeFor(char: Char): KeyStroke? = strokes[char]
}
