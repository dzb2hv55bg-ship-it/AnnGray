import { hasSpacePermission } from './space-permissions.js';

const ALLOWED_REACTIONS = new Set(['HEART', 'SMILE', 'WOW']);
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

export function validateMomentReaction(value) {
  return typeof value === 'string' && ALLOWED_REACTIONS.has(value)
    ? { value }
    : { error: 'INVALID_REACTION' };
}

async function accessibleRoomForMoment(db, userId, momentId) {
  const result = await db.query(
    `SELECT s.id AS space_id,s.owner_id,
        EXISTS(SELECT 1 FROM space_members sm WHERE sm.space_id=s.id AND sm.user_id=$2) AS is_member
       FROM moment_audiences ma
       JOIN moments m ON m.id=ma.moment_id AND m.deleted_at IS NULL AND m.moderation='VISIBLE'
       JOIN media_assets a ON a.id=m.media_asset_id AND a.status='READY' AND a.deleted_at IS NULL
       JOIN spaces s ON s.id=ma.space_id AND s.archived_at IS NULL AND s.completed_at IS NULL
      WHERE ma.moment_id=$1
        AND (s.owner_id=$2 OR EXISTS(
          SELECT 1 FROM space_members sm WHERE sm.space_id=s.id AND sm.user_id=$2
        ) OR (s.visibility='PUBLIC' AND s.published_at IS NOT NULL))
        AND NOT EXISTS(SELECT 1 FROM user_blocks b WHERE
          (b.blocker_id=$2 AND b.blocked_id=m.owner_id) OR
          (b.blocker_id=m.owner_id AND b.blocked_id=$2) OR
          (b.blocker_id=$2 AND b.blocked_id=s.owner_id) OR
          (b.blocker_id=s.owner_id AND b.blocked_id=$2))
      ORDER BY (s.owner_id=$2) DESC, ma.space_id
      LIMIT 1`,
    [momentId,userId],
  );
  return result.rows[0] ?? null;
}

export async function setMomentReaction(pool, userId, momentId, reactionInput) {
  const validated = validateMomentReaction(reactionInput);
  if (validated.error) return validated;
  if (!UUID.test(momentId)) return { error: 'MOMENT_UNAVAILABLE' };
  const room = await accessibleRoomForMoment(pool,userId,momentId);
  if (!room) return { error: 'MOMENT_UNAVAILABLE' };
  if (room.is_member && room.owner_id !== userId &&
      !await hasSpacePermission(pool,userId,room.space_id,'timeline.read')) return { error: 'FORBIDDEN' };
  const result = await pool.query(
    `INSERT INTO reactions(moment_id,user_id,reaction)
     VALUES($1,$2,$3)
     ON CONFLICT(moment_id,user_id) DO UPDATE SET reaction=EXCLUDED.reaction,created_at=now()
     RETURNING moment_id,reaction`,
    [momentId,userId,validated.value],
  );
  return { reaction: result.rows[0] };
}

export async function removeMomentReaction(pool, userId, momentId) {
  if (!UUID.test(momentId)) return { error: 'MOMENT_UNAVAILABLE' };
  const room = await accessibleRoomForMoment(pool,userId,momentId);
  if (!room) return { error: 'MOMENT_UNAVAILABLE' };
  if (room.is_member && room.owner_id !== userId &&
      !await hasSpacePermission(pool,userId,room.space_id,'timeline.read')) return { error: 'FORBIDDEN' };
  await pool.query('DELETE FROM reactions WHERE moment_id=$1 AND user_id=$2',[momentId,userId]);
  return { removed: true, momentId };
}

export async function listSpaceReactions(pool, userId, spaceId) {
  if (!UUID.test(spaceId)) return { error: 'FORBIDDEN' };
  const room = await pool.query(
    `SELECT s.owner_id,
        EXISTS(SELECT 1 FROM space_members sm WHERE sm.space_id=s.id AND sm.user_id=$2) AS is_member
       FROM spaces s
      WHERE s.id=$1 AND s.archived_at IS NULL AND s.completed_at IS NULL
        AND (s.owner_id=$2 OR EXISTS(
          SELECT 1 FROM space_members sm WHERE sm.space_id=s.id AND sm.user_id=$2
        ) OR (s.visibility='PUBLIC' AND s.published_at IS NOT NULL))
        AND NOT EXISTS(SELECT 1 FROM user_blocks b WHERE
          (b.blocker_id=$2 AND b.blocked_id=s.owner_id) OR
          (b.blocker_id=s.owner_id AND b.blocked_id=$2))`,
    [spaceId,userId],
  );
  if (!room.rowCount) return { error: 'FORBIDDEN' };
  if (room.rows[0].is_member && room.rows[0].owner_id !== userId &&
      !await hasSpacePermission(pool,userId,spaceId,'timeline.read')) return { error: 'FORBIDDEN' };
  const result = await pool.query(
    `SELECT r.moment_id,r.reaction
       FROM reactions r
       JOIN moment_audiences ma ON ma.moment_id=r.moment_id AND ma.space_id=$1
       JOIN moments m ON m.id=r.moment_id AND m.deleted_at IS NULL AND m.moderation='VISIBLE'
       JOIN media_assets a ON a.id=m.media_asset_id AND a.status='READY' AND a.deleted_at IS NULL
      WHERE r.user_id=$2
      ORDER BY r.created_at DESC`,
    [spaceId,userId],
  );
  return { items: result.rows };
}
