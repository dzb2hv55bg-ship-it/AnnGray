export const SPACE_PERMISSIONS = Object.freeze([
  'room.edit','room.publish','room.archive','room.delete','roles.manage',
  'members.invite','members.review','members.remove','invites.manage',
  'moments.add','moments.delete_own','moments.delete_any','timeline.read',
  'timeline.pin','comments.create','comments.moderate',
  'film.view','film.edit','film.export',
]);
const permissionSet = new Set(SPACE_PERMISSIONS.filter(permission => permission !== 'roles.manage'));

export function validateSpaceRoleInput(body) {
  const name = typeof body?.name === 'string' ? body.name.trim() : '';
  const permissions = body?.permissions;
  if (name.length < 2 || name.length > 40) return { error: 'INVALID_ROLE_NAME' };
  if (!Array.isArray(permissions) || permissions.length > permissionSet.size ||
      permissions.some(p => typeof p !== 'string' || !permissionSet.has(p)) ||
      new Set(permissions).size !== permissions.length) return { error: 'INVALID_ROLE_PERMISSIONS' };
  return { value: { name, permissions: [...permissions].sort() } };
}

async function isRoomOwner(db, userId, spaceId, lock = false) {
  const result = await db.query(
    `SELECT 1 FROM spaces WHERE id=$1 AND owner_id=$2 AND archived_at IS NULL ${lock ? 'FOR UPDATE' : ''}`,
    [spaceId,userId],
  );
  return result.rowCount === 1;
}

export async function listSpaceRoles(pool,userId,spaceId) {
  const member=await pool.query(
    `SELECT s.owner_id FROM spaces s WHERE s.id=$1 AND s.archived_at IS NULL
      AND EXISTS(SELECT 1 FROM space_members WHERE space_id=$1 AND user_id=$2)`,
    [spaceId,userId],
  );
  if(!member.rowCount) return {error:'FORBIDDEN'};
  const result=await pool.query(
    `SELECT id,name,role_key,permissions,is_system,created_at,updated_at
       FROM space_roles WHERE space_id=$1 ORDER BY is_system DESC,created_at ASC,id ASC`,
    [spaceId],
  );
  return {items:result.rows,canManage:member.rows[0].owner_id===userId};
}

export async function listSpaceMembers(pool,userId,spaceId) {
  const room=await pool.query(
    `SELECT s.owner_id FROM spaces s
      WHERE s.id=$1 AND s.archived_at IS NULL
        AND EXISTS(SELECT 1 FROM space_members sm WHERE sm.space_id=s.id AND sm.user_id=$2)`,
    [spaceId,userId],
  );
  if(!room.rowCount) return {error:'FORBIDDEN'};
  const result=await pool.query(
    `SELECT sm.user_id,u.display_name,sm.role_id,sr.name AS role_name,sr.role_key,(sm.user_id=$2) AS is_self
       FROM space_members sm
       JOIN users u ON u.id=sm.user_id
       JOIN space_roles sr ON sr.id=sm.role_id AND sr.space_id=sm.space_id
      WHERE sm.space_id=$1
      ORDER BY (sm.user_id=(SELECT owner_id FROM spaces WHERE id=$1)) DESC,sm.joined_at ASC`,
    [spaceId],
  );
  const canRemove=await hasSpacePermission(pool,userId,spaceId,'members.remove');
  return {items:result.rows,canManage:room.rows[0].owner_id===userId,canRemove};
}

export async function createSpaceRole(pool,userId,spaceId,input) {
  const client=await pool.connect();
  try {
    await client.query('BEGIN');
    if(!await isRoomOwner(client,userId,spaceId,true)){await client.query('ROLLBACK');return {error:'FORBIDDEN'};}
    const result=await client.query(
      `INSERT INTO space_roles(space_id,name,permissions,is_system,created_by)
       VALUES($1,$2,$3,FALSE,$4) RETURNING id,name,permissions,is_system,created_at`,
      [spaceId,input.name,input.permissions,userId],
    );
    await client.query('COMMIT');
    return {role:result.rows[0]};
  } catch(error) {
    await client.query('ROLLBACK');
    if(error.code==='23505') return {error:'ROLE_NAME_EXISTS'};
    throw error;
  } finally {client.release();}
}

export async function updateSpaceRole(pool,userId,spaceId,roleId,input) {
  const client=await pool.connect();
  try {
    await client.query('BEGIN');
    if(!await isRoomOwner(client,userId,spaceId,true)){await client.query('ROLLBACK');return {error:'FORBIDDEN'};}
    const result=await client.query(
      `UPDATE space_roles SET name=$3,permissions=$4,updated_at=now()
       WHERE id=$1 AND space_id=$2 AND is_system=FALSE
         AND NOT EXISTS(SELECT 1 FROM space_members WHERE space_id=$2 AND role_id=$1 AND user_id=(SELECT owner_id FROM spaces WHERE id=$2))
       RETURNING id,name,permissions,is_system,updated_at`,
      [roleId,spaceId,input.name,input.permissions],
    );
    if(!result.rowCount){await client.query('ROLLBACK');return {error:'ROLE_NOT_EDITABLE'};}
    await client.query('COMMIT');
    return {role:result.rows[0]};
  } catch(error) {
    await client.query('ROLLBACK');
    if(error.code==='23505') return {error:'ROLE_NAME_EXISTS'};
    throw error;
  } finally {client.release();}
}

