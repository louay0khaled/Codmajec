package com.louay.storepos.ui.onboarding

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.louay.storepos.ui.components.BrandMark
import com.louay.storepos.ui.components.LocalAnimationsEnabled
import com.louay.storepos.ui.components.animatedPress
import kotlinx.coroutines.launch

/**
 * Cinematic first-launch onboarding (commercial v1.1.1, owner: «عرض تقديمي
 * احترافي سينمائي فخم وفاخر واستثنائي ومشوق وبسيط في الشرح»). Shown ONCE,
 * on a genuine fresh install only: AppRoot gates it on «no profile exists
 * AND the onboarding flag is unset», and finishing or skipping sets that
 * flag, so it never repeats. It precedes profile setup by construction —
 * no shop data exists yet, and the security lock (which needs a profile +
 * PIN) can never be involved.
 *
 * The stage is deliberately theme-independent: the brand's own cinematic
 * palette — deep ink with gold — whatever identity the owner later picks.
 * All motion is hand-rolled Compose (springs, fades, parallax drift, a
 * slow ambient glow): NO new dependencies, and everything goes still
 * when the owner's master animation switch is off.
 */
private val Ink = Color(0xFF0C0C0F)
private val InkDeep = Color(0xFF060608)
private val Gold = Color(0xFFD4AF37)
private val GoldBright = Color(0xFFF3DC8F)
private val Ivory = Color(0xFFF7F3E8)
private val IvoryMuted = Color(0xFFCFC9B8)

private data class OnboardingSlide(
    val headline: String,
    val line: String,
    val icon: ImageVector?,
    val isBrand: Boolean = false
)

