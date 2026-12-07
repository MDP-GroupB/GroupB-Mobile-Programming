// The Part 1 cheating rows (report section 2.1), one test each, plus the checks on the record
// The scanner here is committee@, an invited team member.
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { doc, setDoc } from 'firebase/firestore';
import { as, EVENT, seed, slotCode, startEnv } from './setup.mjs';
import { currentSlot, manualRecord, qrRecord } from './records.mjs';

let env;
let times;
before(async () => { env = await startEnv(); });
beforeEach(async () => { times = await seed(env); });
after(async () => { await env.cleanup(); });

const record = (db, uid = 'student1') => doc(db, `events/${EVENT}/attendance/${uid}`);
const scanner = () => as(env, 'committee');

// The normal case, so the denials below fail for their own reason
test('allowed: a correct QR scan is saved as verified', async () => {
  await assertSucceeds(setDoc(record(scanner()), qrRecord(times, 'committee')));
});

// ---- Part 1 cheating rows ----

test('cheating "from home": a student cannot check themselves in', async () => {
  await assertFails(setDoc(record(as(env, 'student1')), qrRecord(times, 'student1')));
});

test('cheating "old screenshot": a code from an earlier 20-second slot is refused', async () => {
  const old = currentSlot(times) - 3;
  await assertFails(setDoc(record(scanner()), qrRecord(times, 'committee', { slot: old, code: slotCode('student1', old) })));
});

test('cheating "repeated scan": a second record for the same student is refused', async () => {
  await assertSucceeds(setDoc(record(scanner()), qrRecord(times, 'committee')));
  await assertFails(setDoc(record(scanner()), qrRecord(times, 'committee')));
});

test('cheating "scan after the event": a scan after check-in closed is refused', async () => {
  times = await seed(env, { startInMinutes: -60 });   // started an hour ago, check-in closed at T+30
  await assertFails(setDoc(record(scanner()), qrRecord(times, 'committee')));
});

test('cheating "fake QR": a made-up code is refused', async () => {
  await assertFails(setDoc(record(scanner()), qrRecord(times, 'committee', { code: 'f'.repeat(64) })));
});

test("cheating \"fake QR\": another student's code is refused", async () => {
  const slot = currentSlot(times);
  await assertFails(setDoc(record(scanner()), qrRecord(times, 'committee', { code: slotCode('student2', slot) })));
});

// "Friend using a phone" is stopped by the committee member at the door, not by rules.
// The closest rule: someone with no booking cannot be checked in at all.
test('cheating "friend": a student with no booking cannot be checked in', async () => {
  const slot = currentSlot(times);
  await assertFails(setDoc(record(scanner(), 'student2'),
    qrRecord(times, 'committee', { code: slotCode('student2', slot) }, 'student2')));
});

// ---- The record itself must be true ----

test('denied: a record giving extra points (999) is refused', async () => {
  await assertFails(setDoc(record(scanner()), qrRecord(times, 'committee', { points: 999 })));
});

test('denied: even one extra point (3 instead of 2) is refused', async () => {
  await assertFails(setDoc(record(scanner()), qrRecord(times, 'committee', { points: 3 })));
});

test('denied: a record saved "as" another scanner is refused', async () => {
  await assertFails(setDoc(record(scanner()), qrRecord(times, 'committee', { scannedBy: 'manager' })));
});

test('denied: a record with an extra field is refused', async () => {
  await assertFails(setDoc(record(scanner()), qrRecord(times, 'committee', { bonus: true })));
});

test('allowed: a manual entry with a reason and ID check waits for review', async () => {
  await assertSucceeds(setDoc(record(scanner()), manualRecord(times, 'committee')));
});

test('denied: a manual entry cannot skip review by saying verified', async () => {
  await assertFails(setDoc(record(scanner()), manualRecord(times, 'committee', { status: 'verified' })));
});

test('denied: a manual entry without a reason is refused', async () => {
  await assertFails(setDoc(record(scanner()), manualRecord(times, 'committee', { reason: '' })));
});