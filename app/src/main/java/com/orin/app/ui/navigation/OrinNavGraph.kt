package com.orin.app.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import com.orin.app.ui.chat.ChatLaunchScreen
import com.orin.app.ui.chat.ChatScreen
import com.orin.app.ui.home.HomeScreen
import com.orin.app.ui.memory.MemoryScreen
import com.orin.app.ui.memory.PersonDetailScreen
import com.orin.app.ui.onboarding.OnboardingScreen
import com.orin.app.ui.settings.SettingsScreen
import com.orin.app.ui.splash.SplashScreen

object OrinRoutes {
    const val SPLASH        = "splash"
    const val ONBOARDING    = "onboarding"
    const val HOME          = "home"
    const val CHAT_LAUNCH   = "chat_launch"
    const val CHAT          = "chat"
    const val MEMORY        = "memory"
    const val SETTINGS      = "settings"
    const val PERSON_DETAIL = "person_detail"
}

@Composable
fun OrinNavGraph(
    navController: NavHostController,
    startDestination: String,
    nextDestination: String,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController    = navController,
        startDestination = startDestination,
        modifier         = modifier
    ) {
        composable(OrinRoutes.SPLASH) {
            SplashScreen(
                onSplashComplete = {
                    navController.navigate(nextDestination) {
                        popUpTo(OrinRoutes.SPLASH) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = OrinRoutes.ONBOARDING,
            enterTransition = {
                if (initialState.destination.route == OrinRoutes.SPLASH) {
                    fadeIn(animationSpec = tween(1200))
                } else null
            }
        ) {
            OnboardingScreen(
                onOnboardingComplete = {
                    navController.navigate(OrinRoutes.HOME) {
                        popUpTo(OrinRoutes.ONBOARDING) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = OrinRoutes.HOME,
            enterTransition = {
                if (initialState.destination.route == OrinRoutes.SPLASH) {
                    fadeIn(animationSpec = tween(1200))
                } else null
            }
        ) {
            HomeScreen(
                onNewChat = { sessionId ->
                    navController.navigate("${OrinRoutes.CHAT}/$sessionId")
                },
                onOpenSession = { sessionId ->
                    navController.navigate("${OrinRoutes.CHAT}/$sessionId")
                },
                onOpenSettings = {
                    navController.navigate(OrinRoutes.SETTINGS)
                }
            )
        }

        composable(OrinRoutes.CHAT_LAUNCH) {
            ChatLaunchScreen(
                onNewChat = { sessionId ->
                    navController.navigate("${OrinRoutes.CHAT}/$sessionId") {
                        // Pop chat launch so pressing back from an active chat goes back to Home/previous
                        popUpTo(OrinRoutes.CHAT_LAUNCH) { inclusive = true }
                    }
                },
                onNavigateToHome = {
                    navController.navigate(OrinRoutes.HOME) {
                        popUpTo(OrinRoutes.CHAT_LAUNCH) { inclusive = true }
                    }
                }
            )
        }

        // Chat screen — sessionId is always required; the ViewModel reads it from SavedStateHandle
        composable(
            route = "${OrinRoutes.CHAT}/{sessionId}",
            arguments = listOf(
                navArgument("sessionId") { type = NavType.StringType }
            )
        ) {
            ChatScreen()
        }

        composable(OrinRoutes.MEMORY) {
            MemoryScreen(
                onPersonClick = { personId ->
                    navController.navigate("${OrinRoutes.PERSON_DETAIL}/$personId")
                }
            )
        }

        composable(OrinRoutes.SETTINGS) {
            SettingsScreen(
                onNavigateBack   = { navController.popBackStack() }
            )
        }

        composable(
            route = "${OrinRoutes.PERSON_DETAIL}/{personId}",
            arguments = listOf(navArgument("personId") { type = NavType.LongType })
        ) {
            PersonDetailScreen(onBack = { navController.popBackStack() })
        }
    }
}

/** Extracts the current top-level route for highlighting the bottom nav tab. */
@Composable
fun NavHostController.currentRoute(): String? {
    val navBackStackEntry by currentBackStackEntryAsState()
    return navBackStackEntry?.destination?.route
}
