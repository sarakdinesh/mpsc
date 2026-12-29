package com.universalremote.app

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.universalremote.features.devices.EditDeviceRoute
import com.universalremote.features.devices.SetupRoute
import com.universalremote.features.devices.SetupViewModel
import com.universalremote.features.discovery.ConnectionsRoute
import com.universalremote.features.home.HomeRoute
import com.universalremote.features.remote.RemoteRoute
import com.universalremote.features.remote.RemoteViewModel
import com.universalremote.features.settings.SettingsRoute

private const val HOME = "home"
private const val CONNECTIONS = "connections"
private const val SETTINGS = "settings"
private const val REMOTE = "remote/{${RemoteViewModel.DEVICE_ID}}"
private const val EDIT = "edit/{${SetupViewModel.DEVICE_ID}}"
private const val SETUP = "setup?${SetupViewModel.CATEGORY}={${SetupViewModel.CATEGORY}}" +
    "&${SetupViewModel.BRAND_ID}={${SetupViewModel.BRAND_ID}}&${SetupViewModel.DEVICE_ID}={${SetupViewModel.DEVICE_ID}}"

@Composable
fun AppNavigation(navController: NavHostController = rememberNavController()) {
    fun back() {
        // Ignores a second tap while the closing animation runs, which would otherwise leave an empty screen.
        if (navController.previousBackStackEntry != null) navController.popBackStack()
    }

    fun openRemote(id: Long) = navController.navigate("remote/$id") {
        popUpTo(HOME)
        launchSingleTop = true
    }

    NavHost(navController, startDestination = HOME) {
        composable(HOME) {
            HomeRoute(
                onOpenRemote = ::openRemote,
                onAdd = { category, brandId ->
                    val arguments = listOfNotNull(
                        category?.let { "${SetupViewModel.CATEGORY}=${it.name}" },
                        brandId?.let { "${SetupViewModel.BRAND_ID}=$it" },
                    )
                    navController.navigate("setup?" + arguments.joinToString("&"))
                },
                onConnections = { navController.navigate(CONNECTIONS) },
                onSettings = { navController.navigate(SETTINGS) },
            )
        }
        composable(
            SETUP,
            arguments = listOf(
                navArgument(SetupViewModel.CATEGORY) { type = NavType.StringType; nullable = true },
                navArgument(SetupViewModel.BRAND_ID) { type = NavType.IntType; defaultValue = 0 },
                navArgument(SetupViewModel.DEVICE_ID) { type = NavType.LongType; defaultValue = 0L },
            ),
        ) {
            SetupRoute(
                onClose = ::back,
                onDone = ::openRemote,
                onOpenConnections = { navController.navigate(CONNECTIONS) },
            )
        }
        composable(REMOTE, listOf(navArgument(RemoteViewModel.DEVICE_ID) { type = NavType.LongType })) {
            RemoteRoute(
                onBack = ::back,
                onEdit = { navController.navigate("edit/$it") },
                onFindOtherCodes = { navController.navigate("setup?${SetupViewModel.DEVICE_ID}=$it") },
                onOpenConnections = { navController.navigate(CONNECTIONS) },
            )
        }
        composable(EDIT, listOf(navArgument(SetupViewModel.DEVICE_ID) { type = NavType.LongType })) { entry ->
            val id = entry.arguments!!.getLong(SetupViewModel.DEVICE_ID)
            EditDeviceRoute(
                onBack = ::back,
                onFindCodes = { navController.navigate("setup?${SetupViewModel.DEVICE_ID}=$id") },
                onLeftDevice = { navController.popBackStack(HOME, inclusive = false) },
            )
        }
        composable(CONNECTIONS) { ConnectionsRoute(onBack = ::back) }
        composable(SETTINGS) {
            SettingsRoute(onBack = ::back, onConnections = { navController.navigate(CONNECTIONS) })
        }
    }
}
