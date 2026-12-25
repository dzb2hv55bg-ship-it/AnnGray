import { hasSpacePermission } from './space-permissions.js';

export async function listPinnedRoomMoments(pool,userId,spaceId) {
  const member=await pool.query(
    `SELECT 1 FROM spaces s
      WHERE s.id=$1 AND s.archived_at IS NULL
        AND EXISTS(SELECT 1 FROM space_members sm WHERE sm.space_id=s.id AND sm.user_id=$2)`,
    [spaceId,userId],
  );
  if(!member.rowCount) return {error:'FORBIDDEN'};
  const result=await pool.query(
    `SELECT m.id,m.owner_id,u.display_name,m.captured_at,m.duration_ms,
            p.position,p.pinned_by,p.pinned_at
       FROM space_pinned_moments p
       JOIN moments m ON m.id=p.moment_id AND m.deleted_at IS NULL AND m.moderation='VISIBLE'
       JOIN media_assets a ON a.id=m.media_asset_id AND a.status='READY' AND a.deleted_at IS NULL
       JOIN users u ON u.id=m.owner_id AND u.deleted_at IS NULL
      WHERE p.space_id=$1 ORDER BY p.position,p.pinned_at`,
    [spaceId],
  );
  const canPin=await hasSpacePermission(pool,userId,spaceId,'timeline.pin');
  return {items:result.rows,canPin};
}

export async function setRoomMomentPinned(pool,userId,spaceId,momentId,pinned) {
  const client=await pool.connect();
  try {
    await client.query('BEGIN');
    const room=await client.query(
      'SELECT id FROM spaces WHERE id=$1 AND archived_at IS NULL AND completed_at IS NULL FOR UPDATE',
      [spaceId],
    );
    if(!room.rowCount){await client.query('ROLLBACK');return {error:'ROOM_NOT_EDITABLE'};}
    if(!await hasSpacePermission(client,userId,spaceId,'timeline.pin')) {
      await client.query('ROLLBACK');return {error:'FORBIDDEN'};
    }
    if(pinned) {
      const moment=await client.query(
        `SELECT 1 FROM moments m
          JOIN moment_audiences ma ON ma.moment_id=m.id AND ma.space_id=$2
          JOIN media_assets a ON a.id=m.media_asset_id AND a.status='READY' AND a.deleted_at IS NULL
         WHERE m.id=$1 AND m.deleted_at IS NULL AND m.moderation='VISIBLE'`,
        [momentId,spaceId],
      );
      if(!moment.rowCount){await client.query('ROLLBACK');return {error:'MOMENT_NOT_AVAILABLE'};}
      const existing=await client.query('SELECT position FROM space_pinned_moments WHERE space_id=$1 AND moment_id=$2',[spaceId,momentId]);
      if(existing.rowCount){await client.query('COMMIT');return {pinned:true,alreadyPinned:true};}
      const count=await client.query('SELECT count(*)::int AS count FROM space_pinned_moments WHERE space_id=$1',[spaceId]);
      if(count.rows[0].count>=50){await client.query('ROLLBACK');return {error:'PIN_LIMIT_REACHED'};}
      const position=await client.query('SELECT COALESCE(max(position),-1)+1 AS position FROM space_pinned_moments WHERE space_id=$1',[spaceId]);
      await client.query(
        'INSERT INTO space_pinned_moments(space_id,moment_id,pinned_by,position) VALUES($1,$2,$3,$4)',
        [spaceId,momentId,userId,position.rows[0].position],
      );
      await client.query('COMMIT');
      return {pinned:true,alreadyPinned:false};
    }
    const removed=await client.query(
      'DELETE FROM space_pinned_moments WHERE space_id=$1 AND moment_id=$2 RETURNING moment_id',
      [spaceId,momentId],
    );
    await client.query('COMMIT');
    return {pinned:false,removed:removed.rowCount===1};
  } catch(error){await client.query('ROLLBACK');throw error;}
  finally{client.release();}
}

export async function removeSpaceMember(pool,actorId,spaceId,targetUserId) {
  const client=await pool.connect();
  try {
    await client.query('BEGIN');
    const room=await client.query(
      'SELECT owner_id FROM spaces WHERE id=$1 AND archived_at IS NULL FOR UPDATE',
      [spaceId],
    );
    if(!room.rowCount){await client.query('ROLLBACK');return {error:'ROOM_NOT_FOUND'};}
    if(targetUserId===actorId){await client.query('ROLLBACK');return {error:'USE_LEAVE_ROOM'};}
    if(targetUserId===room.rows[0].owner_id){await client.query('ROLLBACK');return {error:'OWNER_CANNOT_BE_REMOVED'};}
    if(!await hasSpacePermission(client,actorId,spaceId,'members.remove')) {
      await client.query('ROLLBACK');return {error:'FORBIDDEN'};
    }
    const removed=await client.query(
      'DELETE FROM space_members WHERE space_id=$1 AND user_id=$2 RETURNING user_id',
      [spaceId,targetUserId],
    );
    if(!removed.rowCount){await client.query('ROLLBACK');return {error:'MEMBER_NOT_FOUND'};}
    await client.query('COMMIT');
    return {removed:true,userId:targetUserId};
  } catch(error){await client.query('ROLLBACK');throw error;}
  finally{client.release();}
}
