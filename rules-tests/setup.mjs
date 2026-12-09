// Shared set-up for the Firestore rules tests (Area A).
// Every test starts from the same small copy of the README test data, written with the
// rules switched off, then signs in as one test account and tries one thing.
import { initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { doc, setDoc, Timestamp } from 'firebase/firestore';
import { createHash, createHmac } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const rules = readFileSync(fileURLToPath(new URL('../firestore.rules', import.meta.url)), 'utf8');

export const EVENT = 'test-event-1';
export const TEST_SEED = 'scpd-test-seed-2026';

/** Starts the rules test environment against the local Firestore emulator (never the real project). */
export function startEnv() {
  return initializeTestEnvironment({
    projectId: 'demo-scpd',
    firestore: { rules, host: '127.0.0.1', port: 8085 },
  });
}

/** The same code as CodeGenerator.generateSlotCode: HMAC-SHA256(seed, "eventId|uid|slot") as lowercase hex. */
export function slotCode(uid, slot, eventId = EVENT, seed = TEST_SEED) {
  return createHmac('sha256', seed).update(`${eventId}|${uid}|${slot}`).digest('hex');
}

/** The same as CodeGenerator.generateSlotHashes: SHA-256 of each slot's code, 120 of them. */
export function slotHashes(uid, eventId = EVENT, seed = TEST_SEED) {
  return Array.from({ length: 120 }, (_, slot) =>
    createHash('sha256').update(slotCode(uid, slot, eventId, seed)).digest('hex'));
}

/** Signs in as a test account. The uid is the email's name, e.g. 'manager' is manager@example.com. */
export const as = (env, uid) => env.authenticatedContext(uid, { email: `${uid}@example.com` }).firestore();

/**
 * Clears the emulator and writes the test data. The event starts `startInMinutes` from now,
 * so by default check-in (T-10 to T+30 min) is open while the tests run.
 * Returns the times the attendance tests need.
 */
export async function seed(env, { startInMinutes = 5 } = {}) {
  await env.clearFirestore();
  const startMillis = Date.now() + startInMinutes * 60_000;
  const start = Timestamp.fromMillis(startMillis);
  const end = Timestamp.fromMillis(startMillis + 2 * 60 * 60_000);

  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const put = (path, data) => setDoc(doc(db, path), data);

    // Accounts (users/{uid}): managers have managedClubId, everyone else is a plain student.
    await put('users/manager', { name: 'Club Manager', email: 'manager@example.com', maskedId: '203***33', role: 'student', managedClubId: 'robotics-club' });
    await put('users/manager2', { name: 'Manager Two', email: 'manager2@example.com', maskedId: '203***88', role: 'student', managedClubId: 'chess-club' });
    for (const uid of ['president', 'vp', 'committee', 'reviewer', 'student1', 'student2']) {
      await put(`users/${uid}`, { name: uid, email: `${uid}@example.com`, maskedId: '203***11', role: 'student' });
    }

    // Clubs: the robotics club's president and vice-president can scan and review automatically.
    await put('clubs/robotics-club', { name: 'Robotics Club', officerEmails: ['president@example.com', 'vp@example.com'] });
    await put('clubs/chess-club', { name: 'Chess Club', officerEmails: [] });

    // One approved robotics event, worth 2 points.
    await put(`events/${EVENT}`, {
      clubId: 'robotics-club', clubName: 'Robotics Club', title: 'Intro to Robotics Workshop',
      status: 'approved', startTime: start, endTime: end, points: 2, capacity: 30, bookedCount: 1,
    });

    // Its team: committee@ can scan; reviewer@ can scan and review.
    await put(`events/${EVENT}/team/committee@example.com`, { email: 'committee@example.com', name: 'Committee Member', maskedId: '203***44', canScan: true, canReview: false, addedBy: 'manager' });
    await put(`events/${EVENT}/team/reviewer@example.com`, { email: 'reviewer@example.com', name: 'Club Reviewer', maskedId: '203***55', canScan: true, canReview: true, addedBy: 'manager' });
    await put('bookingSchedules/student1', {
  userId: 'student1',
  confirmedEvents: [{
    eventId: EVENT,
    startTimeMillis: startMillis,
    endTimeMillis: startMillis + 2 * 60 * 60_000
  }]
});

    // student1 has a confirmed booking with real hashes (from TEST_SEED); student2 has none.
    await put(`events/${EVENT}/bookings/student1`, {
      userId: 'student1', studentName: 'Student One', maskedId: '203***11', eventTitle: 'Intro to Robotics Workshop',
      eventStart: start, eventEnd: end, status: 'confirmed', slotHashes: slotHashes('student1'),
    });
  });

  return { startMillis, opensMillis: startMillis - 10 * 60_000, start, end };
}