package com.louay.storepos.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.louay.storepos.AppContainer
import com.louay.storepos.ui.auth.AuthScreen
import com.louay.storepos.ui.calculator.CalculatorScreen
import com.louay.storepos.ui.customers.CustomerDetailScreen
import com.louay.storepos.ui.customers.CustomersScreen
import com.louay.storepos.ui.dashboard.DashboardScreen
import com.louay.storepos.ui.inventory.InventoryScreen
import com.louay.storepos.ui.invoice.InvoiceScreen
import com.louay.storepos.ui.pos.PosScreen
import com.louay.storepos.ui.product.ProductEditScreen
import com.louay.storepos.ui.components.GradientFab

object Routes {
    const val DASHBOARD = "dashboard"
    const val PRODUCT_EDIT = "product_edit/{productId}"
    const val INVENTORY = "inventory"
    const val CUSTOMERS = "customers"
    const val POS = "pos"
    const val CUSTOMER_DETAIL = "customer/{customerId}"
    const val CALCULATOR = "calculator"
    const val INVOICE = "invoice/{invoiceId}"

    fun productEdit(productId: Long = -1L) = "product_edit/$productId"
    fun customerDetail(customerId: Long) = "customer/$customerId"
    fun invoice(invoiceId: Long) = "invoice/$invoiceId"
}

private data class Tab(val route: String, val pattern: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab(Routes.DASHBOARD, Routes.DASHBOARD, "الرئيسية", Icons.Filled.Home),
    Tab(Routes.productEdit(), Routes.PRODUCT_EDIT, "إضافة منتج", Icons.Filled.AddCircle),
    Tab(Routes.INVENTORY, Routes.INVENTORY, "المخزون", Icons.Filled.Inventory),
    Tab(Routes.CUSTOMERS, Routes.CUSTOMERS, "الزبائن", Icons.Filled.People),
    Tab(Routes.POS, Routes.POS, "عملية بيع", Icons.Filled.PointOfSale)
)

private val TAB_ROUTES = setOf(
    Routes.DASHBOARD, Routes.PRODUCT_EDIT, Routes.INVENTORY, Routes.CUSTOMERS, Routes.POS
)

/** Session gate: loading → fake auth → main app. Session lives in DataStore. */
@Composable
fun AppRoot(container: AppContainer) {
    val session by container.sessionRepository.session
        .collectAsStateWithLifecycle(initialValue = null)

    when {
        session == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        session?.loggedIn != true -> AuthScreen(container.sessionRepository)
        else -> MainScaffold(container)
    }
}

@Composable
private fun MainScaffold(container: AppContainer) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val onTabRoute = currentRoute in TAB_ROUTES

    Scaffold(
        bottomBar = {
            if (onTabRoute) {
                NavigationBar {
                    TABS.forEach { tab ->
                        val selected = backStack?.destination?.hierarchy
                            ?.any { it.route == tab.pattern } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors()
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (onTabRoute) {
                GradientFab(Icons.Filled.Calculate, "الآلة الحاسبة") {
                    navController.navigate(Routes.CALCULATOR)
                }
            }
        }
    ) { padding ->
        AppNavHost(container, navController, Modifier.padding(padding))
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
        startDestination = Routes.DASHBOARD,
        modifier = modifier,
        enterTransition = {
            fadeIn(tween(220)) + slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Start, tween(220)
            )
        },
        exitTransition = { fadeOut(tween(160)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = {
            fadeOut(tween(160)) + slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.End, tween(200)
            )
        }
    ) {
        composable(Routes.DASHBOARD) {
            DashboardScreen(
                container = container,
                onOpenCalculator = { navController.navigate(Routes.CALCULATOR) },
                onOpenInventory = {
                    navController.navigate(Routes.INVENTORY) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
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
        composable(Routes.INVENTORY) {
            InventoryScreen(
                container = container,
                onEditProduct = { id -> navController.navigate(Routes.productEdit(id)) },
                onAddProduct = { navController.navigate(Routes.productEdit()) }
            )
        }
        composable(Routes.CUSTOMERS) {
            CustomersScreen(
                container = container,
                onOpenCustomer = { id -> navController.navigate(Routes.customerDetail(id)) }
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
        composable(Routes.POS) {
            PosScreen(
                container = container,
                onCheckoutDone = { invoiceId -> navController.navigate(Routes.invoice(invoiceId)) }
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
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.CALCULATOR) {
            CalculatorScreen(onBack = { navController.popBackStack() })
        }
    }
}
