package com.louay.storepos.ui.navigation

import android.content.Intent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.louay.storepos.AppContainer
import com.louay.storepos.data.session.AppTheme
import com.louay.storepos.ui.auth.AuthScreen
import com.louay.storepos.ui.calculator.CalculatorScreen
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import com.louay.storepos.ui.components.AnimatedIconButton
import com.louay.storepos.ui.components.BrandMark
import com.louay.storepos.ui.components.LocalAnimationsEnabled
import com.louay.storepos.ui.components.LocalSoundEffects
import com.louay.storepos.ui.components.LogoImage
import com.louay.storepos.ui.components.primaryGradient
import com.louay.storepos.ui.components.rememberAppVersionName
import com.louay.storepos.ui.customers.CustomerDetailScreen
import com.louay.storepos.ui.customers.CustomersScreen
import com.louay.storepos.ui.dashboard.DashboardScreen
import com.louay.storepos.ui.inventory.CategoriesScreen
import com.louay.storepos.ui.inventory.InventoryScreen
import com.louay.storepos.ui.invoice.InvoiceScreen
import com.louay.storepos.ui.invoice.ReturnScreen
import com.louay.storepos.ui.pos.PosScreen
import com.louay.storepos.ui.product.ProductEditScreen
import com.louay.storepos.ui.invoices.InvoicesScreen
import com.louay.storepos.ui.purchases.PurchaseCreateScreen
import com.louay.storepos.ui.purchases.PurchaseDetailScreen
import com.louay.storepos.ui.settings.SettingsScreen
import com.louay.storepos.ui.theme.GlassBackdrop
import com.louay.storepos.ui.theme.LocalHazeState
import com.louay.storepos.ui.theme.ThemePickerScreen
import com.louay.storepos.ui.theme.glassSurface
import com.louay.storepos.util.CrashTrap
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

object Routes {
    const val POS = "pos"
    const val DASHBOARD = "dashboard"
    const val INVENTORY = "inventory"
    const val CATEGORIES = "categories"
    const val CUSTOMERS = "customers"
    const val INVOICES = "invoices"
    const val PURCHASE_CREATE = "purchase_create"
    const val PURCHASE = "purchase/{purchaseId}"
    const val CALCULATOR = "calculator"
    const val SETTINGS = "settings"
    const val PRODUCT_EDIT = "product_edit/{productId}"
    const val PRODUCT_IMPORT = "product_import"
    const val CUSTOMER_DETAIL = "customer/{customerId}"
    const val INVOICE = "invoice/{invoiceId}"
    const val REFUND = "return/{invoiceId}"

    fun productEdit(productId: Long = -1L) = "product_edit/$productId"
    fun customerDetail(customerId: Long) = "customer/$customerId"
    fun invoice(invoiceId: Long) = "invoice/$invoiceId"
    fun purchase(purchaseId: Long) = "purchase/$purchaseId"
    fun refund(invoiceId: Long) = "return/$invoiceId"
}

/** The main sections living behind the drawer (POS is home; المشتريات joined in v1.2-dev.4). */
private data class Section(val route: String, val label: String, val icon: ImageVector)

private val SECTIONS = listOf(
    Section(Routes.POS, "نقطة البيع", Icons.Filled.PointOfSale),
    Section(Routes.DASHBOARD, "لوحة المتابعة", Icons.Filled.Dashboard),
    Section(Routes.INVENTORY, "المخزون", Icons.Filled.Inventory),
    Section(Routes.CUSTOMERS, "الزبائن والموردون", Icons.Filled.People),
    Section(Routes.INVOICES, "الفواتير", Icons.Filled.ReceiptLong),
    Section(Routes.CALCULATOR, "الآلة الحاسبة", Icons.Filled.Calculate),
    Section(Routes.SETTINGS, "الإعدادات", Icons.Filled.Settings)
)

private val SECTION_ROUTES = SECTIONS.map { it.route }.toSet()

/**
 * Session gate: loading → fake auth → one-time identity picker (v1.7) → main app.
 * Session and identity choice both live in DataStore, so the picker survives
 * process death and shows exactly once per install.
 *
 * Security gate (v1.9; semantics v1.9.2): with the Settings master switch
 * ON (and a PIN set), entry demands authentication whenever this process
 * has not been unlocked. The session lock()s only when the app is CLOSED —
 * cold start (the in-memory flag starts false), Recents task swipe
 * (LockOnTaskRemovedService), a real MainActivity finish, or an explicit
 * logout — never on mere backgrounding (the v1.9 lock-on-every-exit rule
 * was reversed by the owner as too annoying). With the switch OFF the gate
 * behaves exactly as it always did (the persisted loggedIn flag decides).
 *
 * This root also renders the active identity's backdrop and publishes its
 * [HazeState] so bars/drawer/sheets can frost themselves against it.
 */
