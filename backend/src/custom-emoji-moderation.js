import { rm } from 'node:fs/promises';
import { join } from 'node:path';

const UUID=/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

export function isPlatformModerator(userId, configured=process.env.MOMENTO_MODERATOR_USER_IDS || '') {
  if(typeof userId!=='string'||!UUID.test(userId)) return false;
  const ids=new Set(configured.split(',').map(value=>value.trim().toLowerCase()).filter(value=>UUID.test(value)));
  return ids.has(userId.toLowerCase());
}

export async function listEmojiModerationQueue(pool,limit=50) {
  const result=await pool.query(`SELECT e.id,e.owner_id,u.display_name AS owner_name,e.shortcode,
      e.mime_type,e.byte_size,e.created_at
    FROM custom_emojis e JOIN users u ON u.id=e.owner_id
    WHERE e.moderation='PENDING' AND e.deleted_at IS NULL
    ORDER BY e.created_at ASC,e.id ASC LIMIT $1`,[limit]);
  return {items:result.rows.map(item=>({...item,imageUrl:`/v1/custom-emojis/${item.id}/image`}))};
}

export async function reviewCustomEmoji(pool,moderatorId,emojiId,decision,reason,{storageDir=process.env.MOMENTO_MEDIA_DIR}={}) {
  if(!UUID.test(emojiId)) return {error:'EMOJI_NOT_FOUND'};
  if(!['APPROVE','REJECT'].includes(decision)) return {error:'INVALID_DECISION'};
  const note=typeof reason==='string'?reason.trim():'';
  if(note.length>500) return {error:'INVALID_REASON'};
  const client=await pool.connect();
  let rejectedStorageKey=null;
  try {
    await client.query('BEGIN');
    const found=await client.query(`SELECT id,owner_id,storage_key FROM custom_emojis
      WHERE id=$1 AND deleted_at IS NULL AND moderation='PENDING' FOR UPDATE`,[emojiId]);
    if(!found.rowCount){await client.query('ROLLBACK');return {error:'EMOJI_NOT_PENDING'};}
    const moderation=decision==='APPROVE'?'VISIBLE':'REMOVED';
    if(moderation==='REMOVED') rejectedStorageKey=found.rows[0].storage_key;
    await client.query('UPDATE custom_emojis SET moderation=$2 WHERE id=$1',[emojiId,moderation]);
    await client.query(`INSERT INTO moderation_actions(moderator_id,target_user_id,custom_emoji_id,action,reason)
      VALUES($1,$2,$3,$4,$5)`,[moderatorId,found.rows[0].owner_id,emojiId,
      decision==='APPROVE'?'CUSTOM_EMOJI_APPROVED':'CUSTOM_EMOJI_REJECTED',note || 'No reason provided']);
    await client.query('COMMIT');
    // Rejected media is no longer reachable; remove its private file after the
    // audit transaction commits. A cleanup failure must not undo moderation.
    if(storageDir&&/^emojis\\/[0-9a-f-]{36}\\.(?:png|webp)$/i.test(rejectedStorageKey??'')) {
      await rm(join(storageDir,rejectedStorageKey),{force:true}).catch(()=>{});
    }
    return {id:emojiId,moderation};
  } catch(error) {
    await client.query('ROLLBACK');
    throw error;
  } finally {client.release();}
}
