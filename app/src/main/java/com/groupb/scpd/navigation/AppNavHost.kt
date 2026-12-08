package com.groupb.scpd.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.domain.booking.Event
import com.groupb.scpd.navigation.Routes.eventTeamRoute
import com.groupb.scpd.ui.booking.DiscoverScreen
import com.groupb.scpd.ui.booking.DiscoverViewModel
import com.groupb.scpd.ui.booking.EventDetailsScreen
import com.groupb.scpd.ui.booking.MyBookingsScreen
import com.groupb.scpd.ui.booking.MyBookingsViewModel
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun AppNavHost(
    navController: NavHostController = rememberNavController()
) {
    val signInViewModel: SignInViewModel =
        viewModel(factory = SignInViewModel.Factory)

    val signInState by signInViewModel.state.collectAsStateWithLifecycle()
    val profile = signInState.profile

    val app = LocalContext.current.applicationContext as ScpdApp

    val bookingRepository = remember(app) {
        app.container.bookingRepository
    }

    val bookingScope = rememberCoroutineScope()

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
                val homeViewModel: HomeViewModel =
                    viewModel(factory = HomeViewModel.Factory)

                val homeState by homeViewModel.state.collectAsStateWithLifecycle()

                LaunchedEffect(profile) {
                    homeViewModel.start(profile)
                }

                HomeScreen(
                    profile = profile,
                    canScan = homeState.canScan,
                    canReview = homeState.canReview,

                    onDiscover = {
                        navController.navigate(Routes.STUDENT_HOME)
                    },

                    onMyBookings = {
                        navController.navigate(Routes.MY_BOOKINGS)
                    },

                    onPass = {
                        navController.navigate(Routes.PASS)
                    },
                    onPoints = {
                        navController.navigate(Routes.POINTS)
                    },
                    onReviewer = {
                        navController.navigate(Routes.REVIEWER)
                    },

                    onManageEvents = {
                        navController.navigate(Routes.CLUB_HOME)
                    },
                    onScanner = {
                        navController.navigate(Routes.SCANNER_HOME)
                    },
                    onSignOut = {
                        signInViewModel.signOut()
                    }
                )
            }
        }

        composable(Routes.MY_BOOKINGS) {
            val myBookingsViewModel: MyBookingsViewModel = viewModel(
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(
                        modelClass: Class<T>
                    ): T {
                        return MyBookingsViewModel(bookingRepository) as T
                    }
                }
            )

            MyBookingsScreen(
                viewModel = myBookingsViewModel,
                onBack = {
                    navController.popBackStack()
                }
            )
        }




        composable(Routes.STUDENT_HOME) {
            var selectedEvent by remember {
                mutableStateOf<Event?>(null)
            }

            var isBooking by remember {
                mutableStateOf(false)
            }

            var bookingMessage by remember {
                mutableStateOf<String?>(null)
            }

            // Enable booking only when running with local Firebase Emulators.
            val bookingReady = app.isLocalEmulatorMode



            BackHandler(enabled = selectedEvent != null) {
                if (!isBooking) {
                    selectedEvent = null
                    bookingMessage = null
                }
            }

            val event = selectedEvent

            if (event == null) {
                val discoverViewModel: DiscoverViewModel = viewModel(
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(
                            modelClass: Class<T>
                        ): T {
                            return DiscoverViewModel(bookingRepository) as T
                        }
                    }
                )

                DiscoverScreen(
                    viewModel = discoverViewModel,
                    onEventClick = {
                        selectedEvent = it
                        bookingMessage = null
                    }
                )
            }

           else {
                EventDetailsScreen(
                    event = event,

                    onBack = {
                        if (!isBooking) {
                            selectedEvent = null
                            bookingMessage = null
                        }
                    },

                    onBook = {
                        if (!bookingReady) {
                            bookingMessage = "Booking is not enabled yet."
                        } else if (!isBooking) {
                            val currentProfile = profile

                            if (currentProfile == null) {
                                bookingMessage = "Please sign in first."
                            } else {
                                isBooking = true
                                bookingMessage = null

                                bookingScope.launch {
                                    try {
                                        val result = bookingRepository.bookEvent(
                                            eventId = event.id,
                                            studentName = currentProfile.name,
                                            maskedId = currentProfile.maskedId
                                        )

                                        bookingMessage = result.fold(
                                            onSuccess = {
                                                "Booking confirmed."
                                            },
                                            onFailure = {
                                                "Booking failed: ${it.message ?: "Unknown error"}"
                                            }
                                        )
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        bookingMessage =
                                            when {
                                                e.message?.contains("closed", ignoreCase = true) == true ->
                                                    "Booking has closed."
                                                else ->
                                                    "Can't complete booking. Please try again."
                                            }

                                    } finally {
                                        isBooking = false
                                    }
                                }
                            }
                        }
                    },

                    bookingReady = bookingReady,
                    isBooking = isBooking,
                    bookingMessage = bookingMessage
                )
            }
        }


        // Area A: Manage events
        composable(Routes.CLUB_HOME) {
            val clubId = profile?.managedClubId
            if (clubId == null) {
                LaunchedEffect(Unit) {
                    goToSignIn()
                }
            } else {
                ManageEventsRoute(
                    clubId = clubId,
                    onNewProposal = {
                        navController.navigate(Routes.PROPOSAL_FORM)
                    },

                    onOpenProposal = { id ->
                        navController.navigate(
                            "${Routes.PROPOSAL_FORM}?proposalId=$id"
                        )
                    },
                    onOpenTeam = { id ->
                        navController.navigate(Routes.eventTeamRoute(id))
                    }
                )
            }
        }

        // Area A: Proposal form
        composable(
            route = "${Routes.PROPOSAL_FORM}?proposalId={proposalId}",
            arguments = listOf(navArgument("proposalId") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            })
        ) { entry ->
            val clubId = profile?.managedClubId
            if (clubId == null) {
                LaunchedEffect(Unit) {
                    goToSignIn()
                }
            } else {
                ProposalFormRoute(
                    clubId = clubId,
                    proposalId = entry.arguments?.getString("proposalId"),
                    onDone = {
                        navController.popBackStack()
                    }
                )
            }
        }

// Area A: Event team management
        composable(Routes.EVENT_TEAM) { entry ->
            if (profile?.managedClubId == null) {
                LaunchedEffect(Unit) {
                    goToSignIn()
                }
            } else {
                EventTeamRoute(
                    eventId = entry.arguments?.getString("eventId").orEmpty(),
                    onBack = { navController.popBackStack() }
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
            PassScreen(appContainer = app.container)
        }

        composable(Routes.POINTS) {
            PointsAndStatusScreen(appContainer = app.container)
        }

        composable(Routes.REVIEWER) {
            ReviewerScreen(appContainer = app.container)
        }
    }
}