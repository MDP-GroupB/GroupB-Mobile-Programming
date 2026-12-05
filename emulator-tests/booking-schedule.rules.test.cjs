
const { test, before, after } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const {
    initializeTestEnvironment,
    assertSucceeds,
    assertFails
} = require("@firebase/rules-unit-testing");

const {
    doc,
    getDoc,
    setDoc
} = require("firebase/firestore");

let testEnv;

// ==========================================
// Initialize Firestore test environment
// ==========================================

before(async () => {
    testEnv = await initializeTestEnvironment({
    projectId: "demo-mdp-booking",
    firestore: {
        host: "127.0.0.1",
        port: 8080,
        rules: fs.readFileSync(
            path.join(__dirname, "..", "firestore.rules"),
            "utf8"
        )
    }
});


    // Clear previous emulator test data
    await testEnv.clearFirestore();

    // Prepare test data without security rules
    await testEnv.withSecurityRulesDisabled(async (context) => {

        // Create student booking schedule
        await setDoc(
            doc(
                context.firestore(),
                "bookingSchedules",
                "test-student-1"
            ),
            {
                userId: "test-student-1",
                confirmedEvents: []
            }
        );

        // Create approved test event
        const startTime = new Date(
            Date.now() + 2 * 60 * 60 * 1000
        );

        const endTime = new Date(
            startTime.getTime() + 60 * 60 * 1000
        );

        const bookingCutoff = new Date(
            startTime.getTime() - 15 * 60 * 1000
        );

        await setDoc(
            doc(
                context.firestore(),
                "events",
                "security-test-event"
            ),
            {
                title: "Security Test Event",
                status: "approved",
                capacity: 30,
                bookedCount: 0,
                startTime: startTime,
                endTime: endTime,
                bookingCutoff: bookingCutoff
            }
        );
    });
});

// ==========================================
// Cleanup
// ==========================================

after(async () => {
    if (testEnv) {
        await testEnv.cleanup();
    }
});

// ==========================================
// Test 1: Read own schedule
// ==========================================

test("Student can read their own schedule", async () => {

    const db = testEnv.authenticatedContext(
        "test-student-1"
    ).firestore();

    const result = await assertSucceeds(
        getDoc(
            doc(
                db,
                "bookingSchedules",
                "test-student-1"
            )
        )
    );

    assert.equal(
        result.data().userId,
        "test-student-1"
    );
});

// ==========================================
// Test 2: Cannot read another schedule
// ==========================================

test("Student cannot read another schedule", async () => {

    const db = testEnv.authenticatedContext(
        "test-student-2"
    ).firestore();

    await assertFails(
        getDoc(
            doc(
                db,
                "bookingSchedules",
                "test-student-1"
            )
        )
    );
});

// ==========================================
// Test 3: Unauthenticated access denied
// ==========================================

test("Unauthenticated user cannot read schedule", async () => {

    const db = testEnv.unauthenticatedContext().firestore();

    await assertFails(
        getDoc(
            doc(
                db,
                "bookingSchedules",
                "test-student-1"
            )
        )
    );
});

// ==========================================
// Test 4: Cannot directly modify schedule
// ==========================================

test("Student cannot modify schedule directly", async () => {

    const db = testEnv.authenticatedContext(
        "test-student-1"
    ).firestore();

    await assertFails(
        setDoc(
            doc(
                db,
                "bookingSchedules",
                "test-student-1"
            ),
            {
                userId: "test-student-1",
                confirmedEvents: []
            }
        )
    );
});

// ==========================================
// Test 5: Reject booking without atomic updates
// ==========================================

test("Student cannot create booking without atomic updates", async () => {

    const db = testEnv.authenticatedContext(
        "test-student-1"
    ).firestore();

    const bookingRef = doc(
        db,
        "events",
        "security-test-event",
        "bookings",
        "test-student-1"
    );

    await assertFails(
        setDoc(
            bookingRef,
            {
                userId: "test-student-1",
                studentName: "Student One",
                maskedId: "203***11",
                status: "confirmed",
                eventTitle: "Unauthorized booking"
            }
        )
    );
});

test("Valid booking updates all three documents atomically", async () => {
    const { writeBatch, serverTimestamp } =
        require("firebase/firestore");

    const uid = "test-student-1";
    const eventId = "security-test-event";

    const db = testEnv.authenticatedContext(uid).firestore();

    const eventRef = doc(db, "events", eventId);
    const bookingRef = doc(db, "events", eventId, "bookings", uid);
    const scheduleRef = doc(db, "bookingSchedules", uid);

    const eventSnapshot = await assertSucceeds(getDoc(eventRef));
    const event = eventSnapshot.data();

    const batch = writeBatch(db);

    batch.set(bookingRef, {
        userId: uid,
        studentName: "Student One",
        maskedId: "203***11",
        eventTitle: event.title,
        eventStart: event.startTime,
        eventEnd: event.endTime,
        status: "confirmed",
        bookedAt: serverTimestamp(),
        cancelledAt: null,
        slotHashes: []
    });

    batch.set(scheduleRef, {
        userId: uid,
        confirmedEvents: [{
            eventId: eventId,
            startTimeMillis: event.startTime.toMillis(),
            endTimeMillis: event.endTime.toMillis()
        }]
    });

    batch.update(eventRef, {
        bookedCount: event.bookedCount + 1
    });

    await assertSucceeds(batch.commit());
});

