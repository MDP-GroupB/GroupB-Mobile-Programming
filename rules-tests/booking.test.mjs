// Booking rules (S3 to S6). A booking and the event's bookedCount always change together,
// only before the T-15 cut-off, never above capacity, with 120 slotHashes and the student's own name.
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import {
  arrayRemove,
  arrayUnion,
  doc,
  getDoc,
  increment,
  serverTimestamp,
  setDoc,
  updateDoc,
  writeBatch
} from 'firebase/firestore';
import { as, EVENT, seed, slotHashes, startEnv } from './setup.mjs';

let env;
let times;
before(async () => { env = await startEnv(); });
// The event starts in 2 hours, so the T-15 cut-off has not passed. student1 is already booked (count 1).
beforeEach(async () => { times = await seed(env, { startInMinutes: 120 }); });
after(async () => { await env.cleanup(); });

/** A booking exactly as the booking screen saves it. */
const newBooking = (uid, change = {}) => ({
  userId: uid, studentName: uid, maskedId: '203***11', eventTitle: 'Intro to Robotics Workshop',
  eventStart: times.start, eventEnd: times.end, status: 'confirmed',
  bookedAt: serverTimestamp(), cancelledAt: null, slotHashes: slotHashes(uid),
  ...change,
});

/** Books in one batch: the booking plus `countChange` on the event (normally +1). */
function book(uid, { change = {}, countChange = 1, bookingFor = uid } = {}) {
  const db = as(env, uid);
  const batch = writeBatch(db);
  batch.set(doc(db, `events/${EVENT}/bookings/${bookingFor}`), newBooking(bookingFor, change));
  if (countChange !== 0) batch.update(doc(db, `events/${EVENT}`), { bookedCount: increment(countChange) });

  const entry = {
    eventId: EVENT,
    startTimeMillis: times.start.toMillis(),
    endTimeMillis: times.end.toMillis()
  };

  const scheduleRef = doc(db, `bookingSchedules/${uid}`);

  if (uid === 'student1') {
    batch.update(scheduleRef, {
      confirmedEvents: arrayUnion(entry)
    });
  } else {
    batch.set(scheduleRef, {
      userId: uid,
      confirmedEvents: [entry]
    });
  }

  return batch.commit();
}

/** Cancels in one batch: status + cancelledAt, plus `countChange` on the event (normally -1). */
function cancel(uid, countChange = -1) {
  const db = as(env, uid);
  const batch = writeBatch(db);
  batch.update(doc(db, `events/${EVENT}/bookings/${uid}`), { status: 'cancelled', cancelledAt: serverTimestamp() });
  if (countChange !== 0) batch.update(doc(db, `events/${EVENT}`), { bookedCount: increment(countChange) });

  const entry = {
    eventId: EVENT,
    startTimeMillis: times.start.toMillis(),
    endTimeMillis: times.end.toMillis()
  };

  batch.update(doc(db, `bookingSchedules/${uid}`), {
    confirmedEvents: arrayRemove(entry)
  });

  return batch.commit();
}

const setCount = (n) => env.withSecurityRulesDisabled((ctx) => updateDoc(doc(ctx.firestore(), `events/${EVENT}`), { bookedCount: n }));

// The normal cases
test('allowed: a student books before the cut-off and the count goes up by one', async () => {
  await assertSucceeds(book('student2'));
});
test('allowed: a student cancels before the cut-off and the count goes down by one', async () => {
  await assertSucceeds(cancel('student1'));
});
test('allowed: a student can book again after cancelling', async () => {
  await assertSucceeds(cancel('student1'));
  await assertSucceeds(book('student1'));
});

// S4 / cut-off
test('denied: booking a full event (S4)', async () => {
  await setCount(30);   // capacity is 30
  await assertFails(book('student2'));
});
test('denied: booking after the T-15 cut-off', async () => {
  times = await seed(env, { startInMinutes: 10 });   // starts in 10 min: the cut-off was 5 min ago
  await assertFails(book('student2'));
});
test('denied: cancelling after the T-15 cut-off', async () => {
  times = await seed(env, { startInMinutes: 10 });
  await assertFails(cancel('student1'));
});

// The booking and the count must change together
test('denied: a booking without raising the count', async () => {
  await assertFails(book('student2', { countChange: 0 }));
});
test('denied: raising the count by two for one booking', async () => {
  await assertFails(book('student2', { countChange: 2 }));
});
test('denied: raising the count with no booking (filling the event with fake places)', async () => {
  await assertFails(updateDoc(doc(as(env, 'student2'), `events/${EVENT}`), { bookedCount: increment(1) }));
});
test('denied: cancelling without lowering the count', async () => {
  await assertFails(cancel('student1', 0));
});
test('denied: booking twice (already confirmed)', async () => {
  await assertFails(book('student1'));
});

// The booking itself must be true
test('denied: a booking without the 120 slot hashes (no pass could be checked)', async () => {
  await assertFails(book('student2', { change: { slotHashes: [] } }));
});
test("denied: booking under someone else's name", async () => {
  await assertFails(book('student2', { change: { studentName: 'Someone Else' } }));
});
test('denied: booking a place for another student', async () => {
  await assertFails(book('student2', { bookingFor: 'manager' }));
});
test('denied: a booking with wrong event times', async () => {
  await assertFails(book('student2', { change: { eventStart: times.end } }));
});

// bookingSchedules (clash check)

test('denied: a student cannot create a schedule without a booking transaction', async () => {
  await assertFails(
    setDoc(
      doc(as(env, 'student2'), 'bookingSchedules/student2'),
      {
        userId: 'student2',
        confirmedEvents: []
      }
    )
  );
});

test("denied: a student cannot read another student's booking schedule", async () => {
  await env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), 'bookingSchedules/student1'), { userId: 'student1', confirmedEvents: [] }));
  await assertFails(getDoc(doc(as(env, 'student2'), 'bookingSchedules/student1')));
});