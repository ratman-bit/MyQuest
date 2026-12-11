package com.myquest.data.remote

object UinputScript {

    private const val UI_SET_EVBIT = 100
    private const val UI_SET_KEYBIT = 101
    private const val UI_SET_RELBIT = 102
    private const val UI_SET_ABSBIT = 103
    private const val BUS = "bluetooth"

    fun register(device: VirtualDevice): String {
        val configuration = buildList {
            add(UI_SET_EVBIT to device.eventTypes)
            add(UI_SET_KEYBIT to device.keys.distinct())
            if (device.relativeAxes.isNotEmpty()) add(UI_SET_RELBIT to device.relativeAxes)
            if (device.absoluteAxes.isNotEmpty()) add(UI_SET_ABSBIT to device.absoluteAxes.map { it.code })
        }.joinToString(",") { (type, data) -> """{"type":$type,"data":${array(data)}}""" }
        val absInfo = device.absoluteAxes.joinToString(",") { axis ->
            """{"code":${axis.code},"info":{"value":0,"minimum":${axis.minimum},"maximum":${axis.maximum},"fuzz":0,"flat":${axis.flat},"resolution":0}}"""
        }
        return buildString {
            append("""{"id":${device.id},"command":"register","name":${quote(device.deviceName)},""")
            append(""""vid":0,"pid":0,"bus":"$BUS",""")
            append(""""configuration":[$configuration]""")
            if (absInfo.isNotEmpty()) append(""","abs_info":[$absInfo]""")
            append("}\n")
        }
    }

    fun inject(device: VirtualDevice, events: List<Int>): String {
        require(events.size % 3 == 0) { "Events come in type, code, value triples" }
        return """{"id":${device.id},"command":"inject","events":${array(events)}}""" + "\n"
    }

    fun delay(device: VirtualDevice, milliseconds: Int): String =
        """{"id":${device.id},"command":"delay","duration":${milliseconds.coerceAtLeast(1)}}""" + "\n"

    private fun array(values: List<Int>): String = values.joinToString(",", "[", "]")

    private fun quote(value: String): String = buildString {
        append('"')
        for (char in value) {
            when (char) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                else -> if (char.code < 0x20) append("\\u%04x".format(char.code)) else append(char)
            }
        }
        append('"')
    }
}
