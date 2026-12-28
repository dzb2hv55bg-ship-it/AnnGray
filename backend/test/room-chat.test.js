import test from 'node:test';
import assert from 'node:assert/strict';
import {listRoomChatMessages,sendRoomChatMessage,deleteRoomChatMessage,validateRoomChatBody} from '../src/room-chat.js';

const USER='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const ROOM='bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
const MESSAGE='cccccccc-cccc-4ccc-8ccc-cccccccccccc';
const rows=(items=[])=>({rows:items,rowCount:items.length});

test('chat messages are trimmed and bounded',()=>{
  assert.deepEqual(validateRoomChatBody('  hello  '),{value:'hello'});
  assert.deepEqual(validateRoomChatBody('  '),{error:'INVALID_MESSAGE'});
  assert.deepEqual(validateRoomChatBody('x'.repeat(501)),{error:'INVALID_MESSAGE'});
});

test('room chat history is private to current room members',async()=>{
  let historyRead=false;
  const db={query:async(sql,args)=>{
    if(sql.includes('FROM spaces s') && args?.length === 2) {assert.deepEqual(args,[ROOM,USER]);return rows([{id:ROOM,owner_id:USER}]);}
    if(args?.[2] === 'timeline.read') return rows([{allowed:true}]);
    if(sql.includes('FROM room_chat_messages m')) {historyRead=true;assert.match(sql,/NOT EXISTS/);return rows([{id:MESSAGE,body:'hello'}]);}
    return rows();
  }};
  const result=await listRoomChatMessages(db,USER,ROOM,50);
  assert.equal(historyRead,true);
  assert.equal(result.items[0].id,MESSAGE);
});

test('chat history is denied to non-members',async()=>{
  const db={query:async()=>rows()};
  assert.deepEqual(await listRoomChatMessages(db,USER,ROOM),{error:'FORBIDDEN'});
});

test('sending a chat message persists it and returns its author label',async()=>{
  const statements=[];
  const client={query:async(sql,args)=>{
    statements.push(sql);
    if(['BEGIN','COMMIT','ROLLBACK'].includes(sql))return rows();
    if(sql.includes('FROM spaces s'))return rows([{id:ROOM,owner_id:USER}]);
    if(sql.includes('count(*)'))return rows([{count:0}]);
    if(sql.includes('INSERT INTO room_chat_messages'))return rows([{id:MESSAGE,space_id:ROOM,author_id:USER,body:'hello',created_at:'2026-12-26T00:00:00Z'}]);
    if(sql.includes('SELECT display_name'))return rows([{display_name:'Tester'}]);
    return rows();
  },release(){}};
  const result=await sendRoomChatMessage({connect:async()=>client},USER,ROOM,' hello ');
  assert.equal(result.message.display_name,'Tester');
  assert.equal(result.message.body,'hello');
  assert.ok(statements.includes('COMMIT'));
});

test('only the author or room owner can delete a chat message',async()=>{
  const client={query:async(sql)=>sql==='BEGIN'||sql==='COMMIT'||sql==='ROLLBACK'?rows():
    sql.includes('SELECT m.id')?rows([{id:MESSAGE,space_id:ROOM,author_id:USER,owner_id:USER}]):rows(),release(){}};
  assert.deepEqual(await deleteRoomChatMessage({connect:async()=>client},USER,MESSAGE),{deleted:true,messageId:MESSAGE});
});
