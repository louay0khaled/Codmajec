package com.louay.storepos.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.louay.storepos.data.local.CustomerEntity
import com.louay.storepos.ui.theme.AccentAmber
import com.louay.storepos.ui.theme.BrandIdentities
import com.louay.storepos.ui.theme.LocalAppTheme
import com.louay.storepos.ui.theme.AccentGreen
import com.louay.storepos.ui.theme.AccentRed
import com.louay.storepos.ui.theme.mixColors
import com.louay.storepos.util.ImageStore
import com.louay.storepos.util.Numbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Design card, v3 skin («فخامة هادئة»): the identity's own surface at a
 * 24dp radius, NO shadow — depth is tonal — with the spec's boundary
 * treatment (1dp outlineVariant at 40% alpha) so the card still reads
 * where its tone meets the background's. One treatment for ALL eight
 * identities; identities change colors, not geometry. Name and signature
 * are frozen — eighteen files call this.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    val elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    val border = BorderStroke(
        1.dp,
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    )
    val shape = RoundedCornerShape(24.dp)
    if (onClick != null) {
        // v1.10: clickable cards everywhere get the shared bouncy press
        // scale (Motion.kt) — one adoption point, app-wide coverage.
        val interaction = remember { MutableInteractionSource() }
        Card(
            modifier = modifier.animatedPress(interaction, pressedScale = 0.97f),
            shape = shape, colors = colors, elevation = elevation,
            border = border, onClick = onClick, interactionSource = interaction
        ) { content() }
    } else {
        Card(
            modifier = modifier, shape = shape, colors = colors, elevation = elevation, border = border
        ) { content() }
    }
}

/**
 * Spacing scale (v1.2-dev.4 UI overhaul): the ONLY spacing values screens
 * should use — a strict 8pt grid with a 4dp half-step. The overhaul's core
 * diagnosis was composition, not color: identical rhythm everywhere is
 * what makes the app read as one designed product instead of assembled
 * screens. New screens (purchases) are built on these tokens from birth;
 * existing screens adopt them as they are touched.
 */
object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp

    /** v3: the standard screen edge inset (20dp). */
    val screen = 20.dp

    /** v3: the standard gap between sections (24dp — same step as [lg]). */
    val section = 24.dp
}

/**
 * Section title (v1.2-dev.4): ONE treatment for every screen's group
 * headings — titleLarge (20sp per the type ramp), bold, onSurface. Screens
 * must not invent local title styles anymore.
 */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = modifier
    )
}

/**
 * Paid/remaining status chips for invoice-style rows: the sales list's
 * language, shared — a neutral «المدفوع» chip, a red debt chip while
 * money is outstanding, a settled chip when it is not. Used by the sales
 * and purchases lists alike so both sides of the shop speak the same
 * visual dialect. v3 skin: the spec's soft-tint discipline — a semantic
 * color washed to a quiet tint, never a saturated fill.
 */
@Composable
fun MoneyChip(text: String, debt: Boolean = false, settled: Boolean = false) {
    val color = when {
        debt -> AccentRed
        settled -> AccentGreen
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * The brand gradient (drawer header band): for INSTAGRAM it IS the famous
 * five-stop gradient; for every other identity it is the identity's own
 * primary deepened toward black — one gradient language, eight colors.
 */
@Composable
fun primaryGradient(): Brush {
    val gradient = BrandIdentities[LocalAppTheme.current]?.gradient
    val primary = MaterialTheme.colorScheme.primary
    return if (gradient != null) {
        Brush.linearGradient(gradient)
    } else {
        Brush.linearGradient(listOf(primary, mixColors(primary, Color.Black, 0.28f)))
    }
}

/**
 * The owner's shop logo (v1.9), decoded off the main thread through the
 * ImageStore cache and fitted inside [modifier]'s bounds. Renders nothing
 * while loading or when the file is gone — callers pair it with a brand-mark
 * fallback if they need a guaranteed visual.
 */
@Composable
fun LogoImage(
    path: String,
    modifier: Modifier = Modifier,
    maxSizePx: Int = 256
) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, path) {
        value = withContext(Dispatchers.IO) { ImageStore.decodeSampled(path, maxSizePx) }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Fit
        )
    }
}

