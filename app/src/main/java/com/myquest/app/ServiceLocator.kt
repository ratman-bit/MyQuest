package com.myquest.app

import android.content.Context
import com.myquest.data.HeadsetRepository
import com.myquest.data.SettingsStore

object ServiceLocator {

    @Volatile
    private var controller: MyQuestController? = null

    fun controller(context: Context): MyQuestController =
        controller ?: synchronized(this) {
            controller ?: run {
                val appContext = context.applicationContext
                MyQuestController(
                    context = appContext,
                    repository = HeadsetRepository(appContext),
                    settings = SettingsStore(appContext),
                ).also { controller = it }
            }
        }
}
