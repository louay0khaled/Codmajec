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
import com.louay.storepos.util.RateQuote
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
enum class AppTheme { WARM_ARTISAN, APPLE, WHATSAPP, TELEGRAM, SPOTIFY, NETFLIX, INSTAGRAM, X_TWITTER, YOUTUBE }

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
        val ONBOARDING_SEEN = booleanPreferencesKey("onboarding_seen")
        val LOW_STOCK_THRESHOLD = doublePreferencesKey("low_stock_threshold")
        val PRINTER_MAC = stringPreferencesKey("printer_mac")
        val PRINTER_NAME = stringPreferencesKey("printer_name")
        val PRINTER_WIDTH = intPreferencesKey("printer_width")
        val PRINTER_AUTO = booleanPreferencesKey("printer_auto")
        val PRINTER_DRAWER = booleanPreferencesKey("printer_drawer")
        val SECURITY_ENABLED = booleanPreferencesKey("security_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        // v1.10 — automatic backup (SAF folder) + sound/animation masters.
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_TREE_URI = stringPreferencesKey("auto_backup_tree_uri")
        val AUTO_BACKUP_FOLDER_NAME = stringPreferencesKey("auto_backup_folder_name")
        val AUTO_BACKUP_LAST_AT = longPreferencesKey("auto_backup_last_at")
        val AUTO_BACKUP_STATUS = intPreferencesKey("auto_backup_status")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val SOUND_PACK = intPreferencesKey("sound_pack")
        val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
        // v1.2 (Phase-0 prototype) — last fetched USD quote, both scales.
        val USD_BUY_OLD = doublePreferencesKey("usd_buy_old")
        val USD_SELL_OLD = doublePreferencesKey("usd_sell_old")
        val USD_BUY_NEW = doublePreferencesKey("usd_buy_new")
        val USD_SELL_NEW = doublePreferencesKey("usd_sell_new")
        val USD_FETCHED_AT = longPreferencesKey("usd_fetched_at")
        val USD_SOURCE_URL = stringPreferencesKey("usd_source_url")
        // v1.2-dev.2 — automatic refresh: the owner's on/off preference and
        // HOW the cached quote was fetched (manual vs automatic), stored
        // alongside the quote so Settings can show its provenance and the
        // «مسح السعر المحفوظ» proof action can wipe everything at once.
        val USD_AUTO_REFRESH = booleanPreferencesKey("usd_auto_refresh")
        val USD_RATE_SOURCE = stringPreferencesKey("usd_rate_source")
        // v1.2-dev.3 — dual currency master switch (default OFF).
        val USD_ENABLED = booleanPreferencesKey("usd_enabled")
    }

    // NOTE (v1.2): the v1.10 per-event variant keys ("sound_variant_*")
    // are intentionally left in stored preferences untouched — harmless
    // orphans now that pack selection replaced them. No user data is
    // migrated or deleted.

    companion object {
        /** The threshold the stock chips have always used (LOW below 5) — the default. */
        const val DEFAULT_LOW_STOCK_THRESHOLD = 5.0

        /** [lastRateSource] value: the owner pressed «جلب السعر الآن» in Settings. */
        const val RATE_SOURCE_MANUAL = "يدوي"

        /** [lastRateSource] value: the 30-minute worker or the on-resume check fetched it. */
        const val RATE_SOURCE_AUTO = "تلقائي"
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
     * Chosen visual identity. Design v4 (2026-10-24): WARM_ARTISAN is the
     * flagship default — a genuinely fresh install (nothing stored yet)
     * lands on it. A STORED identity always wins (the owner's pick is
     * never overridden). v1.9 migration: EVERY retired stored value
     * (v1.8's APPLE_GLASS / TEAL_CLASSIC, v1.7's GLASS_PRO / APPLE_CLEAN /
     * DARK_CHARCOAL) and any unrecognized string resolves to APPLE — an
     * upgraded install lands safely, never a crash.
     */
    val appTheme: Flow<AppTheme> = context.settingsDataStore.data.map { prefs ->
        when (prefs[Keys.APP_THEME]) {
            null -> AppTheme.WARM_ARTISAN
            "WARM_ARTISAN" -> AppTheme.WARM_ARTISAN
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

    /**
     * True once the owner has been through the cinematic first-launch
     * onboarding (commercial v1.1.1). Absent on every pre-1.1.1 install —
     * but the onboarding gate ALSO requires «no profile yet», and any
     * pre-existing install already has a profile, so upgraders never see
     * it; only genuine fresh installs do. (The old cloud-share backup
     * timestamp key that lived here was removed with that card in 1.1.1;
     * the orphaned stored value, if any, is simply never read again.)
     */
    val onboardingSeen: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_SEEN] ?: false
    }

    /** Marks the onboarding as seen — it never shows again on this install. */
    suspend fun markOnboardingSeen() {
        context.settingsDataStore.edit { prefs -> prefs[Keys.ONBOARDING_SEEN] = true }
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

    // ------------------------------------------------------------------
    // v1.10 — automatic backup (owner: «حفظ تلقائي عند أي تعديل»)
    // ------------------------------------------------------------------

    /** Auto-backup master switch — ON by default; the internal copy is always refreshed. */
    val autoBackupEnabled: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.AUTO_BACKUP_ENABLED] ?: true
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.AUTO_BACKUP_ENABLED] = enabled }
    }

    /** Persisted SAF tree URI of the owner's chosen folder; "" = none chosen. */
    val autoBackupTreeUri: Flow<String> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.AUTO_BACKUP_TREE_URI] ?: ""
    }

    /** Display name of the chosen folder (captured at pick time); "" = none. */
    val autoBackupFolderName: Flow<String> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.AUTO_BACKUP_FOLDER_NAME] ?: ""
    }

    suspend fun setAutoBackupFolder(treeUri: String, folderName: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_BACKUP_TREE_URI] = treeUri
            prefs[Keys.AUTO_BACKUP_FOLDER_NAME] = folderName
        }
    }

    /** When the last auto-backup write VERIFIED successfully — 0 = never. */
    val lastAutoBackupAt: Flow<Long> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.AUTO_BACKUP_LAST_AT] ?: 0L
    }

    /**
     * Destination status of the last auto-backup attempt:
     * 0 = internal copy only (no folder chosen / feature never ran),
     * 1 = folder copy written + verified, 2 = folder problem (needs re-pick).
     */
    val autoBackupStatus: Flow<Int> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.AUTO_BACKUP_STATUS] ?: 0
    }

    suspend fun setAutoBackupResult(atMs: Long, status: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_BACKUP_LAST_AT] = atMs
            prefs[Keys.AUTO_BACKUP_STATUS] = status
        }
    }

    suspend fun setAutoBackupStatus(status: Int) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.AUTO_BACKUP_STATUS] = status }
    }

    // ------------------------------------------------------------------
    // v1.10 — sounds & motion masters (v1.2: pack selection, see below)
    // ------------------------------------------------------------------

    /** Master sound switch (default ON); the chosen pack lives under it. */
    val soundEnabled: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.SOUND_ENABLED] ?: true
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.SOUND_ENABLED] = enabled }
    }

    /**
     * Chosen sound pack (v1.2): 0 = «احترافية هادئة» (pack A),
     * 1 = «كاشير كلاسيكية» (pack B). Absent = 0. One pack applies to
     * every event — this replaces the v1.10 per-event synth variants.
     */
    val soundPack: Flow<Int> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.SOUND_PACK] ?: 0
    }

    suspend fun setSoundPack(pack: Int) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.SOUND_PACK] = pack }
    }

    /** Master animation switch (default ON) — the calm/accessibility mode. */
    val animationsEnabled: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.ANIMATIONS_ENABLED] ?: true
    }

    suspend fun setAnimationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.ANIMATIONS_ENABLED] = enabled }
    }

    // ------------------------------------------------------------------
    // v1.2 (Phase-0 prototype) — cached USD exchange-rate quote
    // ------------------------------------------------------------------

    /**
     * The last quote the hidden-WebView fetcher read from «الليرة اليوم»
     * (see util.ExchangeRateFetcher), or null when no fetch has ever
     * succeeded on this install. Both scales are stored (OLD = the app's
     * working scale, NEW = as the site prints it) so a later round can
     * display either without re-deriving one from the other.
     */
    val lastRateQuote: Flow<RateQuote?> = context.settingsDataStore.data.map { prefs ->
        val fetchedAt = prefs[Keys.USD_FETCHED_AT] ?: 0L
        val buyOld = prefs[Keys.USD_BUY_OLD]
        val sellOld = prefs[Keys.USD_SELL_OLD]
        val buyNew = prefs[Keys.USD_BUY_NEW]
        val sellNew = prefs[Keys.USD_SELL_NEW]
        if (fetchedAt <= 0L || buyOld == null || sellOld == null || buyNew == null || sellNew == null) {
            null
        } else {
            RateQuote(
                buyOld = buyOld,
                sellOld = sellOld,
                buyNew = buyNew,
                sellNew = sellNew,
                fetchedAt = fetchedAt,
                sourceUrl = prefs[Keys.USD_SOURCE_URL] ?: ""
            )
        }
    }

    /**
     * Automatic-refresh preference (v1.2-dev.2, owner: «خليه تلقائي كل
     * نص ساعة») — ON by default. The periodic worker is always scheduled
     * and enforces this flag itself, and the on-resume check reads it too,
     * so toggling needs no re-scheduling anywhere.
     */
    val rateAutoRefresh: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.USD_AUTO_REFRESH] ?: true
    }

    suspend fun setRateAutoRefresh(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.USD_AUTO_REFRESH] = enabled }
    }

    /**
     * Dual-currency master switch (v1.2-dev.3, spec: «مفتاح تفعيل الدولار
     * رئيسي») — ON by default (owner decision 2026-10-24: the dollar is
     * active out of the box; a shop owner who does not want it turns it
     * off here). An explicitly stored value always wins. While off,
     * NOTHING in the app shows or accepts dollars: prices render as pure
     * SYP and the POS has no currency toggle. On top of this switch, every
     * USD surface additionally requires a saved quote — with no rate there
     * are no dollar figures anywhere, invented or otherwise.
     */
    val usdEnabled: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.USD_ENABLED] ?: true
    }

    suspend fun setUsdEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[Keys.USD_ENABLED] = enabled }
    }

    /**
     * How the cached quote was fetched: [RATE_SOURCE_MANUAL] («يدوي») or
     * [RATE_SOURCE_AUTO] («تلقائي»); "" when no quote has ever been saved
     * (or a dev.1 install saved one before provenance existed).
     */
    val lastRateSource: Flow<String> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.USD_RATE_SOURCE] ?: ""
    }

    /**
     * Persists a freshly fetched quote, replacing the previous cached one,
     * together with its [source] provenance (see [lastRateSource]).
     */
    suspend fun setLastRateQuote(quote: RateQuote, source: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.USD_BUY_OLD] = quote.buyOld
            prefs[Keys.USD_SELL_OLD] = quote.sellOld
            prefs[Keys.USD_BUY_NEW] = quote.buyNew
            prefs[Keys.USD_SELL_NEW] = quote.sellNew
            prefs[Keys.USD_FETCHED_AT] = quote.fetchedAt
            prefs[Keys.USD_SOURCE_URL] = quote.sourceUrl
            prefs[Keys.USD_RATE_SOURCE] = source
        }
    }

    /**
     * Wipes the cached quote AND its provenance (v1.2-dev.2) — the
     * owner's proof that no rate is pre-baked into the app: after this,
     * Settings shows «لم يتم جلب السعر بعد» until a fetch actually runs.
     * The auto-refresh preference itself is NOT cleared: it is a setting,
     * not fetched data.
     */
    suspend fun clearLastRateQuote() {
        context.settingsDataStore.edit { prefs ->
            prefs.remove(Keys.USD_BUY_OLD)
            prefs.remove(Keys.USD_SELL_OLD)
            prefs.remove(Keys.USD_BUY_NEW)
            prefs.remove(Keys.USD_SELL_NEW)
            prefs.remove(Keys.USD_FETCHED_AT)
            prefs.remove(Keys.USD_SOURCE_URL)
            prefs.remove(Keys.USD_RATE_SOURCE)
        }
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
