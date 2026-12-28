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

test('room reactions include aggregate counts and exclude blocked participants', async () => {
  const calls=[];
  const pool={
    query:async(sql,args)=>{
      calls.push({sql,args});
      if(sql.includes('SELECT s.owner_id')) return {rowCount:1,rows:[{owner_id:'room-owner',is_member:false}]};
      if(sql.includes('SELECT r.moment_id,r.reaction,r.custom_emoji_id')) {
        if(sql.includes('GROUP BY')) return {rows:[{
          moment_id:'moment-1',reaction:null,custom_emoji_id:'emoji-1',shortcode:'party',count:3
        }]};
        return {rows:[{moment_id:'moment-1',reaction:null,custom_emoji_id:'emoji-1'}]};
      }
      throw new Error('Unexpected SQL');
    }
  };
  const result=await listSpaceReactions(pool,'viewer','123e4567-e89b-42d3-a456-426614174000');
  assert.equal(result.items.length,1);
  assert.equal(result.summary[0].count,3);
  assert.equal(result.summary[0].shortcode,'party');
  const aggregateQuery=calls.find(x=>x.sql.includes('GROUP BY'));
  assert.ok(aggregateQuery.sql.includes('user_blocks'));
  assert.ok(aggregateQuery.sql.includes("e.moderation='VISIBLE'"));
});
