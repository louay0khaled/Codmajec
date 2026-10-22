package com.louay.storepos.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import com.louay.storepos.ui.components.GradientButton
import com.louay.storepos.ui.components.PremiumCard

/** Arabic name + one-line pitch for each brand identity (picker + Settings). */
fun AppTheme.displayName(): String = when (this) {
    AppTheme.APPLE -> "آبل"
    AppTheme.WHATSAPP -> "واتساب"
    AppTheme.TELEGRAM -> "تيليجرام"
    AppTheme.SPOTIFY -> "سبوتيفاي"
    AppTheme.NETFLIX -> "نتفليكس"
    AppTheme.INSTAGRAM -> "إنستغرام"
    AppTheme.X_TWITTER -> "إكس"
    AppTheme.YOUTUBE -> "يوتيوب"
}

fun AppTheme.displayDescription(): String = when (this) {
    AppTheme.APPLE ->
        "ألوان Apple الرسمية: أزرق #0071E3 على رمادي فاتح نهارًا، وأسود حقيقي ليلًا."
    AppTheme.WHATSAPP ->
        "أخضر واتساب #00A884 على بيج المحادثات الكلاسيكي، وليلًا أخضر على كحلي واتساب الداكن."
    AppTheme.TELEGRAM ->
        "أزرق تيليجرام #229ED9 على أبيض هادئ، وليلًا على أزرق تيليجرام الليلي العميق."
    AppTheme.SPOTIFY ->
        "أخضر سبوتيفاي #1DB954 على أسطح فاتحة، وليلًا على أسود سبوتيفاي #121212."
    AppTheme.NETFLIX ->
        "أحمر نتفليكس #E50914 على أبيض، وليلًا على أسود السينما #141414."
    AppTheme.INSTAGRAM ->
        "تدرّج إنستغرام الشهير بقلبه الوردي #D62976 — الخلفية والأزرار تحمل التدرّج نفسه."
    AppTheme.X_TWITTER ->
        "أبيض وأسود بلا زخرفة مع أزرق إكس #1D9BF0 — وليلًا تنعكس الأزرار بيضاء على أسود كامل."
    AppTheme.YOUTUBE ->
        "أحمر يوتيوب #FF0000 على أبيض نقي، وليلًا على رمادي يوتيوب الداكن #0F0F0F."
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

/** One selectable theme card — used by the first-launch picker and Settings. */
@Composable
fun ThemeOptionCard(
    theme: AppTheme,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    PremiumCard(modifier = modifier, onClick = onSelect) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ThemePreviewMock(
                theme = theme,
                compact = compact,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 118.dp else 168.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        theme.displayName(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        theme.displayDescription(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
            if (!compact) {
                GradientButton(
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
 * First-launch identity picker (v1.7; EIGHT brand identities since v1.9):
 * shown ONCE after login when the owner has never chosen an identity
 * (fresh installs and upgraders alike). Previews only — no store data is
 * rendered here. «لاحقًا» keeps the current default (آبل) and never nags
 * again; the choice can be changed anytime in Settings.
 */
@Composable
fun ThemePickerScreen(
    currentTheme: AppTheme,
    onPick: (AppTheme) -> Unit,
    onSkip: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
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
        Text(
            "ثماني هويات بصرية مستوحاة من أشهر تطبيقات الإنترنت — اختر ما يشبه ذوقك وذوق زبائنك، ويمكنك التبديل في أي وقت من الإعدادات. المظهر الفاتح والداكن يعملان مع كل هوية.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Skip lives at the TOP since v1.9.2 (owner: it was buried under
        // eight cards): visible immediately, no scrolling — keeps the
        // current default identity and can be changed later in Settings.
        TextButton(
            onClick = onSkip,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("لاحقًا — المتابعة بالمظهر الحالي وتغييره من الإعدادات")
        }
        AppTheme.entries.forEach { theme ->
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
