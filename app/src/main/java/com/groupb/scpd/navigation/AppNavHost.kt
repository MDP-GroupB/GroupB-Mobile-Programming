package com.groupb.scpd.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.ui.booking.DiscoverScreen
import com.groupb.scpd.ui.home.HomeScreen
import com.groupb.scpd.ui.home.HomeViewModel
import com.groupb.scpd.ui.pass.PassScreen
import com.groupb.scpd.ui.pass.PointsAndStatusScreen
import com.groupb.scpd.ui.pass.ReviewerScreen
import com.groupb.scpd.ui.proposal.ManageEventsRoute
import com.groupb.scpd.ui.proposal.ProposalFormRoute
import com.groupb.scpd.ui.scanner.PrepareScannerScreen
import com.groupb.scpd.ui.scanner.ScanScreen
import com.groupb.scpd.ui.signin.SignInScreen
import com.groupb.scpd.ui.signin.SignInViewModel
import com.groupb.scpd.ui.team.EventTeamRoute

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
                // Which committee tools this user may open (Area A, R6): checked once per sign-in.
                val homeViewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory)
                val homeState by homeViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(profile) { homeViewModel.start(profile) }

                HomeScreen(
                    profile = profile,
                    canScan = homeState.canScan,
                    canReview = homeState.canReview,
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

        // Area A: Manage events (C2). Lists the club's proposals; opens the form for new or editable ones.
        composable(Routes.CLUB_HOME) {
            val clubId = profile?.managedClubId
            if (clubId == null) {
                LaunchedEffect(Unit) { goToSignIn() }   // only event managers can manage events
            } else {
                ManageEventsRoute(
                    clubId = clubId,
                    onNewProposal = { navController.navigate(Routes.PROPOSAL_FORM) },
                    onOpenProposal = { id -> navController.navigate("${Routes.PROPOSAL_FORM}?proposalId=$id") },
                    onOpenTeam = { id -> navController.navigate(Routes.eventTeamRoute(id)) },
                )
            }
        }

        // Area A: the proposal form. proposalId is empty for a new proposal.
        composable(
            route = "${Routes.PROPOSAL_FORM}?proposalId={proposalId}",
            arguments = listOf(navArgument("proposalId") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }),
        ) { entry ->
            val clubId = profile?.managedClubId
            if (clubId == null) {
                LaunchedEffect(Unit) { goToSignIn() }   // only event managers can write proposals
            } else {
                ProposalFormRoute(
                    clubId = clubId,
                    proposalId = entry.arguments?.getString("proposalId"),
                    onDone = { navController.popBackStack() },
                )
            }
        }

        // Area A: Event team (C3). Only event managers; the rules also check it is their club's event.
        composable(Routes.EVENT_TEAM) { entry ->
            if (profile?.managedClubId == null) {
                LaunchedEffect(Unit) { goToSignIn() }
            } else {
                EventTeamRoute(
                    eventId = entry.arguments?.getString("eventId").orEmpty(),
                    onBack = { navController.popBackStack() },
                )
            }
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