package com.myquest.protocol.client

import com.myquest.protocol.profile.FirmwareProfile
import com.myquest.protocol.profile.QuestModel

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val address: String) : ConnectionState
    data class Handshaking(val address: String) : ConnectionState
    data class Connected(
        val address: String,
        val model: QuestModel,
        val profile: FirmwareProfile,
    ) : ConnectionState
    data class Failed(val address: String, val reason: String) : ConnectionState
}
