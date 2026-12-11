package com.myquest

import android.app.Application
import android.util.Log
import com.myquest.app.ServiceLocator
import com.myquest.util.DebugLog

class MyQuestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            DebugLog.sink = { Log.d("MyQuestProto", it) }
        }
        ServiceLocator.controller(this)
    }
}
