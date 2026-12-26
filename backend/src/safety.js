const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const REPORT_REASONS = new Set(['SPAM', 'HARASSMENT', 'INAPPROPRIATE', 'CHILD_SAFETY', 'IMPERSONATION', 'OTHER']);

export function validateSafetyReport(body) {
  if (!body || typeof body !== 'object' || Array.isArray(body)) return { error: 'INVALID_REPORT' };
  const targets = ['targetUserId', 'targetSpaceId', 'targetMomentId'].filter(key => body[key] != null);
  if (targets.length !== 1 || !UUID.test(body[targets[0]])) return { error: 'INVALID_REPORT_TARGET' };
  if (!REPORT_REASONS.has(body.reason)) return { error: 'INVALID_REPORT_REASON' };
  const details = body.details == null ? '' : body.details;
  if (typeof details !== 'string' || [...details].length > 1000 ||
      [...details].some(ch => { const cp = ch.codePointAt(0); return cp <= 8 || cp === 11 || cp === 12 || (cp >= 14 && cp <= 31) || cp === 127; })) {
    return { error: 'INVALID_REPORT_DETAILS' };
  }
  return { value: { targetKey: targets[0], targetId: body[targets[0]], reason: body.reason, details: details.trim() } };
}

export async function createSafetyReport(pool, reporterId, body) {
  const parsed = validateSafetyReport(body);
  if (parsed.error) return parsed;
  const { targetKey, targetId, reason, details } = parsed.value;
  if (targetKey === 'targetUserId' && targetId === reporterId) return { error: 'CANNOT_REPORT_SELF' };
  const column = targetKey === 'targetUserId' ? 'target_user_id'
    : targetKey === 'targetSpaceId' ? 'target_space_id' : 'target_moment_id';
  const result = await pool.query(
    `INSERT INTO safety_reports(reporter_id,${column},reason,details)
     VALUES($1,$2,$3,$4) RETURNING id,status,created_at`,
    [reporterId, targetId, reason, details || null],
  );
  return { report: result.rows[0] };
}

export async function blockUser(pool, blockerId, blockedId) {
  if (typeof blockedId !== 'string' || !UUID.test(blockedId) || blockerId === blockedId) return { error: 'INVALID_BLOCK_TARGET' };
  const result = await pool.query(
    `INSERT INTO user_blocks(blocker_id,blocked_id)
     SELECT $1,u.id FROM users u WHERE u.id=$2 AND u.deleted_at IS NULL
     ON CONFLICT(blocker_id,blocked_id) DO NOTHING
     RETURNING blocked_id`,
    [blockerId, blockedId],
  );
  if (!result.rowCount) {
    const exists = await pool.query('SELECT 1 FROM users WHERE id=$1 AND deleted_at IS NULL', [blockedId]);
    if (!exists.rowCount) return { error: 'USER_NOT_FOUND' };
  }
  return { blocked: true, userId: blockedId };
}

export async function unblockUser(pool, blockerId, blockedId) {
  if (typeof blockedId !== 'string' || !UUID.test(blockedId) || blockerId === blockedId) return { error: 'INVALID_BLOCK_TARGET' };
  await pool.query('DELETE FROM user_blocks WHERE blocker_id=$1 AND blocked_id=$2', [blockerId, blockedId]);
  return { blocked: false, userId: blockedId };
}

export async function listBlockedUsers(pool, blockerId) {
  const result = await pool.query(
    `SELECT u.id,u.display_name,b.created_at
       FROM user_blocks b JOIN users u ON u.id=b.blocked_id
      WHERE b.blocker_id=$1 AND u.deleted_at IS NULL
      ORDER BY b.created_at DESC LIMIT 500`,
    [blockerId],
  );
  return { items: result.rows };
}


export async function listSafetyReports(pool, limit = 50) {
  const boundedLimit = Number.isInteger(limit) ? Math.min(100, Math.max(1, limit)) : 50;
  const result = await pool.query(
    `SELECT r.id,r.reporter_id,reporter.display_name AS reporter_name,r.target_user_id,
       target_user.display_name AS target_user_name,r.target_space_id,target_space.name AS target_space_name,
       r.target_moment_id,r.reason,r.details,r.status,r.created_at,r.reviewed_by,r.reviewed_at,r.resolution_note
      FROM safety_reports r
      JOIN users reporter ON reporter.id=r.reporter_id
      LEFT JOIN users target_user ON target_user.id=r.target_user_id
      LEFT JOIN spaces target_space ON target_space.id=r.target_space_id
     WHERE r.status='OPEN'
     ORDER BY r.created_at ASC LIMIT $1`,
    [boundedLimit],
  );
  return { items: result.rows };
}

export async function reviewSafetyReport(pool, moderatorId, reportId, decision, note = '') {
  if (typeof reportId !== 'string' || !UUID.test(reportId)) return { error: 'INVALID_REPORT_ID' };
  if (!['RESOLVED', 'DISMISSED'].includes(decision)) return { error: 'INVALID_REPORT_DECISION' };
  if (typeof note !== 'string' || [...note].length > 500) return { error: 'INVALID_RESOLUTION_NOTE' };
  const result = await pool.query(
    `UPDATE safety_reports SET status=$2,reviewed_by=$3,reviewed_at=now(),resolution_note=$4
      WHERE id=$1 AND status='OPEN'
      RETURNING id,status,reviewed_at,resolution_note`,
    [reportId, decision, moderatorId, note.trim() || null],
  );
  return result.rowCount ? { report: result.rows[0] } : { error: 'REPORT_NOT_OPEN' };
}
