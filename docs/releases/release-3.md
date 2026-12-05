# Final release — 7 Dec 2026

Release for SQA testing. Screens that are not finished say so on screen ("coming in the final release").

### Build, run and test steps, and the test accounts, are in the [README](../../README.md#getting-started).

## New in this release

### Area A: Manage events for club managers (C1, C2)
Sign in as `manager@example.com` › **Manage events**.

- **+ New proposal** opens the event proposal form, following the university's Event Proposal Form (EPF):
    1. Summary of event proposal: title, event type, event scale, target attendees, price per student, start and end, venue and two backup venues, s-CPD points requested
    2. Event SAFAS: yes or no, and the reason if no
    3. Objectives (under 20 words) and description (under 100 words), with live word counts
- **Autosave:** every answer is saved on the phone as you type, so nothing is lost offline or if the app closes.
- **Save draft** saves the proposal online (works offline too, and uploads when the connection returns).
- **Submit** checks every answer first. Each missing or wrong answer is marked in red with its own message, and the form jumps to the first page with a problem. Submit needs internet and says so when offline.
- **Manage events list:** every proposal of the club with its status (Draft, Rejected, Pending approval, Approved, Cancelled). It updates by itself when the s-CPD office decides.
    - Rejected proposals show the office's reason and **Edit and resubmit**.
    - Drafts, online or only on this phone, can be **continued** or **deleted**.
    - Pending and approved proposals are locked and cannot be changed (R1).

**How to test the approval flow** (the s-CPD office works in the Firebase console):
1. Submit a proposal in the app. It shows **Pending approval**.
2. In the Firebase console › Firestore › `events`, open the new event and set `status` to `rejected` and add a string field `reviewNote` (e.g. `Venue too small.`). The app shows **Rejected** with the reason.
3. Tap **Edit and resubmit**, change something and submit. It is **Pending approval** again.
4. Set `status` to `approved` and add a number field `points` (e.g. `2`). The app shows **Approved** and the points.

<!-- Areas B, C and D: add a short "### Area X: …" section here for anything you merge before the release. -->

## Still in this release from Release 2
- Sign in and sign out, role-based Home, Security Rules (see [Release 2](release-2.md)).
- Discover events, My pass and Prepare scanner, as described in Release 2.

## Known limits
- **Event team (C3)** is not in this release. Committee members for `test-event-1` are set in the Firebase console.
- Only EPF sections 1.0, 1.1, 2.0 and 2.1 are in the form. The committee, timeline, itinerary, budget and later sections, and **Export as PDF**, come before the Part 2 submission.
- The clash check between bookings runs in the app only, because Security Rules cannot search a student's other bookings.
- Admin has no app screens: approvals, rejections and points are done in the Firebase console.