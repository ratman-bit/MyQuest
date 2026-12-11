package com.myquest.protocol.ble

data class DiscoveredHeadset(
    val address: String,
    val name: String?,
    val rssi: Int,
    val advertisesCompanionService: Boolean,
    val serial: String? = null,
) {
    val looksLikeQuest: Boolean
        get() = advertisesCompanionService ||
            serial != null ||
            (name?.let { it.contains("quest", true) || it.contains("oculus", true) } ?: false)

    companion object {
        val stableOrder: Comparator<DiscoveredHeadset> =
            compareBy({ it.serial == null }, { it.serial.orEmpty() }, { it.address })
    }
}
