package com.louay.storepos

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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as StorePosApp).container
        setContent {
            // The user's theme choice (فاتح / داكن / حسب النظام) decides the color scheme.
            val themeMode by container.settingsRepository.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            // The theme family (زجاجي Apple / كلاسيكي) — orthogonal to the
            // light/dark mode above and persisted alongside it.
            val appTheme by container.settingsRepository.appTheme
                .collectAsStateWithLifecycle(initialValue = AppTheme.TEAL_CLASSIC)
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
                        // APPLE_GLASS: transparent root so the backdrop in
                        // AppRoot shows through the frosted chrome.
                        color = if (appTheme == AppTheme.APPLE_GLASS) {
                            Color.Transparent
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ) {
                        AppRoot(container)
                    }
                }
            }
        }
    }
}
