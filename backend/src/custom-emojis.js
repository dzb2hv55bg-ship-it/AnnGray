import { createHash, randomUUID } from 'node:crypto';
import { mkdir, writeFile, rm } from 'node:fs/promises';
import { join } from 'node:path';
import { getEffectiveEntitlement } from './entitlements.js';

const UUID=/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const MAX_BYTES=256*1024;
export function inspectCustomEmojiImage(input) {
  if(typeof input!=='string'||input.length>Math.ceil(MAX_BYTES*4/3)+8) return {error:'INVALID_EMOJI_IMAGE'};
  const match=/^data:(image\/(?:png|webp));base64,([A-Za-z0-9+/]+={0,2})$/.exec(input);
  if(!match) return {error:'UNSUPPORTED_EMOJI_FORMAT'};
  const bytes=Buffer.from(match[2],'base64');
  if(!bytes.length||bytes.length>MAX_BYTES||bytes.toString('base64')!==match[2]) return {error:'INVALID_EMOJI_IMAGE'};
  const png=match[1]==='image/png'&&bytes.length>=24&&bytes.subarray(0,8).equals(Buffer.from([137,80,78,71,13,10,26,10]));
  const webp=match[1]==='image/webp'&&bytes.length>=30&&bytes.toString('ascii',0,4)==='RIFF'&&bytes.toString('ascii',8,12)==='WEBP'&&bytes.toString('ascii',12,16)==='VP8X';
  if(!png&&!webp) return {error:'INVALID_EMOJI_IMAGE'};
  const width=png?bytes.readUInt32BE(16):bytes.readUInt16LE(26);
  const height=png?bytes.readUInt32BE(20):bytes.readUInt16LE(28);
  if(!width||!height||width>128||height>128) return {error:'INVALID_EMOJI_DIMENSIONS'};
  return {bytes,mimeType:match[1]};
}
export async function listCustomEmojis(pool,userId) {
  const [result,owned,entitlement]=await Promise.all([
    pool.query(`SELECT id,owner_id,shortcode,mime_type,byte_size,moderation,created_at
      FROM custom_emojis WHERE space_id IS NULL AND deleted_at IS NULL
        AND moderation IN ('PENDING','VISIBLE') AND (owner_id=$1 OR moderation='VISIBLE')
      ORDER BY (owner_id=$1) DESC,created_at DESC,id`,[userId]),
    pool.query(`SELECT count(*)::int AS used FROM custom_emojis
      WHERE owner_id=$1 AND space_id IS NULL AND deleted_at IS NULL AND moderation IN ('PENDING','VISIBLE')`,[userId]),
    getEffectiveEntitlement(pool,userId),
  ]);
  return {items:result.rows.map(item=>({...item,isMine:item.owner_id===userId,
    imageUrl:item.moderation==='VISIBLE'?`/v1/custom-emojis/${item.id}/image`:null})),
    limit:entitlement.customEmojiLimit,used:owned.rows[0].used};
}
export async function createCustomEmoji(pool,userId,input,{storageDir=process.env.MOMENTO_MEDIA_DIR}={}) {
  if(!storageDir) return {error:'MEDIA_STORAGE_NOT_CONFIGURED',status:503};
  const shortcode=typeof input?.shortcode==='string'?input.shortcode.trim().toLowerCase():'';
  if(!/^[a-z0-9_]{2,32}$/.test(shortcode)) return {error:'INVALID_SHORTCODE'};
  const image=inspectCustomEmojiImage(input?.imageData);
  if(image.error) return {error:image.error};
  const entitlement=await getEffectiveEntitlement(pool,userId);
  if(!entitlement.canUseCustomEmojis||entitlement.customEmojiLimit<1) return {error:'SUBSCRIPTION_REQUIRED',status:403};
  const id=randomUUID(),key=`emojis/${id}.${image.mimeType==='image/png'?'png':'webp'}`;
  const target=join(storageDir,key);
  let stored=false;
  try {
    await mkdir(join(storageDir,'emojis'),{recursive:true,mode:0o700});
    await writeFile(target,image.bytes,{flag:'wx',mode:0o600}); stored=true;
    const client=await pool.connect();
    try {
      await client.query('BEGIN');
      await client.query('SELECT pg_advisory_xact_lock(hashtextextended($1,0))',[userId+':custom-emoji']);
      const count=await client.query(`SELECT count(*)::int AS used FROM custom_emojis
        WHERE owner_id=$1 AND space_id IS NULL AND deleted_at IS NULL AND moderation IN ('PENDING','VISIBLE')`,[userId]);
      if(count.rows[0].used>=entitlement.customEmojiLimit){await client.query('ROLLBACK');return {error:'EMOJI_LIMIT_REACHED',limit:entitlement.customEmojiLimit};}
      const inserted=await client.query(`INSERT INTO custom_emojis(owner_id,shortcode,storage_key,mime_type,byte_size,checksum_sha256,moderation)
        VALUES($1,$2,$3,$4,$5,$6,'PENDING') RETURNING id,shortcode,mime_type,byte_size,moderation,created_at`,
        [userId,shortcode,key,image.mimeType,image.bytes.length,createHash('sha256').update(image.bytes).digest()]);
      await client.query('COMMIT'); stored=false;
      return {emoji:inserted.rows[0],message:'EMOJI_PENDING_MODERATION'};
    } catch(error){await client.query('ROLLBACK');if(error.code==='23505')return {error:'SHORTCODE_ALREADY_EXISTS'};throw error;}
    finally{client.release();}
  } finally {if(stored) await rm(target,{force:true}).catch(()=>{});}
}
export async function deleteCustomEmoji(pool,userId,emojiId) {
  if(!UUID.test(emojiId)) return {error:'EMOJI_NOT_FOUND'};
  const result=await pool.query(`UPDATE custom_emojis SET deleted_at=now()
    WHERE id=$1 AND owner_id=$2 AND space_id IS NULL AND deleted_at IS NULL RETURNING id`,[emojiId,userId]);
  return result.rowCount?{deleted:true,id:emojiId}:{error:'EMOJI_NOT_FOUND'};
}

export async function getCustomEmojiAsset(pool,userId,emojiId,{allowPending=false}={}) {
  if(!UUID.test(emojiId)) return null;
  const result=await pool.query(`SELECT id,owner_id,storage_key,mime_type,byte_size,moderation
    FROM custom_emojis
    WHERE id=$1 AND deleted_at IS NULL
      AND (moderation='VISIBLE' OR (owner_id=$2 AND moderation='PENDING') OR ($3=TRUE AND moderation='PENDING'))`,
    [emojiId,userId,allowPending]);
  return result.rows[0] ?? null;
}
