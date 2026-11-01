package com.louay.storepos.ui.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.louay.storepos.ui.components.LocalAnimationsEnabled
import com.louay.storepos.ui.components.LocalSoundEffects
import com.louay.storepos.ui.components.PressSpec
import com.louay.storepos.ui.theme.BalooFamily
import com.louay.storepos.util.SoundEvent
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Wave C task 1 — the hot-sections bottom bar + the owner's signed
 * gesture (plan §«ميزة موقّعة»: long-press 0.7s → drag → release).
 *
 * The bar lives ALONGSIDE the drawer: the drawer keeps tools/settings
 * (dashboard, assistant, calculator, settings) and the bar carries only
 * the four hot sections, in the plan's order, plus «المزيد» which opens
 * the drawer. Route names are REUSED from [Routes] — no new destination
 * is invented here; «المزيد» is an action, not a destination.
 *
 * Gesture contract (all inside one pointerInput, so tap and drag can
 * never double-fire):
 * - Normal tap: navigates instantly, exactly as the drawer rows do
 *   today (same CLICK sound, same section switch).
 * - Finger held 0.7s without sliding past touch slop: the bar WAKES —
 *   the indicator pill springs to the pressed section and the sections
 *   near the finger magnify like a Dock lens.
 * - Drag: the selection follows the finger with a spring lag (the
 *   [PressSpec] spring), with one light haptic tick per section
 *   boundary crossed (same [HapticFeedbackType.TextHandleMove] tick the
 *   shared AddButton already uses).
 * - Release: navigates to the section under the finger («المزيد»
 *   opens the drawer instead); releasing on the current section is a
 *   no-op, never a state-resetting re-navigate. A finger lifted before
 *   the 0.7s threshold, or slid off before it, is a plain tap/cancel.
 * - The owner's motion master switch ([LocalAnimationsEnabled]) turns
 *   the lens and the spring lag into instant jumps; the gesture itself,
 *   the tap and the haptics keep working.
 */
private const val LONG_PRESS_MILLIS = 700L
private const val LENS_MAX_BOOST = 0.30f

/** One bar cell. `route == null` means the «المزيد» drawer action. */
private data class BottomNavItem(
    val route: String?,
    val label: String,
    val icon: ImageVector
)

private val BOTTOM_NAV_ITEMS = listOf(
    BottomNavItem(Routes.POS, "نقطة البيع", Icons.Filled.PointOfSale),
    BottomNavItem(Routes.INVOICES, "الفواتير", Icons.Filled.ReceiptLong),
    BottomNavItem(Routes.INVENTORY, "المخزون", Icons.Filled.Inventory),
    // Bar label shortened to «الزبائن» (the task's own listing): the full
    // «الزبائن والموردون» name cannot fit a one-fifth cell on one line
    // and stays intact in the drawer.
    BottomNavItem(Routes.CUSTOMERS, "الزبائن", Icons.Filled.People),
    BottomNavItem(null, "المزيد", Icons.Filled.MoreHoriz)
)

private val HOT_ROUTES = BOTTOM_NAV_ITEMS.mapNotNull { it.route }.toSet()

/** Physical slot (0 = leftmost) of a logical item under [isRtl]. */
private fun physicalSlot(logicalIndex: Int, count: Int, isRtl: Boolean): Int =
    if (isRtl) count - 1 - logicalIndex else logicalIndex

/** Logical item index under finger x (px) across a bar [barWidthPx] wide. */
private fun indexAtX(x: Float, barWidthPx: Int, count: Int, isRtl: Boolean): Int {
    if (barWidthPx <= 0) return 0
    val slot = (x / (barWidthPx.toFloat() / count)).toInt().coerceIn(0, count - 1)
    return if (isRtl) count - 1 - slot else slot
}