private val SLIDES = listOf(
    OnboardingSlide(
        headline = "متجري POS",
        line = "محلك كله… في جيبك. نقطة بيع ومخزون وديون، بلا إنترنت وبلا اشتراكات.",
        icon = null,
        isBrand = true
    ),
    OnboardingSlide(
        headline = "بِع بسرعة البرق",
        line = "امسح الباركود، أضف إلى السلة، واطبع الإيصال — في ثوانٍ.",
        icon = Icons.Filled.QrCodeScanner
    ),
    OnboardingSlide(
        headline = "ديونك محفوظة بالحرف",
        line = "كل زبون وكل فاتورة وكل دفعة… والمتبقي دقيق دائمًا.",
        icon = Icons.Filled.AccountBalanceWallet
    ),
    OnboardingSlide(
        headline = "مخزونك يراقب نفسه",
        line = "تنبيه قبل النفاد، فئات ومتغيرات، واستيراد منتجاتك من Excel.",
        icon = Icons.Filled.Inventory
    ),
    OnboardingSlide(
        headline = "بياناتك تُنسخ وحدها",
        line = "نسخ احتياطي تلقائي عند كل عملية، إلى مجلد تختاره أنت.",
        icon = Icons.Filled.Backup
    ),
    OnboardingSlide(
        headline = "محلك… بهوية محلك",
        line = "شعارك واسمك على الفواتير وشاشتك، وثيمات تغيّر مزاج التطبيق.",
        icon = Icons.Filled.Palette
    )
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val pagerState = rememberPagerState(initialPage = 0) { SLIDES.size }
    val scope = rememberCoroutineScope()
    val animationsOn = LocalAnimationsEnabled.current
    val lastPage = SLIDES.lastIndex
    val onLast = pagerState.currentPage == lastPage

    // Ambient life: one slow gold glow drifting behind the stage (a calm
    // 7-second breathing loop). Still when animations are off.
    val glowShift by rememberInfiniteTransition(label = "onboardingGlow").animateFloat(
        initialValue = -26f,
        targetValue = 26f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowShift"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Ink, InkDeep)))
    ) {
        // The drifting glow (pure decoration; clipped by the stage edges).
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-70).dp, x = (if (animationsOn) glowShift else 0f).dp)
                .size(340.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Gold.copy(alpha = 0.16f), Color.Transparent)
                    )
                )
        )

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            OnboardingSlideContent(
                slide = SLIDES[page],
                pageOffset = pageOffset(pagerState, page),
                animationsOn = animationsOn
            )
        }

        // «تخطي» — visible from the FIRST slide (top corner). On the last
        // slide the CTA itself is the way forward, so the corner clears.
        if (!onLast) {
            TextButton(
                onClick = onFinished,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 8.dp)
            ) {
                Text(
                    "تخطي",
                    color = IvoryMuted,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Bottom stage: progress dots + the gold call to action.
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SLIDES.indices.forEach { index ->
                    val active = index == pagerState.currentPage
                    val dotWidth by animateDpAsState(
                        targetValue = if (active) 26.dp else 8.dp,
                        animationSpec = tween(320),
                        label = "dotWidth$index"
                    )
                    Box(
                        modifier = Modifier
                            .width(dotWidth)
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (active) Gold else Color.White.copy(alpha = 0.22f))
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            GoldCtaButton(
                text = if (onLast) "لنبدأ الإعداد" else "التالي",
                onClick = {
                    if (onLast) {
                        onFinished()
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(
                                pagerState.currentPage + 1,
                                animationSpec = tween(480)
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Signed distance of [page] from the pager's settled position (0 = centered). */
@OptIn(ExperimentalFoundationApi::class)
private fun pageOffset(state: PagerState, page: Int): Float =
    (state.currentPage - page) + state.currentPageOffsetFraction

@Composable
private fun OnboardingSlideContent(
    slide: OnboardingSlide,
    pageOffset: Float,
    animationsOn: Boolean
) {
    // Parallax: as the page travels, the medallion drifts slower than the
    // text and the whole composition breathes in scale/alpha — the
    // cinematic depth cue. Static geometry when animations are off.
    val drift = if (animationsOn) pageOffset else 0f
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 34.dp)
            .graphicsLayer {
                alpha = 1f - (kotlin.math.abs(drift) * 0.45f).coerceIn(0f, 0.75f)
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Slow breathing float for the medallion (independent of paging).
        val floatY by rememberInfiniteTransition(label = "medallionFloat").animateFloat(
            initialValue = -6f,
            targetValue = 6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200),
                repeatMode = RepeatMode.Reverse
            ),
            label = "floatY"
        )
        Box(
            modifier = Modifier
                .offset(
                    x = (drift * -30f).dp,
                    y = (if (animationsOn) floatY else 0f).dp
                )
                .size(176.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Gold.copy(alpha = 0.14f), Gold.copy(alpha = 0.03f))
                    )
                )
                .border(1.5.dp, Gold.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (slide.isBrand) {
                BrandMark(modifier = Modifier.size(92.dp), tint = Gold)
            } else if (slide.icon != null) {
                androidx.compose.material3.Icon(
                    imageVector = slide.icon,
                    contentDescription = null,
                    tint = Gold,
                    modifier = Modifier.size(80.dp)
                )
            }
        }
        Spacer(Modifier.height(42.dp))
        Column(
            modifier = Modifier.graphicsLayer {
                translationX = drift * 60f * density
            },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                slide.headline,
                style = if (slide.isBrand) {
                    MaterialTheme.typography.displayMedium
                } else {
                    MaterialTheme.typography.displaySmall
                },
                fontWeight = FontWeight.Bold,
                color = if (slide.isBrand) Gold else Ivory,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Text(
                slide.line,
                style = MaterialTheme.typography.titleMedium,
                color = IvoryMuted,
                textAlign = TextAlign.Center
            )
        }
        // Reserve the space the bottom stage occupies so the composition
        // stays optically centered above it.
        Spacer(Modifier.height(120.dp))
    }
}

/** The onboarding's own call to action: solid gold gradient, ink text, pill. */
@Composable
private fun GoldCtaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Gold, GoldBright)))
            .animatedPress(interaction, pressedScale = 0.96f)
            .clickable(interactionSource = interaction, indication = null) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Ink
        )
    }
}