/** The real versionName from the package manager (never a hardcoded string). */
@Composable
fun rememberAppVersionName(fallback: String = "1.3"): String {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: fallback
    }
}

/**
 * The primary action button, v3 skin: 52dp FULL PILL in `primary` — the
 * one dominant action per screen wears this. Same name/signature as
 * always (thirteen call sites); [PrimaryButton] is its contract twin for
 * new code. Press feedback rides the shared v3 press spring.
 */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(52.dp).animatedPress(interaction, pressedScale = 0.96f),
        interactionSource = interaction,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
            disabledContentColor = MaterialTheme.colorScheme.onPrimary
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

/**
 * Text field, v3 skin: a quiet TONAL fill (surfaceContainerHigh) at 16dp
 * with no border heaviness — the outline appears only as the error
 * color. Numeric variants filter input before it reaches state.
 */
@Composable
fun PremiumTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    isError: Boolean = false,
    supportingText: String? = null,
    leadingIcon: ImageVector? = null,
    singleLine: Boolean = true,
    isPassword: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        singleLine = singleLine,
        isError = isError,
        supportingText = supportingText?.let { msg -> { Text(msg) } },
        leadingIcon = leadingIcon?.let { icon -> { Icon(icon, contentDescription = null) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent,
            disabledBorderColor = Color.Transparent,
            errorBorderColor = MaterialTheme.colorScheme.error
        )
    )
}

