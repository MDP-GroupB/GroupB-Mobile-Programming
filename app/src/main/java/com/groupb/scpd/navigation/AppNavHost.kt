package com.groupb.scpd.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.model.isAdmin
import com.groupb.scpd.data.reminder.ReminderWorker
import com.groupb.scpd.ui.booking.BookingViewModel
import com.groupb.scpd.ui.booking.DiscoverScreen
import com.groupb.scpd.ui.booking.DiscoverViewModel
import com.groupb.scpd.ui.booking.EventDetailsScreen
import com.groupb.scpd.ui.booking.MyBookingsScreen
import com.groupb.scpd.ui.booking.MyBookingsViewModel
import com.groupb.scpd.ui.home.HomeScreen
import com.groupb.scpd.ui.home.HomeSummaryViewModel
import com.groupb.scpd.ui.home.HomeViewModel
import com.groupb.scpd.ui.pass.PassRoute
import com.groupb.scpd.ui.pass.PointsAndStatusRoute
import com.groupb.scpd.ui.pass.ReviewerRoute
import com.groupb.scpd.ui.proposal.ManageEventsRoute
import com.groupb.scpd.ui.proposal.ProposalFormRoute
import com.groupb.scpd.ui.reminder.HomeRemindersViewModel
import com.groupb.scpd.ui.reminder.NotificationSettingsRoute
import com.groupb.scpd.ui.reminder.RemindersOnHome
import com.groupb.scpd.ui.scanner.ManualAttendanceScreen
import com.groupb.scpd.ui.scanner.PrepareScannerScreen
import com.groupb.scpd.ui.scanner.ScanScreen
import com.groupb.scpd.ui.signin.SignInScreen
import com.groupb.scpd.ui.signin.SignInViewModel
import com.groupb.scpd.ui.team.ClubEventIdsCard
import com.groupb.scpd.ui.team.ClubEventIdsViewModel
import com.groupb.scpd.ui.team.EventTeamRoute
import com.groupb.scpd.ui.team.OfficerClubViewModel

