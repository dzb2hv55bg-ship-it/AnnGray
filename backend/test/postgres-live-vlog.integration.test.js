import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {setMomentReaction, removeMomentReaction} from '../src/moment-reactions.js';
import {createSpace,getRoomTimeline,getVisibleMomentStorage} from '../src/spaces.js';
import {storeMomentUpload} from '../src/media-upload.js';
import {getEffectiveEntitlement} from '../src/entitlements.js';
import {createSpaceRole,assignSpaceRole,hasSpacePermission,deleteSpaceRole,listSpaceRoles} from '../src/space-permissions.js';
import {validateRoomFilmInput,saveRoomFilm,getRoomFilm} from '../src/room-films.js';
import {listPinnedRoomMoments,pinRoomMoment,unpinRoomMoment} from '../src/room-pins.js';
import {removeSpaceMember} from '../src/space-management.js';
import {createMomentComment,listSpaceComments,deleteMomentComment} from '../src/moment-comments.js';
import {mkdtemp,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {attachMoment,publishRoom,setRoomSubscription,getSubscriptionUpdates,getPublicRoom} from '../src/live-vlogs.js';

// This test MUST run only against a disposable database with all migrations applied.
// CI sets MOMENTO_TEST_DATABASE_URL; it is never pointed at the user's database.
test('PostgreSQL: A publishes a room, B follows, sees new moments, private room stays private',
 {skip:!process.env.MOMENTO_TEST_DATABASE_URL}, async()=>{
 const {Pool}=await import('pg');
 const pool=new Pool({connectionString:process.env.MOMENTO_TEST_DATABASE_URL});
 const a=randomUUID(), b=randomUUID(), outsider=randomUUID(), key=randomUUID();
 try {
  for(const [id,name] of [[a,'A'],[b,'B'],[outsider,'C']])
   await pool.query('INSERT INTO users(id,display_name) VALUES($1,$2)',[id,name]);
  const room=await createSpace(pool,a,{name:'Live vlog',description:'Day 1',kind:'CIRCLE',visibility:'PUBLIC',joinPolicy:'OPEN'},key);
  const replay=await createSpace(pool,a,{name:'Live vlog',description:'Day 1',kind:'CIRCLE',visibility:'PUBLIC',joinPolicy:'OPEN'},key);
  assert.equal(room.id,replay.id);
  const privateRoom=await createSpace(pool,a,{name:'Private diary',description:'',kind:'CIRCLE',visibility:'PRIVATE',joinPolicy:'INVITE_ONLY'},randomUUID());
  assert.equal((await getPublicRoom(pool,outsider,privateRoom.id)).error,'ROOM_UNAVAILABLE');
  const addMoment=async()=>{
   const asset=randomUUID();
   await pool.query(`INSERT INTO media_assets(id,owner_id,storage_key,mime_type,byte_size,duration_ms,status)
     VALUES($1,$2,$3,'video/mp4',100,3000,'READY')`,[asset,a,asset+'.mp4']);
   const result=await pool.query(`INSERT INTO moments(owner_id,media_asset_id,captured_at,duration_ms)
     VALUES($1,$2,now(),3000) RETURNING id`,[a,asset]);
   return result.rows[0].id;
  };
  const m1=await addMoment();
  assert.equal((await attachMoment(pool,a,room.id,m1)).momentId,m1);
  assert.equal((await attachMoment(pool,a,room.id,m1)).momentId,m1);
  assert.ok((await publishRoom(pool,a,room.id)).room);
  assert.deepEqual(await setRoomSubscription(pool,b,room.id,true),{following:true});
  const m2=await addMoment();
  assert.equal((await attachMoment(pool,a,room.id,m2)).momentId,m2);
  assert.equal((await attachMoment(pool,b,room.id,m2)).error,'FORBIDDEN_OR_MISSING');
  const updates=await getSubscriptionUpdates(pool,b);
  assert.ok(updates.items.some(i=>i.moment_id===m2));
  assert.equal((await getPublicRoom(pool,b,room.id)).room.id,room.id);
  assert.equal((await getPublicRoom(pool,b,privateRoom.id)).error,'ROOM_UNAVAILABLE');
  const links=await pool.query('SELECT count(*)::int AS n FROM moment_audiences WHERE moment_id=$1',[m2]);
  assert.equal(links.rows[0].n,1);
  assert.ok(await getVisibleMomentStorage(pool,b,m2));
  assert.ok(await getVisibleMomentStorage(pool,null,m2));
  const emoji = randomUUID();
  await pool.query(`INSERT INTO custom_emojis(id,owner_id,shortcode,storage_key,mime_type,byte_size,checksum_sha256)
    VALUES($1,$2,'test_emoji',$3,'image/png',100,$4)`, [emoji,b,emoji+'.png',Buffer.alloc(32)]);
  await pool.query('INSERT INTO reactions(moment_id,user_id,reaction,custom_emoji_id) VALUES($1,$2,NULL,$3)',[m2,b,emoji]);
  assert.equal((await setMomentReaction(pool,b,m2,'HEART')).reaction.reaction,'HEART');
  assert.equal((await pool.query('SELECT custom_emoji_id FROM reactions WHERE moment_id=$1 AND user_id=$2',[m2,b])).rows[0].custom_emoji_id,null);
  await setMomentReaction(pool,a,m2,'WOW');
  assert.equal((await removeMomentReaction(pool,b,m2)).removed,true);
  const remaining = await pool.query('SELECT user_id,reaction FROM reactions WHERE moment_id=$1',[m2]);
  assert.deepEqual(remaining.rows,[{user_id:a,reaction:'WOW'}]);


 } finally {
  const ids=[a,b,outsider];
  await pool.query('DELETE FROM spaces WHERE owner_id=ANY($1::uuid[])',[ids]).catch(()=>{});
  await pool.query('DELETE FROM moments WHERE owner_id=ANY($1::uuid[])',[ids]).catch(()=>{});
  await pool.query('DELETE FROM upload_idempotency WHERE user_id=ANY($1::uuid[])',[ids]).catch(()=>{});
  await pool.query('DELETE FROM media_assets WHERE owner_id=ANY($1::uuid[])',[ids]).catch(()=>{});
  await pool.query('DELETE FROM users WHERE id=ANY($1::uuid[])',[ids]).catch(()=>{});
  await pool.end();
 }
});

// Deliberately synthetic media bytes and a stubbed probe: tests durable PostgreSQL
// idempotency, NOT the integrity or camera origin of an actual video file.
test('PostgreSQL: lost upload response retries to the same moment and rejects changed bytes',
 {skip:!process.env.MOMENTO_TEST_DATABASE_URL}, async()=>{
 const {Pool}=await import('pg');
 const pool=new Pool({connectionString:process.env.MOMENTO_TEST_DATABASE_URL});
 const user=randomUUID(), request=randomUUID();
 const storageDir=await mkdtemp(join(tmpdir(),'momento-upload-ci-'));
 const opts={storageDir,capturedAt:new Date().toISOString(),clientRequestId:request,
  probeFn:async()=>({format:{duration:'3.0'},streams:[{codec_type:'video',codec_name:'h264',width:640,height:480}]}),maxDurationMs:5000};
 try {
  await pool.query('INSERT INTO users(id,display_name) VALUES($1,$2)',[user,'Upload CI']);
  const first=await storeMomentUpload(pool,user,Buffer.from('synthetic-video-a'),opts);
  assert.ok(first.moment?.id,JSON.stringify(first));
  const retry=await storeMomentUpload(pool,user,Buffer.from('synthetic-video-a'),opts);
  assert.equal(retry.moment?.id,first.moment.id);
  assert.equal(retry.replayed,true);
  const conflict=await storeMomentUpload(pool,user,Buffer.from('synthetic-video-b'),opts);
  assert.equal(conflict.error,'IDEMPOTENCY_CONFLICT');
  const rows=await pool.query('SELECT COUNT(*)::int AS n FROM moments WHERE owner_id=$1',[user]);
  assert.equal(rows.rows[0].n,1);
 } finally {
  await pool.query('DELETE FROM moments WHERE owner_id=$1',[user]).catch(()=>{});
  await pool.query('DELETE FROM upload_idempotency WHERE user_id=$1',[user]).catch(()=>{});
  await pool.query('DELETE FROM media_assets WHERE owner_id=$1',[user]).catch(()=>{});
  await pool.query('DELETE FROM users WHERE id=$1',[user]).catch(()=>{});
  await pool.end();
  await rm(storageDir,{recursive:true,force:true});
 }
});


// The database is the source of paid entitlements; a client cannot submit a tier.
test('PostgreSQL: paid tier controls upload duration and expiry falls back to Free',
 {skip:!process.env.MOMENTO_TEST_DATABASE_URL}, async()=>{
 const {Pool}=await import('pg');
 const pool=new Pool({connectionString:process.env.MOMENTO_TEST_DATABASE_URL});
 const user=randomUUID();
 const storageDir=await mkdtemp(join(tmpdir(),'momento-entitlement-ci-'));
 const makeOpts=(duration, maxDurationMs)=>({
  storageDir,capturedAt:new Date().toISOString(),clientRequestId:randomUUID(),maxDurationMs,
  probeFn:async()=>({format:{duration:String(duration)},streams:[{codec_type:'video',codec_name:'h264',width:640,height:480}]})
 });
 try {
  await pool.query('INSERT INTO users(id,display_name) VALUES($1,$2)',[user,'Entitlement CI']);
  const free=await getEffectiveEntitlement(pool,user);
  assert.deepEqual(free,{tier:'FREE',maxDurationMs:2000,customEmojiLimit:0,canUseCustomEmojis:false,canCreateRoomEmojiPacks:false,storageQuotaBytes:5*1024**3,offlineCacheBytes:256*1024**2,profileThemeLevel:'BASE',filterLevel:'BASE',dayFilmLevel:'BASIC',analyticsLevel:'BASIC',scheduledPublicationLimit:0,roomManagementLevel:'BASIC',familyPlanAvailable:false,familySeatsIncluded:1,animatedAvatarLevel:'NONE',exportQuality:'STANDARD',canExportFullArchive:false});
  const blocked=await storeMomentUpload(pool,user,Buffer.from('free-six-seconds'),makeOpts(6.5,free.maxDurationMs));
  assert.equal(blocked.error,'INVALID_VIDEO_DURATION');

  await pool.query(`INSERT INTO user_entitlements(user_id,tier,source,status,started_at,expires_at)
    VALUES($1,'PRO','ADMIN','ACTIVE',now(),now()+interval '30 days')`,[user]);
  const pro=await getEffectiveEntitlement(pool,user);
  assert.deepEqual(pro,{tier:'PRO',maxDurationMs:7000,customEmojiLimit:10,canUseCustomEmojis:true,canCreateRoomEmojiPacks:true,storageQuotaBytes:100*1024**3,offlineCacheBytes:5*1024**3,profileThemeLevel:'PRO',filterLevel:'ALL',dayFilmLevel:'ADVANCED',analyticsLevel:'ADVANCED',scheduledPublicationLimit:50,roomManagementLevel:'ADVANCED',familyPlanAvailable:true,familySeatsIncluded:1,animatedAvatarLevel:'STANDARD',exportQuality:'FULL_HD',canExportFullArchive:false});
  const accepted=await storeMomentUpload(pool,user,Buffer.from('pro-six-seconds'),makeOpts(6.5,pro.maxDurationMs));
  assert.equal(accepted.moment?.duration_ms,6500,JSON.stringify(accepted));

  await pool.query(`UPDATE user_entitlements SET tier='PRO_MAX' WHERE user_id=$1`,[user]);
  const proMax=await getEffectiveEntitlement(pool,user);
  assert.deepEqual(proMax,{tier:'PRO_MAX',maxDurationMs:10000,customEmojiLimit:25,canUseCustomEmojis:true,canCreateRoomEmojiPacks:true,storageQuotaBytes:500*1024**3,offlineCacheBytes:20*1024**3,profileThemeLevel:'MAX',filterLevel:'ALL',dayFilmLevel:'MAX',analyticsLevel:'FULL',scheduledPublicationLimit:200,roomManagementLevel:'MAX',familyPlanAvailable:true,familySeatsIncluded:5,animatedAvatarLevel:'PREMIUM',exportQuality:'MAX_SOURCE',canExportFullArchive:true});
  const maxAccepted=await storeMomentUpload(pool,user,Buffer.from('max-ten-seconds'),makeOpts(10,proMax.maxDurationMs));
  assert.equal(maxAccepted.moment?.duration_ms,10000,JSON.stringify(maxAccepted));

  await pool.query(`UPDATE user_entitlements SET status='EXPIRED', expires_at=now()-interval '1 second' WHERE user_id=$1`,[user]);
  assert.equal((await getEffectiveEntitlement(pool,user)).tier,'FREE');
  assert.equal((await getEffectiveEntitlement(pool,user)).maxDurationMs,2000);
 } finally {
  await pool.query('DELETE FROM moments WHERE owner_id=$1',[user]).catch(()=>{});
  await pool.query('DELETE FROM upload_idempotency WHERE user_id=$1',[user]).catch(()=>{});
  await pool.query('DELETE FROM media_assets WHERE owner_id=$1',[user]).catch(()=>{});
  await pool.query('DELETE FROM users WHERE id=$1',[user]).catch(()=>{});
  await pool.end();
  await rm(storageDir,{recursive:true,force:true});
 }
});


test('PostgreSQL: room creator manages custom roles and assigned permissions are enforced', 
 {skip:!process.env.MOMENTO_TEST_DATABASE_URL}, async()=>{
 const {Pool}=await import('pg');
 const pool=new Pool({connectionString:process.env.MOMENTO_TEST_DATABASE_URL});
 const owner=randomUUID(),member=randomUUID(),removedMember=randomUUID(),roomKey=randomUUID();
 try {
  await pool.query('INSERT INTO users(id,display_name) VALUES($1,$2),($3,$4),($5,$6)',[owner,'Room owner',member,'Room member',removedMember,'Removable member']);
  const room=await createSpace(pool,owner,{name:'Roles test',description:'',kind:'CIRCLE',visibility:'PRIVATE',joinPolicy:'INVITE_ONLY'},roomKey);
  await pool.query(`INSERT INTO space_members(space_id,user_id,role,role_id)
    SELECT $1,$2,'MEMBER',id FROM space_roles WHERE space_id=$1 AND role_key='MEMBER'`,[room.id,member]);
  const role=await createSpaceRole(pool,owner,room.id,{name:'Монтажёр',permissions:['film.edit','moments.add','timeline.read','timeline.pin','comments.create','members.remove']});
  assert.ok(role.role?.id,JSON.stringify(role));
  assert.equal((await listSpaceRoles(pool,owner,room.id)).canManage,true);
  assert.equal(await hasSpacePermission(pool,member,room.id,'roles.manage'),false);
  assert.equal(await hasSpacePermission(pool,member,room.id,'film.edit'),false);
  assert.deepEqual(await assignSpaceRole(pool,owner,room.id,member,role.role.id),{member:{user_id:member,role_id:role.role.id}});
  assert.equal(await hasSpacePermission(pool,member,room.id,'film.edit'),true);
  assert.equal(await hasSpacePermission(pool,member,room.id,'room.delete'),false);
  const asset=randomUUID();
  await pool.query(`INSERT INTO media_assets(id,owner_id,storage_key,mime_type,byte_size,duration_ms,status)
    VALUES($1,$2,$3,'video/mp4',100,2000,'READY')`,[asset,member,asset+'.mp4']);
  const moment=await pool.query(`INSERT INTO moments(owner_id,media_asset_id,captured_at,duration_ms)
    VALUES($1,$2,now(),2000) RETURNING id`,[member,asset]);
  assert.equal((await attachMoment(pool,member,room.id,moment.rows[0].id)).momentId,moment.rows[0].id);
  const createdComment=await createMomentComment(pool,member,moment.rows[0].id,'Привет из комнаты');
  assert.equal(createdComment.comment.body,'Привет из комнаты',JSON.stringify(createdComment));
  const roomComments=await listSpaceComments(pool,member,room.id);
  assert.ok(roomComments.items.some(item=>item.id===createdComment.comment.id));
  assert.deepEqual(await deleteMomentComment(pool,member,createdComment.comment.id),{deleted:true,commentId:createdComment.comment.id});
  const pinned=await pinRoomMoment(pool,member,room.id,moment.rows[0].id);
  assert.equal(pinned.pin.moment_id,moment.rows[0].id);
  assert.equal(await hasSpacePermission(pool,member,room.id,'timeline.read'),true);
  const pinList=await listPinnedRoomMoments(pool,member,room.id);
  assert.equal(pinList.items.length,1);
  assert.equal(pinList.canPin,true);
  assert.deepEqual(await unpinRoomMoment(pool,member,room.id,moment.rows[0].id),{unpinned:true,momentId:moment.rows[0].id});
  await pool.query(`INSERT INTO space_members(space_id,user_id,role,role_id)
    SELECT $1,$2,'MEMBER',id FROM space_roles WHERE space_id=$1 AND role_key='MEMBER'`,[room.id,removedMember]);
  assert.deepEqual(await removeSpaceMember(pool,member,room.id,owner),{error:'OWNER_CANNOT_BE_REMOVED'});
  assert.deepEqual(await removeSpaceMember(pool,member,room.id,member),{error:'USE_LEAVE_ROOM'});
  assert.deepEqual(await removeSpaceMember(pool,member,room.id,removedMember),{removed:true,userId:removedMember});
  const momentId=moment.rows[0].id;
  assert.equal(await getVisibleMomentStorage(pool,owner,momentId),asset+'.mp4');
  assert.equal(await getVisibleMomentStorage(pool,member,momentId),asset+'.mp4');
  assert.equal(await getVisibleMomentStorage(pool,removedMember,momentId),null);
  const restricted=await createSpaceRole(pool,owner,room.id,{name:'Без шкалы',permissions:['comments.create']});
  assert.ok(restricted.role?.id,JSON.stringify(restricted));
  assert.ok((await assignSpaceRole(pool,owner,room.id,removedMember,restricted.role.id)).error);
  await pool.query('INSERT INTO space_members(space_id,user_id,role,role_id) VALUES($1,$2,$3,$4)',
    [room.id,removedMember,'MEMBER',restricted.role.id]);
  assert.deepEqual(await getRoomTimeline(pool,removedMember,room.id,null,null,20),{error:'FORBIDDEN'});
  assert.equal(await getVisibleMomentStorage(pool,removedMember,momentId),null);
  assert.equal(await getVisibleMomentStorage(pool,null,momentId),null);

  const filmInput=validateRoomFilmInput({
    title:'Фильм комнаты',style:'CINEMATIC',musicMode:'AUTO',expectedRevision:0,
    clips:[{momentId:moment.rows[0].id,position:0,trackIndex:0,trimStartMs:0,trimEndMs:2000,transitionAfter:'CUT'}]
  });
  assert.equal(filmInput.error,undefined);
  const film=await saveRoomFilm(pool,member,room.id,filmInput.value);
  assert.equal(film.project.revision,1,JSON.stringify(film));
  assert.equal(film.clips.length,1);
  assert.equal((await getRoomFilm(pool,member,room.id)).clips.length,1);
  const stale=await saveRoomFilm(pool,member,room.id,{...filmInput.value,expectedRevision:0});
  assert.equal(stale.error,'FILM_REVISION_CONFLICT');
  assert.equal(stale.currentRevision,1);
  const updated=await saveRoomFilm(pool,member,room.id,{...filmInput.value,expectedRevision:1,style:'DYNAMIC'});
  assert.equal(updated.project.revision,2);
  assert.equal(updated.project.style,'DYNAMIC');
  assert.equal((await publishRoom(pool,member,room.id)).error,'FORBIDDEN');
  assert.deepEqual(await deleteSpaceRole(pool,owner,room.id,role.role.id),{error:'ROLE_IN_USE'});
  const memberRole=await pool.query(`SELECT id FROM space_roles WHERE space_id=$1 AND role_key='MEMBER'`,[room.id]);
  assert.ok((await assignSpaceRole(pool,owner,room.id,member,memberRole.rows[0].id)).member);
  assert.deepEqual(await deleteSpaceRole(pool,owner,room.id,role.role.id),{deleted:true,roleId:role.role.id});
  const ownerRole=await pool.query(`SELECT id FROM space_roles WHERE space_id=$1 AND role_key='OWNER'`,[room.id]);
  assert.deepEqual(await assignSpaceRole(pool,owner,room.id,member,ownerRole.rows[0].id),{error:'ROLE_NOT_ASSIGNABLE'});
 } finally {
  const testUsers=[owner,member,removedMember];
  await pool.query('DELETE FROM spaces WHERE owner_id=$1',[owner]).catch(()=>{});
  await pool.query('DELETE FROM moments WHERE owner_id=ANY($1::uuid[])',[testUsers]).catch(()=>{});
  await pool.query('DELETE FROM upload_idempotency WHERE user_id=ANY($1::uuid[])',[testUsers]).catch(()=>{});
  await pool.query('DELETE FROM media_assets WHERE owner_id=ANY($1::uuid[])',[testUsers]).catch(()=>{});
  await pool.query('DELETE FROM users WHERE id=ANY($1::uuid[])',[testUsers]).catch(()=>{});
  await pool.end();
 }
});
