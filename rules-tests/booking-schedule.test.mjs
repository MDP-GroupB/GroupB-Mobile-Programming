// Atomic booking schedule, cancellation, and rebooking Security Rules tests
// (merged from the former standalone emulator-tests suite into rules-tests).
import { after, before, test } from 'node:test';
import assert from 'node:assert/strict';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import {
  doc,
  getDoc,
  serverTimestamp,
  setDoc,
  updateDoc,
  writeBatch,
} from 'firebase/firestore';
import { startEnv } from './setup.mjs';

let testEnv;

const dummySlotHashes = () =>
  Array.from({ length: 120 }, (_, i) => i.toString(16).padStart(64, '0'));

before(async () => {
  testEnv = await startEnv();
  await testEnv.clearFirestore();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();

    await setDoc(doc(db, 'bookingSchedules', 'test-student-1'), {
      userId: 'test-student-1',
      confirmedEvents: [],
    });

    await setDoc(doc(db, 'users', 'test-student-1'), {
      name: 'Student One',
      maskedId: '203***11',
    });

    await setDoc(doc(db, 'users', 'test-student-new'), {
      name: 'New Student',
      maskedId: '204***22',
    });

    const startTime = new Date(Date.now() + 2 * 60 * 60 * 1000);
    const endTime = new Date(startTime.getTime() + 60 * 60 * 1000);
    const bookingCutoff = new Date(startTime.getTime() - 15 * 60 * 1000);

    await setDoc(doc(db, 'events', 'security-test-event'), {
      title: 'Security Test Event',
      status: 'approved',
      capacity: 30,
      bookedCount: 0,
      startTime,
      endTime,
      bookingCutoff,
    });
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

test('Student can read their own schedule', async () => {
  const db = testEnv.authenticatedContext('test-student-1').firestore();
  const result = await assertSucceeds(getDoc(doc(db, 'bookingSchedules', 'test-student-1')));
  assert.equal(result.data().userId, 'test-student-1');
});

test('Student cannot read another schedule', async () => {
  const db = testEnv.authenticatedContext('test-student-2').firestore();
  await assertFails(getDoc(doc(db, 'bookingSchedules', 'test-student-1')));
});

test('Unauthenticated user cannot read schedule', async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(getDoc(doc(db, 'bookingSchedules', 'test-student-1')));
});

test('Student cannot modify schedule directly', async () => {
  const db = testEnv.authenticatedContext('test-student-1').firestore();
  await assertFails(
    setDoc(doc(db, 'bookingSchedules', 'test-student-1'), {
      userId: 'test-student-1',
      confirmedEvents: [],
    }),
  );
});

test('Student cannot create booking without atomic updates', async () => {
  const db = testEnv.authenticatedContext('test-student-1').firestore();
  const bookingRef = doc(db, 'events', 'security-test-event', 'bookings', 'test-student-1');
  await assertFails(
    setDoc(bookingRef, {
      userId: 'test-student-1',
      studentName: 'Student One',
      maskedId: '203***11',
      status: 'confirmed',
      eventTitle: 'Unauthorized booking',
    }),
  );
});

test('Valid booking updates all three documents atomically', async () => {
  const uid = 'test-student-1';
  const eventId = 'security-test-event';
  const db = testEnv.authenticatedContext(uid).firestore();

  const eventRef = doc(db, 'events', eventId);
  const bookingRef = doc(db, 'events', eventId, 'bookings', uid);
  const scheduleRef = doc(db, 'bookingSchedules', uid);

  const event = (await assertSucceeds(getDoc(eventRef))).data();
  const batch = writeBatch(db);

  batch.set(bookingRef, {
    userId: uid,
    studentName: 'Student One',
    maskedId: '203***11',
    eventTitle: event.title,
    eventStart: event.startTime,
    eventEnd: event.endTime,
    status: 'confirmed',
    bookedAt: serverTimestamp(),
    cancelledAt: null,
    slotHashes: dummySlotHashes(),
  });

  batch.set(scheduleRef, {
    userId: uid,
    confirmedEvents: [{
      eventId,
      startTimeMillis: event.startTime.toMillis(),
      endTimeMillis: event.endTime.toMillis(),
    }],
  });

  batch.update(eventRef, { bookedCount: event.bookedCount + 1 });

  await assertSucceeds(batch.commit());
});

test('First-time student can create booking schedule atomically', async () => {
  const uid = 'test-student-new';
  const eventId = 'security-test-event';
  const db = testEnv.authenticatedContext(uid).firestore();

  const eventRef = doc(db, 'events', eventId);
  const bookingRef = doc(db, 'events', eventId, 'bookings', uid);
  const scheduleRef = doc(db, 'bookingSchedules', uid);

  const event = (await assertSucceeds(getDoc(eventRef))).data();
  const existing = await assertSucceeds(getDoc(scheduleRef));
  assert.equal(existing.exists(), false);

  const batch = writeBatch(db);

  batch.set(bookingRef, {
    userId: uid,
    studentName: 'New Student',
    maskedId: '204***22',
    eventTitle: event.title,
    eventStart: event.startTime,
    eventEnd: event.endTime,
    status: 'confirmed',
    bookedAt: serverTimestamp(),
    cancelledAt: null,
    slotHashes: dummySlotHashes(),
  });

  batch.set(scheduleRef, {
    userId: uid,
    confirmedEvents: [{
      eventId,
      startTimeMillis: event.startTime.toMillis(),
      endTimeMillis: event.endTime.toMillis(),
    }],
  });

  batch.update(eventRef, { bookedCount: event.bookedCount + 1 });

  await assertSucceeds(batch.commit());

  const result = await assertSucceeds(getDoc(scheduleRef));
  assert.equal(result.exists(), true);
  assert.equal(result.data().confirmedEvents.length, 1);
});

test('Student cannot create schedule without booking transaction', async () => {
  const uid = 'test-student-invalid';
  const db = testEnv.authenticatedContext(uid).firestore();
  const event = (await assertSucceeds(getDoc(doc(db, 'events', 'security-test-event')))).data();

  await assertFails(
    setDoc(doc(db, 'bookingSchedules', uid), {
      userId: uid,
      confirmedEvents: [{
        eventId: 'security-test-event',
        startTimeMillis: event.startTime.toMillis(),
        endTimeMillis: event.endTime.toMillis(),
      }],
    }),
  );
});

test('Student cannot increase bookedCount without booking', async () => {
  const db = testEnv.authenticatedContext('test-student-unauthorized-counter').firestore();
  const eventRef = doc(db, 'events', 'security-test-event');
  const currentCount = (await assertSucceeds(getDoc(eventRef))).data().bookedCount;

  await assertFails(updateDoc(eventRef, { bookedCount: currentCount + 1 }));
});

async function testBlockedBooking({ eventId, uid, full }) {
  const now = Date.now();
  // For the expired-cutoff case, start in 10 min so the T-15 cutoff passed 5 min ago.
  const startTime = full
    ? new Date(now + 2 * 60 * 60 * 1000)
    : new Date(now + 10 * 60 * 1000);
  const endTime = new Date(startTime.getTime() + 60 * 60 * 1000);
  const bookingCutoff = new Date(startTime.getTime() - 15 * 60 * 1000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await setDoc(doc(adminDb, 'users', uid), {
      name: 'Test Student',
      maskedId: '203***11',
    });
    await setDoc(doc(adminDb, 'events', eventId), {
      title: 'Security Boundary Test',
      status: 'approved',
      capacity: 1,
      bookedCount: full ? 1 : 0,
      startTime,
      endTime,
      bookingCutoff,
    });
  });

  const db = testEnv.authenticatedContext(uid).firestore();
  const eventRef = doc(db, 'events', eventId);
  const bookingRef = doc(db, 'events', eventId, 'bookings', uid);
  const scheduleRef = doc(db, 'bookingSchedules', uid);

  const batch = writeBatch(db);
  batch.set(bookingRef, {
    userId: uid,
    studentName: 'Test Student',
    maskedId: '203***11',
    eventTitle: 'Security Boundary Test',
    eventStart: startTime,
    eventEnd: endTime,
    status: 'confirmed',
    bookedAt: serverTimestamp(),
    cancelledAt: null,
    slotHashes: dummySlotHashes(),
  });
  batch.set(scheduleRef, {
    userId: uid,
    confirmedEvents: [{
      eventId,
      startTimeMillis: startTime.getTime(),
      endTimeMillis: endTime.getTime(),
    }],
  });
  batch.update(eventRef, { bookedCount: full ? 2 : 1 });

  await assertFails(batch.commit());

  const eventSnapshot = await assertSucceeds(getDoc(eventRef));
  const bookingSnapshot = await assertSucceeds(getDoc(bookingRef));
  const scheduleSnapshot = await assertSucceeds(getDoc(scheduleRef));

  assert.equal(eventSnapshot.data().bookedCount, full ? 1 : 0);
  assert.equal(bookingSnapshot.exists(), false);
  assert.equal(scheduleSnapshot.exists(), false);
}

