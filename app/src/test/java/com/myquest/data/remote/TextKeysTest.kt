package com.myquest.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextKeysTest {

    @Test
    fun lettersUseShiftOnlyForCapitals() {
        assertEquals(KeyStroke(30, false), TextKeys.strokeFor('a'))
        assertEquals(KeyStroke(30, true), TextKeys.strokeFor('A'))
        assertEquals(KeyStroke(16, false), TextKeys.strokeFor('q'))
        assertEquals(KeyStroke(50, true), TextKeys.strokeFor('M'))
    }

    @Test
    fun digitsAndSymbolsFollowTheUsLayout() {
        assertEquals(KeyStroke(2, false), TextKeys.strokeFor('1'))
        assertEquals(KeyStroke(11, false), TextKeys.strokeFor('0'))
        assertEquals(KeyStroke(3, true), TextKeys.strokeFor('@'))
        assertEquals(KeyStroke(43, true), TextKeys.strokeFor('|'))
        assertEquals(KeyStroke(53, true), TextKeys.strokeFor('?'))
        assertEquals(KeyStroke(40, true), TextKeys.strokeFor('"'))
        assertEquals(KeyStroke(Evdev.KEY_SPACE, false), TextKeys.strokeFor(' '))
        assertEquals(KeyStroke(Evdev.KEY_ENTER, false), TextKeys.strokeFor('\n'))
    }

    @Test
    fun unknownCharactersHaveNoStroke() {
        assertNull(TextKeys.strokeFor('é'))
        assertNull(TextKeys.strokeFor('€'))
    }
}
