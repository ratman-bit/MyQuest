package com.myquest.data

object SerialMatcher {

    private const val MIN_LENGTH = 6

    fun matches(first: String?, second: String?): Boolean {
        val a = normalize(first)
        val b = normalize(second)
        if (a.length < MIN_LENGTH || b.length < MIN_LENGTH) return false
        return a == b || a.startsWith(b) || b.startsWith(a) || a.endsWith(b) || b.endsWith(a)
    }

    private fun normalize(serial: String?): String = serial?.trim()?.uppercase().orEmpty()
}
