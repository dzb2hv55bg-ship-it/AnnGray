import test from 'node:test';
import assert from 'node:assert/strict';
import { validateMomentReaction, setMomentReaction, removeMomentReaction, listSpaceReactions } from '../src/moment-reactions.js';

test('reaction values are restricted to the database enum', () => {
  for (const value of ['HEART','SMILE','WOW']) assert.deepEqual(validateMomentReaction(value),{value});
  for (const value of ['❤️','FIRE','LIKE','',null,42]) assert.deepEqual(validateMomentReaction(value),{error:'INVALID_REACTION'});
});

test('set reaction validates before touching the database', async () => {
  let queries=0;
  const pool={query:async()=>{queries++;return {rows:[]};}};
  assert.deepEqual(await setMomentReaction(pool,'user','123e4567-e89b-42d3-a456-426614174000','FIRE'),{error:'INVALID_REACTION'});
  assert.equal(queries,0);
});

test('invalid moment IDs are rejected before database access', async () => {
  let queries=0;
  const pool={query:async()=>{queries++;return {rows:[]};}};
  assert.deepEqual(await removeMomentReaction(pool,'user','not-a-uuid'),{error:'MOMENT_UNAVAILABLE'});
  assert.equal(queries,0);
  assert.deepEqual(await listSpaceReactions(pool,'user','not-a-uuid'),{error:'FORBIDDEN'});
  assert.equal(queries,0);
});