@Composable
fun HotSectionsBottomBar(
    currentRoute: String?,
    onNavigateToSection: (String) -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animationsOn = LocalAnimationsEnabled.current
    val sounds = LocalSoundEffects.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val count = BOTTOM_NAV_ITEMS.size

    // The selected cell: a hot route selects itself; any other section
    // (dashboard / assistant / calculator / settings) selects «المزيد»,
    // because those destinations live behind the drawer it opens.
    val selectedIndex = when {
        currentRoute in HOT_ROUTES ->
            BOTTOM_NAV_ITEMS.indexOfFirst { it.route == currentRoute }
        currentRoute != null -> count - 1 // «المزيد» cell
        else -> -1
    }

    var barWidthPx by remember { mutableIntStateOf(0) }
    var gestureActive by remember { mutableStateOf(false) }
    var pressedIndex by remember { mutableStateOf<Int?>(null) }
    var fingerX by remember { mutableFloatStateOf(0f) }
    var fingerIndex by remember { mutableIntStateOf(0) }

    // The selection the pill/highlight follows: the finger while the
    // gesture is awake, the current section otherwise. The spring is the
    // one PressSpec spring — the visible «lag behind the finger».
    val pillTarget = if (gestureActive) fingerIndex.toFloat() else selectedIndex.toFloat()
    val laggedIndex by animateFloatAsState(
        targetValue = pillTarget,
        animationSpec = if (animationsOn) {
            spring(
                dampingRatio = PressSpec.DampingRatio,
                stiffness = PressSpec.Stiffness
            )
        } else {
            snap()
        },
        label = "bottomNavPill"
    )
    val highlightIndex = if (gestureActive) laggedIndex.roundToInt() else selectedIndex

    val latestNavigate by rememberUpdatedState(onNavigateToSection)
    val latestOpenDrawer by rememberUpdatedState(onOpenDrawer)
    val latestSounds by rememberUpdatedState(sounds)
    // The pointerInput(Unit) block below is created once, so activate()
    // must read the CURRENT route through updated state — comparing
    // against the captured `currentRoute` parameter would freeze on the
    // route of the first composition and break every later tap.
    val latestCurrentRoute by rememberUpdatedState(currentRoute)

    fun activate(index: Int) {
        val item = BOTTOM_NAV_ITEMS[index]
        if (item.route != null) {
            if (item.route != latestCurrentRoute) {
                latestSounds(SoundEvent.CLICK)
                latestNavigate(item.route)
            }
        } else {
            latestSounds(SoundEvent.CLICK)
            latestOpenDrawer()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { barWidthPx = it.width }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val downIndex = indexAtX(
                        down.position.x, size.width, count, isRtl
                    )
                    pressedIndex = downIndex
                    fingerX = down.position.x
                    fingerIndex = downIndex
                    val touchSlop = viewConfiguration.touchSlop
                    var woke = false
                    // Phase 1 — wait for the 0.7s threshold. A lift before
                    // it is a tap; a slide past touch slop cancels. All
                    // decisions read the tracked pointer's own change
                    // (never the event's aggregate type), so a second
                    // finger cannot hijack the gesture.
                    val timedOut = withTimeoutOrNull(LONG_PRESS_MILLIS) {
                        var done = false
                        while (!done) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: continue
                            when {
                                change.previousPressed && !change.pressed && !change.isConsumed -> {
                                    // Plain tap, only if the finger is
                                    // still on the pressed cell.
                                    if (indexAtX(
                                            change.position.x, size.width,
                                            count, isRtl
                                        ) == downIndex
                                    ) {
                                        activate(downIndex)
                                    }
                                    done = true
                                }
                                // Up already consumed elsewhere: a cancel, not a tap.
                                change.previousPressed && !change.pressed -> {
                                    done = true // cancelled: no navigation
                                }
                                !change.isConsumed &&
                                    change.position != change.previousPosition &&
                                    (abs(change.position.x - down.position.x) > touchSlop ||
                                        abs(change.position.y - down.position.y) > touchSlop) -> {
                                    done = true // pre-wake slide: cancel
                                }
                            }
                        }
                        false // returned only when the loop ended early
                    }
                    // withTimeoutOrNull returns null on timeout (the wake)
                    // and false when phase 1 ended early (tap/cancel).
                    woke = timedOut == null
                    if (woke) {
                        gestureActive = true
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        // Phase 2 — drag until release/cancel.
                        var dragging = true
                        while (dragging) {
                            val event = awaitPointerEvent()
                            // A fresh Press for another pointer means our
                            // gesture already ended (release exactly on
                            // the 0.7s boundary) and a new one began:
                            // end without navigating rather than swallow
                            // the new gesture's events forever.
                            if (event.type == PointerEventType.Press &&
                                event.changes.any { it.id != down.id }
                            ) {
                                dragging = false
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: continue
                            when {
                                change.previousPressed && !change.pressed && !change.isConsumed -> {
                                    activate(fingerIndex)
                                    dragging = false
                                }
                                // Up already consumed elsewhere: a cancel, not a release-navigate.
                                change.previousPressed && !change.pressed -> {
                                    dragging = false
                                }
                                !change.isConsumed &&
                                    change.position != change.previousPosition -> {
                                    change.consume()
                                    fingerX = change.position.x
                                    val next = indexAtX(
                                        change.position.x, size.width,
                                        count, isRtl
                                    )
                                    if (next != fingerIndex) {
                                        fingerIndex = next
                                        haptics.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove
                                        )
                                    }
                                }
                            }
                        }
                        gestureActive = false
                    }
                    pressedIndex = null
                }
            }
    ) {
        // Indicator pill: rides the lagged selection; hidden only when
        // no section is current (should not happen on section screens).
        if (selectedIndex >= 0 || gestureActive) {
            val itemWidthPx = if (barWidthPx > 0) barWidthPx.toFloat() / count else 0f
            val pillWidthPx = itemWidthPx * 0.88f
            val slotFloat = if (isRtl) {
                count - 1 - laggedIndex
            } else {
                laggedIndex
            }
            val pillX = (slotFloat * itemWidthPx + (itemWidthPx - pillWidthPx) / 2f)
                .coerceAtLeast(0f)
            Box(
                Modifier
                    .offset { IntOffset(pillX.roundToInt(), 0) }
                    .size(
                        width = with(density) { pillWidthPx.toDp() },
                        height = 56.dp
                    )
                    .align(Alignment.CenterStart)
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(72.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BOTTOM_NAV_ITEMS.forEachIndexed { index, item ->
                val isHighlighted = index == highlightIndex
                // Dock lens: cells near the finger grow up to +30% while
                // the gesture is awake (flat 1f when motion is off); a
                // merely-pressed cell whispers with the PressSpec card
                // scale until the bar wakes.
                val itemCenterX = if (barWidthPx > 0) {
                    val itemWidthPx = barWidthPx.toFloat() / count
                    physicalSlot(index, count, isRtl) * itemWidthPx + itemWidthPx / 2f
                } else {
                    0f
                }
                val distanceCells = if (barWidthPx > 0) {
                    abs(fingerX - itemCenterX) / (barWidthPx.toFloat() / count)
                } else {
                    Float.MAX_VALUE
                }
                val lensScale = if (gestureActive && animationsOn) {
                    1f + LENS_MAX_BOOST * (1f - (distanceCells / 1.5f)).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val pressScale = if (pressedIndex == index && !gestureActive) {
                    PressSpec.Card
                } else {
                    1f
                }
                Column(
                    Modifier
                        .weight(1f)
                        .graphicsLayer {
                            val s = lensScale * pressScale
                            scaleX = s
                            scaleY = s
                        },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        item.icon,
                        contentDescription = item.label,
                        modifier = Modifier.size(24.dp),
                        tint = if (isHighlighted) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Spacer(Modifier.size(2.dp))
                    Text(
                        item.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = BalooFamily
                        ),
                        fontWeight = if (isHighlighted) {
                            FontWeight.Bold
                        } else {
                            FontWeight.SemiBold
                        },
                        color = if (isHighlighted) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}
