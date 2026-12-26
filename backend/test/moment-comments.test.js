import test from 'node:test';
import assert from 'node:assert/strict';
import {
  validateCommentBody,listMomentComments,listSpaceComments,createMomentComment,deleteMomentComment,
} from '../src/moment-comments.js';

const USER='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const OTHER='bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
const ROOM='cccccccc-cccc-4ccc-8ccc-cccccccccccc';
const MOMENT='dddddddd-dddd-4ddd-8ddd-dddddddddddd';
const COMMENT='eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee';
const rows=(items=[])=>({rows:items,rowCount:items.length});

test('comment body is trimmed and bounded to 500 characters',()=>{
  assert.deepEqual(validateCommentBody('  Привет  '),{value:'Привет'});
  assert.deepEqual(validateCommentBody('   '),{error:'INVALID_COMMENT'});
  assert.deepEqual(validateCommentBody('x'.repeat(501)),{error:'INVALID_COMMENT'});
  assert.deepEqual(validateCommentBody(null),{error:'INVALID_COMMENT'});
});

test('comment listing fails closed for a moment outside the viewer rooms',async()=>{
  const result=await listMomentComments({query:async()=>rows()},USER,MOMENT);
  assert.deepEqual(result,{error:'MOMENT_UNAVAILABLE'});
});

test('public room viewers can list comments scoped to moments in that room',async()=>{
  const db={query:async(sql,args)=>{
    if(sql.includes('FROM spaces s')) return rows([{owner_id:OTHER,is_member:false}]);
    if(sql.includes('FROM comments c')) {
      assert.deepEqual(args,[ROOM,USER,500]);
      return rows([{id:COMMENT,moment_id:MOMENT,author_id:OTHER,display_name:'Участник',body:'Привет'}]);
    }
    return rows();
  }};
  const result=await listSpaceComments(db,USER,ROOM);
  assert.equal(result.items.length,1);
  assert.equal(result.items[0].moment_id,MOMENT);
});

test('room member without timeline.read cannot list room comments',async()=>{
  const db={query:async(sql)=>{
    if(sql.includes('FROM spaces s')) return rows([{owner_id:OTHER,is_member:true}]);
    if(sql.includes('sr.permissions')) return rows();
    return rows();
  }};
  assert.deepEqual(await listSpaceComments(db,USER,ROOM),{error:'FORBIDDEN'});
});

test('public room viewers can comment on visible moments',async()=>{
  const statements=[];
  const client={query:async(sql,args)=>{
    statements.push({sql,args});
    if(['BEGIN','COMMIT','ROLLBACK'].includes(sql)) return rows();
    if(sql.includes('FROM moment_audiences')) return rows([{space_id:ROOM,owner_id:OTHER,is_member:false}]);
    if(sql.includes('INSERT INTO comments')) return rows([{id:COMMENT,moment_id:MOMENT,author_id:USER,body:'Привет',created_at:'2026-12-26T00:00:00Z'}]);
    return rows();
  },release(){}};
  const result=await createMomentComment({connect:async()=>client},USER,MOMENT,' Привет ');
  assert.equal(result.comment.body,'Привет');
  assert.ok(statements.some(x=>x.sql==='COMMIT'));
  assert.ok(!statements.some(x=>x.sql.includes('sr.permissions')));
});

test('room members need comments.create permission',async()=>{
  const client={query:async(sql)=>{
    if(['BEGIN','ROLLBACK'].includes(sql)) return rows();
    if(sql.includes('FROM moment_audiences')) return rows([{space_id:ROOM,owner_id:OTHER,is_member:true}]);
    if(sql.includes('sr.permissions')) return rows();
    return rows();
  },release(){}};
  assert.deepEqual(await createMomentComment({connect:async()=>client},USER,MOMENT,'hello'),{error:'FORBIDDEN'});
});

test('comment author can soft-delete their own comment',async()=>{
  const statements=[];
  const client={query:async(sql,args)=>{
    statements.push(sql);
    if(['BEGIN','COMMIT','ROLLBACK'].includes(sql)) return rows();
    if(sql.includes('FROM comments')) return rows([{id:COMMENT,moment_id:MOMENT,author_id:USER}]);
    return rows();
  },release(){}};
  assert.deepEqual(await deleteMomentComment({connect:async()=>client},USER,COMMENT),{deleted:true,commentId:COMMENT});
  assert.ok(statements.some(sql=>sql.includes('UPDATE comments SET deleted_at=now()')));
});

test('unrelated users cannot delete comments',async()=>{
  const client={query:async(sql)=>{
    if(['BEGIN','ROLLBACK'].includes(sql)) return rows();
    if(sql.includes('FROM comments')) return rows([{id:COMMENT,moment_id:MOMENT,author_id:OTHER}]);
    if(sql.includes('FROM moment_audiences')) return rows();
    return rows();
  },release(){}};
  assert.deepEqual(await deleteMomentComment({connect:async()=>client},USER,COMMENT),{error:'FORBIDDEN'});
});
