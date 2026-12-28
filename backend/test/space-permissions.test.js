import test from 'node:test';
import assert from 'node:assert/strict';
import {
  SPACE_PERMISSIONS, validateSpaceRoleInput, listSpaceRoles, createSpaceRole,
  updateSpaceRole, deleteSpaceRole, assignSpaceRole, hasSpacePermission, listSpaceMembers,
} from '../src/space-permissions.js';

const USER='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const ROOM='bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
const ROLE='cccccccc-cccc-4ccc-8ccc-cccccccccccc';
const OTHER='dddddddd-dddd-4ddd-8ddd-dddddddddddd';
const rows=(items=[])=>({rows:items,rowCount:items.length});

test('permission vocabulary is explicit and bounded',()=>{
  assert.equal(SPACE_PERMISSIONS.length,19);
  assert.deepEqual(validateSpaceRoleInput({name:'  Editor  ',permissions:['moments.add','film.edit']}),
    {value:{name:'Editor',permissions:['film.edit','moments.add']}});
  for(const body of [
    {name:'x',permissions:[]},
    {name:'Valid',permissions:['owner.transfer']},
    {name:'Valid',permissions:['roles.manage']},
    {name:'Valid',permissions:['roles.manage']},
    {name:'Valid',permissions:['moments.add','moments.add']},
    {name:'Valid',permissions:'moments.add'},
    {name:'Valid',permissions:Array(20).fill('moments.add')},
  ]) assert.ok(validateSpaceRoleInput(body).error);
});

test('room creator permission cannot be delegated through custom roles',()=>{
  assert.equal(validateSpaceRoleInput({name:'Delegate',permissions:['roles.manage']}).error,'INVALID_ROLE_PERMISSIONS');
  assert.equal(SPACE_PERMISSIONS.includes('roles.manage'),true);
});

test('only room members can list roles',async()=>{
  const db={query:async(sql)=>sql.includes('SELECT 1 FROM space_members')?rows():rows([{id:ROLE,name:'Участник'}])};
  assert.deepEqual(await listSpaceRoles(db,USER,ROOM),{error:'FORBIDDEN'});
});

test('owner can create a custom role, non-owner cannot',async()=>{
  const queries=[];
  const client={query:async(sql,args)=>{queries.push(sql);if(sql==='BEGIN'||sql==='COMMIT'||sql==='ROLLBACK')return rows();if(sql.includes('SELECT 1 FROM spaces'))return rows([{ok:1}]);if(sql.includes('INSERT INTO space_roles'))return rows([{id:ROLE,name:'Монтажёр',permissions:['film.edit'],is_system:false}]);return rows();},release(){}};
  const pool={connect:async()=>client};
  assert.deepEqual(await createSpaceRole(pool,USER,ROOM,{name:'Монтажёр',permissions:['film.edit']}),{
    role:{id:ROLE,name:'Монтажёр',permissions:['film.edit'],is_system:false}
  });
  assert.ok(queries.includes('COMMIT'));
  const denied={connect:async()=>({query:async(sql)=>sql==='BEGIN'||sql==='ROLLBACK'?rows():rows(),release(){}})};
  assert.deepEqual(await createSpaceRole(denied,OTHER,ROOM,{name:'Editor',permissions:[]}),{error:'FORBIDDEN'});
});

test('system roles cannot be edited or deleted; in-use custom roles cannot be deleted',async()=>{
  let statements=[];
  const client={query:async(sql)=>{statements.push(sql);if(sql==='BEGIN'||sql==='ROLLBACK'||sql==='COMMIT')return rows();if(sql.includes('SELECT 1 FROM spaces'))return rows([{ok:1}]);if(sql.includes('SELECT 1 FROM space_members'))return rows([{ok:1}]);return rows();},release(){}};
  const pool={connect:async()=>client};
  assert.deepEqual(await deleteSpaceRole(pool,USER,ROOM,ROLE),{error:'ROLE_IN_USE'});
  assert.ok(statements.includes('ROLLBACK'));
});