export async function deleteSpaceRole(pool,userId,spaceId,roleId) {
  const client=await pool.connect();
  try {
    await client.query('BEGIN');
    if(!await isRoomOwner(client,userId,spaceId,true)){await client.query('ROLLBACK');return {error:'FORBIDDEN'};}
    const used=await client.query('SELECT 1 FROM space_members WHERE space_id=$1 AND role_id=$2 LIMIT 1',[spaceId,roleId]);
    if(used.rowCount){await client.query('ROLLBACK');return {error:'ROLE_IN_USE'};}
    const removed=await client.query('DELETE FROM space_roles WHERE id=$1 AND space_id=$2 AND is_system=FALSE RETURNING id',[roleId,spaceId]);
    if(!removed.rowCount){await client.query('ROLLBACK');return {error:'ROLE_NOT_DELETABLE'};}
    await client.query('COMMIT');
    return {deleted:true,roleId};
  } catch(error){await client.query('ROLLBACK');throw error;}
  finally{client.release();}
}

export async function assignSpaceRole(pool,userId,spaceId,targetUserId,roleId) {
  const client=await pool.connect();
  try {
    await client.query('BEGIN');
    if(!await isRoomOwner(client,userId,spaceId,true)){await client.query('ROLLBACK');return {error:'FORBIDDEN'};}
    const role=await client.query(
      `SELECT id,role_key FROM space_roles WHERE id=$1 AND space_id=$2 AND NOT (is_system AND role_key='OWNER')`,
      [roleId,spaceId],
    );
    if(!role.rowCount){await client.query('ROLLBACK');return {error:'ROLE_NOT_ASSIGNABLE'};}
    const target=await client.query(
      `UPDATE space_members SET role_id=$3,role='MEMBER'
       WHERE space_id=$1 AND user_id=$2
         AND user_id<>(SELECT owner_id FROM spaces WHERE id=$1)
       RETURNING user_id,role_id`,
      [spaceId,targetUserId,roleId],
    );
    if(!target.rowCount){await client.query('ROLLBACK');return {error:'MEMBER_NOT_FOUND'};}
    await client.query('COMMIT');
    return {member:target.rows[0]};
  } catch(error){await client.query('ROLLBACK');throw error;}
  finally{client.release();}
}


export async function removeSpaceMember(pool,userId,spaceId,targetUserId) {
  if(userId===targetUserId) return {error:'CANNOT_REMOVE_SELF'};
  const client=await pool.connect();
  try {
    await client.query('BEGIN');
    const room=await client.query(
      'SELECT owner_id FROM spaces WHERE id=$1 AND archived_at IS NULL FOR UPDATE',
      [spaceId],
    );
    if(!room.rowCount){await client.query('ROLLBACK');return {error:'ROOM_NOT_FOUND'};}
    if(!await hasSpacePermission(client,userId,spaceId,'members.remove')) {
      await client.query('ROLLBACK');
      return {error:'FORBIDDEN'};
    }
    if(room.rows[0].owner_id===targetUserId) {
      await client.query('ROLLBACK');
      return {error:'OWNER_PROTECTED'};
    }
    const removed=await client.query(
      'DELETE FROM space_members WHERE space_id=$1 AND user_id=$2 RETURNING user_id',
      [spaceId,targetUserId],
    );
    if(!removed.rowCount){await client.query('ROLLBACK');return {error:'MEMBER_NOT_FOUND'};}
    await client.query('COMMIT');
    return {removed:true,userId:targetUserId};
  } catch(error) {
    await client.query('ROLLBACK');
    throw error;
  } finally {client.release();}
}

export async function hasSpacePermission(db,userId,spaceId,permission) {
  if(!permissionSet.has(permission)) return false;
  const result=await db.query(
    `SELECT 1 FROM spaces s
      JOIN space_members sm ON sm.space_id=s.id AND sm.user_id=$2
      JOIN space_roles sr ON sr.id=sm.role_id AND sr.space_id=s.id
     WHERE s.id=$1 AND s.archived_at IS NULL AND s.owner_id<>$2
       AND (sr.permissions @> ARRAY[$3]::TEXT[] OR ($3='film.view' AND sr.permissions && ARRAY['film.edit','film.export']::TEXT[]))
     UNION ALL
     SELECT 1 FROM spaces s WHERE s.id=$1 AND s.owner_id=$2 AND s.archived_at IS NULL
     LIMIT 1`,
    [spaceId,userId,permission],
  );
  return result.rowCount===1;
}
