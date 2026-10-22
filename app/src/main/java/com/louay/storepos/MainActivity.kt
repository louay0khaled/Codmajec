package com.louay.storepos

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.louay.storepos.data.session.AppTheme
import com.louay.storepos.data.session.ThemeMode
import com.louay.storepos.ui.navigation.AppRoot
import com.louay.storepos.ui.theme.StorePosTheme

/**
 * A plain [ComponentActivity] — deliberately NOT a FragmentActivity.
 *
 * v1.9 made this a FragmentActivity so the fingerprint BiometricPrompt
 * could anchor on it, and that one superclass change broke every
 * activity-result launcher in the app (camera, gallery, logo picker,
 * backup import, permission prompts): androidx.fragment 1.2.5 (resolved
 * transitively from androidx.biometric 1.1.0) guards
 * FragmentActivity.startActivityForResult with checkForValidRequestCode,
 * while androidx.activity 1.9.2's ActivityResultRegistry mints request
 * codes ≥ 0x00010000 by design — every launch threw
 * "Can only use lower 16 bits for requestCode". Since v1.9.1 the prompt
 * lives on its own dedicated host (BiometricPromptActivity, a
 * launcher-free FragmentActivity island) and this activity is back to the
 * class where registry request codes are legal.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Lock hook (v1.9.2): keep the task-removal watchdog alive while
        // the app runs, so a Recents swipe locks the session even in the
        // cases where this activity is already destroyed by then.
        runCatching { startService(Intent(this, LockOnTaskRemovedService::class.java)) }
        val container = (application as StorePosApp).container
        setContent {
            // The user's theme choice (فاتح / داكن / حسب النظام) decides the color scheme.
            val themeMode by container.settingsRepository.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            // The visual identity (آبل / واتساب / تيليجرام / …) — orthogonal to
            // the light/dark mode above and persisted alongside it.
            val appTheme by container.settingsRepository.appTheme
                .collectAsStateWithLifecycle(initialValue = AppTheme.APPLE)
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> systemDark
            }
            StorePosTheme(appTheme = appTheme, darkTheme = darkTheme) {
                // The product UI is Arabic-first: force RTL regardless of the device locale.
                // Numerals stay English (0-9) via the Numbers utility.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        // Transparent root in every identity (v1.9): the
                        // identity backdrop rendered by AppRoot shows through
                        // and the chrome frosts itself against it.
                        color = Color.Transparent
                    ) {
                        AppRoot(container)
                    }
                }
            }
        }
    }

    /**
     * Lock hook (v1.9.2): a REAL finish — the task was swiped away from
     * Recents, or the activity otherwise closed for good — locks the
     * session, so the next entry authenticates. Config-change destroys
     * (rotation, theme/night-mode recreation) arrive with
     * isFinishing == false and deliberately do NOT lock: nothing was
     * closed, the owner is still inside his session.
     */
    override fun onDestroy() {
        if (isFinishing) {
            (application as? StorePosApp)?.container?.sessionRepository?.lock()
        }
        super.onDestroy()
    }
}