test('role assignment cannot grant creator role or change room owner',async()=>{
  let statements=[];
  const client={query:async(sql)=>{statements.push(sql);if(sql==='BEGIN'||sql==='ROLLBACK'||sql==='COMMIT')return rows();if(sql.includes('SELECT 1 FROM spaces'))return rows([{ok:1}]);if(sql.includes('SELECT id,role_key'))return rows([{id:ROLE,role_key:'MEMBER'}]);if(sql.includes('UPDATE space_members'))return rows([{user_id:OTHER,role_id:ROLE}]);return rows();},release(){}};
  const pool={connect:async()=>client};
  assert.deepEqual(await assignSpaceRole(pool,USER,ROOM,OTHER,ROLE),{member:{user_id:OTHER,role_id:ROLE}});
  assert.match(statements.find(x=>x.includes('SELECT id,role_key')),/NOT \(is_system AND role_key='OWNER'\)/);
  assert.match(statements.find(x=>x.includes('UPDATE space_members')),/user_id<>\(SELECT owner_id/);
});

test('unknown permission always denies and known permission is loaded from the assigned room role',async()=>{
  let sql='';
  const db={query:async(q,args)=>{sql=q;assert.deepEqual(args,[ROOM,USER,'film.edit']);return rows([{allowed:true}]);}};
  assert.equal(await hasSpacePermission(db,USER,ROOM,'unknown.permission'),false);
  assert.equal(await hasSpacePermission(db,USER,ROOM,'film.edit'),true);
  assert.match(sql,/sr\.permissions @> ARRAY\[\$3\]::TEXT\[\]/);
  assert.match(sql,/s\.owner_id<>\$2/);
});

test('room owner can update a custom role but not a system role',async()=>{
  let updateCount=0;
  const client={query:async(sql)=>{if(sql==='BEGIN'||sql==='COMMIT'||sql==='ROLLBACK')return rows();if(sql.includes('SELECT 1 FROM spaces'))return rows([{ok:1}]);if(sql.includes('UPDATE space_roles')){updateCount++;return rows([{id:ROLE,name:'Editor',permissions:['film.edit'],is_system:false}]);}return rows();},release(){}};
  const pool={connect:async()=>client};
  assert.deepEqual(await updateSpaceRole(pool,USER,ROOM,ROLE,{name:'Editor',permissions:['film.edit']}),{
    role:{id:ROLE,name:'Editor',permissions:['film.edit'],is_system:false}
  });
  assert.equal(updateCount,1);
  const systemClient={query:async(sql)=>sql==='BEGIN'||sql==='ROLLBACK'?rows():sql.includes('SELECT 1 FROM spaces')?rows([{ok:1}]):rows(),release(){}};
  assert.deepEqual(await updateSpaceRole({connect:async()=>systemClient},USER,ROOM,ROLE,{name:'Owner',permissions:[]}),{error:'ROLE_NOT_EDITABLE'});
});

test('room members can view member roles but outsiders cannot',async()=>{
  const memberDb={query:async(sql)=>sql.includes('SELECT s.owner_id')?rows([{owner_id:USER}]):rows([{user_id:USER,display_name:'Owner',role_id:ROLE,role_name:'Создатель',role_key:'OWNER'}])};
  assert.deepEqual(await listSpaceMembers(memberDb,USER,ROOM),{
    items:[{user_id:USER,display_name:'Owner',role_id:ROLE,role_name:'Создатель',role_key:'OWNER'}],
    canManage:true,
    canRemoveMembers:true
  });
  const outsiderDb={query:async()=>rows()};
  assert.deepEqual(await listSpaceMembers(outsiderDb,OTHER,ROOM),{error:'FORBIDDEN'});
});

test('film editors and exporters implicitly receive read access to the film',async()=>{
  let sql='';
  const db={query:async(q)=>{sql=q;return rows([{allowed:true}]);}};
  assert.equal(await hasSpacePermission(db,USER,ROOM,'film.view'),true);
  assert.match(sql,/sr\.permissions && ARRAY\['film.edit','film.export'\]/);
});

test('timeline pin permission implies timeline read permission',async()=>{
  let sql='';
  const db={query:async(q,args)=>{sql=q;assert.deepEqual(args,[ROOM,USER,'timeline.read']);return rows([{allowed:true}]);}};
  assert.equal(await hasSpacePermission(db,USER,ROOM,'timeline.read'),true);
  assert.match(sql,/timeline\.pin/);
});

test('member removal requires members.remove and protects owner and self',async()=>{
  const statements=[];
  const client={query:async(sql,args)=>{
    statements.push({sql,args});
    if(['BEGIN','COMMIT','ROLLBACK'].includes(sql))return rows();
    if(sql.includes('SELECT owner_id FROM spaces'))return rows([{owner_id:USER}]);
    if(sql.includes('JOIN space_members sm'))return rows([{allowed:true}]);
    if(sql.includes('DELETE FROM space_members'))return rows([{user_id:OTHER}]);
    return rows();
  },release(){}};
  const pool={connect:async()=>client};
  const {removeSpaceMember}=await import('../src/space-management.js');
  assert.deepEqual(await removeSpaceMember(pool,USER,ROOM,OTHER),{removed:true,userId:OTHER});
  assert.ok(statements.some(x=>x.sql.includes('DELETE FROM space_members')));
  assert.deepEqual(await removeSpaceMember(pool,USER,ROOM,USER),{error:'USE_LEAVE_ROOM'});
});

test('member removal cannot remove room creator',async()=>{
  const client={query:async(sql)=>sql==='BEGIN'||sql==='ROLLBACK'?rows():sql.includes('SELECT owner_id FROM spaces')?rows([{owner_id:USER}]):rows([{allowed:true}]),release(){}};
  const {removeSpaceMember}=await import('../src/space-management.js');
  assert.deepEqual(await removeSpaceMember({connect:async()=>client},OTHER,ROOM,USER),{error:'OWNER_CANNOT_BE_REMOVED'});
});
