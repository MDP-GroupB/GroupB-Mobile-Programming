// C10: reviewing attendance records that wait for review, and who may read records.
// Reviewers: the event manager, the president and VP, and team members with Can review (reviewer@).
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { collection, doc, getDoc, getDocs, serverTimestamp, setDoc, Timestamp, updateDoc } from 'firebase/firestore';
import { as, EVENT, seed, startEnv } from './setup.mjs';

let env;
const PATH = `events/${EVENT}/attendance/student1`;

before(async () => { env = await startEnv(); });
beforeEach(async () => {
  const times = await seed(env);
  // A manual entry for student1, waiting for review (written with the rules off).
  await env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), PATH), {
    userId: 'student1', studentName: 'Student One', maskedId: '203***11',
    method: 'manual', reason: 'Phone battery died', idCheckMethod: 'Student card checked',
    scannedAt: Timestamp.now(), uploadedAt: Timestamp.now(), scannedBy: 'committee',
    points: 2, eventEnd: times.end, status: 'needs_review',
  }));
});
after(async () => { await env.cleanup(); });

const confirm = (uid) => ({ status: 'verified', reviewedBy: uid, reviewedAt: serverTimestamp() });
const reject = (uid, rejectReason) => ({ status: 'rejected', rejectReason, reviewedBy: uid, reviewedAt: serverTimestamp() });

test('allowed: a team member with Can review confirms a record', async () => {
  await assertSucceeds(updateDoc(doc(as(env, 'reviewer'), PATH), confirm('reviewer')));
});
test('allowed: the president rejects a record with a reason', async () => {
  await assertSucceeds(updateDoc(doc(as(env, 'president'), PATH), reject('president', 'Not seen at the event')));
});
test('allowed: the event manager confirms a record', async () => {
  await assertSucceeds(updateDoc(doc(as(env, 'manager'), PATH), confirm('manager')));
});
test('denied: a team member without Can review cannot review', async () => {
  await assertFails(updateDoc(doc(as(env, 'committee'), PATH), confirm('committee')));
});
test('denied: a student cannot review their own record', async () => {
  await assertFails(updateDoc(doc(as(env, 'student1'), PATH), confirm('student1')));
});
test('denied: a rejection without a reason is refused', async () => {
  await assertFails(updateDoc(doc(as(env, 'reviewer'), PATH), reject('reviewer', '')));
});
test('denied: a confirmed record cannot carry a reject reason', async () => {
  await assertFails(updateDoc(doc(as(env, 'reviewer'), PATH), { ...confirm('reviewer'), rejectReason: 'x' }));
});
test('denied: a reviewer cannot change the points', async () => {
  await assertFails(updateDoc(doc(as(env, 'reviewer'), PATH), { ...confirm('reviewer'), points: 999 }));
});
test('denied: a record already reviewed cannot be reviewed again', async () => {
  await assertSucceeds(updateDoc(doc(as(env, 'reviewer'), PATH), confirm('reviewer')));
  await assertFails(updateDoc(doc(as(env, 'reviewer'), PATH), reject('reviewer', 'Changed my mind')));
});

test('allowed: a student reads their own attendance record', async () => {
  await assertSucceeds(getDoc(doc(as(env, 'student1'), PATH)));
});
test("denied: a student cannot read another student's record", async () => {
  await assertFails(getDoc(doc(as(env, 'student2'), PATH)));
});
test('allowed: a reviewer reads the record', async () => {
  await assertSucceeds(getDoc(doc(as(env, 'reviewer'), PATH)));
});
test('allowed: a scanner can open one record, to tell a duplicate from a rejection (PR #18)', async () => {
  await assertSucceeds(getDoc(doc(as(env, 'committee'), PATH)));
});
test('denied: a team member without Can review cannot list all the records', async () => {
  await assertFails(getDocs(collection(as(env, 'committee'), `events/${EVENT}/attendance`)));
});
test("denied: another club's manager cannot open a record at this event", async () => {
  await assertFails(getDoc(doc(as(env, 'manager2'), PATH)));
});