import { avatarAccent } from './author-identity';
import { localHandle } from './room-social';
import { resolveFilmPreset } from './camera-presets';
import { cachedClip, readDevice, uploadClip, writeDevice } from './supabase-device';
import type { Reaction, RoomSyncAdapter } from './room-social';

const rawUrl=process.env.EXPO_PUBLIC_SUPABASE_URL?.trim();
const anonKey=process.env.EXPO_PUBLIC_SUPABASE_ANON_KEY?.trim();
const configuredUrl=(() => {
  try {
    const url=new URL(rawUrl ?? '');
    if ((url.protocol==='https:' || (url.protocol==='http:' && ['localhost','127.0.0.1'].includes(url.hostname)))
      && !url.username && !url.password && (url.pathname==='/' || !url.pathname) && !url.search && !url.hash) return url.origin;
  } catch { /* Local mode needs no configuration. */ }
})();
export const supabaseScope=configuredUrl && anonKey ? configuredUrl.replace(/[^a-zA-Z0-9]/g,'_') : undefined;
export const supabaseEnabled=!!supabaseScope;
const bucket='momento-room-clips';

type Session={access_token:string;refresh_token:string;expires_at:number;expires_in?:number;user:{id:string}};
type MemberRow={user_id:string;display_name:string;avatar_color:string};
type ClipRow={id:string;author_id:string; storage_path:string; author_name:string; duration_ms:number; filter_id:string; recorded_at:string; posted_at:string};
type ReactionRow={clip_id:string;author_id:string;reaction:Reaction};
type NoteRow={id:string;clip_id:string;author_id:string;author_name:string;text:string;position_ms:number;created_at:string};

