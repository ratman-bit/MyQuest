package com.myquest.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "myquest_settings")

class SettingsStore(private val context: Context) {

    private val scanOnlyQuestsKey = booleanPreferencesKey("scan_only_quests")
    private val dynamicColorKey = booleanPreferencesKey("dynamic_color")
    private val lastSetupModeKey = stringPreferencesKey("last_setup_mode")
    private val linkBySerialKey = booleanPreferencesKey("link_by_serial")

    val scanOnlyQuests: Flow<Boolean> = context.dataStore.data.map { it[scanOnlyQuestsKey] ?: true }
    val dynamicColor: Flow<Boolean> = context.dataStore.data.map { it[dynamicColorKey] ?: true }
    val lastSetupMode: Flow<String?> = context.dataStore.data.map { it[lastSetupModeKey] }
    val linkBySerial: Flow<Boolean> = context.dataStore.data.map { it[linkBySerialKey] ?: true }

    suspend fun setScanOnlyQuests(value: Boolean) {
        context.dataStore.edit { it[scanOnlyQuestsKey] = value }
    }

    suspend fun setDynamicColor(value: Boolean) {
        context.dataStore.edit { it[dynamicColorKey] = value }
    }

    suspend fun setLinkBySerial(value: Boolean) {
        context.dataStore.edit { it[linkBySerialKey] = value }
    }

    suspend fun setLastSetupMode(value: String) {
        context.dataStore.edit { it[lastSetupModeKey] = value }
    }
}