test('Full event rejects over-capacity booking', async () => {
  await testBlockedBooking({
    eventId: 'security-full-event',
    uid: 'test-student-full',
    full: true,
  });
});

test('Expired cutoff rejects booking', async () => {
  await testBlockedBooking({
    eventId: 'security-cutoff-event',
    uid: 'test-student-expired',
    full: false,
  });
});

test('Student can cancel their booking atomically', async () => {
  const uid = 'test-student-cancel';
  const eventId = 'cancel-test-event';
  const start = new Date(Date.now() + 2 * 60 * 60 * 1000);
  const end = new Date(start.getTime() + 60 * 60 * 1000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await setDoc(doc(adminDb, 'events', eventId), {
      title: 'Cancellation Test',
      status: 'approved',
      capacity: 30,
      bookedCount: 1,
      startTime: start,
      endTime: end,
      bookingCutoff: new Date(start.getTime() - 900000),
    });
    await setDoc(doc(adminDb, 'events', eventId, 'bookings', uid), {
      userId: uid,
      status: 'confirmed',
      eventStart: start,
      eventEnd: end,
      cancelledAt: null,
    });
    await setDoc(doc(adminDb, 'bookingSchedules', uid), {
      userId: uid,
      confirmedEvents: [{
        eventId,
        startTimeMillis: start.getTime(),
        endTimeMillis: end.getTime(),
      }],
    });
  });

  const db = testEnv.authenticatedContext(uid).firestore();
  const eventRef = doc(db, 'events', eventId);
  const bookingRef = doc(db, 'events', eventId, 'bookings', uid);
  const scheduleRef = doc(db, 'bookingSchedules', uid);

  const batch = writeBatch(db);
  batch.update(bookingRef, { status: 'cancelled', cancelledAt: serverTimestamp() });
  batch.update(scheduleRef, { confirmedEvents: [] });
  batch.update(eventRef, { bookedCount: 0 });

  await assertSucceeds(batch.commit());

  const event = await assertSucceeds(getDoc(eventRef));
  const booking = await assertSucceeds(getDoc(bookingRef));
  const schedule = await assertSucceeds(getDoc(scheduleRef));

  assert.equal(event.data().bookedCount, 0);
  assert.equal(booking.data().status, 'cancelled');
  assert.equal(schedule.data().confirmedEvents.length, 0);
});

