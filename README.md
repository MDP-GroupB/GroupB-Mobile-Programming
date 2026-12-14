# COMP3040 Mobile Device Programming Group B — s-CPD

## Project Overview

The s-CPD platform is an Android application designed to help students discover approved activities, book places, record attendance and track their earned points. It also allows clubs to manage events and the s-CPD office to review event proposals.

## Team Members

| Name | GitHub | Area |
|---|---|---|
| Yew Xin Nie | [@NekomaPizza10](https://github.com/NekomaPizza10) | A: Foundation, security, club side |
| Lishuai | [@yllnaf](https://github.com/yllnaf) | B: Student booking |
| Zheng Kai Qi | [@Zheng123-AA](https://github.com/Zheng123-AA) | C: Pass, points, reviewer |
| Ahmed Gobran | [@Ahmedgobran](https://github.com/Ahmedgobran) | D: Committee scanner |

## Getting started

### How to build and run

1. Install the latest stable **Android Studio**.
2. Clone this repository and open the project folder in Android Studio (**File › Open**). Wait for **Gradle sync** to finish.
   `app/google-services.json` is included, so the app connects to our Firebase project (`mdp-scpd-groupb`) with no extra setup.
3. Create the test emulator: **Device Manager › + › Create Virtual Device › Pixel 2**, with a system image of **Android 12 (API 31) or higher**.
4. Select the Pixel 2 emulator and click **Run ▶** (app module).
5. The app needs an internet connection to sign in.

### How to run the tests

- **Unit tests** (run on your computer, no emulator): `./gradlew testDebugUnitTest` (on Windows: `.\gradlew testDebugUnitTest`)
  Covers sign-in and sign-out (the roster is cleared), Home's scanner access, the event proposal rules, budget sums, form, autosave and Manage events list, the event team (C3), booking rules (clash and cut-off), the pass code generator, the check-in window and slots, the QR code checker, the scanner ViewModels, Export as PDF, and event reminders (when to remind, keeping reminders in step with bookings, Notification settings).
- **Instrumented tests** (need the emulator running): `./gradlew connectedDebugAndroidTest`
  Covers the scanner's Room database (`ScannerDaoTest`) and scanner Compose UI screens (`ScannerScreensUiTest`).
- **Security Rules tests** (123 tests, run against the local Firestore emulator, never the real project):
  1. Once: install [Node.js](https://nodejs.org) (LTS) and the Firebase CLI (`npm install -g firebase-tools`), then `cd rules-tests`, `npm install`, `cd ..`.
  2. The emulator needs Java 21 or newer. Android Studio includes one; on Windows PowerShell:
     `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; $env:Path = "$env:JAVA_HOME\bin;$env:Path"`
  3. From the repository root: `firebase emulators:exec --only firestore --project demo-scpd "npm --prefix rules-tests test"`

  They cover who may scan and see an event team, every Part 1 cheating row (from home, old screenshot, repeated scan, scan after the event, fake QR, friend), fake points, the reviewer rules (C10), booking cut-off and capacity, and the private EPF document.

### Testing check-in on the emulator (paste-code mode)

Emulators cannot scan a real QR code reliably, so the scanner also accepts a pasted pass code (Part 1, section 2).

1. Start two Pixel 2 emulators. Sign in on one as `student1@example.com` and on the other as `committee@example.com`.
2. Student: **Discover events** › book an event whose check-in is open (T-10 to T+30 minutes; Admin can set the start time in the console) › **My pass** › **Copy code**.
3. Committee: **Committee tools** › the event › **Download roster** › scan screen › paste the code within 20 seconds. The student is checked in; pasting it again says it is already recorded.
4. Back online, the record uploads, and the student's **My SCPD points** shows it once the event has ended.

**Backup for testers:** [`tools/test-pass-codes.html`](tools/test-pass-codes.html) makes valid codes for the ready-made `test-event-1` bookings (student1 and student2, test seed only). Use it to try the scanner alone, or rare cases such as an expired code.

**Make sure the times match exactly.**
The start time entered on the page must match `test-event-1`'s `startTime` in Firestore, including the seconds. If they don't match, the page and scanner will calculate different 20-second slots, causing every code to show **Code Expired**.
After updating `startTime`, click **Download roster** again so the scanner gets the updated start time.
Also, make sure your computer and emulator clocks are synchronised and differ by no more than a few seconds.
On the emulator, go to **Settings → System → Date & time** and enable **Set time automatically**.

The test seed is for test data only. Real bookings get their own secret seed on the student's phone.

### Testing event reminders (own feature 1, S13)

A reminder arrives 1 hour or 1 day before a booked event. To see one without waiting, use an event that starts in about 65 minutes:

1. Sign in as `student1@example.com` › **Notification settings** › turn **Event reminders** on › **Allow** › choose **1 hour before**.
2. Admin, in the Firebase console: pick an approved event student1 has not booked and set `startTime` to about 65 minutes from now, `endTime` an hour later, and `bookingCutoff`, `checkinOpens` and `checkinCloses` to 15 minutes before, 10 minutes before and 30 minutes after the start.
3. Student1: **Discover events** › book that event › go back to **Home** (Home brings the reminders up to date).
4. About 5 minutes later the notification "*Event* starts in 1 hour" appears, even with the app closed. Tapping it opens **My bookings** (after signing in).
5. Cancel the booking before the reminder time and go back to Home: no reminder appears.

If notifications are turned off for SCPD while reminders are on, Home shows a banner and Notification settings a pop-up, both with a **Turn on** button. Reminder settings are kept per account on the phone; signing out removes all reminders.

### Test accounts

These are throwaway test accounts in our Firebase project. Do not reuse these passwords anywhere.

| Role | Email | Password | What to try |
|---|---|---|---|
| Student | student1@example.com | `Test1234!` | Discover events, My pass. No Committee tools. |
| Student | student2@example.com | `Test1234!` | Same as student1 |
| Event manager (robotics-club) | manager@example.com | `Test1234!` | Manage events: create, save and submit a proposal, see its status, continue or delete drafts. Can scan its own club's events. |
| Club president (robotics-club) | president@example.com | `Test1234!` | Committee tools › Prepare scanner for `test-event-1`, without being invited. Cannot create or edit proposals or the team. |
| Club vice-president (robotics-club) | vp@example.com | `Test1234!` | Same as the president |
| Event manager (chess-club) | manager2@example.com | `Test1234!` | Manage events for chess-club. Scanning `test-event-1` (robotics-club) is refused. |
| Committee member | committee@example.com | `Test1234!` | Invited to the `test-event-1` team: Committee tools › Prepare scanner |
| Team member who can review | reviewer@example.com | `Test1234!` | Added to the `test-event-1` team with **Can review** ticked: scan, plus review attendance (Area C) |
| Admin | admin@example.com | `Test1234!` | Admin work is done in the Firebase console: see the [Admin guide](docs/part2/admin-guide.md) |

## Releases

- [Final release — 7 Dec 2026](docs/releases/release-3.md): what works, how to test it, known limits
- [Release 2 — 24 Nov 2026](docs/releases/release-2.md): test data, what works and what's coming

## Project Documentation

### Part 1 — Requirements and Analysis

1. [Requirements Analysis](docs/part1/requirements-analysis.md)
2. [Challenges and Assumptions](docs/part1/challenges-assumptions.md)
3. [Technical Design](docs/part1/technical-design.md)
4. [User Interface Design](docs/part1/ui-design.md)

### Part 2 — Implementation

- [Part 2 Report (PDF)](docs/part2/part2-report.pdf): delivered scope, architecture, changes from Part 1, challenges, testing and validation
- [Firestore schema](docs/part2/firestore-schema.md)
- [Admin guide](docs/part2/admin-guide.md): how the s-CPD office approves proposals, assigns club managers and reverses points in the Firebase console (A1 to A3)

## Team areas and workflow

| Area | Owner | Builds |
|---|---|---|
| A: Foundation, security, club side | Yew Xin Nie  | Firebase, sign-in and roles, Security Rules, club manager screens, README |
| B: Student booking | Lishuai      | Discover, event details, booking, cancel, My bookings |
| C: Pass, points, reviewer | Zheng Kai Qi | Attendance pass, My SCPD points, reviewer screens |
| D: Committee scanner | Ahmed Gobran | Scanner, offline save, upload sync, manual request |

Each feature is built on its own short branch named `<area letter>/<feature>` (for example `a/create-proposal`),
pushed at least weekly, and merged into `main` by pull request after review by another member. The branch is then deleted.

## Third-party libraries and sources

Add a row whenever you add a library, or use a tutorial or example code.

| Library / source | Used for | Area | Licence |
|---|---|---|---|
| AndroidX (Core, Activity, Lifecycle, ViewModel) | App components, ViewModels | All | Apache 2.0 |
| Jetpack Compose + Material 3 | All screens | All | Apache 2.0 |
| Navigation Compose | Moving between screens | A | Apache 2.0 |
| Firebase Android SDK (Auth, Firestore) | Sign-in and shared data | All | Apache 2.0 |
| kotlinx-coroutines-play-services | Awaiting Firebase calls | A | Apache 2.0 |
| Firebase CLI (firebase-tools) | Deploying and testing Security Rules | A | MIT |
| JUnit 4 | Unit tests | All | EPL 1.0 |
| AndroidX Test / Espresso | UI tests | All | Apache 2.0 |
| Compose UI Test (`androidx.compose.ui:ui-test-junit4`) | Automated Compose UI tests on the emulator | D | Apache 2.0 |
| ZXing core | Drawing the pass QR code | C | Apache 2.0 |
| Android Keystore (`android.security.keystore`, Android SDK) | AES-256-GCM encryption of local pass seeds stored in SharedPreferences | C | Apache 2.0 |
| Room | Offline scanner storage | D | Apache 2.0 |
| KSP (Kotlin Symbol Processing) | Generating Room's database code | D | Apache 2.0 |
| kotlinx-coroutines-test | Testing ViewModels and coroutines | D | Apache 2.0 |
| kotlinx-serialization-json | Autosaving the proposal form on the phone as JSON | A | Apache 2.0 |
| @firebase/rules-unit-testing | Security Rules tests against the Firestore emulator | A | Apache 2.0 |
| Firebase JavaScript SDK (`firebase`) | Reads and writes in the Security Rules tests | A | Apache 2.0 |
| Cloud Firestore emulator (Firebase Local Emulator Suite) | Running the Security Rules tests locally | A | Google Terms of Service |
| Node.js test runner (`node:test`) | Running the Security Rules tests | A | MIT |
| qrcodejs (cdnjs) | Drawing the QR code on the test pass code page | A | MIT |
| [Firebase docs: Test your Security Rules](https://firebase.google.com/docs/rules/unit-tests) | How the rules tests are set up | A | Documentation (CC BY 4.0) |
| Jetpack WorkManager (`androidx.work:work-runtime-ktx`) | Background upload of queued offline scans and T-15 roster sync (D); scheduled event reminders (A) | D, A | Apache 2.0 |
| CameraX (`androidx.camera:*`) | Live camera preview and frame analysis for offline QR check-in | D | Apache 2.0 |
| ML Kit Barcode Scanning (`com.google.mlkit:barcode-scanning`) | Bundled on-device offline QR code decoding | D | ML Kit Terms of Service |
| Android PdfDocument (`android.graphics.pdf`, part of the Android SDK) | Export as PDF: drawing the EPF on A4 pages (outside the lectures; saving follows the Storage lecture's CreateDocument example) | A | Apache 2.0 |
| Jetpack DataStore (`androidx.datastore:datastore-preferences`) | Saving each student's reminder settings and one-time approval notices (Storage lecture) | A | Apache 2.0 |
| Lucide Icons (`lucide.dev`, `res/drawable/ic_*.xml`) | 19 custom 24dp UI vector icons | All | ISC (portions derived from Feather Icons, MIT) |
| Google Gemini (AI-assisted artwork) | Generating the s-CPD app icon foreground and sign-in logo (`scpd_logo.png`, `ic_launcher_logo_fg.png`) | A, D | AI-generated asset |
