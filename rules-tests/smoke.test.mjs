// Step 35: proves the test set-up works. The full rules tests come in step 36.
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { collection, getDocs } from 'firebase/firestore';
import { as, EVENT, seed, startEnv } from './setup.mjs';

let env;
before(async () => { env = await startEnv(); });
beforeEach(async () => { await seed(env); });
after(async () => { await env.cleanup(); });

test('the event manager can read the event team', async () => {
  await assertSucceeds(getDocs(collection(as(env, 'manager'), `events/${EVENT}/team`)));
});

test('an ordinary student cannot read the event team', async () => {
  await assertFails(getDocs(collection(as(env, 'student1'), `events/${EVENT}/team`)));
});

test('someone who is not signed in cannot read the event team', async () => {
  await assertFails(getDocs(collection(env.unauthenticatedContext().firestore(), `events/${EVENT}/team`)));
});