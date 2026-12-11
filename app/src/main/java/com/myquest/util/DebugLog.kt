package com.myquest.util

object DebugLog {

    @Volatile
    var sink: ((String) -> Unit)? = null

    inline fun d(message: () -> String) {
        sink?.invoke(message())
    }
}
