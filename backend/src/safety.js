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
