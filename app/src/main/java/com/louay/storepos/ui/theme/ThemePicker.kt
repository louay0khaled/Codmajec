package com.louay.storepos.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.louay.storepos.data.session.AppTheme
import com.louay.storepos.ui.components.PrimaryButton
import com.louay.storepos.ui.components.WarmCard
import com.louay.storepos.ui.components.PremiumCard

/** Arabic name for each brand identity (picker + Settings). */
fun AppTheme.displayName(): String = when (this) {
    AppTheme.WARM_ARTISAN -> "دافئ حرفي"
    AppTheme.APPLE -> "آبل"
    AppTheme.WHATSAPP -> "واتساب"
    AppTheme.TELEGRAM -> "تيليجرام"
    AppTheme.SPOTIFY -> "سبوتيفاي"
    AppTheme.NETFLIX -> "نتفليكس"
    AppTheme.INSTAGRAM -> "إنستغرام"
    AppTheme.X_TWITTER -> "إكس"
    AppTheme.YOUTUBE -> "يوتيوب"
}

/**
 * A miniature store UI rendered INSIDE the candidate theme (real colors, type
 * scale, shapes and component treatments) — the owner judges the actual look,
 * not a screenshot. Real backdrop blur is not sampled inside previews (Haze
 * state is nulled): the translucent fallback shows instead, which is also
 * what pre-Android-12 devices get.
 *
 * EVERY preview renders the identity's LIGHT (day) appearance (v1.9): the
 * owner judges each identity by its real day colors, whatever mode the
 * phone happens to be in while browsing the picker; the night appearance
 * follows automatically from the same identity once chosen.
 */
@Composable
fun ThemePreviewMock(theme: AppTheme, modifier: Modifier = Modifier, compact: Boolean = false) {
    val dark = false
    CompositionLocalProvider(LocalHazeState provides null) {
        StorePosTheme(appTheme = theme, darkTheme = dark) {
            // Instagram's preview wears its signature gradient (washed
            // toward white so the mock UI stays readable) — the identity IS
            // the gradient; a flat swatch would be a dishonest preview.
            val gradient = BrandIdentities.getValue(theme).gradient
            val backdrop = if (gradient != null) {
                Modifier.background(
                    androidx.compose.ui.graphics.Brush.linearGradient(
                        gradient.map { mixColors(it, Color.White, 0.30f) }
                    )
                )
            } else {
                Modifier.background(MaterialTheme.colorScheme.background)
            }
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(16.dp))
                    .then(backdrop)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            ) {
                Column {
                    // Fake app bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .width(52.dp)
                                .height(7.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                        )
                    }
                    Column(
                        Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PremiumCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Text(
                                    "مبيعات اليوم",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "125,000 ل.س",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Mini product tile (3:4)
                            Box(
                                modifier = Modifier
                                    .width(40.dp)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                            )
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(0.85f)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                                )
                                Box(
                                    Modifier
                                        .fillMaxWidth(0.6f)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
                                )
                                if (!compact) {
                                    // Pill primary action (GradientButton treatment)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(MaterialTheme.colorScheme.primary)
                                            .padding(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            "إتمام البيع",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The identity's five preview dots, straight from its LIGHT palette record. */
@Composable
private fun PaletteDots(theme: AppTheme) {
    val light = BrandIdentities.getValue(theme).light
    val dots = listOf(
        light.primary, light.secondary, light.background, light.surface, light.onSurface
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        dots.forEach { color ->
            Box(
                Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
        }
    }
}

/**
 * One selectable identity card (v4) — used by the first-launch picker and
 * Settings: a paper WarmCard carrying the live preview mock, the five
 * palette dots and the Baloo name; WARM_ARTISAN wears the amber
 * «الأساسية» chip; the selected card gets the 2dp terracotta ring + check.
 */
@Composable
fun ThemeOptionCard(
    theme: AppTheme,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val ring = if (selected) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(30.dp))
    } else {
        Modifier
    }
    WarmCard(
        modifier = modifier.then(ring),
        onClick = onSelect,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ThemePreviewMock(
                theme = theme,
                compact = compact,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 118.dp else 168.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    theme.displayName(),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                if (theme == AppTheme.WARM_ARTISAN) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "الأساسية",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                }
                if (selected) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = "الثيم الحالي",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            PaletteDots(theme)
            if (!compact) {
                PrimaryButton(
                    text = if (selected) "الثيم الحالي" else "اختر هذا الثيم",
                    onClick = onSelect,
                    enabled = !selected,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * First-launch identity picker (v1.7; brand identities since v1.9, the
 * Warm Artisan flagship added v4): shown ONCE after login when the owner
 * has never chosen an identity (fresh installs and upgraders alike).
 * Previews only — no store data is rendered here. «لاحقًا» keeps the
 * current default (دافئ حرفي) and never nags again; the choice can be
 * changed anytime in Settings. WARM_ARTISAN always lists FIRST.
 */
@Composable
fun ThemePickerScreen(
    currentTheme: AppTheme,
    onPick: (AppTheme) -> Unit,
    onSkip: () -> Unit
) {
    // WARM_ARTISAN first, the eight brand identities after it.
    val orderedThemes = listOf(AppTheme.WARM_ARTISAN) +
        AppTheme.entries.filter { it != AppTheme.WARM_ARTISAN }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            "اختر هوية متجرك",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold
        )
        // Skip lives at the TOP since v1.9.2 (owner: it was buried under
        // eight cards): visible immediately, no scrolling — keeps the
        // current default identity and can be changed later in Settings.
        TextButton(
            onClick = onSkip,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("لاحقًا")
        }
        orderedThemes.forEach { theme ->
            ThemeOptionCard(
                theme = theme,
                selected = theme == currentTheme,
                onSelect = { onPick(theme) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}
