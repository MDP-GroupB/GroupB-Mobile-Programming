# Final release — 7 Dec 2026

Release for SQA testing. Screens that are not finished say so on screen ("coming in the final release").

### Build, run and test steps, the test accounts, and how to test the scanner with a pasted code are in the [README](../../README.md#getting-started). How the s-CPD office approves proposals, assigns managers and reverses points is in the [Admin guide](../part2/admin-guide.md).

## New in this release

### Area A: Manage events for club managers (C1, C2)
Sign in as `manager@example.com` › **Manage events**.

- **+ New proposal** opens the event proposal form, following the university's Event Proposal Form (EPF), one page per section:
  1. Summary of event proposal: title, event type, event scale, target attendees, price per student, start and end, venue and two backup venues, s-CPD points requested
  2. Event SAFAS: yes or no, and the reason if no
  3. Objectives (under 20 words) and description (under 100 words), with live word counts
  4. Event team committee (EPF 3.0): role, name, contact number, student ID
  5. Project timeline (EPF 3.1): deadline, task, department
  6. Event details & itinerary (EPF 5.0): date and time, activity, details, venue, person in charge
  7. Tentative budget (EPF 6.0): income and expenses, with totals and profit or loss worked out automatically
- Pages 4 to 7 are tables: **+ Add** a row, **Remove** a row. Grey examples show what to type.
- **Privacy:** committee contact numbers, student IDs and the budget are saved in a private document that students can never read, only the club's manager, president, vice-president and the s-CPD office.
- **Autosave:** every answer is saved on the phone as you type, so nothing is lost offline or if the app closes.
- **Save draft** saves the proposal online (works offline too, and uploads when the connection returns).
- **Submit** checks every answer first. Each missing or wrong answer is marked in red, the page's chip shows "!", and the form jumps to the first page with a problem. Submit needs internet and says so when offline.
- **Manage events list:** every proposal of the club with its status (Draft, Rejected, Pending approval, Approved, Cancelled). It updates by itself when the s-CPD office decides.
  - Rejected proposals show the office's reason and **Edit and resubmit**.
  - Drafts, online or only on this phone, can be **continued** or **deleted**.
  - Pending and approved proposals are locked and cannot be changed (R1).

**How to test the approval flow:** submit a proposal, then follow [Admin guide › A1](../part2/admin-guide.md#a1-approve-or-reject-a-proposal) to reject it (the app shows the reason, then **Edit and resubmit**) and to approve it (the app shows **Approved** and the points).

### Area A: Event team (C3)
On an **Approved** event in Manage events, tap **Event team**.
- Type a student's university email › **Find student** › check the name and masked ID › tick **Can also review attendance** if wanted › **Add to team**.
- Each member has a **Can review** switch and **Remove from team** (with a confirmation).
- Try it: as `manager@example.com`, open `test-event-1` › Event team. `committee@example.com` (can scan) and `reviewer@example.com` (can scan and review) are already on it.

### Area A: Who can scan (R6)
- **Committee tools** on Home is shown only to people who can scan: the event manager, the club's president and vice-president (automatically), and invited team members. Students, admin and other clubs' managers don't see it.
- The Security Rules enforce the same thing on the server: try `manager2@example.com` (Chess Club) with `test-event-1`; the roster download is refused.

### Area A: Security Rules, tested
The rules now check every write that matters, and 123 automatic tests prove it (see the README):
- **Bookings:** only before the T-15 cut-off, never above capacity, with 120 slot hashes and the student's own name; the place count changes in the same write as the booking or cancellation.
- **Attendance records:** only from someone who can scan the event, only for a confirmed booking, inside the check-in window, with a real pass code for that 20-second slot (its SHA-256 must match the booking's hash), the event's exact points, and no second record. Manual entries always wait for review.
- **Reviewing (C10):** only the event manager, president, vice-president or a team member with Can review; a rejection needs a reason; a record is reviewed once.
- Every Part 1 cheating row has its own test: from home, old screenshot, repeated scan, scan after the event, fake QR, friend.

### Fixes from SQA testing
- **Sign out** now clears the downloaded scanner roster, so the next person on the phone cannot see the previous roster count or "Proceed to Scanner".
- **`test-event-1`** now has bookings with 120 valid slot hashes, and a test page makes matching pass codes, so QR checking can be tested with a pasted code (see the README).

<!-- Areas B, C and D: add a short "### Area X: …" section here for anything you merge before the release. -->

## Still in this release from Release 2
- Sign in, role-based Home (see [Release 2](release-2.md)).
- Discover events, My pass and Prepare scanner, as described in Release 2.

## Known limits
- The clash check between a student's bookings runs in the app only, because Security Rules cannot search a student's other bookings.
- Only the core proposal sections are checked by the Security Rules on submit; the committee, timeline, itinerary and budget are checked by the app.
- Admin has no app screens: approvals, rejections, managers and point reversals are done in the Firebase console ([Admin guide](../part2/admin-guide.md)).
- President and vice-president are set per club in the console (`officerEmails`); there is no screen to change them.