package com.louay.storepos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.louay.storepos.ui.navigation.AppRoot
import com.louay.storepos.ui.theme.StorePosTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as StorePosApp).container
        setContent {
            StorePosTheme {
                // The product UI is Arabic-first: force RTL regardless of the device locale.
                // Numerals stay English (0-9) via the Numbers utility.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AppRoot(container)
                    }
                }
            }
        }
    }
}