@Composable
fun AppRoot(container: AppContainer) {
    val session by container.sessionRepository.session
        .collectAsStateWithLifecycle(initialValue = null)
    val appTheme by container.settingsRepository.appTheme
        .collectAsStateWithLifecycle(initialValue = AppTheme.APPLE)
    val themeChosen by container.settingsRepository.themeChosen
        .collectAsStateWithLifecycle(initialValue = false)
    val onboardingSeen by container.settingsRepository.onboardingSeen
        .collectAsStateWithLifecycle(initialValue = false)
    val securityEnabled by container.settingsRepository.securityEnabled
        .collectAsStateWithLifecycle(initialValue = false)
    val animationsEnabled by container.settingsRepository.animationsEnabled
        .collectAsStateWithLifecycle(initialValue = true)
    val unlockedInProcess by container.sessionRepository.unlockedInProcess
        .collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val hazeState = remember { HazeState() }

    val current = session
    val needsSetup = current != null && !current.hasProfile
    val lockedByFlag = current != null && current.hasProfile && !current.loggedIn
    val lockedBySecurity = current != null && current.hasProfile &&
        securityEnabled && current.pin.isNotEmpty() && !unlockedInProcess

    Box(Modifier.fillMaxSize()) {
        GlassBackdrop(state = hazeState, modifier = Modifier.fillMaxSize())
        CompositionLocalProvider(
            LocalHazeState provides hazeState,
            // v1.10: the shared motion/sound system roots here — wrappers
            // app-wide read the owner's masters + the sound sink from these.
            LocalAnimationsEnabled provides animationsEnabled,
            LocalSoundEffects provides { event -> container.soundManager.play(event) }
        ) {
            when {
                current == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                // Cinematic onboarding (commercial v1.1.1): a genuine fresh
                // install — no profile yet and the intro never seen — meets
                // the presentation FIRST; finishing or skipping it lands on
                // the profile setup below, then the theme picker, then POS.
                // The gate needs «no profile», so returning/upgrading users
                // (who always have one) can never reach it, and the lock
                // branches are untouched (onboarding precedes any PIN by
                // construction).
                current != null && !current.hasProfile && !onboardingSeen ->
                    com.louay.storepos.ui.onboarding.OnboardingScreen(
                        onFinished = {
                            scope.launch { container.settingsRepository.markOnboardingSeen() }
                        }
                    )
                needsSetup || lockedByFlag || lockedBySecurity -> AuthScreen(container)
                // One-time picker: AFTER login (no store data is shown in it —
                // only identity previews), exactly once; «لاحقًا» keeps the
                // default (آبل) and never nags again.
                !themeChosen -> ThemePickerScreen(
                    currentTheme = appTheme,
                    onPick = { picked ->
                        scope.launch { container.settingsRepository.setAppTheme(picked) }
                    },
                    onSkip = {
                        scope.launch { container.settingsRepository.markThemeChosen() }
                    }
                )
                else -> MainShell(container)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainShell(container: AppContainer) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val onSection = currentRoute in SECTION_ROUTES
    val section = SECTIONS.firstOrNull { it.route == currentRoute }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val session by container.sessionRepository.session
        .collectAsStateWithLifecycle(initialValue = null)
    val context = LocalContext.current
    val appVersion = rememberAppVersionName()

    // Glass chrome (universal since v1.9): the scaffold lets the AppRoot
    // identity backdrop show through and the top bar / drawer frost
    // themselves against it, in every identity.
    val glass = true

    // Feed the crash trap: the current route pattern is the single most useful
    // clue in a report (e.g. it names the screen that was open when things died).
    LaunchedEffect(currentRoute) {
        CrashTrap.lastRoute = currentRoute
    }

    // If the previous session left crash evidence, offer to share it — once.
    var crashReport by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        crashReport = CrashTrap.pendingReport(context)
    }
    crashReport?.let { report ->
        AlertDialog(
            onDismissRequest = {
                CrashTrap.clearPending(context)
                crashReport = null
            },
            title = { Text("حدث عطل في آخر جلسة") },
            text = { Text(report.lines().take(6).joinToString("\n")) },
            confirmButton = {
                TextButton(onClick = {
                    val intent = CrashTrap.shareIntent(context, report)
                    context.startActivity(Intent.createChooser(intent, "إرسال التقرير للمطوّر"))
                    CrashTrap.clearPending(context)
                    crashReport = null
                }) { Text("إرسال التقرير للمطوّر") }
            },
            dismissButton = {
                TextButton(onClick = {
                    CrashTrap.clearPending(context)
                    crashReport = null
                }) { Text("تجاهل") }
            }
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = onSection,
        drawerContent = {
            ModalDrawerSheet(
                // Material3 names this `drawerContainerColor` (NOT `containerColor`
                // like Scaffold/TopAppBar) — the wrong name failed overload
                // resolution for the whole call in v1.7's first CI runs.
                drawerContainerColor = if (glass) Color.Transparent else MaterialTheme.colorScheme.surface,
                modifier = if (glass) {
                    Modifier.glassSurface(RoundedCornerShape(16.dp))
                } else {
                    Modifier
                }
            ) {
                // Identity header: gradient band, the OWNER'S LOGO when one
                // is set (v1.9 — his brand leads his drawer; the app brand
                // mark is only the no-logo fallback) + store name + phone.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(primaryGradient())
                ) {
                    Row(
                        Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val logoPath = session?.logoPath.orEmpty()
                        if (logoPath.isNotBlank()) {
                            LogoImage(
                                path = logoPath,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        } else {
                            BrandMark(Modifier.size(34.dp), tint = Color.White)
                        }
                        Spacer(Modifier.size(12.dp))
                        Column {
                            Text(
                                session?.storeName?.ifBlank { "متجري" } ?: "متجري",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            if (!session?.ownerPhone.isNullOrBlank()) {
                                Text(
                                    session?.ownerPhone ?: "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                val sounds = LocalSoundEffects.current
                SECTIONS.forEach { item ->
                    val selected = currentRoute == item.route
                    // v1.10: the selected chip springs to full size (state
                    // transition), and navigation taps play the CLICK sound.
                    val chipScale by animateFloatAsState(
                        targetValue = if (selected) 1f else 0.9f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "drawerChip"
                    )
                    NavigationDrawerItem(
                        icon = {
                            // Icon chip: filled primary when selected, soft container otherwise.
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.primaryContainer
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    item.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(19.dp)
                                        .graphicsLayer { scaleX = chipScale; scaleY = chipScale },
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        },
                        label = { Text(item.label) },
                        selected = selected,
                        onClick = {
                            sounds(com.louay.storepos.util.SoundEvent.CLICK)
                            scope.launch { drawerState.close() }
                            navController.navigateToSection(item.route)
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                    )
                }
                Spacer(Modifier.weight(1f))
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Text(
                        "متجري POS — الإصدار $appVersion",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "طُوِّر بواسطة لؤي خالد",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    ) {
        Scaffold(
            containerColor = if (glass) Color.Transparent else MaterialTheme.colorScheme.background,
            topBar = {
                if (onSection && section != null) {
                    TopAppBar(
                        title = { Text(section.label) },
                        modifier = if (glass) {
                            Modifier.glassSurface(RoundedCornerShape(0.dp))
                        } else {
                            Modifier
                        },
                        navigationIcon = {
                            AnimatedIconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Filled.Menu, contentDescription = "القائمة")
                            }
                        },
                        actions = {
                            if (section.route != Routes.CALCULATOR) {
                                AnimatedIconButton(
                                    onClick = { navController.navigateToSection(Routes.CALCULATOR) }
                                ) {
                                    Icon(Icons.Filled.Calculate, contentDescription = "الآلة الحاسبة")
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = if (glass) Color.Transparent
                            else MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                            actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        ) { padding ->
            AppNavHost(container, navController, Modifier.padding(padding))
        }
    }
}

/** Tab-style section switching: POS stays the start destination, state is saved/restored. */
private fun NavHostController.navigateToSection(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun AppNavHost(
    container: AppContainer,
    navController: NavHostController,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = Routes.POS,
        modifier = modifier,
        // Apple-grade motion (v1.7): fade + a slight rise, 280ms ease-out,
        // replacing the v1.6 plain 90ms fades. Exit stays a calm short fade.
        enterTransition = {
            fadeIn(tween(280, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 14 }
        },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(280, easing = FastOutSlowInEasing)) },
        popExitTransition = {
            fadeOut(tween(220)) +
                slideOutVertically(tween(280, easing = FastOutSlowInEasing)) { it / 14 }
        }
    ) {
        composable(Routes.POS) {
            PosScreen(
                container = container,
                onCheckoutDone = { invoiceId -> navController.navigate(Routes.invoice(invoiceId)) }
            )
        }
        composable(Routes.DASHBOARD) {
            DashboardScreen(
                container = container,
                onEditProduct = { id -> navController.navigate(Routes.productEdit(id)) },
                onOpenCustomer = { id -> navController.navigate(Routes.customerDetail(id)) },
                // dev.5 quick actions: sections ride the SAME state-saving
                // section switch as the drawer (passed down from AppShell).
                onOpenPos = { navController.navigateToSection(Routes.POS) },
                onCreatePurchase = { navController.navigate(Routes.PURCHASE_CREATE) },
                onAddProduct = { navController.navigate(Routes.productEdit()) },
                onOpenInvoices = { navController.navigateToSection(Routes.INVOICES) },
                onOpenCustomers = { navController.navigateToSection(Routes.CUSTOMERS) }
            )
        }
        composable(Routes.INVENTORY) {
            InventoryScreen(
                container = container,
                onEditProduct = { id -> navController.navigate(Routes.productEdit(id)) },
                onAddProduct = { navController.navigate(Routes.productEdit()) },
                onManageCategories = { navController.navigate(Routes.CATEGORIES) },
                onImportProducts = { navController.navigate(Routes.PRODUCT_IMPORT) },
                onCreatePurchase = { navController.navigate(Routes.PURCHASE_CREATE) }
            )
        }
        composable(Routes.PRODUCT_IMPORT) {
            com.louay.storepos.ui.inventory.ProductImportScreen(
                container = container,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.CATEGORIES) {
            CategoriesScreen(
                container = container,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.CUSTOMERS) {
            CustomersScreen(
                container = container,
                onOpenCustomer = { id -> navController.navigate(Routes.customerDetail(id)) }
            )
        }
        composable(Routes.INVOICES) {
            InvoicesScreen(
                container = container,
                onOpenInvoice = { invoiceId -> navController.navigate(Routes.invoice(invoiceId)) },
                onOpenPurchase = { purchaseId -> navController.navigate(Routes.purchase(purchaseId)) }
            )
        }
        composable(Routes.PURCHASE_CREATE) {
            PurchaseCreateScreen(
                container = container,
                onBack = { navController.popBackStack() },
                onCreated = { purchaseId ->
                    navController.popBackStack()
                    navController.navigate(Routes.purchase(purchaseId))
                }
            )
        }
        composable(
            Routes.PURCHASE,
            arguments = listOf(navArgument("purchaseId") { type = NavType.LongType })
        ) { entry ->
            val purchaseId = entry.arguments?.getLong("purchaseId") ?: 0L
            PurchaseDetailScreen(
                container = container,
                purchaseId = purchaseId,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.CALCULATOR) {
            CalculatorScreen()
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(container = container)
        }
        composable(
            Routes.PRODUCT_EDIT,
            arguments = listOf(navArgument("productId") {
                type = NavType.LongType
                defaultValue = -1L
            })
        ) { entry ->
            val productId = entry.arguments?.getLong("productId") ?: -1L
            ProductEditScreen(
                container = container,
                productId = if (productId < 0) null else productId,
                onDone = { navController.popBackStack() }
            )
        }
        composable(
            Routes.CUSTOMER_DETAIL,
            arguments = listOf(navArgument("customerId") { type = NavType.LongType })
        ) { entry ->
            val customerId = entry.arguments?.getLong("customerId") ?: 0L
            CustomerDetailScreen(
                container = container,
                customerId = customerId,
                onBack = { navController.popBackStack() },
                onOpenInvoice = { invoiceId -> navController.navigate(Routes.invoice(invoiceId)) }
            )
        }
        composable(
            Routes.INVOICE,
            arguments = listOf(navArgument("invoiceId") { type = NavType.LongType })
        ) { entry ->
            val invoiceId = entry.arguments?.getLong("invoiceId") ?: 0L
            InvoiceScreen(
                container = container,
                invoiceId = invoiceId,
                onBack = { navController.popBackStack() },
                onRefund = { id -> navController.navigate(Routes.refund(id)) }
            )
        }
        composable(
            Routes.REFUND,
            arguments = listOf(navArgument("invoiceId") { type = NavType.LongType })
        ) { entry ->
            val invoiceId = entry.arguments?.getLong("invoiceId") ?: 0L
            ReturnScreen(
                container = container,
                invoiceId = invoiceId,
                onBack = { navController.popBackStack() },
                onDone = { navController.popBackStack() }
            )
        }
    }
}
