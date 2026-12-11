package com.myquest.protocol.client

import com.myquest.protocol.command.RequestError

object HeadsetErrors {

    fun describe(code: Int?, serverText: String?): String {
        val text = serverText?.trim().orEmpty()
        return when (code) {
            RequestError.UNKNOWN -> withDetails("The headset could not do that.", text)
            RequestError.BAD_REQUEST -> withDetails("The headset rejected the request.", text)
            RequestError.UNSUPPORTED_METHOD -> "This is not available on this headset's firmware."
            RequestError.BATTERY_TOO_LOW -> "The headset's battery is too low. Charge it and try again."
            RequestError.BAD_ARGUMENT -> withDetails("The headset rejected that value.", text)
            RequestError.AUTHENTICATION_FAILURE ->
                "The headset did not accept this phone's key. It is paired with another phone or app; factory reset the headset to pair it here."
            RequestError.TIMED_OUT -> "The headset took too long to answer. Try again."
            RequestError.ALREADY_IN_PROGRESS -> "The headset is already working on that. Give it a moment."
            RequestError.USER_PIN_REQUIRED -> "The headset is locked. Unlock it with its PIN first."
            RequestError.INTERNAL_ERROR -> withDetails("The headset ran into an internal error. Try again.", text)
            RequestError.WIFI_NO_NETWORK ->
                "The headset cannot see that network. Move it closer to the router and scan again."
            RequestError.WIFI_INVALID_AUTH -> "The Wi-Fi password is wrong."
            RequestError.BAD_ACCESS_TOKEN -> "The headset rejected the account token."
            RequestError.DEVICE_WIFI_ERROR -> "The headset's Wi-Fi reported an error. Try again."
            RequestError.DEVICE_BLE_ERROR -> "The headset's Bluetooth reported an error. Try again."
            RequestError.WIFI_NO_INTERNET -> "The headset joined the network but cannot reach Meta's servers."
            RequestError.WIFI_AUTH_TIMEOUT -> "The network did not answer in time. Check the password and try again."
            RequestError.WIFI_IP_CONFIG_FAIL -> "The headset joined the network but did not get an IP address."
            RequestError.OPERATION_NOT_ALLOWED -> notAllowed(text)
            RequestError.BAD_LOCK_PIN -> "That PIN is wrong."
            RequestError.PIN_LOCK_NOT_SET -> "The headset has no PIN set."
            RequestError.TOO_MANY_PIN_TRIES -> "Too many wrong PIN attempts. Wait a while before trying again."
            RequestError.GK_CHECK_FAILED -> "This feature is switched off on this headset."
            RequestError.WRONG_USER_LOGGED_IN -> "A different account is already signed in on the headset."
            RequestError.INVALID_LOGIN_CREDENTIALS -> "The headset rejected the account details."
            RequestError.NO_LINKED_OCULUS_ACCOUNT -> "This Meta account has no linked Oculus account."
            RequestError.TWO_FACTOR_LOGIN_REQUIRED -> "This account needs two-factor sign-in, which cannot be done from here."
            RequestError.ACCOUNT_ALREADY_ON_DEVICE -> "That account is already on the headset."
            null -> withDetails("The headset reported an error.", text)
            else -> withDetails("The headset reported error $code.", text)
        }
    }

    private fun notAllowed(text: String): String = when {
        text.contains("NUX OTA", ignoreCase = true) ->
            "The headset only allows this once its first-time setup has passed the update check. Run automatic setup first, or use Force USB ADB."
        text.contains("blocked for this account", ignoreCase = true) ->
            "Developer mode is blocked for the account on this headset. Force USB ADB may still work."
        else -> withDetails("The headset does not allow that right now.", text)
    }

    private fun withDetails(sentence: String, text: String): String =
        if (text.isEmpty()) sentence else "$sentence ($text)"
}
