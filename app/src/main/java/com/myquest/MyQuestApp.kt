package com.myquest

import android.app.Application
import com.myquest.app.ServiceLocator

class MyQuestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceLocator.controller(this)
    }
}