test('Student cannot cancel without atomic updates', async () => {
  const uid = 'test-student-invalid-cancel';
  const eventId = 'invalid-cancel-event';
  const start = new Date(Date.now() + 2 * 60 * 60 * 1000);
  const end = new Date(start.getTime() + 60 * 60 * 1000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await setDoc(doc(adminDb, 'events', eventId), {
      title: 'Invalid Cancellation Test',
      status: 'approved',
      capacity: 30,
      bookedCount: 1,
      startTime: start,
      endTime: end,
      bookingCutoff: new Date(start.getTime() - 900000),
    });
    await setDoc(doc(adminDb, 'events', eventId, 'bookings', uid), {
      userId: uid,
      status: 'confirmed',
      eventStart: start,
      eventEnd: end,
      cancelledAt: null,
    });
    await setDoc(doc(adminDb, 'bookingSchedules', uid), {
      userId: uid,
      confirmedEvents: [{
        eventId,
        startTimeMillis: start.getTime(),
        endTimeMillis: end.getTime(),
      }],
    });
  });

  const db = testEnv.authenticatedContext(uid).firestore();
  await assertFails(
    updateDoc(doc(db, 'events', eventId, 'bookings', uid), {
      status: 'cancelled',
      cancelledAt: serverTimestamp(),
    }),
  );
});

