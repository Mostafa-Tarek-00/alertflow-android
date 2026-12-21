package io.github.mostafatarek00.alertflow.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "alertflow_settings",
)

data class AppSettings(
    val monitoringEnabled: Boolean = false,
    val enhancedImsEnabled: Boolean = false,
    val languageTag: String = "",
    val onboardingCompleted: Boolean = false,
)

data class PendingVolumeRestore(
    val streamType: Int,
    val originalVolume: Int,
)

class AppSettingsRepository(private val context: Context) {

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            monitoringEnabled = prefs[KEY_MONITORING_ENABLED] ?: false,
            enhancedImsEnabled = prefs[KEY_ENHANCED_IMS_ENABLED] ?: false,
            languageTag = prefs[KEY_LANGUAGE_TAG] ?: "",
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
        )
    }

    suspend fun currentSettings(): AppSettings = settings.first()

    suspend fun setMonitoringEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_MONITORING_ENABLED] = enabled }
    }

    suspend fun setEnhancedImsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_ENHANCED_IMS_ENABLED] = enabled }
    }

    suspend fun setLanguageTag(tag: String) {
        context.settingsDataStore.edit { it[KEY_LANGUAGE_TAG] = tag }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.settingsDataStore.edit { it[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun savePendingVolumeRestore(streamType: Int, originalVolume: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_RESTORE_STREAM] = streamType
            prefs[KEY_RESTORE_VOLUME] = originalVolume
        }
    }

    suspend fun readPendingVolumeRestore(): PendingVolumeRestore? {
        val prefs = context.settingsDataStore.data.first()
        val stream = prefs[KEY_RESTORE_STREAM] ?: return null
        val volume = prefs[KEY_RESTORE_VOLUME] ?: return null
        return PendingVolumeRestore(streamType = stream, originalVolume = volume)
    }

    suspend fun clearPendingVolumeRestore() {
        context.settingsDataStore.edit { prefs ->
            prefs.remove(KEY_RESTORE_STREAM)
            prefs.remove(KEY_RESTORE_VOLUME)
        }
    }

    private companion object {
        val KEY_MONITORING_ENABLED = booleanPreferencesKey("monitoring_enabled")
        val KEY_ENHANCED_IMS_ENABLED = booleanPreferencesKey("enhanced_ims_enabled")
        val KEY_LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val KEY_RESTORE_STREAM = intPreferencesKey("pending_volume_restore_stream")
        val KEY_RESTORE_VOLUME = intPreferencesKey("pending_volume_restore_level")
    }
}
