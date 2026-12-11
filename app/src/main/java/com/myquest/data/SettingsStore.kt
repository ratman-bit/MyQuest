package com.myquest.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "myquest_settings")

class SettingsStore(private val context: Context) {

    private val scanOnlyQuestsKey = booleanPreferencesKey("scan_only_quests")
    private val dynamicColorKey = booleanPreferencesKey("dynamic_color")
    private val linkBySerialKey = booleanPreferencesKey("link_by_serial")
    private val touchpadSpeedKey = floatPreferencesKey("remote_touchpad_speed")
    private val motionSpeedKey = floatPreferencesKey("remote_motion_speed")

    val scanOnlyQuests: Flow<Boolean> = context.dataStore.data.map { it[scanOnlyQuestsKey] ?: true }
    val dynamicColor: Flow<Boolean> = context.dataStore.data.map { it[dynamicColorKey] ?: true }
    val linkBySerial: Flow<Boolean> = context.dataStore.data.map { it[linkBySerialKey] ?: true }
    val touchpadSpeed: Flow<Float> = context.dataStore.data.map { it[touchpadSpeedKey] ?: DEFAULT_SPEED }
    val motionSpeed: Flow<Float> = context.dataStore.data.map { it[motionSpeedKey] ?: DEFAULT_SPEED }

    suspend fun setScanOnlyQuests(value: Boolean) {
        context.dataStore.edit { it[scanOnlyQuestsKey] = value }
    }

    suspend fun setDynamicColor(value: Boolean) {
        context.dataStore.edit { it[dynamicColorKey] = value }
    }

    suspend fun setLinkBySerial(value: Boolean) {
        context.dataStore.edit { it[linkBySerialKey] = value }
    }

    suspend fun setTouchpadSpeed(value: Float) {
        context.dataStore.edit { it[touchpadSpeedKey] = value }
    }

    suspend fun setMotionSpeed(value: Float) {
        context.dataStore.edit { it[motionSpeedKey] = value }
    }

    companion object {
        const val DEFAULT_SPEED = 1f
    }
}
