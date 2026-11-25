package com.myquest.protocol.setup

enum class SetupMode {
    AnonymousAutomatic,
    LoggedInAutomatic,
    Manual,
}

data class SetupOptions(
    val mode: SetupMode,
    val deviceKey: ByteArray? = null,
    val writeDeviceKey: Boolean = false,
    val oculusAccessToken: String? = null,
    val oculusUserId: String? = null,
    val metaAccessToken: String? = null,
    val metaUserId: String? = null,
    val anonymousToken: String = "0",
    val createSalsaAccount: Boolean = true,
    val salsaStatus: Int? = 1,
    val acknowledgeSafetyWarning: Boolean = true,
    val completeNux: Boolean = true,
    val skipAppsDownload: Boolean = true,
    val disableGuardian: Boolean = true,
    val doNotDisturb: Boolean = false,
)

enum class StepStatus {
    Running,
    Done,
    Skipped,
    Failed,
}

sealed interface SetupEvent {
    data class StepStarted(val id: String, val title: String) : SetupEvent
    data class StepFinished(val id: String, val status: StepStatus, val detail: String? = null) : SetupEvent
    data class Completed(val success: Boolean) : SetupEvent
}
