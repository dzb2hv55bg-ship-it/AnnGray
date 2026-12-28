import { hasSpacePermission } from './space-permissions.js';

const COMMENT_LIMIT = 500;

export function validateCommentBody(value) {
  if (typeof value !== 'string') return { error: 'INVALID_COMMENT' };
  const body = value.trim();
  if (body.length < 1 || body.length > COMMENT_LIMIT) return { error: 'INVALID_COMMENT' };
  return { value: body };
}

async function visibleMomentRoom(db, userId, momentId, lock = false) {
  const result = await db.query(
    `SELECT ma.space_id, s.owner_id,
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
      LIMIT 1 ${lock ? 'FOR UPDATE OF m' : ''}`,
    [momentId, userId],
  );
  return result.rows[0] ?? null;
}

export async function listMomentComments(pool, userId, momentId, limit = 100) {
  const room = await visibleMomentRoom(pool, userId, momentId);
  if (!room) return { error: 'MOMENT_UNAVAILABLE' };
  const result = await pool.query(
    `SELECT c.id,c.moment_id,c.author_id,u.display_name,c.body,c.created_at
       FROM comments c
       JOIN users u ON u.id=c.author_id AND u.deleted_at IS NULL
      JOIN moments m ON m.id=c.moment_id AND m.deleted_at IS NULL AND m.moderation='VISIBLE'
      WHERE c.moment_id=$1 AND c.deleted_at IS NULL
        AND NOT EXISTS(SELECT 1 FROM user_blocks b WHERE
          (b.blocker_id=$2 AND b.blocked_id=c.author_id) OR
          (b.blocker_id=c.author_id AND b.blocked_id=$2) OR
          (b.blocker_id=m.owner_id AND b.blocked_id=c.author_id) OR
          (b.blocker_id=c.author_id AND b.blocked_id=m.owner_id))
      ORDER BY c.created_at ASC,c.id ASC
      LIMIT $3`,
    [momentId,userId,limit],
  );
  return { items: result.rows };
}

export async function listSpaceComments(pool, userId, spaceId, limit = 500) {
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
      !await hasSpacePermission(pool,userId,spaceId,'timeline.read')) {
    return { error: 'FORBIDDEN' };
  }
  const result = await pool.query(
    `SELECT c.id,c.moment_id,c.author_id,u.display_name,c.body,c.created_at
       FROM comments c
       JOIN moment_audiences ma ON ma.moment_id=c.moment_id AND ma.space_id=$1
       JOIN moments m ON m.id=c.moment_id AND m.deleted_at IS NULL AND m.moderation='VISIBLE'
       JOIN media_assets a ON a.id=m.media_asset_id AND a.status='READY' AND a.deleted_at IS NULL
       JOIN users u ON u.id=c.author_id AND u.deleted_at IS NULL
      WHERE c.deleted_at IS NULL
        AND NOT EXISTS(SELECT 1 FROM user_blocks b WHERE
          (b.blocker_id=$2 AND b.blocked_id=c.author_id) OR
          (b.blocker_id=c.author_id AND b.blocked_id=$2) OR
          (b.blocker_id=m.owner_id AND b.blocked_id=c.author_id) OR
          (b.blocker_id=c.author_id AND b.blocked_id=m.owner_id))
      ORDER BY c.created_at ASC,c.id ASC
      LIMIT $3`,
    [spaceId,userId,limit],
  );
  return { items: result.rows };
}

export async function createMomentComment(pool, userId, momentId, bodyInput) {
  const validated = validateCommentBody(bodyInput);
  if (validated.error) return validated;
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    const room = await visibleMomentRoom(client, userId, momentId, true);
    if (!room) {
      await client.query('ROLLBACK');
      return { error: 'MOMENT_UNAVAILABLE' };
    }
    if (room.is_member && room.owner_id !== userId &&
        !await hasSpacePermission(client,userId,room.space_id,'comments.create')) {
      await client.query('ROLLBACK');
      return { error: 'FORBIDDEN' };
    }
    const result = await client.query(
      `INSERT INTO comments(moment_id,author_id,body)
       VALUES($1,$2,$3)
       RETURNING id,moment_id,author_id,body,created_at`,
      [momentId,userId,validated.value],
    );
    await client.query('COMMIT');
    return { comment: result.rows[0] };
  } catch (error) {
    await client.query('ROLLBACK');
    throw error;
  } finally {
    client.release();
  }
}

export async function deleteMomentComment(pool, userId, commentId) {
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    const comment = await client.query(
      `SELECT c.id,c.moment_id,c.author_id
         FROM comments c
        WHERE c.id=$1 AND c.deleted_at IS NULL
        FOR UPDATE`,
      [commentId],
    );
    if (!comment.rowCount) {
      await client.query('ROLLBACK');
      return { error: 'COMMENT_NOT_FOUND' };
    }
    const row = comment.rows[0];
    let allowed = row.author_id === userId;
    if (!allowed) {
      const rooms = await client.query(
        `SELECT ma.space_id,s.owner_id
           FROM moment_audiences ma
           JOIN spaces s ON s.id=ma.space_id AND s.archived_at IS NULL
          WHERE ma.moment_id=$1
            AND (s.owner_id=$2 OR EXISTS(
              SELECT 1 FROM space_members sm WHERE sm.space_id=s.id AND sm.user_id=$2
            ))`,
        [row.moment_id,userId],
      );
      for (const room of rooms.rows) {
        if (room.owner_id === userId ||
            await hasSpacePermission(client,userId,room.space_id,'comments.moderate')) {
          allowed = true;
          break;
        }
      }
    }
    if (!allowed) {
      await client.query('ROLLBACK');
      return { error: 'FORBIDDEN' };
    }
    await client.query('UPDATE comments SET deleted_at=now() WHERE id=$1',[commentId]);
    await client.query('COMMIT');
    return { deleted: true, commentId };
  } catch (error) {
    await client.query('ROLLBACK');
    throw error;
  } finally {
    client.release();
  }
}
