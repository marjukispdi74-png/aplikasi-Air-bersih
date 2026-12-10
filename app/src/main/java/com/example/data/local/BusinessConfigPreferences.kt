package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.BusinessConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.businessConfigDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "business_config_prefs"
)

class BusinessConfigPreferences(private val context: Context) {
    private val keyBusinessName = stringPreferencesKey("business_name")
    private val keyAddress = stringPreferencesKey("address")
    private val keyDefaultTariff = longPreferencesKey("default_tariff")
    private val keyTargetCustomers = longPreferencesKey("target_customers")
    private val keyCreatedAt = longPreferencesKey("created_at")
    private val keyUpdatedAt = longPreferencesKey("updated_at")

    val config: Flow<BusinessConfig> = context.businessConfigDataStore.data.map { prefs ->
        BusinessConfig(
            id = "business",
            businessName = prefs[keyBusinessName] ?: "Biro Marjuki",
            address = prefs[keyAddress] ?: "RT 11",
            defaultTariff = prefs[keyDefaultTariff] ?: 50_000L,
            targetCustomers = prefs[keyTargetCustomers] ?: 150L,
            createdAt = prefs[keyCreatedAt],
            updatedAt = prefs[keyUpdatedAt]
        )
    }

    suspend fun ensureDefaults() {
        context.businessConfigDataStore.edit { prefs ->
            val now = System.currentTimeMillis()
            if (prefs[keyBusinessName] == null) prefs[keyBusinessName] = "Biro Marjuki"
            if (prefs[keyAddress] == null) prefs[keyAddress] = "RT 11"
            if (prefs[keyDefaultTariff] == null) prefs[keyDefaultTariff] = 50_000L
            if (prefs[keyTargetCustomers] == null) prefs[keyTargetCustomers] = 150L
            if (prefs[keyCreatedAt] == null) prefs[keyCreatedAt] = now
            if (prefs[keyUpdatedAt] == null) prefs[keyUpdatedAt] = now
        }
    }

    suspend fun saveConfig(
        businessName: String,
        address: String,
        defaultTariff: Long,
        targetCustomers: Long
    ) {
        val now = System.currentTimeMillis()
        context.businessConfigDataStore.edit { prefs ->
            prefs[keyBusinessName] = businessName
            prefs[keyAddress] = address
            prefs[keyDefaultTariff] = defaultTariff
            prefs[keyTargetCustomers] = targetCustomers
            if (prefs[keyCreatedAt] == null) prefs[keyCreatedAt] = now
            prefs[keyUpdatedAt] = now
        }
    }
}
