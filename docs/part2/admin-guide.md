# Admin guide: the s-CPD office in the Firebase console

As planned in Part 1, Admin has no app screens. The s-CPD office works directly in the **Firebase console › Firestore Database › Data** of project `mdp-scpd-groupb`, signed in with a Google account that has access to the project.

> **Careful:** the console is not checked by the Security Rules. Type field names and values exactly as below (they are case-sensitive), and pick the field **type** shown.

## A1: Approve or reject a proposal

Find it: open the `events` collection. Submitted proposals have `status` = `pending`. The public part is the event document. The committee, timeline, itinerary and budget are in its subcollection **`private › epf`**.

**Approve**

| Field | Type | Value |
|---|---|---|
| `status` | string | `approved` |
| `points` | number | the s-CPD points awarded, e.g. `2` (may differ from `requestedPoints`) |
| `decidedBy` | string | your name |
| `decidedAt` | timestamp | now |

The event then appears in **Discover events** for students, and the club's **Manage events** shows *Approved* with the points. Approved events are locked: the club cannot change them.

**Reject**, or return for changes

| Field | Type | Value |
|---|---|---|
| `status` | string | `rejected` |
| `reviewNote` | string | **required**: the reason, or what to change. The club sees it. |
| `decidedBy` | string | your name |
| `decidedAt` | timestamp | now |

The club sees *Rejected* with your note and can tap **Edit and resubmit**, which sends it back as `pending`. Part 1's *Returned for changes* is this same flow, so the app has one status for both.

**Cancel an approved event** (A4, nice-to-have): set `status` to `cancelled`. It stays visible to booked students as *Cancelled*.

## A2: Club managers and club officers

**Make a student the event manager of a club:** open `users › {their uid}` (the uid is in **Authentication › Users**). Add a string field `managedClubId` with the club's document ID, e.g. `robotics-club`. They can then create and submit proposals for that club only, and scan and review its events.

**Remove them:** delete the `managedClubId` field. They can no longer create or edit that club's events.

**Create a club:** add a document to `clubs` with the club's ID (lowercase with hyphens, e.g. `chess-club`):

| Field | Type | Value |
|---|---|---|
| `name` | string | e.g. `Chess Club` (stored on every proposal and checked by the rules) |
| `officerEmails` | array of strings | the president's and vice-president's university emails, in **lowercase** |

The president and vice-president can scan and review all their club's events without being added to a team. They cannot create or edit proposals.

**Let managers find a student for an event team (C3):** each student needs a document in `directory` whose ID is their email in lowercase, with string fields `name` and `maskedId` (first 3 and last 2 digits of the student ID, e.g. `203***11`).

## A3: Reverse wrongly awarded points

Add a document to `pointReversals` (click **Auto-ID** for the document ID):

| Field | Type | Value |
|---|---|---|
| `userId` | string | the student's uid |
| `eventId` | string | the event's document ID |
| `points` | number | the points to take off, as a positive number, e.g. `2` |
| `reason` | string | **required**: why. The student sees it in their points history. |
| `reversedBy` | string | your name |
| `createdAt` | timestamp | now |

The original attendance record is not changed or deleted, so the history shows the award and the reversal side by side (Part 1, R5).

## Accounts

New accounts are created in **Authentication › Add user**. Then add a `users › {uid}` document with string fields `name`, `email`, `maskedId` and `role` (`student`, or `admin` for office staff).