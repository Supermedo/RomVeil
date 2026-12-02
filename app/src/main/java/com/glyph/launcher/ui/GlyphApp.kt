package com.glyph.launcher.ui

import android.app.Activity
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.glyph.launcher.ui.main.MainScreen
import com.glyph.launcher.ui.permission.StoragePermissionScreen
import com.glyph.launcher.ui.settings.SettingsScreen
import com.glyph.launcher.ui.setup.SetupScreen
import com.glyph.launcher.util.PreferencesManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@Composable
fun GlyphApp(appViewModel: GlyphAppViewModel = hiltViewModel()) {
    val navController = rememberNavController()
    val activity = LocalContext.current as? Activity

    NavHost(
        navController = navController,
        startDestination = Route.PERMISSION,
        enterTransition = { fadeIn(tween(220)) },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = { fadeOut(tween(180)) }
    ) {
        composable(Route.PERMISSION) {
            val scope = rememberCoroutineScope()
            // The permission callback can fire more than once (resume + recomposition);
            // navigate only the first time.
            var navigated by rememberSaveable { mutableStateOf(false) }
            StoragePermissionScreen(
                onPermissionGranted = {
                    if (!navigated) {
                        navigated = true
                        scope.launch {
                            val target = if (appViewModel.isSetupComplete()) Route.MAIN else Route.SETUP
                            navController.navigate(target) {
                                popUpTo(Route.PERMISSION) { inclusive = true }
                            }
                        }
                    }
                },
                onBack = { activity?.finish() }
            )
        }

        composable(Route.SETUP) {
            SetupScreen(
                onSetupComplete = {
                    navController.navigate(Route.MAIN) {
                        popUpTo(Route.SETUP) { inclusive = true }
                    }
                },
                onBack = { if (!navController.popBackStack()) activity?.finish() }
            )
        }

        composable(Route.MAIN) {
            MainScreen(
                onNavigateToSettings = { navController.navigate(Route.SETTINGS) { launchSingleTop = true } },
                // Leave the app but keep it alive, like a launcher. (Calling onBackPressed here
                // used to re-enter this same handler and recurse.)
                onBack = { activity?.moveTaskToBack(true) }
            )
        }

        composable(Route.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}

object Route {
    const val PERMISSION = "permission"
    const val SETUP = "setup"
    const val MAIN = "main"
    const val SETTINGS = "settings"
}

@HiltViewModel
class GlyphAppViewModel @Inject constructor(
    private val preferencesManager: PreferencesManager
) : ViewModel() {
    suspend fun isSetupComplete(): Boolean = preferencesManager.isSetupComplete.first()
}
