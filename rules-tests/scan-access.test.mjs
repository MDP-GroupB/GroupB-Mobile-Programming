// Who may scan and see an event's team, and who may manage it.
// Allowed to scan: the event manager, the club president and VP, and invited team members.
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import {
  collection, collectionGroup, deleteDoc, doc, getDoc, getDocs, query, serverTimestamp, setDoc, updateDoc, where,
} from 'firebase/firestore';
import { as, EVENT, seed, startEnv } from './setup.mjs';
import { qrRecord } from './records.mjs';

let env;
let times;
before(async () => { env = await startEnv(); });
beforeEach(async () => { times = await seed(env); });
after(async () => { await env.cleanup(); });

const team = (db, event = EVENT) => collection(db, `events/${event}/team`);
const bookings = (db) => collection(db, `events/${EVENT}/bookings`);
const attendance = (db, uid = 'student1') => doc(db, `events/${EVENT}/attendance/${uid}`);
const member = (uid) => ({
  email: `${uid}@example.com`, name: uid, maskedId: '203***22',
  canScan: true, canReview: false, addedBy: 'manager', addedAt: serverTimestamp(),
});
const draft = (uid) => ({
  clubId: 'robotics-club', clubName: 'Robotics Club', createdBy: uid, title: 'New event',
  bookedCount: 0, status: 'draft', createdAt: serverTimestamp(),
});

// Allowed to scan
for (const who of ['manager', 'president', 'vp', 'committee']) {
  test(`allowed: ${who} can read the event team`, async () => {
    await assertSucceeds(getDocs(team(as(env, who))));
  });
  test(`allowed: ${who} can read the event's bookings (Prepare scanner)`, async () => {
    await assertSucceeds(getDocs(bookings(as(env, who))));
  });
  test(`allowed: ${who} can save a correct attendance record`, async () => {
    await assertSucceeds(setDoc(attendance(as(env, who)), qrRecord(times, who)));
  });
}

// Not allowed to scan
for (const who of ['student1', 'manager2']) {
  test(`denied: ${who} cannot read the event team`, async () => {
    await assertFails(getDocs(team(as(env, who))));
  });
  test(`denied: ${who} cannot read the event's bookings`, async () => {
    await assertFails(getDocs(bookings(as(env, who))));
  });
  test(`denied: ${who} cannot save an attendance record`, async () => {
    await assertFails(setDoc(attendance(as(env, who)), qrRecord(times, who)));
  });
}

test("denied: the robotics president cannot scan another club's event", async () => {
  await env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), 'events/chess-event-1'), {
    clubId: 'chess-club', clubName: 'Chess Club', title: 'Chess night', status: 'approved',
    startTime: times.start, endTime: times.end, points: 1,
  }));
  await assertFails(getDocs(team(as(env, 'president'), 'chess-event-1')));
});

// The president and VP can scan and review, but not manage proposals or the team
for (const who of ['president', 'vp']) {
  test(`denied: ${who} cannot create a proposal`, async () => {
    await assertFails(setDoc(doc(as(env, who), 'events/new-proposal'), draft(who)));
  });
  test(`denied: ${who} cannot edit the approved event`, async () => {
    await assertFails(updateDoc(doc(as(env, who), `events/${EVENT}`), { title: 'Changed' }));
  });
  test(`denied: ${who} cannot add a team member`, async () => {
    await assertFails(setDoc(doc(as(env, who), `events/${EVENT}/team/student2@example.com`), member('student2')));
  });
  test(`denied: ${who} cannot change a team member's review permission`, async () => {
    await assertFails(updateDoc(doc(as(env, who), `events/${EVENT}/team/committee@example.com`), { canReview: true }));
  });
  test(`denied: ${who} cannot remove a team member`, async () => {
    await assertFails(deleteDoc(doc(as(env, who), `events/${EVENT}/team/committee@example.com`)));
  });
}

// The event manager manages proposals and the team (C1, C3)
test('allowed: the event manager can create a proposal draft', async () => {
  await assertSucceeds(setDoc(doc(as(env, 'manager'), 'events/new-proposal'), draft('manager')));
});
test('allowed: the event manager can add a team member by email', async () => {
  await assertSucceeds(setDoc(doc(as(env, 'manager'), `events/${EVENT}/team/student2@example.com`), member('student2')));
});
test("denied: another club's manager cannot add to this event's team", async () => {
  await assertFails(setDoc(doc(as(env, 'manager2'), `events/${EVENT}/team/student2@example.com`), member('student2')));
});
test('allowed: the event manager can toggle canReview on a team member', async () => {
  await assertSucceeds(updateDoc(doc(as(env, 'manager'), `events/${EVENT}/team/committee@example.com`), { canReview: true }));
});
test('denied: updating a team member cannot alter fields other than canReview', async () => {
  await assertFails(updateDoc(doc(as(env, 'manager'), `events/${EVENT}/team/committee@example.com`), { canReview: true, name: 'Spoofed' }));
});
test('denied: creating a team member cannot forge addedBy', async () => {
  await assertFails(setDoc(doc(as(env, 'manager'), `events/${EVENT}/team/student2@example.com`), { ...member('student2'), addedBy: 'admin' }));
});

// Unimplemented subcollections remain closed by default
for (const sub of ['waitlist', 'revisions']) {
  test(`denied: signed-in user cannot write to events/${EVENT}/${sub}`, async () => {
    await assertFails(setDoc(doc(as(env, 'student1'), `events/${EVENT}/${sub}/doc1`), { spam: true }));
  });
  test(`denied: signed-in user cannot read events/${EVENT}/${sub}`, async () => {
    await assertFails(getDoc(doc(as(env, 'student1'), `events/${EVENT}/${sub}/doc1`)));
  });
}

// Home: "am I on any event team?"
test('allowed: a team member can find their own team entries (Home)', async () => {
  const db = as(env, 'committee');
  await assertSucceeds(getDocs(query(collectionGroup(db, 'team'), where('email', '==', 'committee@example.com'))));
});
test("denied: a student cannot look up someone else's team entries", async () => {
  const db = as(env, 'student1');
  await assertFails(getDocs(query(collectionGroup(db, 'team'), where('email', '==', 'committee@example.com'))));
});

test('allowed: a student can read their own booking', async () => {
  await assertSucceeds(getDoc(doc(as(env, 'student1'), `events/${EVENT}/bookings/student1`)));
});