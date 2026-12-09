package com.nofluffgym.data.preferences

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "nofluffgym_prefs")

enum class WeightUnit(val label: String, val stepLarge: Double, val stepSmall: Double) {
    LB("lb", 5.0, 2.5),
    KG("kg", 2.5, 1.25)
}

data class UserPreferences(
    val weightUnit: WeightUnit = WeightUnit.LB,
    val defaultRestSeconds: Int = 90,
    val deviceName: String = defaultDeviceLabel()
)

private fun defaultDeviceLabel(): String {
    val model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android Device"
    val mfg = Build.MANUFACTURER?.takeIf { it.isNotBlank() } ?: ""
    return if (mfg.isNotBlank() && !model.startsWith(mfg, ignoreCase = true)) {
        "${mfg.replaceFirstChar { it.uppercase() }} $model"
    } else {
        model
    }
}

class UserPreferencesStore(private val context: Context) {
    private object Keys {
        val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
        val DEFAULT_REST_SECONDS = intPreferencesKey("default_rest_seconds")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val DEVICE_NAME = stringPreferencesKey("device_name")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val unit = runCatching {
            WeightUnit.valueOf(prefs[Keys.WEIGHT_UNIT] ?: WeightUnit.LB.name)
        }.getOrDefault(WeightUnit.LB)
        UserPreferences(
            weightUnit = unit,
            defaultRestSeconds = prefs[Keys.DEFAULT_REST_SECONDS] ?: 90,
            deviceName = prefs[Keys.DEVICE_NAME] ?: defaultDeviceLabel()
        )
    }

    suspend fun getOrCreateDeviceId(): String {
        val existing = context.dataStore.data.first()[Keys.DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        context.dataStore.edit { it[Keys.DEVICE_ID] = generated }
        return generated
    }

    suspend fun setWeightUnit(unit: WeightUnit) {
        context.dataStore.edit { it[Keys.WEIGHT_UNIT] = unit.name }
    }

    suspend fun setDefaultRestSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_REST_SECONDS] = seconds.coerceAtLeast(0) }
    }

    suspend fun setDeviceName(name: String) {
        val clean = name.trim()
        if (clean.isNotEmpty()) {
            context.dataStore.edit { it[Keys.DEVICE_NAME] = clean }
        }
    }
}
