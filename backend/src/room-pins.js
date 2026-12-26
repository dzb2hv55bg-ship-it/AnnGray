import { hasSpacePermission } from './space-permissions.js';

async function canReadRoom(db,userId,spaceId) {
  const result=await db.query(`SELECT s.owner_id,
      EXISTS(SELECT 1 FROM space_members sm WHERE sm.space_id=s.id AND sm.user_id=$2) AS is_member
    FROM spaces s WHERE s.id=$1 AND s.archived_at IS NULL
      AND (EXISTS(SELECT 1 FROM space_members sm WHERE sm.space_id=s.id AND sm.user_id=$2)
        OR (s.visibility='PUBLIC' AND s.published_at IS NOT NULL))
      AND NOT EXISTS(SELECT 1 FROM user_blocks b WHERE
        (b.blocker_id=$2 AND b.blocked_id=s.owner_id) OR
        (b.blocker_id=s.owner_id AND b.blocked_id=$2))`,[spaceId,userId]);
  if(result.rowCount!==1) return false;
  const room=result.rows[0];
  return !room.is_member || room.owner_id===userId ||
    await hasSpacePermission(db,userId,spaceId,'timeline.read');
}

export async function pinRoomMoment(pool,userId,spaceId,momentId) {
  const client=await pool.connect();
  try {
    await client.query('BEGIN');
    const room=await client.query('SELECT id FROM spaces WHERE id=$1 AND archived_at IS NULL AND completed_at IS NULL FOR UPDATE',[spaceId]);
    if(!room.rowCount){await client.query('ROLLBACK');return {error:'ROOM_NOT_EDITABLE'};}
    if(!await hasSpacePermission(client,userId,spaceId,'timeline.pin')) {
      await client.query('ROLLBACK');
      return {error:'FORBIDDEN'};
    }
    const attached=await client.query(`SELECT ma.moment_id FROM moment_audiences ma
      JOIN moments m ON m.id=ma.moment_id AND m.deleted_at IS NULL AND m.moderation='VISIBLE'
      JOIN media_assets a ON a.id=m.media_asset_id AND a.status='READY' AND a.deleted_at IS NULL
      JOIN spaces s ON s.id=ma.space_id AND s.archived_at IS NULL
      WHERE ma.space_id=$1 AND ma.moment_id=$2 FOR UPDATE OF ma`,[spaceId,momentId]);
    if(!attached.rowCount) {
      await client.query('ROLLBACK');
      return {error:'MOMENT_NOT_IN_ROOM'};
    }
    const result=await client.query(`INSERT INTO room_pins(space_id,moment_id,pinned_by)
      VALUES($1,$2,$3)
      ON CONFLICT(space_id,moment_id) DO UPDATE SET pinned_by=EXCLUDED.pinned_by,pinned_at=now()
      RETURNING space_id,moment_id,pinned_by,pinned_at`,[spaceId,momentId,userId]);
    await client.query('COMMIT');
    return {pin:result.rows[0]};
  } catch(error) {
    await client.query('ROLLBACK');
    throw error;
  } finally {client.release();}
}

export async function unpinRoomMoment(pool,userId,spaceId,momentId) {
  const client=await pool.connect();
  try {
    await client.query('BEGIN');
    const room=await client.query('SELECT id FROM spaces WHERE id=$1 AND archived_at IS NULL FOR UPDATE',[spaceId]);
    if(!room.rowCount){await client.query('ROLLBACK');return {error:'ROOM_NOT_FOUND'};}
    if(!await hasSpacePermission(client,userId,spaceId,'timeline.pin')) {
      await client.query('ROLLBACK');
      return {error:'FORBIDDEN'};
    }
    const result=await client.query(`DELETE FROM room_pins
      WHERE space_id=$1 AND moment_id=$2 RETURNING moment_id`,[spaceId,momentId]);
    if(!result.rowCount) {
      await client.query('ROLLBACK');
      return {error:'PIN_NOT_FOUND'};
    }
    await client.query('COMMIT');
    return {unpinned:true,momentId};
  } catch(error) {
    await client.query('ROLLBACK');
    throw error;
  } finally {client.release();}
}

export async function listPinnedRoomMoments(pool,userId,spaceId) {
  if(!await canReadRoom(pool,userId,spaceId)) return {error:'FORBIDDEN'};
  const result=await pool.query(`SELECT m.id,m.owner_id,m.captured_at::text AS captured_at,
      m.duration_ms,m.caption,u.display_name,p.pinned_at,p.pinned_by
    FROM room_pins p
    JOIN moment_audiences ma ON ma.space_id=p.space_id AND ma.moment_id=p.moment_id
    JOIN moments m ON m.id=p.moment_id AND m.deleted_at IS NULL AND m.moderation='VISIBLE'
    JOIN media_assets a ON a.id=m.media_asset_id AND a.status='READY' AND a.deleted_at IS NULL
    JOIN users u ON u.id=m.owner_id AND u.deleted_at IS NULL
    WHERE p.space_id=$1
      AND NOT EXISTS(SELECT 1 FROM user_blocks b WHERE
        (b.blocker_id=$2 AND b.blocked_id=m.owner_id) OR
        (b.blocker_id=m.owner_id AND b.blocked_id=$2))
    ORDER BY p.pinned_at DESC,p.moment_id DESC LIMIT 100`,[spaceId,userId]);
  const canPin=await hasSpacePermission(pool,userId,spaceId,'timeline.pin');
  return {items:result.rows,canPin};
}
