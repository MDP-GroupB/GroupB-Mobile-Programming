package com.groupb.scpd.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.groupb.scpd.ui.booking.DiscoverScreen
import com.groupb.scpd.ui.common.PlaceholderScreen
import com.groupb.scpd.ui.home.HomeScreen
import com.groupb.scpd.ui.pass.PassScreen
import com.groupb.scpd.ui.scanner.PrepareScannerScreen
import com.groupb.scpd.ui.signin.SignInScreen
import com.groupb.scpd.ui.signin.SignInViewModel
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.groupb.scpd.domain.booking.Event
import com.groupb.scpd.ui.booking.EventDetailsScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import com.groupb.scpd.ScpdApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.groupb.scpd.ui.booking.MyBookingsScreen
import com.groupb.scpd.ui.scanner.ScanScreen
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
                HomeScreen(
                    profile = profile,
                    onDiscover = {
                        navController.navigate(Routes.STUDENT_HOME)
                    },
                    onMyBookings = {
                        navController.navigate(Routes.MY_BOOKINGS)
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
                    }
                )
            }
        }

        composable(Routes.MY_BOOKINGS) {
            MyBookingsScreen(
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
                DiscoverScreen(
                    onEventClick = {
                        selectedEvent = it
                        bookingMessage = null
                    }
                )
            } else {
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
                                            e.message ?: "Booking failed."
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


        composable(Routes.SCANNER_HOME) {
            PrepareScannerScreen(
                onStartScanning = { eventId ->
                    navController.navigate(Routes.scanRoute(eventId))
                }
            )
        }

        composable(Routes.SCAN) { backStackEntry ->
            val eventId =
                backStackEntry.arguments?.getString("eventId").orEmpty()

            ScanScreen(
                eventId = eventId,
                onBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(Routes.PASS) {
            PassScreen()
        }
    }
}