test('Expired cancellation deadline rejects cancellation', async () => {
  const uid = 'test-student-expired-cancel';
  const eventId = 'expired-cancel-event';
  const start = new Date(Date.now() + 5 * 60 * 1000);
  const end = new Date(start.getTime() + 60 * 60 * 1000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await setDoc(doc(adminDb, 'events', eventId), {
      title: 'Expired Cancellation Test',
      status: 'approved',
      capacity: 30,
      bookedCount: 1,
      startTime: start,
      endTime: end,
      bookingCutoff: new Date(start.getTime() - 900000),
    });
    await setDoc(doc(adminDb, 'events', eventId, 'bookings', uid), {
      userId: uid,
      status: 'confirmed',
      eventStart: start,
      eventEnd: end,
      cancelledAt: null,
    });
    await setDoc(doc(adminDb, 'bookingSchedules', uid), {
      userId: uid,
      confirmedEvents: [{
        eventId,
        startTimeMillis: start.getTime(),
        endTimeMillis: end.getTime(),
      }],
    });
  });

  const db = testEnv.authenticatedContext(uid).firestore();
  const batch = writeBatch(db);
  batch.update(doc(db, 'events', eventId, 'bookings', uid), { status: 'cancelled', cancelledAt: serverTimestamp() });
  batch.update(doc(db, 'bookingSchedules', uid), { confirmedEvents: [] });
  batch.update(doc(db, 'events', eventId), { bookedCount: 0 });

  await assertFails(batch.commit());
});

test("Student cannot cancel another student's booking", async () => {
  const ownerUid = 'test-booking-owner';
  const attackerUid = 'test-booking-attacker';
  const eventId = 'unauthorized-cancel-event';
  const start = new Date(Date.now() + 2 * 60 * 60 * 1000);
  const end = new Date(start.getTime() + 60 * 60 * 1000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await setDoc(doc(adminDb, 'events', eventId), {
      title: 'Unauthorized Cancellation Test',
      status: 'approved',
      capacity: 30,
      bookedCount: 1,
      startTime: start,
      endTime: end,
      bookingCutoff: new Date(start.getTime() - 900000),
    });
    await setDoc(doc(adminDb, 'events', eventId, 'bookings', ownerUid), {
      userId: ownerUid,
      status: 'confirmed',
      eventStart: start,
      eventEnd: end,
      cancelledAt: null,
    });
    await setDoc(doc(adminDb, 'bookingSchedules', ownerUid), {
      userId: ownerUid,
      confirmedEvents: [{
        eventId,
        startTimeMillis: start.getTime(),
        endTimeMillis: end.getTime(),
      }],
    });
  });

  const db = testEnv.authenticatedContext(attackerUid).firestore();
  const batch = writeBatch(db);
  batch.update(doc(db, 'events', eventId, 'bookings', ownerUid), { status: 'cancelled', cancelledAt: serverTimestamp() });
  batch.update(doc(db, 'bookingSchedules', ownerUid), { confirmedEvents: [] });
  batch.update(doc(db, 'events', eventId), { bookedCount: 0 });

  await assertFails(batch.commit());

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    const booking = await getDoc(doc(adminDb, 'events', eventId, 'bookings', ownerUid));
    const event = await getDoc(doc(adminDb, 'events', eventId));
    const schedule = await getDoc(doc(adminDb, 'bookingSchedules', ownerUid));

    assert.equal(booking.data().status, 'confirmed');
    assert.equal(event.data().bookedCount, 1);
    assert.equal(schedule.data().confirmedEvents.length, 1);
  });
});

