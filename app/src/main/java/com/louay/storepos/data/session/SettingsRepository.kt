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
 * Visual identity. Orthogonal to [ThemeMode]: the mode decides light/day vs
 * dark/night, the identity decides the palette. The composition (glass
 * chrome, pill buttons, card geometry) is shared by all identities — only
 * the colors change (v1.9, owner: «أزيل كل الثيمات واصنع ثيمات لأشهر
 * الهويات البصرية على الإنترنت»).
 *
 * v1.9 lineup — eight identities inspired by famous internet brands, each a
 * data-driven palette record in ui/theme (palette → ONE scheme builder):
 * APPLE (the default), WHATSAPP, TELEGRAM, SPOTIFY, NETFLIX, INSTAGRAM
 * (the gradient identity), X_TWITTER, YOUTUBE.
 *
 * Every earlier stored name (APPLE_GLASS / TEAL_CLASSIC from v1.8, and
 * GLASS_PRO / APPLE_CLEAN / DARK_CHARCOAL from v1.7) no longer exists; the
 * [appTheme] reader maps ANY legacy or unknown value to APPLE, the new
 * default, so an upgraded install can never crash on a retired string.
 */
enum class AppTheme { APPLE, WHATSAPP, TELEGRAM, SPOTIFY, NETFLIX, INSTAGRAM, X_TWITTER, YOUTUBE }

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
        val SECURITY_ENABLED = booleanPreferencesKey("security_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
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
     * Chosen visual identity; absent/unknown/legacy = APPLE (the v1.9
     * default). v1.9 migration: EVERY retired stored value (v1.8's
     * APPLE_GLASS / TEAL_CLASSIC, v1.7's GLASS_PRO / APPLE_CLEAN /
     * DARK_CHARCOAL) and any unrecognized string resolves to APPLE — an
     * upgraded install lands on the new default, never a crash.
     */
    val appTheme: Flow<AppTheme> = context.settingsDataStore.data.map { prefs ->
        when (prefs[Keys.APP_THEME]) {
            "WHATSAPP" -> AppTheme.WHATSAPP
            "TELEGRAM" -> AppTheme.TELEGRAM
            "SPOTIFY" -> AppTheme.SPOTIFY
            "NETFLIX" -> AppTheme.NETFLIX
            "INSTAGRAM" -> AppTheme.INSTAGRAM
            "X_TWITTER" -> AppTheme.X_TWITTER
            "YOUTUBE" -> AppTheme.YOUTUBE
            else -> AppTheme.APPLE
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

    /**
     * App-lock master switch (v1.9, owner: «خيار الأمان زر تشغيل وإيقاف»).
     * OFF (default) = the app never locks: a stored PIN stays unused.
     * ON = a PIN must exist (Settings routes through PIN creation when the
     * switch is flipped with no PIN) and the app locks when it is CLOSED
     * (cold start, Recents swipe, real activity finish, explicit logout).
     * Since v1.9.2 backgrounding alone NEVER locks — the owner found the
     * v1.9 lock-on-every-exit rule «مزعج جدًا» and reversed it.
     */
    val securityEnabled: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.SECURITY_ENABLED] ?: false
    }

    suspend fun setSecurityEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SECURITY_ENABLED] = enabled
            // Fingerprint unlock lives UNDER the master switch: killing the
            // switch retires the sub-toggle's stored value with it, so the
            // two can never disagree about state.
            if (!enabled) prefs[Keys.BIOMETRIC_ENABLED] = false
        }
    }

    /**
     * Fingerprint-unlock sub-toggle (v1.9): meaningful only while
     * [securityEnabled] is on. Settings renders it only when the device can
     * actually authenticate (hardware present + a fingerprint enrolled).
     */
    val biometricEnabled: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.BIOMETRIC_ENABLED] ?: false
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.BIOMETRIC_ENABLED] = enabled }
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
