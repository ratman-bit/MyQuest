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

    SetDevicePin(4001),
    DevicePinStatus(4002),
    PinUnlock(4004),
    RemoveDevicePin(4006),

    WipeData(5001),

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
    StartWirelessPairing(6018),
    WirelessPairingDetails(6019),
    RebootDevice(6020),

    DeviceStatus(8001),
    BuildInfo(8002),

    SetSafetyWarning(9101),
    NuxCompleted(9201),

    SkipAppsDownload(14001),
    SkipFirstTimeSetup(14002),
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

object SkipSetupType {
    const val DEFAULT = 0
}

object SkipSetupResult {
    const val SUCCESS = 0
}

object LockMethod {
    const val PIN = 2
}

object RequestError {
    const val UNKNOWN = 0
    const val BAD_REQUEST = 1
    const val UNSUPPORTED_METHOD = 2
    const val BATTERY_TOO_LOW = 3
    const val BAD_ARGUMENT = 4
    const val AUTHENTICATION_FAILURE = 5
    const val TIMED_OUT = 6
    const val ALREADY_IN_PROGRESS = 7
    const val USER_PIN_REQUIRED = 8
    const val INTERNAL_ERROR = 9
    const val WIFI_NO_NETWORK = 11
    const val WIFI_INVALID_AUTH = 12
    const val BAD_ACCESS_TOKEN = 13
    const val DEVICE_WIFI_ERROR = 14
    const val DEVICE_BLE_ERROR = 15
    const val WIFI_NO_INTERNET = 16
    const val WIFI_AUTH_TIMEOUT = 17
    const val WIFI_IP_CONFIG_FAIL = 18
    const val OPERATION_NOT_ALLOWED = 19
    const val UPDATE_REQUIRED = 20
    const val WIFI_CAPTIVE_PORTAL = 21
    const val BAD_LOCK_PIN = 401
    const val PIN_LOCK_NOT_SET = 402
    const val TOO_MANY_PIN_TRIES = 403
    const val GK_CHECK_FAILED = 801
    const val WRONG_USER_LOGGED_IN = 901
    const val INVALID_LOGIN_CREDENTIALS = 1002
    const val NO_LINKED_OCULUS_ACCOUNT = 1003
    const val TWO_FACTOR_LOGIN_REQUIRED = 1004
    const val ACCOUNT_ALREADY_ON_DEVICE = 1005
}

object ErrorDetail {
    const val FAILED_OPERATION = 1010
    const val NOT_LOGGED_IN = 1045
    const val NOT_DEVELOPER = 1054
}

object ResponseStatus {
    const val OK = 0
    const val ERROR = 1
}