@Composable
fun AppNavHost(
    navController: NavHostController = rememberNavController(),
    openRequest: String? = null,        // Area A: set when the app was opened by tapping a reminder
    onOpenRequestHandled: () -> Unit = {},
) {
    val signInViewModel: SignInViewModel =
        viewModel(factory = SignInViewModel.Factory)

    val signInState by signInViewModel.state.collectAsStateWithLifecycle()
    val profile = signInState.profile

    val app = LocalContext.current.applicationContext as ScpdApp

    val bookingRepository = remember(app) {
        app.container.bookingRepository
    }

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
                onSignIn = signInViewModel::signIn,
                onTestAccount = signInViewModel::fillTestAccount,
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

                // Area A (S13): every time Home is shown (e.g. back from booking or cancelling),
                // bring the reminder jobs in line with the student's bookings
                val homeRemindersViewModel: HomeRemindersViewModel =
                    viewModel(factory = HomeRemindersViewModel.Factory)
                val remindersState by homeRemindersViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(profile) { homeRemindersViewModel.refresh() }

                // Area A: president/VP get a view-only Club Events card for their club
                val officerClubViewModel: OfficerClubViewModel = viewModel(factory = OfficerClubViewModel.Factory)
                val officerClubId by officerClubViewModel.clubId.collectAsStateWithLifecycle()
                LaunchedEffect(profile) { officerClubViewModel.start(profile) }

                // The points balance and booking count, reloaded every time Home is shown
                val summaryViewModel: HomeSummaryViewModel = viewModel(factory = HomeSummaryViewModel.Factory)
                val summary by summaryViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(profile) { if (!profile.isAdmin) summaryViewModel.refresh() }

                // Area A (S13): a tapped reminder opens My bookings, where the student opens the pass
                LaunchedEffect(openRequest) {
                    if (openRequest == ReminderWorker.OPEN_MY_BOOKINGS) {
                        onOpenRequestHandled()
                        navController.navigate(Routes.MY_BOOKINGS)
                    }
                }


                HomeScreen(
                    profile = profile,
                    canScan = homeState.canScan,
                    canReview = homeState.canReview,
                    summary = summary,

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
                    onViewClubEvents = officerClubId?.let { id -> { navController.navigate(Routes.clubViewRoute(id)) } },
                    onNotificationSettings = {
                        navController.navigate(Routes.NOTIFICATION_SETTINGS)
                    },
                    onSignOut = {
                        signInViewModel.requestSignOut()
                    },
                    pendingUploadsBeforeSignOut = signInState.pendingUploadsBeforeSignOut,
                    onConfirmSignOutWithPending = signInViewModel::signOut,
                    onDismissSignOutWarning = signInViewModel::dismissSignOutWarning,
                    banner = {
                        // Admins have no bookings, so no reminder prompt or banner
                        if (!profile.isAdmin) {
                            RemindersOnHome(
                                state = remindersState,
                                onTurnOn = homeRemindersViewModel::turnOnReminders,
                                onDismissPrompt = homeRemindersViewModel::dismissPrompt,
                            )
                        }
                    },
                )
            }
        }

        composable(Routes.NOTIFICATION_SETTINGS) {   // Area A: event reminders (S13)
            NotificationSettingsRoute(onBack = dropUnlessResumed { navController.popBackStack() })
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
                onBack = dropUnlessResumed { navController.popBackStack() }
            )
        }


        composable(Routes.STUDENT_HOME) {
            var selectedEventId by rememberSaveable {
                mutableStateOf<String?>(null)
            }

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

            val bookingViewModel: BookingViewModel = viewModel(
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(
                        modelClass: Class<T>
                    ): T {
                        return BookingViewModel(bookingRepository) as T
                    }
                }
            )

            val discoverState by discoverViewModel.state.collectAsStateWithLifecycle()
            val bookingState by bookingViewModel.state.collectAsStateWithLifecycle()

            val event = selectedEventId?.let { id ->
                discoverState.events.find { it.id == id }
            }

            BackHandler(enabled = selectedEventId != null) {
                if (!bookingState.isBooking) {
                    selectedEventId = null
                    bookingViewModel.clearMessage()
                }
            }

            if (event == null) {
                DiscoverScreen(
                    viewModel = discoverViewModel,
                    onBack = dropUnlessResumed { navController.popBackStack() },
                    onEventClick = {
                        selectedEventId = it.id
                        bookingViewModel.clearMessage()
                    }
                )
            } else {
                // Reload bookings each time details open (and when coming back from My bookings).
                LaunchedEffect(event.id) { bookingViewModel.refreshBooked() }

                EventDetailsScreen(
                    event = event,

                    onBack = {
                        if (!bookingState.isBooking) {
                            selectedEventId = null
                            bookingViewModel.clearMessage()
                        }
                    },

                    onBook = {
                        val currentProfile = profile

                        if (currentProfile != null) {
                            bookingViewModel.bookEvent(
                                eventId = event.id,
                                studentName = currentProfile.name,
                                maskedId = currentProfile.maskedId
                            )
                        } else {
                            goToSignIn()
                        }
                    },

                    isBooking = bookingState.isBooking,
                    bookingMessage = bookingState.bookingMessage,
                    isBooked = event.id in bookingState.bookedEventIds,
                    onMyBookings = dropUnlessResumed {
                        bookingViewModel.clearMessage()
                        navController.navigate(Routes.MY_BOOKINGS)
                    }
                )
            }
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
                    onBack = dropUnlessResumed { navController.popBackStack() },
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
                    onDone = dropUnlessResumed { navController.popBackStack() },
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
                    onBack = dropUnlessResumed { navController.popBackStack() },
                )
            }
        }

        // Area A: president/VP view their club's proposals, read only (the rules let officers read them)
        composable(
            Routes.CLUB_VIEW,
            arguments = listOf(navArgument("clubId") { type = NavType.StringType }),
        ) { entry ->
            ManageEventsRoute(
                clubId = entry.arguments?.getString("clubId").orEmpty(),
                onNewProposal = {},
                onOpenProposal = {},
                onOpenTeam = {},
                onBack = dropUnlessResumed { navController.popBackStack() },
                readOnly = true,
            )
        }

        composable(Routes.SCANNER_HOME) {
            // Area A: the club's manager, president and VP see their club's event IDs here
            val clubEventsViewModel: ClubEventIdsViewModel = viewModel(factory = ClubEventIdsViewModel.Factory)
            val clubEvents by clubEventsViewModel.events.collectAsStateWithLifecycle()
            LaunchedEffect(profile) { profile?.let { clubEventsViewModel.start(it) } }

            PrepareScannerScreen(
                onBack = dropUnlessResumed { navController.popBackStack() },
                onStartScanning = { eventId ->
                    navController.navigate(Routes.scanRoute(eventId))
                },
                clubEvents = { onUse -> ClubEventIdsCard(clubEvents, onUse) },
            )
        }

        composable(Routes.SCAN) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getString("eventId").orEmpty()
            ScanScreen(
                eventId = eventId,
                onBack = dropUnlessResumed { navController.popBackStack() },
                onOpenManualAttendance = {
                    navController.navigate(Routes.manualAttendanceRoute(eventId))
                }
            )
        }

        composable(Routes.MANUAL_ATTENDANCE) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getString("eventId").orEmpty()
            ManualAttendanceScreen(
                eventId = eventId,
                onBack = dropUnlessResumed { navController.popBackStack() }
            )
        }
        composable(Routes.PASS) {
            PassRoute(onBack = dropUnlessResumed { navController.popBackStack() })
        }

        composable(Routes.POINTS) {
            PointsAndStatusRoute(onBack = dropUnlessResumed { navController.popBackStack() })
        }

        composable(Routes.REVIEWER) {
            ReviewerRoute(onBack = dropUnlessResumed { navController.popBackStack() })
        }
    }
}