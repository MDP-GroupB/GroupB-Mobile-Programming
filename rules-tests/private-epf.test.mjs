// Step 37: the private EPF document (committee contacts, student IDs, ...).
// Only the club's event manager writes it (draft or rejected, with the event); the president and VP can read it.
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { deleteDoc, doc, getDoc, serverTimestamp, setDoc, writeBatch } from 'firebase/firestore';
import { as, EVENT, seed, startEnv } from './setup.mjs';

let env;
const EPF = { committee: [{ role: 'Organising Chairperson', name: 'Student One', contactNo: '0123456789', studentId: '20311111' }], timeline: [] };
const draft = (uid) => ({
  clubId: 'robotics-club', clubName: 'Robotics Club', createdBy: uid, title: 'New event',
  bookedCount: 0, status: 'draft', createdAt: serverTimestamp(),
});

before(async () => { env = await startEnv(); });
beforeEach(async () => {
  await seed(env);
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, `events/${EVENT}/private/epf`), EPF);                    // approved event
    await setDoc(doc(db, 'events/draft-1'), { ...draft('manager'), createdAt: new Date() });
    await setDoc(doc(db, 'events/draft-1/private/epf'), EPF);                      // draft
  });
});
after(async () => { await env.cleanup(); });

test('allowed: the event manager saves a new proposal and its private part together', async () => {
  const db = as(env, 'manager');
  const batch = writeBatch(db);
  batch.set(doc(db, 'events/new-1'), draft('manager'));
  batch.set(doc(db, 'events/new-1/private/epf'), EPF);
  await assertSucceeds(batch.commit());
});
test('allowed: the event manager reads the private part', async () => {
  await assertSucceeds(getDoc(doc(as(env, 'manager'), `events/${EVENT}/private/epf`)));
});
test('allowed: the president reads the private part', async () => {
  await assertSucceeds(getDoc(doc(as(env, 'president'), `events/${EVENT}/private/epf`)));
});
test("denied: a student cannot read committee contacts and student IDs", async () => {
  await assertFails(getDoc(doc(as(env, 'student1'), `events/${EVENT}/private/epf`)));
});
test("denied: a team member cannot read the private part", async () => {
  await assertFails(getDoc(doc(as(env, 'committee'), `events/${EVENT}/private/epf`)));
});
test("denied: another club's manager cannot read the private part", async () => {
  await assertFails(getDoc(doc(as(env, 'manager2'), `events/${EVENT}/private/epf`)));
});
test('denied: the president cannot change the private part of a draft', async () => {
  await assertFails(setDoc(doc(as(env, 'president'), 'events/draft-1/private/epf'), EPF));
});
test('denied: the private part of an approved event is locked', async () => {
  await assertFails(setDoc(doc(as(env, 'manager'), `events/${EVENT}/private/epf`), EPF));
});
test('denied: the private part cannot hold unknown fields', async () => {
  const db = as(env, 'manager');
  const batch = writeBatch(db);
  batch.set(doc(db, 'events/draft-1'), { title: 'Still a draft' }, { merge: true });
  batch.set(doc(db, 'events/draft-1/private/epf'), { ...EPF, secret: 'x' });
  await assertFails(batch.commit());
});
test('allowed: the event manager deletes a draft with its private part', async () => {
  const db = as(env, 'manager');
  const batch = writeBatch(db);
  batch.delete(doc(db, 'events/draft-1/private/epf'));
  batch.delete(doc(db, 'events/draft-1'));
  await assertSucceeds(batch.commit());
});
test('denied: the private part of an approved event cannot be deleted', async () => {
  await assertFails(deleteDoc(doc(as(env, 'manager'), `events/${EVENT}/private/epf`)));
});