test('Student cannot cancel the same booking twice', async () => {
  const uid = 'test-student-double-cancel';
  const eventId = 'double-cancel-event';
  const start = new Date(Date.now() + 2 * 60 * 60 * 1000);
  const end = new Date(start.getTime() + 60 * 60 * 1000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await setDoc(doc(db, 'events', eventId), {
      title: 'Double Cancellation Test',
      status: 'approved',
      capacity: 30,
      bookedCount: 2,
      startTime: start,
      endTime: end,
      bookingCutoff: new Date(start.getTime() - 900000),
    });
    await setDoc(doc(db, 'events', eventId, 'bookings', uid), {
      userId: uid,
      status: 'confirmed',
      eventStart: start,
      eventEnd: end,
      cancelledAt: null,
    });
    await setDoc(doc(db, 'bookingSchedules', uid), {
      userId: uid,
      confirmedEvents: [{
        eventId,
        startTimeMillis: start.getTime(),
        endTimeMillis: end.getTime(),
      }],
    });
  });

  const db = testEnv.authenticatedContext(uid).firestore();
  const eventRef = doc(db, 'events', eventId);
  const bookingRef = doc(db, 'events', eventId, 'bookings', uid);
  const scheduleRef = doc(db, 'bookingSchedules', uid);

  const firstBatch = writeBatch(db);
  firstBatch.update(bookingRef, { status: 'cancelled', cancelledAt: serverTimestamp() });
  firstBatch.update(scheduleRef, { confirmedEvents: [] });
  firstBatch.update(eventRef, { bookedCount: 1 });
  await assertSucceeds(firstBatch.commit());

  const secondBatch = writeBatch(db);
  secondBatch.update(bookingRef, { status: 'cancelled', cancelledAt: serverTimestamp() });
  secondBatch.update(scheduleRef, { confirmedEvents: [] });
  secondBatch.update(eventRef, { bookedCount: 0 });
  await assertFails(secondBatch.commit());

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    const event = await getDoc(doc(adminDb, 'events', eventId));
    const booking = await getDoc(doc(adminDb, 'events', eventId, 'bookings', uid));
    const schedule = await getDoc(doc(adminDb, 'bookingSchedules', uid));

    assert.equal(event.data().bookedCount, 1);
    assert.equal(booking.data().status, 'cancelled');
    assert.equal(schedule.data().confirmedEvents.length, 0);
  });
});

async function seedRebookingFixture(uid, eventId, status = 'cancelled') {
  const now = Date.now();
  const start = new Date(now + 48 * 60 * 60 * 1000);
  const end = new Date(start.getTime() + 60 * 60 * 1000);
  const entry = {
    eventId,
    startTimeMillis: start.getTime(),
    endTimeMillis: end.getTime(),
  };

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await setDoc(doc(db, 'users', uid), { name: 'Test Student', maskedId: '****0001' });
    await setDoc(doc(db, 'events', eventId), {
      title: 'Rebooking Rules Test',
      status: 'approved',
      capacity: 30,
      bookedCount: status === 'confirmed' ? 1 : 0,
      startTime: start,
      endTime: end,
      bookingCutoff: new Date(start.getTime() - 3600000),
    });
    await setDoc(doc(db, 'events', eventId, 'bookings', uid), {
      userId: uid,
      studentName: 'Test Student',
      maskedId: '****0001',
      eventTitle: 'Rebooking Rules Test',
      eventStart: start,
      eventEnd: end,
      status,
      bookedAt: new Date(now - 60000),
      cancelledAt: status === 'cancelled' ? new Date(now - 30000) : null,
      slotHashes: [],
    });
    await setDoc(doc(db, 'bookingSchedules', uid), {
      userId: uid,
      confirmedEvents: status === 'confirmed' ? [entry] : [],
    });
  });

  return { uid, eventId, status, entry };
}