export class SupabaseRoomError extends Error {
  constructor(public readonly status:number, public readonly code:string, message:string) { super(message); }
}
async function request<T>(path:string,method='GET',token?:string,body?:object,prefer?:string):Promise<T> {
  const controller=new AbortController();
  const timeout=setTimeout(()=>controller.abort(),15000);
  try {
    const response=await fetch(configuredUrl+path,{
      method,signal:controller.signal,
      headers:{apikey:anonKey!, ...(token?{Authorization:'Bearer '+token}:{}),
        ...(body?{'Content-Type':'application/json'}:{}), ...(prefer?{Prefer:prefer}:{})},
      body:body?JSON.stringify(body):undefined,
    });
    const text=await response.text();
    const data=text?JSON.parse(text):undefined;
    if (!response.ok) throw new SupabaseRoomError(response.status,data?.code ?? data?.error_code ?? '',data?.message ?? 'Синхронизация пока недоступна.');
    return data as T;
  } finally {clearTimeout(timeout);}
}
let activeSession: Session | undefined;
let authFlight: Promise<Session> | undefined;
async function authenticate() {
  const raw=activeSession ? null : await readDevice(supabaseScope!);
  const previous=activeSession ?? (raw ? JSON.parse(raw) as Session : undefined);
  if (previous && previous.expires_at>Date.now()/1000+60) { activeSession=previous; return previous; }
  // An expired session must refresh the existing identity. Creating a replacement would silently lose room membership.
  const next=previous
    ? await request<Session>('/auth/v1/token?grant_type=refresh_token','POST',undefined,{refresh_token:previous.refresh_token})
    : await request<Session>('/auth/v1/signup','POST',undefined,{data:{}});
  if (!next?.access_token || !next.refresh_token || !next.user?.id) throw new Error('Включите anonymous sign-ins в Supabase.');
  next.expires_at ||= Math.floor(Date.now()/1000)+(next.expires_in ?? 3600);
  activeSession=next;
  await writeDevice(supabaseScope!,JSON.stringify(next));
  return next;
}
function session() {
  authFlight ??= authenticate().finally(()=>{authFlight=undefined;});
  return authFlight;
}
async function tablePages<T>(table:string,select:string,match:string,order:string,token:string) {
  const output:T[]=[];
  const size=200;
  for (let offset=0;;offset+=size) {
    const rows=await request<T[]>(`/rest/v1/${table}?select=${select}&${match}&order=${order}&limit=${size}&offset=${offset}`,'GET',token);
    output.push(...rows);
    if (rows.length<size) return output;
  }
}
function clipExtension(uri:string) { return /\.webm(?:[?#]|$)/i.test(uri) ? 'webm' : 'mp4'; }
const storagePath=(path:string)=>path.split('/').map(encodeURIComponent).join('/');

export const supabaseRoomAdapter: RoomSyncAdapter | undefined = supabaseEnabled ? {
  async updateIdentity({name,avatarColor}) {
    const {access_token}=await session();
    await request('/rest/v1/rpc/momento_update_room_identity','POST',access_token,{member_name:name,member_color:avatarColor});
  },
  async createRoom({name,mutationId,inviteCode}) {
    const {access_token}=await session();
    await request('/rest/v1/rpc/momento_create_room','POST',access_token,{room_key:mutationId,room_name:name,room_code:inviteCode});
    return {roomKey:mutationId,inviteCode};
  },
  async acceptInvite(code) {
    const {access_token}=await session();
    const [room]=await request<{id:string;name:string}[]>('/rest/v1/rpc/momento_join_room','POST',access_token,{room_code:code});
    if (!room) throw new SupabaseRoomError(404,'INVITE_UNKNOWN','Приглашение не найдено.');
    return {roomKey:room.id,name:room.name};
  },
  async publish({roomKey,mutationId,sourceUri,clip,author}) {
    const auth=await session();
    const ext=clipExtension(sourceUri);
    const path=`${roomKey}/${auth.user.id}/${mutationId}.${ext}`;
    const upload=await uploadClip(sourceUri,`${configuredUrl}/storage/v1/object/${bucket}/${storagePath(path)}`,{
      apikey:anonKey!,Authorization:'Bearer '+auth.access_token,'Content-Type':'video/'+ext,'x-upsert':'false',
    });
    if (!upload.ok) {
      const error=await upload.json().catch(()=>({}));
      if (upload.status!==409 && error.statusCode!=='409' && error.error!=='Duplicate') {
        throw new SupabaseRoomError(upload.status,'UPLOAD_FAILED','Не удалось загрузить видео.');
      }
    }
    await request('/rest/v1/room_clips?on_conflict=id','POST',auth.access_token,{
      id:mutationId,room_id:roomKey,author_id:auth.user.id,author_name:author.slice(0,64),storage_path:path,
      duration_ms:Math.round(clip.duration*1000),filter_id:resolveFilmPreset(clip.filterId),recorded_at:new Date(clip.capturedAt).toISOString(),
    },'resolution=ignore-duplicates,return=minimal');
    return {momentKey:mutationId};
  },
  async react({roomKey,momentKey,reaction}) {
    const auth=await session();
    if (!reaction) await request(`/rest/v1/clip_reactions?room_id=eq.${roomKey}&clip_id=eq.${momentKey}&author_id=eq.${auth.user.id}`,'DELETE',auth.access_token);
    else await request('/rest/v1/clip_reactions?on_conflict=clip_id,author_id','POST',auth.access_token,{
      room_id:roomKey,clip_id:momentKey,author_id:auth.user.id,reaction,
    },'resolution=merge-duplicates,return=minimal');
  },
  async reply({roomKey,momentKey,mutationId,text,atMs,author}) {
    const auth=await session();
    await request('/rest/v1/clip_notes?on_conflict=id','POST',auth.access_token,{
      id:mutationId,room_id:roomKey,clip_id:momentKey,author_id:auth.user.id,author_name:author.slice(0,64),text,position_ms:atMs,
    },'resolution=ignore-duplicates,return=minimal');
  },
  async readRoom(roomKey) {
    const auth=await session();
    const [match]=await request<{id:string}[]>(`/rest/v1/rooms?select=id&id=eq.${roomKey}`,'GET',auth.access_token);
    if (!match) throw new SupabaseRoomError(403,'ROOM_ACCESS','Комната недоступна.');
    const filter='room_id=eq.'+roomKey;
    const [clips,reactions,notes,members]=await Promise.all([
      tablePages<ClipRow>('room_clips','id,author_id,storage_path,author_name,duration_ms,filter_id,recorded_at,posted_at',filter,'recorded_at.desc,id.desc',auth.access_token),
      tablePages<ReactionRow>('clip_reactions','clip_id,author_id,reaction',filter,'clip_id,author_id',auth.access_token),
      tablePages<NoteRow>('clip_notes','id,clip_id,author_id,author_name,text,position_ms,created_at',filter,'created_at,id',auth.access_token),
      tablePages<MemberRow>('room_members','user_id,display_name,avatar_color',filter,'user_id',auth.access_token)
        .catch(error=>{if(error instanceof SupabaseRoomError && error.code==='42703')return [];throw error;}),
    ]);
    const identities=new Map(members.map(member=>[member.user_id,member]));
    const authorName=(id:string,fallback:string)=>{
      const name=identities.get(id)?.display_name;
      return name?.trim()?localHandle(name):fallback;
    };
    const result=[];
    for (const clip of clips) {
      let uri='';
      const cacheKey=supabaseScope!+'_'+auth.user.id+'_'+clip.storage_path;
      try {
        uri=await cachedClip(cacheKey,async()=>{
          const signed=await request<{signedURL:string}>(`/storage/v1/object/sign/${bucket}/${storagePath(clip.storage_path)}`,'POST',auth.access_token,{expiresIn:3600});
          return configuredUrl+'/storage/v1'+signed.signedURL;
        });
      } catch { /* A missing clip can retry on the next poll. */ }
      if (uri) result.push({momentKey:clip.id,cacheKey,uri,author:authorName(clip.author_id,clip.author_name),authorKey:clip.author_id,avatarColor:avatarAccent(identities.get(clip.author_id)?.avatar_color),duration:clip.duration_ms/1000,
        filterId:resolveFilmPreset(clip.filter_id),capturedAt:Date.parse(clip.recorded_at),postedAt:Date.parse(clip.posted_at)});
    }
    const feedback:Awaited<ReturnType<RoomSyncAdapter['readRoom']>>['feedback']=[];
    const rows=new Map<string,(typeof feedback)[number]>();
    function item(momentKey:string,authorKey:string) {
      const key=momentKey+':'+authorKey;
      let row=rows.get(key);
      if (!row) { row={momentKey,authorKey,reaction:null,notes:[]}; rows.set(key,row); feedback.push(row); }
      return row;
    }
    for (const react of reactions) item(react.clip_id,react.author_id).reaction=react.reaction;
    for (const note of notes) item(note.clip_id,note.author_id).notes.push({
      noteKey:note.id,author:authorName(note.author_id,note.author_name),text:note.text,atMs:note.position_ms,createdAt:Date.parse(note.created_at),
    });
    return {viewerKey:auth.user.id,clips:result,feedback};
  },
} : undefined;
