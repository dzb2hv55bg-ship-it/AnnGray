import { createHash, randomUUID } from 'node:crypto';
import { inflateSync } from 'node:zlib';
import { mkdir, writeFile, rm } from 'node:fs/promises';
import { join } from 'node:path';
import { getEffectiveEntitlement } from './entitlements.js';

const UUID=/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const MAX_BYTES=256*1024;
function crc32(bytes) {
  let crc=0xffffffff;
  for(const byte of bytes) {
    crc^=byte;
    for(let bit=0;bit<8;bit++) crc=(crc>>>1)^((crc&1)?0xedb88320:0);
  }
  return (crc^0xffffffff)>>>0;
}
function inspectPng(bytes) {
  const signature=Buffer.from([137,80,78,71,13,10,26,10]);
  if(bytes.length<45||!bytes.subarray(0,8).equals(signature)) return null;
  let offset=8,header=null,seenData=false,endedData=false,ended=false;
  const data=[];
  while(offset+12<=bytes.length) {
    const length=bytes.readUInt32BE(offset);
    if(length>MAX_BYTES||offset+12+length>bytes.length) return null;
    const type=bytes.toString('ascii',offset+4,offset+8);
    const body=bytes.subarray(offset+8,offset+8+length);
    const expected=bytes.readUInt32BE(offset+8+length);
    if(crc32(bytes.subarray(offset+4,offset+8+length))!==expected) return null;
    if(!header) {
      if(type!=='IHDR'||length!==13) return null;
      const width=body.readUInt32BE(0),height=body.readUInt32BE(4);
      const depth=body[8],color=body[9];
      const allowedDepths={0:[1,2,4,8,16],2:[8,16],3:[1,2,4,8],4:[8,16],6:[8,16]};
      if(!width||!height||width>128||height>128||!allowedDepths[color]?.includes(depth)||
        body[10]!==0||body[11]!==0||body[12]!==0) return null;
      header={width,height,depth,color};
    } else if(type==='IDAT') {
      if(endedData) return null;
      seenData=true;data.push(body);
    } else {
      if(type==='IEND') {
        if(length!==0||!seenData) return null;
        ended=true;offset+=12+length;break;
      }
      if(seenData) endedData=true;
      if(type==='IHDR'||type==='PLTE'&&seenData) return null;
    }
    offset+=12+length;
  }
  if(!ended||offset!==bytes.length||!header) return null;
  const channels={0:1,2:3,3:1,4:2,6:4}[header.color];
  const rowBytes=Math.ceil(header.width*channels*header.depth/8);
  const expectedSize=(rowBytes+1)*header.height;
  let raw;
  try { raw=inflateSync(Buffer.concat(data),{maxOutputLength:expectedSize}); } catch { return null; }
  if(raw.length!==expectedSize) return null;
  for(let y=0;y<header.height;y++) if(raw[y*(rowBytes+1)]>4) return null;
  return {width:header.width,height:header.height};
}
function inspectWebp(bytes) {
  if(bytes.length<30||bytes.toString('ascii',0,4)!=='RIFF'||
    bytes.toString('ascii',8,12)!=='WEBP'||bytes.readUInt32LE(4)!==bytes.length-8) return null;
  let offset=12,canvas=null,frame=null,extended=false;
  while(offset+8<=bytes.length) {
    const type=bytes.toString('ascii',offset,offset+4),size=bytes.readUInt32LE(offset+4);
    const begin=offset+8,end=begin+size+(size&1);
    if(end>bytes.length) return null;
    const chunk=bytes.subarray(begin,begin+size);
    // RIFF chunks with odd payload lengths carry one zero padding byte.
    if((size&1)&&bytes[end-1]!==0) return null;
    if(type==='ANIM'||type==='ANMF') return null;
    if(type==='VP8X') {
      if(extended||size!==10||(chunk[0]&0x02)!==0) return null;
      extended=true;
      canvas={width:1+chunk.readUIntLE(4,3),height:1+chunk.readUIntLE(7,3)};
    } else if(type==='VP8 '&&size>=10&&chunk[3]===0x9d&&chunk[4]===0x01&&chunk[5]===0x2a) {
      if(frame) return null;
      frame={width:chunk.readUInt16LE(6)&0x3fff,height:chunk.readUInt16LE(8)&0x3fff};
    } else if(type==='VP8L'&&size>=5&&chunk[0]===0x2f) {
      if(frame) return null;
      const bits=chunk.readUInt32LE(1);
      frame={width:(bits&0x3fff)+1,height:((bits>>>14)&0x3fff)+1};
    }
    offset=end;
  }
  if(offset!==bytes.length||!frame) return null;
  const dimensions=canvas??frame;
  if(!dimensions.width||!dimensions.height||dimensions.width>128||dimensions.height>128) return null;
  if(canvas&&(frame.width>canvas.width||frame.height>canvas.height)) return null;
  return dimensions;
}
export function inspectCustomEmojiImage(input) {
  if(typeof input!=='string'||input.length>Math.ceil(MAX_BYTES*4/3)+40) return {error:'INVALID_EMOJI_IMAGE'};
  const match=/^data:(image\/(?:png|webp));base64,([A-Za-z0-9+/]+={0,2})$/.exec(input);
  if(!match) return {error:'UNSUPPORTED_EMOJI_FORMAT'};
  const bytes=Buffer.from(match[2],'base64');
  if(!bytes.length||bytes.length>MAX_BYTES||bytes.toString('base64')!==match[2]) return {error:'INVALID_EMOJI_IMAGE'};
  const dimensions=match[1]==='image/png'?inspectPng(bytes):inspectWebp(bytes);
  if(!dimensions) return {error:'INVALID_EMOJI_IMAGE'};
  return {bytes,mimeType:match[1],...dimensions};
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
