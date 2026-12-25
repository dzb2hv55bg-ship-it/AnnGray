import { hasSpacePermission } from './space-permissions.js';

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
