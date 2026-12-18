package com.bacamanga.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bacamanga.domain.model.ImageQuality
import com.bacamanga.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "bacamanga_preferences")

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val IMAGE_QUALITY = stringPreferencesKey("image_quality")
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        val saved = prefs[Keys.THEME_MODE]
        runCatching { if (saved != null) ThemeMode.valueOf(saved) else ThemeMode.SYSTEM }
            .getOrDefault(ThemeMode.SYSTEM)
    }

    val imageQuality: Flow<ImageQuality> = context.dataStore.data.map { prefs ->
        val saved = prefs[Keys.IMAGE_QUALITY]
        runCatching { if (saved != null) ImageQuality.valueOf(saved) else ImageQuality.DATA_SAVER }
            .getOrDefault(ImageQuality.DATA_SAVER)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setImageQuality(quality: ImageQuality) {
        context.dataStore.edit { prefs ->
            prefs[Keys.IMAGE_QUALITY] = quality.name
        }
    }
}