/** Dashboard stat card, v3 skin: soft-tint icon chip + display-role value + caption. */
@Composable
fun StatCard(
    title: String,
    value: String,
    icon: ImageVector,
    chipColor: Color,
    modifier: Modifier = Modifier
) {
    PremiumCard(modifier = modifier) {
        Column(Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(chipColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = chipColor, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(
                value,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Stock status: green available / amber low (<threshold) / red out. Pill badge. */
enum class StockStatus { AVAILABLE, LOW, OUT }

fun stockStatusOf(quantity: Double, threshold: Double = 5.0): StockStatus = when {
    quantity <= 0.0 -> StockStatus.OUT
    quantity < threshold -> StockStatus.LOW
    else -> StockStatus.AVAILABLE
}

@Composable
fun StatusBadge(quantity: Double, threshold: Double = 5.0) {
    val (label, color) = when (stockStatusOf(quantity, threshold)) {
        StockStatus.AVAILABLE -> "متوفر" to AccentGreen
        StockStatus.LOW -> "منخفض" to AccentAmber
        StockStatus.OUT -> "نافد" to AccentRed
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** Small stock pill used on POS tiles: quantity + unit, colored by status. */
@Composable
fun StockChip(quantity: Double, unit: String, modifier: Modifier = Modifier, threshold: Double = 5.0) {
    val color = when (stockStatusOf(quantity, threshold)) {
        StockStatus.AVAILABLE -> AccentGreen
        StockStatus.LOW -> AccentAmber
        StockStatus.OUT -> AccentRed
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // maxLines = 1 + softWrap = false is a hard guarantee, not a hope: the
        // chip sizes to its content and the text can never wrap vertically
        // (v1.8 — the squeezed-chip defect in the owner's 1.7.2 screenshot).
        Text(
            "${Numbers.qty(quantity)} $unit",
            style = MaterialTheme.typography.labelLarge,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Empty state, v3 skin: a quiet TONAL disc (surfaceContainerLow — no
 * saturated container), the title, and an optional one-line hint (the
 * purge rule keeps hints rare and short). Never a blank screen.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    hint: String? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon, contentDescription = null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (!hint.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Product photo from a local file path. Served from ImageStore's LruCache when possible
 * (instant on scroll rebinds), otherwise decoded off the main thread once.
 */
@Composable
fun ProductImage(
    path: String?,
    modifier: Modifier = Modifier,
    placeholderIcon: ImageVector
) {
    var bitmap by remember(path) {
        mutableStateOf(
            if (path.isNullOrBlank()) null
            else ImageStore.cachedBitmap(path)?.asImageBitmap()
        )
    }
    LaunchedEffect(path) {
        if (bitmap == null && !path.isNullOrBlank()) {
            bitmap = withContext(Dispatchers.IO) {
                ImageStore.decodeSampled(path)?.asImageBitmap()
            }
        }
    }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp, contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop
            )
        } else {
            Icon(
                placeholderIcon, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

/**
 * Apple-grade entrance (v1.7): fade + a 24dp rise, 600ms ease-out, staggered
 * ~30ms per index. Fires ONCE per [itemKey] per screen (tracked by the
 * caller-owned [seen] set), never on scroll-back or recomposition, and only
 * for the first ~12 items so long grids (POS!) stay instant-feeling.
 */
@Composable
fun Modifier.entranceRise(itemKey: Any, index: Int, seen: MutableSet<Any>): Modifier {
    val firstComposition = remember(itemKey) { !seen.contains(itemKey) }
    if (!firstComposition || index >= 12) {
        if (firstComposition) seen += itemKey
        return this
    }
    val progress = remember(itemKey) { Animatable(0f) }
    LaunchedEffect(itemKey) {
        seen += itemKey
        if (index > 0) delay(index * 30L)
        progress.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
    }
    return this.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 24.dp.toPx()
    }
}

/** Soft pulsing placeholder used while lists load (v3: tonal tier, tile radius). */
@Composable
fun ShimmerBox(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "shimmerAlpha"
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha))
    )
}

/**
 * Shared add/edit customer dialog — used by the Customers screen AND the POS checkout
 * sheet's quick-add, so a cashier can register a customer mid-sale for partial/credit.
 * Name is always required; when [requirePhone] is set (credit context) a valid phone is too,
 * otherwise a blank phone only shows a warning.
 */
@Composable
fun CustomerFormDialog(
    initial: CustomerEntity?,
    onDismiss: () -> Unit,
    onSave: (CustomerEntity) -> Unit,
    onDelete: (() -> Unit)? = null,
    requirePhone: Boolean = false
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(if (initial == null) "إضافة زبون" else "تعديل زبون") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PremiumTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = "اسم الزبون"
                )
                PremiumTextField(
                    value = phone,
                    onValueChange = { phone = Numbers.sanitizePhone(it); error = null },
                    label = if (requirePhone) "رقم الهاتف (مطلوب للبيع الآجل)" else "رقم الهاتف",
                    keyboardType = KeyboardType.Phone
                )
                if (phone.isBlank() && !requirePhone) {
                    Text(
                        "بدون رقم هاتف: لا إرسال واتساب",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AccentAmber
                    )
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("حذف هذا الزبون", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    name.isBlank() -> error = "اسم الزبون مطلوب"
                    requirePhone && phone.isBlank() ->
                        error = "رقم الهاتف مطلوب لإتمام بيع جزئي أو آجل"
                    phone.isNotBlank() && !Numbers.isValidPhone(phone) ->
                        error = "أدخل رقم هاتف صحيح (7 إلى 15 رقمًا)"
                    else -> onSave(
                        CustomerEntity(
                            id = initial?.id ?: 0,
                            name = name.trim(),
                            phone = phone,
                            createdAt = initial?.createdAt ?: System.currentTimeMillis()
                        )
                    )
                }
            }) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

// ================================================================
// Design v3 contract components («فخامة هادئة», spec 2026-10-24).
// New screens and rebuilt screens compose from THESE; the re-skinned
// classics above remain for the call sites that already speak them.
// ================================================================

/**
 * In-content screen header (v3): the LARGE headline title living in the
 * content (never cramped in a top bar), an optional values-only subtitle
 * (a date, a count — never prose), and trailing actions.
 */
@Composable
fun LargeTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        actions()
    }
}

/** Search field, v3: a 52dp full pill on the high tonal tier, borderless. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchPill(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "بحث"
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        placeholder = { Text(placeholder) },
        leadingIcon = {
            Icon(
                Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        singleLine = true,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent
        )
    )
}

/**
 * Expressive segmented control (v3): connected pills on a tonal track;
 * the selected segment fills with the primary container. One row, equal
 * weights, spring press on every segment.
 */
@Composable
fun SegmentedGroup(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val interaction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer
                        else Color.Transparent
                    )
                    .animatedPress(interaction, pressedScale = 0.96f)
                    .clickable(
                        interactionSource = interaction,
                        indication = null
                    ) { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/** The v3 primary action: a 52dp full pill in `primary`, spring-pressed. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(52.dp)
            .animatedPress(interaction, pressedScale = 0.96f),
        interactionSource = interaction,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
            disabledContentColor = MaterialTheme.colorScheme.onPrimary
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

/** The v3 secondary action: a 44dp tonal pill (surfaceContainerHigh). */
@Composable
fun TonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(44.dp)
            .animatedPress(interaction, pressedScale = 0.96f),
        interactionSource = interaction,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

/**
 * The floating bottom action bar (v3): an INVERSE-surface pill floating
 * over the content — the cart bar, sticky save bars. Content reads in
 * inverseOnSurface; actions inside it (a PrimaryButton segment, chips)
 * keep their own colors.
 */
@Composable
fun FloatingBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.inverseSurface)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * Money figure (v3): the amount in a display/title role (Tajawal
 * ExtraBold/Bold comes from the role) with the «ل.س» suffix sized down
 * beside it — figures dominate, currency whispers.
 */
@Composable
fun MoneyText(
    value: Double,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleLarge,
    color: Color = Color.Unspecified,
    suffix: String = "ل.س"
) {
    val text = buildAnnotatedString {
        append(Numbers.money(value))
        if (suffix.isNotBlank()) {
            append(" ")
            withStyle(
                SpanStyle(
                    fontSize = style.fontSize * 0.55f,
                    fontWeight = FontWeight.Medium
                )
            ) { append(suffix) }
        }
    }
    Text(
        text,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = 1,
        softWrap = false
    )
}

/**
 * Tonal content card (v3): 24dp on surfaceContainerLow, no shadow, no
 * border — the quiet workhorse under [StatTile] and form sections.
 */
@Composable
fun TonalCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    )
    val elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    val shape = RoundedCornerShape(24.dp)
    if (onClick != null) {
        val interaction = remember { MutableInteractionSource() }
        Card(
            modifier = modifier.animatedPress(interaction, pressedScale = 0.98f),
            shape = shape, colors = colors, elevation = elevation,
            onClick = onClick, interactionSource = interaction
        ) { content() }
    } else {
        Card(
            modifier = modifier, shape = shape, colors = colors, elevation = elevation
        ) { content() }
    }
}

/** Compact stat (v3): optional tint chip, display-role value, caption label. */
@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    icon: ImageVector? = null
) {
    TonalCard(modifier = modifier) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            if (icon != null && tint != null) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(10.dp))
            }
            Text(
                value,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Shared soft-tint pill — the one anatomy under every v3 semantic chip. */
@Composable
private fun SoftTintChip(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** Invoice-kind badge (v3): purchases read amber, sales read green — soft tints only. */
@Composable
fun KindBadge(text: String, purchase: Boolean, modifier: Modifier = Modifier) {
    SoftTintChip(text, if (purchase) AccentAmber else AccentGreen, modifier)
}

/** Balance chip (v3): [MoneyChip]'s language in the v3 soft-tint anatomy. */
@Composable
fun BalanceChip(
    text: String,
    modifier: Modifier = Modifier,
    debt: Boolean = false,
    settled: Boolean = false
) {
    val color = when {
        debt -> AccentRed
        settled -> AccentGreen
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    SoftTintChip(text, color, modifier)
}

/** Stock-state pill (v3): status word + quantity, tinted by [stockStatusOf]. */
@Composable
fun StockPill(quantity: Double, modifier: Modifier = Modifier, threshold: Double = 5.0) {
    val (label, color) = when (stockStatusOf(quantity, threshold)) {
        StockStatus.AVAILABLE -> "متوفر" to AccentGreen
        StockStatus.LOW -> "منخفض" to AccentAmber
        StockStatus.OUT -> "نافد" to AccentRed
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(
            "$label • ${Numbers.qty(quantity)}",
            style = MaterialTheme.typography.labelLarge,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * The shared bottom-sheet wrapper (v3): 28dp top corners and a drag
 * handle, on the identity surface. Sheets put their PrimaryButton at the
 * bottom of [content].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        content = content
    )
}

/** Minimal empty state (v3): tonal disc + ONE line. Nothing else. */
@Composable
fun MinimalEmpty(icon: ImageVector, line: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon, contentDescription = null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            line,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
