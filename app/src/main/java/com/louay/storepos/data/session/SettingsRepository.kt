package com.louay.storepos.data.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings_prefs")

/** App-wide appearance preference, persisted on-device only. */
enum class ThemeMode { LIGHT, DARK, SYSTEM }

/**
 * Visual theme family. Orthogonal to [ThemeMode]: the mode decides
 * light/dark, the theme decides palette, shapes and surface treatments.
 *
 * v1.8 lineup (owner verdict on the v1.7 four: «لا تشبه Apple في شيئ»):
 *  - APPLE_GLASS — the flagship: authentic Apple frosted glass. LIGHT by
 *    default (soft #F5F5F7 backdrop, white cards, #0071E3 accent, pill
 *    buttons); its dark appearance is iOS dark (true black, #1C1C1E cards).
 *  - TEAL_CLASSIC — the v1.6 store look, kept as the legacy alternative and
 *    still the value an install with no stored choice resolves to.
 *
 * The v1.7 stored names (GLASS_PRO / APPLE_CLEAN / DARK_CHARCOAL) no longer
 * exist as enum entries; the [appTheme] reader maps them forward to
 * APPLE_GLASS so an upgraded install lands on the new flagship, never a crash.
 */
enum class AppTheme { APPLE_GLASS, TEAL_CLASSIC }

/**
 * Thermal (ESC/POS) printer configuration (v1.6): the bonded Bluetooth device
 * chosen by the owner, the roll width in dots, and the two behavior toggles.
 * [mac] null = no printer configured — thermal printing stays unavailable.
 */
data class ThermalPrinterSettings(
    val mac: String? = null,
    val name: String? = null,
    val widthDots: Int = WIDTH_58MM,
    val autoPrint: Boolean = false,
    val drawerPulse: Boolean = false
) {
    val configured: Boolean get() = !mac.isNullOrBlank()

    companion object {
        const val WIDTH_58MM = 384
        const val WIDTH_80MM = 576
    }
}

/** Small preferences store for app settings that are not part of the shop session. */
class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_THEME = stringPreferencesKey("app_theme")
        val THEME_CHOSEN = booleanPreferencesKey("theme_chosen")
        val LAST_CLOUD_BACKUP_AT = longPreferencesKey("last_cloud_backup_at")
        val LOW_STOCK_THRESHOLD = doublePreferencesKey("low_stock_threshold")
        val PRINTER_MAC = stringPreferencesKey("printer_mac")
        val PRINTER_NAME = stringPreferencesKey("printer_name")
        val PRINTER_WIDTH = intPreferencesKey("printer_width")
        val PRINTER_AUTO = booleanPreferencesKey("printer_auto")
        val PRINTER_DRAWER = booleanPreferencesKey("printer_drawer")
    }

    companion object {
        /** The threshold the stock chips have always used (LOW below 5) — the default. */
        const val DEFAULT_LOW_STOCK_THRESHOLD = 5.0
    }

    val themeMode: Flow<ThemeMode> = context.settingsDataStore.data.map { prefs ->
        when (prefs[Keys.THEME_MODE]) {
            "LIGHT" -> ThemeMode.LIGHT
            "DARK" -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
    }

    /**
     * Chosen visual theme; absent/unknown = TEAL_CLASSIC (the pre-1.7 look).
     * v1.8 migration: the retired v1.7 stored values (GLASS_PRO, APPLE_CLEAN,
     * DARK_CHARCOAL) resolve to the new APPLE_GLASS flagship instead of
     * failing — an upgraded install can never crash or lose its choice here.
     */
    val appTheme: Flow<AppTheme> = context.settingsDataStore.data.map { prefs ->
        when (prefs[Keys.APP_THEME]) {
            "APPLE_GLASS" -> AppTheme.APPLE_GLASS
            "GLASS_PRO", "APPLE_CLEAN", "DARK_CHARCOAL" -> AppTheme.APPLE_GLASS
            else -> AppTheme.TEAL_CLASSIC
        }
    }

    /** True once the owner has seen the first-launch theme picker (or skipped it). */
    val themeChosen: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.THEME_CHOSEN] ?: false
    }

    /** Applies a theme immediately and marks the picker as done. */
    suspend fun setAppTheme(theme: AppTheme) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.APP_THEME] = theme.name
            prefs[Keys.THEME_CHOSEN] = true
        }
    }

    /** Dismisses the first-launch picker without changing the current theme. */
    suspend fun markThemeChosen() {
        context.settingsDataStore.edit { prefs -> prefs[Keys.THEME_CHOSEN] = true }
    }

    /** When the owner last sent a backup to their own cloud (Telegram/Drive) — 0 = never. */
    val lastCloudBackupAt: Flow<Long> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.LAST_CLOUD_BACKUP_AT] ?: 0L
    }

    suspend fun setLastCloudBackupAt(epochMs: Long) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.LAST_CLOUD_BACKUP_AT] = epochMs }
    }

    /** Low-stock alert threshold for the dashboard's low-stock section (v1.6; section relocated in v1.7). */
    val lowStockThreshold: Flow<Double> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.LOW_STOCK_THRESHOLD] ?: DEFAULT_LOW_STOCK_THRESHOLD
    }

    suspend fun setLowStockThreshold(value: Double) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LOW_STOCK_THRESHOLD] = value.coerceAtLeast(0.0)
        }
    }

    /** Thermal printer configuration (v1.6), read by Settings + invoice/POS print actions. */
    val thermalPrinter: Flow<ThermalPrinterSettings> = context.settingsDataStore.data.map { prefs ->
        ThermalPrinterSettings(
            mac = prefs[Keys.PRINTER_MAC],
            name = prefs[Keys.PRINTER_NAME],
            widthDots = prefs[Keys.PRINTER_WIDTH] ?: ThermalPrinterSettings.WIDTH_58MM,
            autoPrint = prefs[Keys.PRINTER_AUTO] ?: false,
            drawerPulse = prefs[Keys.PRINTER_DRAWER] ?: false
        )
    }

    suspend fun setThermalPrinter(settings: ThermalPrinterSettings) {
        context.settingsDataStore.edit { prefs ->
            if (settings.mac == null) prefs.remove(Keys.PRINTER_MAC) else prefs[Keys.PRINTER_MAC] = settings.mac
            if (settings.name == null) prefs.remove(Keys.PRINTER_NAME) else prefs[Keys.PRINTER_NAME] = settings.name
            prefs[Keys.PRINTER_WIDTH] = settings.widthDots
            prefs[Keys.PRINTER_AUTO] = settings.autoPrint
            prefs[Keys.PRINTER_DRAWER] = settings.drawerPulse
        }
    }
}
