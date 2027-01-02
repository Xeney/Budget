package com.damir.budget

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import com.damir.budget.data.ThemeMode
import com.damir.budget.ui.BudgetViewModel
import com.damir.budget.ui.screens.CreditDetailScreen
import com.damir.budget.ui.screens.FundDetailScreen
import com.damir.budget.ui.screens.JarDetailScreen
import com.damir.budget.ui.screens.OperationsScreen
import com.damir.budget.ui.screens.OverviewScreen
import com.damir.budget.ui.screens.PersonDebtDetailScreen
import com.damir.budget.ui.screens.PlansScreen
import com.damir.budget.ui.screens.ReportsScreen
import com.damir.budget.ui.screens.SettingsScreen
import com.damir.budget.ui.theme.BudgetTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: BudgetViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val dark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val view = LocalView.current
            val context = LocalContext.current
            SideEffect {
                val window = (context as? Activity)?.window ?: return@SideEffect
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
            BudgetTheme(settings.themeMode, settings.accentColor) {
                BudgetRoot(vm)
            }
        }
    }
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val topDestinations = listOf(
    TopLevelDestination("overview", "Обзор", Icons.Rounded.Home),
    TopLevelDestination("operations", "Операции", Icons.Rounded.ReceiptLong),
    TopLevelDestination("plans", "Планы", Icons.Rounded.Savings),
    TopLevelDestination("reports", "Итоги", Icons.Rounded.BarChart)
)

@Composable
private fun BudgetRoot(vm: BudgetViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = topDestinations.any { it.route == currentRoute }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openPlans(tab: Int) {
        vm.setPlansTab(tab)
        navigateTopLevel("plans")
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                BudgetBottomBar(
                    currentRoute = currentRoute,
                    onSelect = { route ->
                        if (route == "plans") {
                            // Keep the last selected tab inside Plans.
                            navigateTopLevel("plans")
                        } else {
                            navigateTopLevel(route)
                        }
                    }
                )
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "overview",
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable("overview") {
                OverviewScreen(
                    vm = vm,
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenFund = { id -> navController.navigate("fund/$id") },
                    onOpenJar = { id -> navController.navigate("jar/$id") },
                    onOpenCredit = { id -> navController.navigate("credit/$id") },
                    onOpenPersonDebt = { id -> navController.navigate("person/$id") },
                    onOpenPlans = { tab -> openPlans(tab) }
                )
            }
            composable("operations") {
                OperationsScreen(
                    vm = vm,
                    onOpenFund = { id -> navController.navigate("fund/$id") },
                    onOpenCredit = { id -> navController.navigate("credit/$id") },
                    onOpenPersonDebt = { id -> navController.navigate("person/$id") },
                    onOpenJar = { id -> navController.navigate("jar/$id") }
                )
            }
            composable("plans") {
                PlansScreen(
                    vm = vm,
                    onOpenFund = { id -> navController.navigate("fund/$id") },
                    onOpenJar = { id -> navController.navigate("jar/$id") },
                    onOpenCredit = { id -> navController.navigate("credit/$id") },
                    onOpenPersonDebt = { id -> navController.navigate("person/$id") }
                )
            }
            composable("reports") { ReportsScreen(vm = vm) }
            composable("settings") {
                SettingsScreen(vm = vm, onBack = { navController.popBackStack() })
            }
            composable(
                route = "fund/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                FundDetailScreen(vm = vm, fundId = id, onBack = { navController.popBackStack() })
            }
            composable(
                route = "credit/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                CreditDetailScreen(vm = vm, creditId = id, onBack = { navController.popBackStack() })
            }
            composable(
                route = "person/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                PersonDebtDetailScreen(vm = vm, debtId = id, onBack = { navController.popBackStack() })
            }
            composable(
                route = "jar/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                JarDetailScreen(vm = vm, jarId = id, onBack = { navController.popBackStack() })
            }
        }
    }
}

@Composable
private fun BudgetBottomBar(currentRoute: String?, onSelect: (String) -> Unit) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp
        ) {
            topDestinations.forEach { destination ->
                val selected = currentRoute == destination.route
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(destination.route) },
                    icon = { Icon(destination.icon, contentDescription = destination.label) },
                    label = { Text(destination.label) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}
