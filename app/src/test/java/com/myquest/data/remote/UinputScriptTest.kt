package com.myquest.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UinputScriptTest {

    @Test
    fun controllerRegistrationListsEveryTypeOnce() {
        val json = UinputScript.register(VirtualDevice.Controller)
        assertTrue(json.endsWith("}\n"))
        assertTrue(json.contains(""""command":"register""""))
        assertTrue(json.contains(""""name":"MyQuest Controller""""))
        assertTrue(json.contains(""""bus":"bluetooth""""))
        assertEquals(1, Regex(""""type":100""").findAll(json).count())
        assertEquals(1, Regex(""""type":101""").findAll(json).count())
        assertEquals(1, Regex(""""type":103""").findAll(json).count())
        assertTrue(json.contains("""{"type":100,"data":[1,3]}"""))
        assertTrue(json.contains(Evdev.BTN_START.toString()))
        assertTrue(json.contains("""{"code":0,"info":{"value":0,"minimum":-32767,"maximum":32767,"fuzz":0,"flat":1024,"resolution":0}}"""))
    }

    @Test
    fun pointerRegistrationHasRelativeAxesAndNoAbsInfo() {
        val json = UinputScript.register(VirtualDevice.Pointer)
        assertTrue(json.contains("""{"type":100,"data":[1,2]}"""))
        assertTrue(json.contains("""{"type":101,"data":[272,273,274]}"""))
        assertTrue(json.contains("""{"type":102,"data":[0,1,6,8]}"""))
        assertTrue(!json.contains("abs_info"))
    }

    @Test
    fun injectAndDelayLines() {
        assertEquals(
            """{"id":2,"command":"inject","events":[2,0,5,0,0,0]}""" + "\n",
            UinputScript.inject(VirtualDevice.Pointer, listOf(2, 0, 5, 0, 0, 0)),
        )
        assertEquals("""{"id":3,"command":"delay","duration":12}""" + "\n", UinputScript.delay(VirtualDevice.Keyboard, 12))
    }

    @Test(expected = IllegalArgumentException::class)
    fun injectRejectsIncompleteEvents() {
        UinputScript.inject(VirtualDevice.Pointer, listOf(2, 0))
    }
}