function makeRebookingBatch(db, fixture, includeSchedule = true) {
  const { uid, eventId, status, entry } = fixture;
  const eventRef = doc(db, 'events', eventId);
  const bookingRef = doc(db, 'events', eventId, 'bookings', uid);
  const scheduleRef = doc(db, 'bookingSchedules', uid);

  const batch = writeBatch(db);
  batch.set(bookingRef, {
    userId: uid,
    studentName: 'Test Student',
    maskedId: '****0001',
    eventTitle: 'Rebooking Rules Test',
    eventStart: new Date(entry.startTimeMillis),
    eventEnd: new Date(entry.endTimeMillis),
    status: 'confirmed',
    bookedAt: serverTimestamp(),
    cancelledAt: null,
    slotHashes: dummySlotHashes(),
  });

  if (includeSchedule) {
    batch.update(scheduleRef, {
      confirmedEvents: status === 'confirmed' ? [entry, entry] : [entry],
    });
  }

  batch.update(eventRef, { bookedCount: status === 'confirmed' ? 2 : 1 });
  return batch;
}

test('Rebooking: cancelled booking succeeds atomically', async () => {
  const uid = 'rebook-student-success';
  const eventId = 'rebook-success-event';
  const fixture = await seedRebookingFixture(uid, eventId);
  const db = testEnv.authenticatedContext(uid).firestore();

  await assertSucceeds(makeRebookingBatch(db, fixture).commit());

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    const event = await getDoc(doc(adminDb, 'events', eventId));
    const booking = await getDoc(doc(adminDb, 'events', eventId, 'bookings', uid));
    const schedule = await getDoc(doc(adminDb, 'bookingSchedules', uid));

    assert.equal(event.data().bookedCount, 1);
    assert.equal(booking.data().status, 'confirmed');
    assert.equal(booking.data().cancelledAt, null);
    assert.ok(booking.data().bookedAt);
    assert.equal(schedule.data().confirmedEvents.length, 1);
    assert.equal(schedule.data().confirmedEvents[0].eventId, eventId);
  });
});

test('Rebooking: duplicate confirmed booking is rejected', async () => {
  const uid = 'rebook-student-duplicate';
  const eventId = 'rebook-duplicate-event';
  const fixture = await seedRebookingFixture(uid, eventId, 'confirmed');
  const db = testEnv.authenticatedContext(uid).firestore();

  await assertFails(makeRebookingBatch(db, fixture).commit());
});

test('Rebooking: missing schedule update is rejected', async () => {
  const uid = 'rebook-student-incomplete';
  const eventId = 'rebook-incomplete-event';
  const fixture = await seedRebookingFixture(uid, eventId);
  const db = testEnv.authenticatedContext(uid).firestore();

  await assertFails(makeRebookingBatch(db, fixture, false).commit());
});

test('Rebooking: another student is rejected', async () => {
  const uid = 'rebook-student-owner';
  const eventId = 'rebook-owner-event';
  const fixture = await seedRebookingFixture(uid, eventId);
  const attackerDb = testEnv.authenticatedContext('rebook-student-attacker').firestore();

  await assertFails(makeRebookingBatch(attackerDb, fixture).commit());
});
