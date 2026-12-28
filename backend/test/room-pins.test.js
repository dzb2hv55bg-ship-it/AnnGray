import test from 'node:test';
import assert from 'node:assert/strict';
import {pinRoomMoment,unpinRoomMoment,listPinnedRoomMoments} from '../src/room-pins.js';

const USER='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const ROOM='bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
const MOMENT='cccccccc-cccc-4ccc-8ccc-cccccccccccc';
const rows=(items=[])=>({rows:items,rowCount:items.length});

test('pin requires timeline.pin permission',async()=>{
  const client={query:async(sql)=>sql==='BEGIN'||sql==='ROLLBACK'?rows():sql.includes('SELECT id FROM spaces')?rows([{id:ROOM}]):sql.includes('sr.permissions')?rows():rows([{ok:1}]),release(){}};
  assert.deepEqual(await pinRoomMoment({connect:async()=>client},USER,ROOM,MOMENT),{error:'FORBIDDEN'});
});

test('pinning only succeeds for a visible ready moment already attached to the room',async()=>{
  const statements=[];
  const client={query:async(sql)=>{statements.push(sql);if(['BEGIN','COMMIT','ROLLBACK'].includes(sql))return rows();if(sql.includes('SELECT id FROM spaces'))return rows([{id:ROOM}]);if(sql.includes('sr.permissions'))return rows([{ok:1}]);if(sql.includes('FROM moment_audiences'))return rows([{moment_id:MOMENT}]);if(sql.includes('INSERT INTO room_pins'))return rows([{space_id:ROOM,moment_id:MOMENT,pinned_by:USER,pinned_at:'2026-12-26T00:00:00Z'}]);return rows();},release(){}};
  const result=await pinRoomMoment({connect:async()=>client},USER,ROOM,MOMENT);
  assert.equal(result.pin.moment_id,MOMENT);
  assert.ok(statements.some(x=>x.includes('ON CONFLICT(space_id,moment_id) DO UPDATE')));
  assert.match(statements.find(x=>x.includes('FROM moment_audiences')),/m\.moderation='VISIBLE'/);
  assert.match(statements.find(x=>x.includes('FROM moment_audiences')),/a\.status='READY'/);
});

test('pin rejects a moment not attached to the room',async()=>{
  const client={query:async(sql)=>sql==='BEGIN'||sql==='ROLLBACK'?rows():sql.includes('SELECT id FROM spaces')?rows([{id:ROOM}]):sql.includes('sr.permissions')?rows([{ok:1}]):rows(),release(){}};
  assert.deepEqual(await pinRoomMoment({connect:async()=>client},USER,ROOM,MOMENT),{error:'MOMENT_NOT_IN_ROOM'});
});

test('unpin requires permission and returns not-found for an absent pin',async()=>{
  const client={query:async(sql)=>sql==='BEGIN'||sql==='ROLLBACK'?rows():sql.includes('SELECT id FROM spaces')?rows([{id:ROOM}]):sql.includes('sr.permissions')?rows([{ok:1}]):rows(),release(){}};
  assert.deepEqual(await unpinRoomMoment({connect:async()=>client},USER,ROOM,MOMENT),{error:'PIN_NOT_FOUND'});
});

test('pinned moments are visible only to room viewers and respect user blocks',async()=>{
  let called=false;
  const db={query:async(sql,args)=>{
    called=true;
    if(sql.includes('FROM spaces s') && !sql.includes('JOIN space_members sm')){assert.deepEqual(args,[ROOM,USER]);return rows([{owner_id:USER,is_member:true}]);}
    if(sql.includes('sr.permissions')){assert.deepEqual(args,[ROOM,USER,'timeline.pin']);return rows([{allowed:true}]);}
    if(sql.includes('FROM room_pins')){assert.deepEqual(args,[ROOM,USER]);assert.match(sql,/NOT EXISTS\(SELECT 1 FROM user_blocks/);assert.match(sql,/a\.deleted_at IS NULL/);return rows([{id:MOMENT}]);}
    return rows();
  }};
  assert.deepEqual(await listPinnedRoomMoments(db,USER,ROOM),{items:[{id:MOMENT}],canPin:true});
  assert.equal(called,true);
  assert.deepEqual(await listPinnedRoomMoments({query:async()=>rows()},USER,ROOM),{error:'FORBIDDEN'});
});
