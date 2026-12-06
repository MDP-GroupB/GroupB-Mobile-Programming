package com.groupb.scpd.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.ui.booking.DiscoverScreen
import com.groupb.scpd.ui.common.PlaceholderScreen
import com.groupb.scpd.ui.home.HomeScreen
import com.groupb.scpd.ui.pass.PassScreen
import com.groupb.scpd.ui.pass.PointsAndStatusScreen
import com.groupb.scpd.ui.pass.ReviewerScreen
import com.groupb.scpd.ui.scanner.PrepareScannerScreen
import com.groupb.scpd.ui.scanner.ScanScreen
import com.groupb.scpd.ui.signin.SignInScreen
import com.groupb.scpd.ui.signin.SignInViewModel

@Composable
fun AppNavHost(
    navController: NavHostController = rememberNavController()
) {
    val context = LocalContext.current
    val appContainer = remember(context) {
        (context.applicationContext as ScpdApp).container
    }

    val signInViewModel: SignInViewModel =
        viewModel(factory = SignInViewModel.Factory)

    val signInState by signInViewModel.state.collectAsStateWithLifecycle()
    val profile = signInState.profile

    fun goToSignIn() {
        navController.navigate(Routes.SIGN_IN) {
            popUpTo(navController.graph.id) {
                inclusive = true
            }
            launchSingleTop = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.SIGN_IN
    ) {

        // Megan's Firebase sign-in screen
        composable(Routes.SIGN_IN) {
            LaunchedEffect(profile) {
                if (profile != null) {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.SIGN_IN) {
                            inclusive = true
                        }
                    }
                }
            }

            SignInScreen(
                state = signInState,
                onEmailChange = signInViewModel::onEmailChange,
                onPasswordChange = signInViewModel::onPasswordChange,
                onSignIn = signInViewModel::signIn
            )
        }

        // Megan's Home screen and role navigation
        composable(Routes.HOME) {
            if (profile == null) {
                LaunchedEffect(Unit) {
                    goToSignIn()
                }
            } else {
                HomeScreen(
                    profile = profile,
                    onDiscover = {
                        navController.navigate(Routes.STUDENT_HOME)
                    },
                    onPass = {
                        navController.navigate(Routes.PASS)
                    },
                    onManageEvents = {
                        navController.navigate(Routes.CLUB_HOME)
                    },
                    onScanner = {
                        navController.navigate(Routes.SCANNER_HOME)
                    },
                    onSignOut = {
                        signInViewModel.signOut()
                    },
                    onPoints = {
                        navController.navigate(Routes.POINTS)
                    },
                    onReviewer = {
                        navController.navigate(Routes.REVIEWER)
                    },
                )
            }
        }

        composable(Routes.STUDENT_HOME) {
            DiscoverScreen()
        }

        composable(Routes.CLUB_HOME) {
            PlaceholderScreen("Manage events: coming in the final release")
        }

        composable(Routes.SCANNER_HOME) {
            PrepareScannerScreen(
                onStartScanning = { eventId ->
                    navController.navigate(Routes.scanRoute(eventId))
                }
            )
        }

        composable(Routes.SCAN) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getString("eventId").orEmpty()
            ScanScreen(
                eventId = eventId,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.PASS) {
            PassScreen(appContainer = appContainer)
        }

        composable(Routes.POINTS) {
            PointsAndStatusScreen(appContainer = appContainer)
        }

        composable(Routes.REVIEWER) {
            ReviewerScreen(appContainer = appContainer)
        }
    }
}