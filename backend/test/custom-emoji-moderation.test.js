import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, mkdir, writeFile, access, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { isPlatformModerator, reviewCustomEmoji, listEmojiModerationQueue } from '../src/custom-emoji-moderation.js';

const moderator='123e4567-e89b-42d3-a456-426614174000';
const emoji='123e4567-e89b-42d3-a456-426614174001';

test('platform moderation is disabled unless an exact UUID is allowlisted',()=>{
  assert.equal(isPlatformModerator(moderator,''),false);
  assert.equal(isPlatformModerator(moderator,moderator.toUpperCase()),true);
  assert.equal(isPlatformModerator('not-a-uuid',moderator),false);
});

test('moderation rejects invalid decisions before database access',async()=>{
  let connects=0;
  assert.deepEqual(await reviewCustomEmoji({connect:async()=>{connects++;}},moderator,emoji,'MAYBE',''),{error:'INVALID_DECISION'});
  assert.equal(connects,0);
});

test('moderation approves a pending emoji and writes an audit record atomically',async()=>{
  const statements=[];
  const client={query:async(sql,args=[])=>{
    statements.push({sql,args});
    if(sql.includes('SELECT id,owner_id,storage_key FROM custom_emojis')) return {rowCount:1,rows:[{id:emoji,owner_id:moderator,storage_key:`emojis/${emoji}.png`}]};
    return {rowCount:1,rows:[]};
  },release(){}};
  const result=await reviewCustomEmoji({connect:async()=>client},moderator,emoji,'APPROVE','checked');
  assert.deepEqual(result,{id:emoji,moderation:'VISIBLE'});
  assert.equal(statements[0].sql,'BEGIN');
  assert.ok(statements.some(x=>x.sql.includes('UPDATE custom_emojis')));
  assert.ok(statements.some(x=>x.sql.includes('INSERT INTO moderation_actions')));
  assert.equal(statements.at(-1).sql,'COMMIT');
});

test('moderation queue is ordered and bounded by its SQL limit',async()=>{
  let args;
  const pool={query:async(_sql,values)=>{args=values;return {rows:[]};}};
  assert.deepEqual(await listEmojiModerationQueue(pool,25),{items:[]});
  assert.deepEqual(args,[25]);
});


test('rejecting a custom emoji removes its private media after the audit commit',async()=>{
  const storageDir=await mkdtemp(join(tmpdir(),'momento-emoji-moderation-'));
  const emojiDir=join(storageDir,'emojis');
  await mkdir(emojiDir);
  const file=join(emojiDir,emoji+'.png');
  await writeFile(file,Buffer.from('test-image'));
  const statements=[];
  const client={query:async(sql,args=[])=>{
    statements.push({sql,args});
    if(sql.includes('SELECT id,owner_id,storage_key FROM custom_emojis'))
      return {rowCount:1,rows:[{id:emoji,owner_id:moderator,storage_key:`emojis/${emoji}.png`}]};
    return {rowCount:1,rows:[]};
  },release(){}};
  try {
    const result=await reviewCustomEmoji({connect:async()=>client},moderator,emoji,'REJECT','unsafe',{storageDir});
    assert.deepEqual(result,{id:emoji,moderation:'REMOVED'});
    assert.equal(statements.at(-1).sql,'COMMIT');
    await assert.rejects(access(file));
  } finally { await rm(storageDir,{recursive:true,force:true}); }
});
