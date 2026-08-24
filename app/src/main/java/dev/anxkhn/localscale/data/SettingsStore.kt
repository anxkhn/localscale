package dev.anxkhn.localscale.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.anxkhn.localscale.domain.HeightUnit
import dev.anxkhn.localscale.domain.WeightUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

data class AppSettings(
    val activeProfileId: Long = 0,
    val weightUnit: WeightUnit = WeightUnit.Kg,
    val heightUnit: HeightUnit = HeightUnit.Cm,
    val pairedAddress: String = "",
    val pairedName: String = "",
    val pairedCid: Int = 0x000E,
    val theme: String = "system",
)

class SettingsStore(private val context: Context) {
    private val active = longPreferencesKey("active_profile")
    private val unit = intPreferencesKey("weight_unit")
    private val height = stringPreferencesKey("height_unit")
    private val address = stringPreferencesKey("paired_address")
    private val name = stringPreferencesKey("paired_name")
    private val cid = intPreferencesKey("paired_cid")
    private val theme = stringPreferencesKey("theme")

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            activeProfileId = prefs[active] ?: 0,
            weightUnit = WeightUnit.fromProtocol(prefs[unit] ?: 0),
            heightUnit = if (prefs[height] == "ft") HeightUnit.FtIn else HeightUnit.Cm,
            pairedAddress = prefs[address].orEmpty(),
            pairedName = prefs[name].orEmpty(),
            pairedCid = prefs[cid] ?: 0x000E,
            theme = prefs[theme] ?: "system",
        )
    }

    suspend fun setActiveProfile(id: Long) {
        context.dataStore.edit { it[active] = id }
    }

    suspend fun setWeightUnit(value: WeightUnit) {
        context.dataStore.edit { it[unit] = value.protocol }
    }

    suspend fun setHeightUnit(value: HeightUnit) {
        context.dataStore.edit { it[height] = if (value == HeightUnit.FtIn) "ft" else "cm" }
    }

    suspend fun setPairedScale(address: String, name: String, deviceCid: Int) {
        context.dataStore.edit {
            it[this.address] = address
            it[this.name] = name
            it[cid] = deviceCid
        }
    }

    suspend fun clearPairedScale() {
        context.dataStore.edit {
            it.remove(address)
            it.remove(name)
            it.remove(cid)
        }
    }

    suspend fun setTheme(value: String) {
        context.dataStore.edit { it[theme] = value }
    }
}
