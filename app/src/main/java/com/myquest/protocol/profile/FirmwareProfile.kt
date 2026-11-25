package com.myquest.protocol.profile

import com.myquest.protocol.proto.BuildInfoResponse

data class FirmwareCapabilities(
    val supportsWriteDeviceKey: Boolean = true,
    val supportsCombinedAccessToken: Boolean = true,
    val supportsSalsaAccount: Boolean = true,
    val supportsRetailNuxConfiguration: Boolean = true,
    val supportsSkipAppsDownload: Boolean = true,
    val supportsExperimentGroup: Boolean = true,
    val supportsManagedMode: Boolean = true,
    val supportsAdbWirelessPairing: Boolean = true,
)

data class FirmwareVersion(
    val release: String?,
    val incremental: String?,
    val baseOs: String?,
    val majorVersion: Int?,
) {
    val label: String
        get() = majorVersion?.let { "v$it" } ?: release ?: incremental ?: "unknown"

    companion object {
        private val versionRegex = Regex("""\bv?(\d{2,3})\b""")

        fun parse(buildInfo: BuildInfoResponse?): FirmwareVersion {
            val sources = listOfNotNull(
                buildInfo?.versionIncremental,
                buildInfo?.display,
                buildInfo?.fingerprint,
                buildInfo?.versionRelease,
            )
            var major: Int? = null
            for (source in sources) {
                val match = versionRegex.find(source)
                if (match != null) {
                    val candidate = match.groupValues[1].toIntOrNull()
                    if (candidate != null && candidate in 10..200) {
                        major = candidate
                        break
                    }
                }
            }
            return FirmwareVersion(
                release = buildInfo?.versionRelease,
                incremental = buildInfo?.versionIncremental,
                baseOs = buildInfo?.baseOsVersion,
                majorVersion = major,
            )
        }
    }
}

data class FirmwareProfile(
    val model: QuestModel,
    val version: FirmwareVersion,
    val capabilities: FirmwareCapabilities,
) {
    companion object {
        private const val LEGACY_THRESHOLD = 55

        fun resolve(buildInfo: BuildInfoResponse?): FirmwareProfile {
            val model = QuestModel.identify(buildInfo)
            val version = FirmwareVersion.parse(buildInfo)
            val capabilities = capabilitiesFor(version)
            return FirmwareProfile(model, version, capabilities)
        }

        private fun capabilitiesFor(version: FirmwareVersion): FirmwareCapabilities {
            val major = version.majorVersion ?: return FirmwareCapabilities()
            if (major < LEGACY_THRESHOLD) {
                return FirmwareCapabilities(
                    supportsWriteDeviceKey = true,
                    supportsCombinedAccessToken = false,
                    supportsSalsaAccount = false,
                    supportsRetailNuxConfiguration = false,
                    supportsSkipAppsDownload = false,
                    supportsExperimentGroup = false,
                    supportsManagedMode = true,
                    supportsAdbWirelessPairing = false,
                )
            }
            return FirmwareCapabilities()
        }
    }
}
