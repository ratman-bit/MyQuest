package com.myquest.protocol.command

enum class QuestCommand(val code: Int) {
    KeyExchange(1),
    Authenticate(2),

    WifiScan(1001),
    WifiConnect(1002),
    WifiStatus(1003),
    WifiForget(1004),
    WifiEnable(1005),
    WifiDisable(1006),
    WifiConnectStored(1007),

    WriteDeviceKey(2003),
    OculusAccessToken(2004),
    MetaAccessToken(2301),
    CombinedAccessToken(2302),

    ControllerScan(3001),
    ControllerPair(3002),
    ControllerStatus(3003),
    ControllerUnpair(3004),
    ControllerHandedness(3005),
    ControllerConfigure(3006),
    ControllerUpdate(3009),

    SetDevicePin(4001),
    DevicePinStatus(4002),
    PinUnlock(4004),
    RemoveDevicePin(4006),

    WipeData(5001),
    OtaStatus(5005),

    SetDeveloperMode(6001),
    GetDeveloperMode(6002),
    SetMtpEnabled(6003),
    GetMtpEnabled(6004),
    SetAdbEnabled(6005),
    GetAdbEnabled(6006),
    SetOtaEnabled(6007),
    GetOtaEnabled(6008),
    SetCrashReportsEnabled(6009),
    GetCrashReportsEnabled(6010),
    SetDeviceName(6015),
    AdbPairingInfo(6018),
    AdbPairingInfoAlt(6019),

    DeviceStatus(8001),
    BuildInfo(8002),
    FeatureAvailability(8003),
    BatteryStatus(8004),

    SetSystemTime(9002),
    SetSafetyWarning(9101),
    NuxCompleted(9201),
    SetExperimentGroup(9202),

    GetAdbStatus(10001),

    SetManagedModeLevel(11001),
    GetManagedModeLevel(11002),

    CastDiscover(13001),
    CastStart(13002),
    CastStatus(13003),
    CastStop(13004),

    SkipAppsDownload(14001),
    RetailNuxConfiguration(14002);

    companion object {
        private val byCode = entries.associateBy { it.code }
        fun fromCode(code: Int): QuestCommand? = byCode[code]
    }
}

object MessageType {
    const val REQUEST = 1
}

object WifiAuth {
    const val NONE = 1
    const val EAP = 2
    const val WPA = 3
    const val WEP = 4
}

object WifiReachability {
    const val OK = 1
    const val SERVERS_UNREACHABLE = 2
    const val INTERNET_UNREACHABLE = 3
    const val ROUTER_UNREACHABLE = 4
}

object RequestError {
    const val WIFI_NO_INTERNET = 16
}

object ResponseStatus {
    const val OK = 0
    const val ERROR = 1
}
