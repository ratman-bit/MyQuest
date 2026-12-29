package com.myquest.protocol.profile

import com.myquest.protocol.proto.BuildInfoResponse

data class FirmwareVersion(
    val releaseLabel: String?,
    val incremental: String?,
) {
    val label: String
        get() = releaseLabel ?: incremental?.let { "build $it" } ?: "unknown"

    companion object {
        private val displayVersion = Regex("""\bv(\d{1,3}(?:\.\d{1,2})?)\b""")

        fun parse(buildInfo: BuildInfoResponse?): FirmwareVersion {
            val incremental = buildInfo?.versionIncremental?.trim()?.takeIf { it.isNotEmpty() }
            val reported = buildInfo?.versionDisplayName?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { if (it.first().isDigit()) "v$it" else it }
            val label = reported
                ?: FirmwareReleases.labelFor(incremental)
                ?: buildInfo?.display?.let { displayVersion.find(it) }?.let { "v${it.groupValues[1]}" }
            return FirmwareVersion(releaseLabel = label, incremental = incremental)
        }
    }
}

data class FirmwareProfile(
    val model: QuestModel,
    val version: FirmwareVersion,
) {
    companion object {
        fun resolve(buildInfo: BuildInfoResponse?): FirmwareProfile =
            FirmwareProfile(QuestModel.identify(buildInfo), FirmwareVersion.parse(buildInfo))
    }
}
