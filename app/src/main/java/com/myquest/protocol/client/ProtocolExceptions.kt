package com.myquest.protocol.client

open class QuestProtocolException(message: String, cause: Throwable? = null) : Exception(message, cause)

class QuestDisconnectedException(
    message: String = "The headset disconnected",
    cause: Throwable? = null,
) : QuestProtocolException(message, cause)

class QuestHandshakeException(message: String, cause: Throwable? = null) : QuestProtocolException(message, cause)

class QuestAuthenticationException(message: String, val pinRejected: Boolean = false) : QuestProtocolException(message)

class QuestSessionLostException(
    message: String = "The headset reset the secure session",
) : QuestProtocolException(message)

class QuestRequestException(
    val errorCode: Int?,
    val description: String?,
    val details: String?,
) : QuestProtocolException(HeadsetErrors.describe(errorCode, details ?: description))
