package com.myquest.protocol.client

open class QuestProtocolException(message: String, cause: Throwable? = null) : Exception(message, cause)

class QuestDisconnectedException(message: String = "Headset disconnected") : QuestProtocolException(message)

class QuestHandshakeException(message: String, cause: Throwable? = null) : QuestProtocolException(message, cause)

class QuestAuthenticationException(message: String) : QuestProtocolException(message)

class QuestSessionLostException(
    message: String = "The headset reset the secure session. Disconnect and connect again.",
) : QuestProtocolException(message)

class QuestRequestException(
    val errorCode: Int?,
    val description: String?,
    val details: String?,
) : QuestProtocolException(buildString {
    append(description ?: "Request error")
    if (errorCode != null) append(" (code $errorCode)")
    if (details != null) append(": ").append(details)
})

class QuestCommandUnsupportedException(message: String) : QuestProtocolException(message)
