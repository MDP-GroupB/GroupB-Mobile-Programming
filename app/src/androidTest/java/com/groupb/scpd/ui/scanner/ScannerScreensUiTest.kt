package com.groupb.scpd.ui.scanner

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.groupb.scpd.domain.checkin.CachedBookingForCheck
import com.groupb.scpd.domain.checkin.CheckInWindow
import com.groupb.scpd.domain.checkin.ManualAttendanceProblem
import com.groupb.scpd.domain.checkin.PendingAttendance
import com.groupb.scpd.domain.checkin.ScanCodeChecker
import com.groupb.scpd.domain.checkin.ScannerEventPreview
import com.groupb.scpd.domain.pass.CodeGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScannerScreensUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val eventId = "test-event-1"
    private val eventStartMillis = 1_800_000_600_000L
    private val checkinOpensMillis = CheckInWindow.opensAtMillis(eventStartMillis)

    @Test
    fun prepareScanner_showsEventConfirmationCardAndDownloadsOnTap() {
        var confirmClicks = 0
        val preview = ScannerEventPreview(
            eventId = eventId,
            title = "Intro to Robotics Workshop",
            clubName = "Robotics Club",
            startTimeMillis = eventStartMillis,
            endTimeMillis = eventStartMillis + 7_200_000L
        )

        composeTestRule.setContent {
            MaterialTheme {
                PrepareScannerContent(
                    uiState = PrepareScannerUiState(
                        eventIdInput = eventId,
                        foundEvent = preview
                    ),
                    onEventIdChanged = {},
                    onFindEventClick = {},
                    onConfirmEventClick = { confirmClicks++ },
                    onRefreshRosterClick = {},
                    onStartScanning = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("eventConfirmationCard").assertIsDisplayed()
        composeTestRule.onNodeWithText("Intro to Robotics Workshop").assertIsDisplayed()
        composeTestRule.onNodeWithText("Club: Robotics Club").assertIsDisplayed()
        composeTestRule.onNodeWithTag("proceedToScannerButton").assertDoesNotExist()

        composeTestRule.onNodeWithTag("eventConfirmationCard").performClick()
        assertEquals(1, confirmClicks)
    }

    @Test
    fun prepareScanner_savedRosterShowsOutdatedWarningAndProceedOffline() {
        var proceedClicks = 0

        composeTestRule.setContent {
            MaterialTheme {
                PrepareScannerContent(
                    uiState = PrepareScannerUiState(
                        eventIdInput = eventId,
                        cachedEventTitle = "Intro to Robotics Workshop",
                        cachedCount = 6,
                        lastUpdatedAtMillis = eventStartMillis - 30 * 60_000L,
                        isOutdated = true
                    ),
                    onEventIdChanged = {},
                    onFindEventClick = {},
                    onConfirmEventClick = {},
                    onRefreshRosterClick = {},
                    onStartScanning = { proceedClicks++ }
                )
            }
        }

        composeTestRule.onNodeWithTag("listUpdatedAtText").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("outdatedListWarning").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("proceedToScannerButton")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        assertEquals(1, proceedClicks)
    }

    @Test
    fun scanScreen_pasteValidCodeShowsVerifiedBannerAndPendingUploadRow() {
        val secretSeed = "ui_test_seed_123"
        val studentUid = "stu_001"
        val hashes = CodeGenerator.generateSlotHashes(secretSeed, eventId, studentUid)
        val payload = CodeGenerator.buildQrPayload(secretSeed, eventId, studentUid, slot = 0)
        val booking = CachedBookingForCheck(
            eventId = eventId,
            userId = studentUid,
            studentName = "Ali Ahmad",
            maskedId = "203***11",
            slotHashes = hashes
        )
        val scanTime = checkinOpensMillis + 5_000L

        composeTestRule.setContent {
            MaterialTheme {
                var state by remember {
                    mutableStateOf(
                        ScanUiState(
                            eventId = eventId,
                            eventTitle = "Intro to Robotics Workshop"
                        )
                    )
                }

                ScanContent(
                    uiState = state,
                    onCodeInputChanged = { state = state.copy(pastedCodeInput = it) },
                    onVerifyClick = {
                        val result = ScanCodeChecker.verifyScan(
                            rawQrString = state.pastedCodeInput,
                            activeEventId = eventId,
                            eventStartMillis = eventStartMillis,
                            scanTimeMillis = scanTime,
                            bookingsByUserId = mapOf(studentUid to booking),
                            alreadyScannedUserIds = emptySet()
                        )
                        state = state.copy(
                            lastResult = result,
                            pastedCodeInput = "",
                            recentScans = listOf(
                                PendingAttendance(
                                    eventId = eventId,
                                    userId = studentUid,
                                    studentName = "Ali Ahmad",
                                    maskedId = "203***11",
                                    method = "qr",
                                    slot = 0,
                                    code = payload.substringAfterLast('|'),
                                    scannedAtMillis = scanTime,
                                    scannedByUid = "committee_1",
                                    points = 2,
                                    eventEndMillis = eventStartMillis + 7_200_000L,
                                    syncState = "PENDING"
                                )
                            )
                        )
                    },
                    onBack = {},
                    useCameraMode = false
                )
            }
        }

        composeTestRule.onNodeWithTag("verifyCodeButton").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("pasteCodeInput").performTextReplacement(payload)
        composeTestRule.onNodeWithTag("verifyCodeButton").assertIsEnabled().performClick()

        val list = composeTestRule.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasTestTag("scanResultBanner"))
        composeTestRule.onNodeWithTag("scanResultBanner").assertIsDisplayed()
        composeTestRule.onNodeWithText("Check-in Recorded (Offline)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ali Ahmad (203***11)").assertIsDisplayed()

        list.performScrollToNode(hasText("Pending upload"))
        composeTestRule.onNodeWithText("Pending upload").assertIsDisplayed()
    }

    @Test
    fun scanScreen_bookingNotFoundShowsRefreshAndManualReviewActions() {
        var refreshClicks = 0
        var manualClicks = 0
        var switchedToCamera = false

        val payload = CodeGenerator.buildQrPayload("seed", eventId, "stu_missing", slot = 0)
        val notFoundResult = ScanCodeChecker.verifyScan(
            rawQrString = payload,
            activeEventId = eventId,
            eventStartMillis = eventStartMillis,
            scanTimeMillis = checkinOpensMillis + 5_000L,
            bookingsByUserId = emptyMap(),
            alreadyScannedUserIds = emptySet()
        )

        composeTestRule.setContent {
            MaterialTheme {
                ScanContent(
                    uiState = ScanUiState(
                        eventId = eventId,
                        eventTitle = "Intro to Robotics Workshop",
                        lastResult = notFoundResult
                    ),
                    onCodeInputChanged = {},
                    onVerifyClick = {},
                    onBack = {},
                    onRefreshRoster = { refreshClicks++ },
                    onOpenManualAttendance = { manualClicks++ },
                    useCameraMode = false,
                    onModeChanged = { switchedToCamera = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("cameraModeChip").performClick()
        assertTrue(switchedToCamera)

        val list = composeTestRule.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasTestTag("scanResultBanner"))
        composeTestRule.onNodeWithText("Booking Not Found").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notFoundRefreshButton").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("requestManualReviewButton").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, refreshClicks)
        assertEquals(1, manualClicks)
    }

    @Test
    fun manualAttendance_rosterShowsHintDisablesRecordedAndSelectsBookedStudent() {
        val student1 = CachedBookingForCheck(eventId, "stu_001", "Ali Ahmad", "203***11", emptyList())
        val student2 = CachedBookingForCheck(eventId, "stu_002", "Zara Lim", "203***99", emptyList())
        var selected: CachedBookingForCheck? = null

        composeTestRule.setContent {
            MaterialTheme {
                ManualAttendanceContent(
                    uiState = ManualAttendanceUiState(
                        eventId = eventId,
                        eventTitle = "Intro to Robotics Workshop",
                        isLoading = false,
                        roster = listOf(student1, student2),
                        alreadyRecordedUserIds = setOf("stu_002")
                    ),
                    onSearchQueryChanged = {},
                    onSelectStudent = { selected = it },
                    onClearSelection = {},
                    onReasonChanged = {},
                    onIdCheckMethodChanged = {},
                    onSubmit = {},
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Not on the list? Go back and tap Refresh.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Zara Lim").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Ali Ahmad").assertIsEnabled().performClick()

        assertEquals(student1, selected)
    }

    @Test
    fun manualAttendance_formRequiresIdCheckAndAcceptsPresetSelection() {
        val student = CachedBookingForCheck(eventId, "stu_001", "Ali Ahmad", "203***11", emptyList())
        var submitSuccess = false

        composeTestRule.setContent {
            MaterialTheme {
                var state by remember {
                    mutableStateOf(
                        ManualAttendanceUiState(
                            eventId = eventId,
                            eventTitle = "Intro to Robotics Workshop",
                            isLoading = false,
                            selectedStudent = student
                        )
                    )
                }

                ManualAttendanceContent(
                    uiState = state,
                    onSearchQueryChanged = {},
                    onSelectStudent = {},
                    onClearSelection = {},
                    onReasonChanged = { state = state.copy(reason = it, errorMessage = null) },
                    onIdCheckMethodChanged = { state = state.copy(idCheckMethod = it, errorMessage = null) },
                    onSubmit = {
                        state = if (state.idCheckMethod.isBlank()) {
                            state.copy(errorMessage = ManualAttendanceProblem.MISSING_ID_CHECK.message)
                        } else {
                            submitSuccess = true
                            state.copy(errorMessage = null)
                        }
                    },
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Phone battery died").performClick()
        composeTestRule.onNodeWithTag("submitManualRequestButton").performScrollTo().performClick()

        composeTestRule.onNodeWithTag("manualErrorText").assertIsDisplayed()
        composeTestRule.onNodeWithText(ManualAttendanceProblem.MISSING_ID_CHECK.message).assertIsDisplayed()

        composeTestRule.onNodeWithText("Student card checked").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("submitManualRequestButton").performScrollTo().performClick()

        assertTrue(submitSuccess)
    }
}