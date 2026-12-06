package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppThemePreset
import com.example.model.StyleSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.apexSettingsDataStore by preferencesDataStore(name = "apexfiles_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val FLOWING_GRADIENT = booleanPreferencesKey("flowing_gradient")
        val CUSTOM_PRIMARY = longPreferencesKey("custom_primary")
        val CUSTOM_SECONDARY = longPreferencesKey("custom_secondary")
        val CUSTOM_DARK_BASE = booleanPreferencesKey("custom_dark_base")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
        val ROOT_ENABLED = booleanPreferencesKey("root_enabled")
        val TERMINAL_FONT = intPreferencesKey("terminal_font")
        val EDITOR_FONT = intPreferencesKey("editor_font")
        val GRID_VIEW = booleanPreferencesKey("grid_view")
    }

    val settingsFlow: Flow<StyleSettings> = context.apexSettingsDataStore.data.map { prefs ->
        val presetName = prefs[Keys.THEME_PRESET] ?: AppThemePreset.NEON.name
        val preset = runCatching { AppThemePreset.valueOf(presetName) }
            .getOrDefault(AppThemePreset.NEON)

        StyleSettings(
            themePreset = preset,
            flowingGradientEnabled = prefs[Keys.FLOWING_GRADIENT] ?: true,
            customPrimaryHex = prefs[Keys.CUSTOM_PRIMARY] ?: 0xFF00F0FF,
            customSecondaryHex = prefs[Keys.CUSTOM_SECONDARY] ?: 0xFFFF007F,
            customDarkBase = prefs[Keys.CUSTOM_DARK_BASE] ?: true,
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN] ?: true,
            rootEnabled = prefs[Keys.ROOT_ENABLED] ?: false,
            terminalFontSizeSp = prefs[Keys.TERMINAL_FONT] ?: 13,
            editorFontSizeSp = prefs[Keys.EDITOR_FONT] ?: 13,
            isGridView = prefs[Keys.GRID_VIEW] ?: false
        )
    }

    suspend fun updateThemePreset(preset: AppThemePreset) {
        context.apexSettingsDataStore.edit { it[Keys.THEME_PRESET] = preset.name }
    }

    suspend fun setFlowingGradient(enabled: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.FLOWING_GRADIENT] = enabled }
    }

    suspend fun setCustomColors(primary: Long, secondary: Long, darkBase: Boolean) {
        context.apexSettingsDataStore.edit {
            it[Keys.CUSTOM_PRIMARY] = primary
            it[Keys.CUSTOM_SECONDARY] = secondary
            it[Keys.CUSTOM_DARK_BASE] = darkBase
            it[Keys.THEME_PRESET] = AppThemePreset.CUSTOM.name
        }
    }

    suspend fun setShowHidden(show: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.SHOW_HIDDEN] = show }
    }

    suspend fun setRootEnabled(enabled: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.ROOT_ENABLED] = enabled }
    }

    suspend fun setTerminalFontSize(sizeSp: Int) {
        context.apexSettingsDataStore.edit { it[Keys.TERMINAL_FONT] = sizeSp.coerceIn(10, 22) }
    }

    suspend fun setEditorFontSize(sizeSp: Int) {
        context.apexSettingsDataStore.edit { it[Keys.EDITOR_FONT] = sizeSp.coerceIn(10, 22) }
    }

    suspend fun setGridView(grid: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.GRID_VIEW] = grid }
    }
}
