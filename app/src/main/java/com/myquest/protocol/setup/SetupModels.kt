package com.myquest.protocol.setup

enum class SetupMode {
    AnonymousAutomatic,
    LoggedInAutomatic,
}

data class SetupOptions(
    val mode: SetupMode,
    val deviceKey: ByteArray? = null,
    val oculusAccessToken: String? = null,
    val oculusUserId: String? = null,
    val metaAccessToken: String? = null,
    val metaUserId: String? = null,
    val anonymousToken: String = DEFAULT_ANONYMOUS_TOKEN,
    val anonymousUserId: String = DEFAULT_ANONYMOUS_USER_ID,
    val blockSystemUpdate: Boolean = true,
    val restartWhenDone: Boolean = true,
) {
    companion object {
        const val DEFAULT_ANONYMOUS_TOKEN = "0"
        const val DEFAULT_ANONYMOUS_USER_ID = "1"
    }
}

enum class StepStatus {
    Running,
    Done,
    Skipped,
    Failed,
}

enum class NuxState(val code: Int, val label: String) {
    NewDevice(0, "Waiting for the update check"),
    OkayToReboot(1, "Ready to restart"),
    SafeMode(2, "Safe mode"),
    UpdateReady(3, "System update downloaded"),
    NoUpdate(4, "No system update"),
    WaitingForReboot(5, "Restarting"),
    Rebooting(6, "Restarting"),
    NotifyEndpoint(7, "Finalizing"),
    Complete(8, "Complete"),
    WaitingForApps(9, "Waiting for app downloads");

    val pastUpdateCheck: Boolean
        get() = this == WaitingForApps || this == NotifyEndpoint || this == Complete

    companion object {
        fun fromCode(code: Int?): NuxState? = entries.firstOrNull { it.code == code }
    }
}

sealed interface SetupEvent {
    data class StepStarted(val id: String, val title: String) : SetupEvent
    data class StepProgress(val id: String, val detail: String) : SetupEvent
    data class StepFinished(val id: String, val status: StepStatus, val detail: String? = null) : SetupEvent
    data class Completed(
        val success: Boolean,
        val summary: String? = null,
        val headsetRestarting: Boolean = false,
    ) : SetupEvent
}
