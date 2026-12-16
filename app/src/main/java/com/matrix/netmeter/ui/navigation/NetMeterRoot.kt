package com.matrix.netmeter.ui.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.matrix.netmeter.data.LoadState
import com.matrix.netmeter.ui.MainViewModel
import com.matrix.netmeter.ui.analytics.AnalyticsScreen
import com.matrix.netmeter.ui.dashboard.DashboardScreen
import com.matrix.netmeter.ui.details.AppDetailsScreen
import com.matrix.netmeter.ui.onboarding.PermissionScreen
import com.matrix.netmeter.ui.settings.SettingsScreen

private object Routes {
    const val HOME = "home"
    const val APP = "app/{key}"
    const val ANALYTICS = "analytics"
    const val SETTINGS = "settings"

    fun app(key: String) = "app/" + Uri.encode(key)
}

/** Shows onboarding while Usage Access is off, and the app's screens once it is on. */
@Composable
fun NetMeterRoot(viewModel: MainViewModel) {
    val granted by viewModel.accessGranted.collectAsStateWithLifecycle()
    val loadState by viewModel.loadState.collectAsStateWithLifecycle()
    val stillOff by viewModel.accessStillOff.collectAsStateWithLifecycle()
    val noAccess = loadState as? LoadState.NoAccess
    val showOnboarding = !granted || noAccess != null

    AnimatedContent(
        targetState = showOnboarding,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
        label = "root",
    ) { onboarding ->
        if (onboarding) {
            PermissionScreen(
                revoked = noAccess?.revoked == true,
                stillOff = stillOff,
                onCheckAgain = viewModel::recheckAccess,
            )
        } else {
            AppNavigation(viewModel)
        }
    }
}

@Composable
private fun AppNavigation(viewModel: MainViewModel) {
    val nav = rememberNavController()
    val openApp: (String) -> Unit = { key -> nav.navigate(Routes.app(key)) { launchSingleTop = true } }
    val back: () -> Unit = { nav.popBackStack() }
    Box(Modifier.fillMaxSize()) {
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            enterTransition = { slideInHorizontally(tween(260)) { it / 6 } + fadeIn(tween(220)) },
            exitTransition = { fadeOut(tween(160)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { slideOutHorizontally(tween(220)) { it / 6 } + fadeOut(tween(180)) },
        ) {
            composable(Routes.HOME) {
                DashboardScreen(
                    viewModel = viewModel,
                    onOpenApp = openApp,
                    onOpenAnalytics = { nav.navigate(Routes.ANALYTICS) { launchSingleTop = true } },
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                )
            }
            composable(Routes.APP, arguments = listOf(navArgument("key") { type = NavType.StringType })) { entry ->
                val key = entry.arguments?.getString("key").orEmpty()
                AppDetailsScreen(viewModel, key, onBack = back)
            }
            composable(Routes.ANALYTICS) { AnalyticsScreen(viewModel, onBack = back, onOpenApp = openApp) }
            composable(Routes.SETTINGS) { SettingsScreen(viewModel, onBack = back) }
        }
    }
}
