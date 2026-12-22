package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AccentPalette
import com.example.domain.model.GallerySettings
import com.example.domain.model.SortOrder
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.galleryDataStore: DataStore<Preferences> by preferencesDataStore(name = "gallery_settings")

class GalleryPreferences(private val context: Context) {

    private object Keys {
        val DEFAULT_COLUMNS = intPreferencesKey("default_columns")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val CUSTOM_ACCENT_HUE = floatPreferencesKey("custom_accent_hue")
        val AUTO_PLAY_VIDEOS = booleanPreferencesKey("auto_play_videos")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden_albums")
        val TRASH_RETENTION_DAYS = intPreferencesKey("trash_retention_days")
        val PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val PIN_SALT = stringPreferencesKey("vault_pin_salt")
    }

    val settingsFlow: Flow<GallerySettings> = context.galleryDataStore.data.map { prefs ->
        val cols = (prefs[Keys.DEFAULT_COLUMNS] ?: 3).coerceIn(2, 6)
        val sort = prefs[Keys.SORT_ORDER]?.let { name ->
            runCatching { SortOrder.valueOf(name) }.getOrNull()
        } ?: SortOrder.DATE_DESC
        val theme = prefs[Keys.THEME_MODE]?.let { name ->
            runCatching { ThemeMode.valueOf(name) }.getOrNull()
        } ?: ThemeMode.SYSTEM
        val palette = prefs[Keys.ACCENT_PALETTE]?.let { name ->
            runCatching { AccentPalette.valueOf(name) }.getOrNull()
        } ?: AccentPalette.LAVENDER
        val customHue = (prefs[Keys.CUSTOM_ACCENT_HUE] ?: 335f).coerceIn(0f, 360f)
        GallerySettings(
            defaultColumns = cols,
            sortOrder = sort,
            themeMode = theme,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            accentPalette = palette,
            customAccentHue = customHue,
            autoPlayVideos = prefs[Keys.AUTO_PLAY_VIDEOS] ?: true,
            showHiddenAlbums = prefs[Keys.SHOW_HIDDEN] ?: false,
            trashRetentionDays = prefs[Keys.TRASH_RETENTION_DAYS] ?: 30
        )
    }

    val hasPinFlow: Flow<Boolean> = context.galleryDataStore.data.map { prefs ->
        !prefs[Keys.PIN_HASH].isNullOrEmpty() && !prefs[Keys.PIN_SALT].isNullOrEmpty()
    }

    val pinCredentialsFlow: Flow<Pair<String?, String?>> = context.galleryDataStore.data.map { prefs ->
        prefs[Keys.PIN_HASH] to prefs[Keys.PIN_SALT]
    }

    suspend fun setDefaultColumns(columns: Int) {
        context.galleryDataStore.edit { it[Keys.DEFAULT_COLUMNS] = columns.coerceIn(2, 6) }
    }

    suspend fun setSortOrder(order: SortOrder) {
        context.galleryDataStore.edit { it[Keys.SORT_ORDER] = order.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.galleryDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.galleryDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAccentPalette(palette: AccentPalette) {
        context.galleryDataStore.edit {
            it[Keys.ACCENT_PALETTE] = palette.name
            it[Keys.DYNAMIC_COLOR] = false
        }
    }

    suspend fun setCustomAccentHue(hue: Float) {
        context.galleryDataStore.edit {
            it[Keys.CUSTOM_ACCENT_HUE] = hue.coerceIn(0f, 360f)
            it[Keys.ACCENT_PALETTE] = AccentPalette.CUSTOM.name
            it[Keys.DYNAMIC_COLOR] = false
        }
    }

    suspend fun setAutoPlayVideos(enabled: Boolean) {
        context.galleryDataStore.edit { it[Keys.AUTO_PLAY_VIDEOS] = enabled }
    }

    suspend fun setShowHiddenAlbums(show: Boolean) {
        context.galleryDataStore.edit { it[Keys.SHOW_HIDDEN] = show }
    }

    suspend fun setTrashRetentionDays(days: Int) {
        context.galleryDataStore.edit { it[Keys.TRASH_RETENTION_DAYS] = days.coerceIn(7, 90) }
    }

    suspend fun savePinCredentials(hashBase64: String, saltBase64: String) {
        context.galleryDataStore.edit {
            it[Keys.PIN_HASH] = hashBase64
            it[Keys.PIN_SALT] = saltBase64
        }
    }

    suspend fun clearPinCredentials() {
        context.galleryDataStore.edit {
            it.remove(Keys.PIN_HASH)
            it.remove(Keys.PIN_SALT)
        }
    }
}
