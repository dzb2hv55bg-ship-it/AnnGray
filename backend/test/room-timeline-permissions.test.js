import test from 'node:test';
import assert from 'node:assert/strict';
import {getRoomTimeline} from '../src/spaces.js';

const USER='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const ROOM='bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
const OWNER='cccccccc-cccc-4ccc-8ccc-cccccccccccc';
const rows=(items=[])=>({rows:items,rowCount:items.length});

test('room members without timeline.read cannot fetch the room timeline',async()=>{
  let timelineQueried=false;
  const db={query:async(sql)=>{
    if(sql.includes('FROM spaces s'))return rows([{owner_id:OWNER,is_member:true}]);
    if(sql.includes('JOIN space_members sm'))return rows();
    timelineQueried=true;
    return rows();
  }};
  assert.deepEqual(await getRoomTimeline(db,USER,ROOM,null,null,20),{error:'FORBIDDEN'});
  assert.equal(timelineQueried,false);
});

test('public non-members can read a published room timeline without a member role',async()=>{
  let timelineQueried=false;
  const db={query:async(sql)=>{
    if(sql.includes('FROM spaces s'))return rows([{owner_id:OWNER,is_member:false}]);
    timelineQueried=true;
    return rows([]);
  }};
  assert.deepEqual(await getRoomTimeline(db,USER,ROOM,null,null,20),{items:[],nextCursor:null});
  assert.equal(timelineQueried,true);
});

test('room members with timeline.read can fetch the room timeline',async()=>{
  let timelineQueried=false;
  const db={query:async(sql)=>{
    if(sql.includes('FROM spaces s'))return rows([{owner_id:OWNER,is_member:true}]);
    if(sql.includes('JOIN space_members sm'))return rows([{allowed:true}]);
    timelineQueried=true;
    return rows([{id:'dddddddd-dddd-4ddd-8ddd-dddddddddddd',captured_at:'2026-12-26T00:00:00Z'}]);
  }};
  const result=await getRoomTimeline(db,USER,ROOM,null,null,20);
  assert.equal(result.items.length,1);
  assert.equal(timelineQueried,true);
});