test("First-time student can create booking schedule atomically", async () => {
    const { writeBatch, serverTimestamp } =
        require("firebase/firestore");

    const uid = "test-student-new";
    const eventId = "security-test-event";
    const db = testEnv.authenticatedContext(uid).firestore();

    const eventRef = doc(db, "events", eventId);
    const bookingRef = doc(db, "events", eventId, "bookings", uid);
    const scheduleRef = doc(db, "bookingSchedules", uid);

    const eventSnapshot = await assertSucceeds(getDoc(eventRef));
    const event = eventSnapshot.data();

    const existing = await assertSucceeds(getDoc(scheduleRef));
    assert.equal(existing.exists(), false);

    const batch = writeBatch(db);

    batch.set(bookingRef, {
        userId: uid,
        studentName: "New Student",
        maskedId: "204***22",
        eventTitle: event.title,
        eventStart: event.startTime,
        eventEnd: event.endTime,
        status: "confirmed",
        bookedAt: serverTimestamp(),
        cancelledAt: null,
        slotHashes: []
    });

    batch.set(scheduleRef, {
        userId: uid,
        confirmedEvents: [{
            eventId: eventId,
            startTimeMillis: event.startTime.toMillis(),
            endTimeMillis: event.endTime.toMillis()
        }]
    });

    batch.update(eventRef, {
        bookedCount: event.bookedCount + 1
    });

    await assertSucceeds(batch.commit());

    const result = await assertSucceeds(getDoc(scheduleRef));
    assert.equal(result.exists(), true);
    assert.equal(result.data().confirmedEvents.length, 1);
});

test("Student cannot create schedule without booking transaction", async () => {
    const uid = "test-student-invalid";
    const db = testEnv.authenticatedContext(uid).firestore();

    const eventSnapshot = await assertSucceeds(
        getDoc(doc(db, "events", "security-test-event"))
    );
    const event = eventSnapshot.data();

    await assertFails(
        setDoc(doc(db, "bookingSchedules", uid), {
            userId: uid,
            confirmedEvents: [{
                eventId: "security-test-event",
                startTimeMillis: event.startTime.toMillis(),
                endTimeMillis: event.endTime.toMillis()
            }]
        })
    );
});

test("Student cannot increase bookedCount without booking", async () => {
    const { updateDoc } = require("firebase/firestore");

    const db = testEnv.authenticatedContext(
        "test-student-unauthorized-counter"
    ).firestore();

    const eventRef = doc(
        db,
        "events",
        "security-test-event"
    );

    const eventSnapshot = await assertSucceeds(
        getDoc(eventRef)
    );

    const currentCount = eventSnapshot.data().bookedCount;

    // This must be rejected because no booking is created.
    await assertFails(
        updateDoc(eventRef, {
            bookedCount: currentCount + 1
        })
    );
});



async function testBlockedBooking({ eventId, uid, full }) {
    const { writeBatch, serverTimestamp } =
        require("firebase/firestore");

    const now = Date.now();
    const startTime = new Date(now + 2 * 60 * 60 * 1000);
    const endTime = new Date(now + 3 * 60 * 60 * 1000);

    const bookingCutoff = full
        ? new Date(startTime.getTime() - 15 * 60 * 1000)
        : new Date(now - 5 * 60 * 1000);

    // Prepare isolated test data.
    await testEnv.withSecurityRulesDisabled(async (context) => {
        await setDoc(
            doc(context.firestore(), "events", eventId),
            {
                title: "Security Boundary Test",
                status: "approved",
                capacity: 1,
                bookedCount: full ? 1 : 0,
                startTime,
                endTime,
                bookingCutoff
            }
        );
    });

    const db = testEnv.authenticatedContext(uid).firestore();

    const eventRef = doc(db, "events", eventId);
    const bookingRef = doc(db, "events", eventId, "bookings", uid);
    const scheduleRef = doc(db, "bookingSchedules", uid);

    const batch = writeBatch(db);

    // Booking document
    batch.set(bookingRef, {
        userId: uid,
        studentName: "Test Student",
        maskedId: "203***11",
        eventTitle: "Security Boundary Test",
        eventStart: startTime,
        eventEnd: endTime,
        status: "confirmed",
        bookedAt: serverTimestamp(),
        cancelledAt: null,
        slotHashes: []
    });

    // Student schedule
    batch.set(scheduleRef, {
        userId: uid,
        confirmedEvents: [{
            eventId,
            startTimeMillis: startTime.getTime(),
            endTimeMillis: endTime.getTime()
        }]
    });

    // Increase booking count
    batch.update(eventRef, {
        bookedCount: full ? 2 : 1
    });

    // Security rules must reject the complete batch.
    await assertFails(batch.commit());

    // Verify that the rejected batch wrote nothing.
    const eventSnapshot =
        await assertSucceeds(getDoc(eventRef));
    const bookingSnapshot =
        await assertSucceeds(getDoc(bookingRef));
    const scheduleSnapshot =
        await assertSucceeds(getDoc(scheduleRef));

    assert.equal(
        eventSnapshot.data().bookedCount,
        full ? 1 : 0
    );
    assert.equal(bookingSnapshot.exists(), false);
    assert.equal(scheduleSnapshot.exists(), false);
}

test("Full event rejects over-capacity booking", async () => {
    await testBlockedBooking({
        eventId: "security-full-event",
        uid: "test-student-full",
        full: true
    });
});

test("Expired cutoff rejects booking", async () => {
    await testBlockedBooking({
        eventId: "security-cutoff-event",
        uid: "test-student-expired",
        full: false
    });
});
