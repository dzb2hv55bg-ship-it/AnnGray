import { avatarAccent } from './author-identity';
import type { Profile } from './types';
import { randomUUID } from 'expo-crypto';
import { offlineClip } from './supabase-device';
import * as store from './store';
import { localHandle, normalizeNote, type Reaction, type RoomFeedback, type RoomMoment, type RoomRepository, type RoomSyncAdapter } from './room-social';
import { supabaseEnabled, supabaseRoomAdapter, supabaseScope, SupabaseRoomError } from './supabase-room-adapter';

type Snapshot=Awaited<ReturnType<RoomSyncAdapter['readRoom']>>;
type LocalLink={roomKey?:string;inviteCode:string;owned:boolean};
type Job = {sent?:true} & (
  | { kind:'create'; id:string; roomId:number; name:string }
  | { kind:'join'; id:string; roomId:number }
  | { kind:'publish'; id:string; roomId:number; momentId:number; clip:RoomMoment }
  | { kind:'react'; id:string; roomId:number; momentId:number; reaction:Reaction|null }
  | { kind:'note'; id:string; roomId:number; momentId:number; text:string; atMs:number; author:string; createdAt:number });
type State={
  rooms:Record<number,LocalLink>;
  publishKeys:Record<string,string>;
  remoteIds:Record<string,number>;
  snapshots:Record<number,Snapshot>;
  outbox:Job[];
  nextRemoteId:number;
  syncedIdentity?:string;
};
const createState=():State=>({rooms:{},publishKeys:{},remoteIds:{},snapshots:{},outbox:[],nextRemoteId:-1000000000});
const pair=(roomId:number,momentId:number)=>roomId+':'+momentId;
const statuses=new Map<number,'syncing'|'synced'|'offline'|'unavailable'>();
const listeners=new Map<number,Set<()=>void>>();
const polls=new Map<number,ReturnType<typeof setInterval>>();
const refreshes=new Map<number,Promise<void>>();
let statePromise:Promise<State>|undefined;
let mutations:Promise<unknown>=Promise.resolve();
let flushing:Promise<void>|undefined;
let retry:ReturnType<typeof setTimeout>|undefined;

function state() {
  statePromise ??= store.readRoomSync(supabaseScope!).then(raw=>raw?JSON.parse(raw) as State:createState()).catch(error=>{
    statePromise=undefined;throw error;
  });
  return statePromise;
}
function update<T>(change:(data:State)=>T|Promise<T>):Promise<T> {
  const task=mutations.then(async()=>{
    const draft:State=JSON.parse(JSON.stringify(await state()));
    const value=await change(draft);
    await store.writeRoomSync(supabaseScope!,JSON.stringify(draft));
    statePromise=Promise.resolve(draft);
    if (draft.outbox.some(job=>!job.sent)) scheduleRetry();
    return value;
  });
  mutations=task.catch(()=>undefined);
  return task;
}
function emit(roomId:number,status:ReturnType<typeof roomSyncStatus>) {
  if (status!=='local') statuses.set(roomId,status);
  listeners.get(roomId)?.forEach(listener=>listener());
}
export async function saveRoomIdentity(profile:Profile) {
  await store.writeProfile(profile);
  if (supabaseEnabled) {scheduleRetry();void flush();}
}

export function startRoomSync() { if (supabaseEnabled) void flush(); }
export function roomSyncStatus(roomId:number) {
  return supabaseEnabled ? statuses.get(roomId) ?? 'offline' : 'local';
}
export function watchRoom(roomId:number,listener:()=>void) {
  if (!supabaseEnabled || !Number.isSafeInteger(roomId)) return ()=>{};
  const group=listeners.get(roomId) ?? new Set<()=>void>();
  group.add(listener);
  listeners.set(roomId,group);
  void refreshRoom(roomId);
  if (!polls.has(roomId)) polls.set(roomId,setInterval(()=>void refreshRoom(roomId),8000));
  return ()=>{
    group.delete(listener);
    if (!group.size) {
      clearInterval(polls.get(roomId));
      polls.delete(roomId);
      listeners.delete(roomId);
    }
  };
}
function scheduleRetry() {
  if (retry!==undefined) return;
  retry=setTimeout(()=>{retry=undefined;void flush();},15000);
}
function remoteKey(data:State,roomId:number,momentId:number) {
  return data.publishKeys[pair(roomId,momentId)]
    ?? data.snapshots[roomId]?.clips.find(item=>data.remoteIds[item.momentKey]===momentId)?.momentKey;
}

function flush() {
  if (!supabaseRoomAdapter) return Promise.resolve();
  const adapter=supabaseRoomAdapter;
  flushing ??= (async()=>{
    const blocked=new Set<number>();
    for (const job of (await state()).outbox) {
      if (job.sent) continue;
      if (blocked.has(job.roomId)) continue;
      const data=await state();
      const link=data.rooms[job.roomId];
      if (!link) continue;
      try {
        if (job.kind==='create') await adapter.createRoom({name:job.name,mutationId:link.roomKey!,inviteCode:link.inviteCode});
        else if (job.kind==='join') {
          const result=await adapter.acceptInvite(link.inviteCode);
          await store.renameRoom(job.roomId,result.name);
          await update(draft=>{draft.rooms[job.roomId].roomKey=result.roomKey;});
        } else {
          const roomKey=link.roomKey;
          if (!roomKey) {blocked.add(job.roomId);continue;}
          if (job.kind==='publish') {
            await adapter.publish({roomKey,mutationId:job.id,sourceUri:job.clip.uri,clip:job.clip,author:job.clip.author});
          } else {
            const momentKey=remoteKey(data,job.roomId,job.momentId);
            if (!momentKey) {blocked.add(job.roomId);continue;}
            if (job.kind==='react') await adapter.react({roomKey,momentKey,mutationId:job.id,reaction:job.reaction});
            else await adapter.reply({roomKey,momentKey,mutationId:job.id,text:job.text,atMs:job.atMs,author:job.author});
          }
        }
        await update(draft=>{
          const sent=draft.outbox.find(item=>item.id===job.id);
          if (sent) sent.sent=true;
          if (job.kind==='create'||job.kind==='join') delete draft.syncedIdentity;
        });
        emit(job.roomId,'syncing');
      } catch (error) {
        blocked.add(job.roomId);
        if (job.kind==='join' && error instanceof SupabaseRoomError && error.status===404) {
          await update(draft=>{draft.outbox=draft.outbox.filter(item=>item.id!==job.id);});
          emit(job.roomId,'unavailable');
        } else emit(job.roomId,'offline');
      }
    }
    const data=await state();
    if (Object.values(data.rooms).some(room=>room.roomKey)) {
      const profile=await store.readProfile();
      const identity={name:profile.name,avatarColor:avatarAccent(profile.avatarColor)};
      const fingerprint=JSON.stringify(identity);
      if (fingerprint!==data.syncedIdentity) {
        try {
          await adapter.updateIdentity(identity);
          await update(draft=>{draft.syncedIdentity=fingerprint;});
        } catch { scheduleRetry(); }
      }
    }
  })().catch(()=>undefined).finally(()=>{
    flushing=undefined;
    void state().then(data=>{if(data.outbox.some(job=>!job.sent))scheduleRetry();}).catch(()=>undefined);
  });
  return flushing;
}

async function ensureLinked(roomId:number, name:string) {
  if ((await state()).rooms[roomId]) return;
  const inviteCode=await store.roomInvite(roomId);
  await update(data=>{
    if (data.rooms[roomId]) return;
    data.rooms[roomId]={roomKey:randomUUID(), inviteCode,owned:true};
    data.outbox.push({kind:'create',id:randomUUID(),roomId,name});
  });
}
async function enqueuePublications(roomId:number) {
  const data=await state();
  if (!data.rooms[roomId]) return;
  const clips=(await store.listRoomMoments(roomId)).filter(clip=>clip.uri && !data.publishKeys[pair(roomId,clip.id)]);
  if (!clips.length) return;
  const previous=await Promise.all(clips.map(clip=>store.readRoomFeedback(roomId,clip.id)));
  await update(draft=>{
    for (const [index,clip] of clips.entries()) {
      const key=pair(roomId,clip.id);
      if (draft.publishKeys[key]) continue;
      const id=randomUUID();
      draft.publishKeys[key]=id;
      draft.outbox.push({kind:'publish',id,roomId,momentId:clip.id,clip});
      const feedback=previous[index];
      if (feedback.reaction) draft.outbox.push({kind:'react',id:randomUUID(),roomId,momentId:clip.id,reaction:feedback.reaction});
      for (const note of feedback.notes) draft.outbox.push({
        kind:'note',id:randomUUID(),roomId,momentId:clip.id,author:clip.author,text:note.text,atMs:note.atMs,createdAt:note.createdAt,
      });
    }
  });
}
export function refreshRoom(roomId:number) {
  if (!supabaseRoomAdapter || !Number.isSafeInteger(roomId)) return Promise.resolve();
  const adapter=supabaseRoomAdapter;
  const existing=refreshes.get(roomId);
  if (existing) return existing;
  const refresh=(async()=>{
    await enqueuePublications(roomId);
    await flush();
    const data=await state();
    const link=data.rooms[roomId];
    if (!link?.roomKey) return;
    if (data.outbox.some(job=>job.roomId===roomId && !job.sent)) return;
    const confirmed=new Set(data.outbox.filter(job=>job.roomId===roomId && job.sent).map(job=>job.id));
    const snapshot=await adapter.readRoom(link.roomKey);
    await update(draft=>{
      // Offline renders use stable file URIs. Web object URLs are session-only and refreshed on opening.
      draft.snapshots[roomId]=snapshot;
      draft.outbox=draft.outbox.filter(job=>!confirmed.has(job.id));
      for (const clip of snapshot.clips) draft.remoteIds[clip.momentKey] ??= draft.nextRemoteId--;
    });
    emit(roomId,'synced');
  })().catch(async error=>{
    if (error instanceof SupabaseRoomError && error.status===403) {
      await update(draft=>{delete draft.snapshots[roomId];});
      emit(roomId,'unavailable');
    } else emit(roomId,'offline');
  }).finally(()=>{refreshes.delete(roomId);});
  refreshes.set(roomId,refresh);
  return refresh;
}

async function listRoomMoments(roomId:number) {
  const local=await store.listRoomMoments(roomId);
  if (!supabaseEnabled) return local;
  const data=await state();
  const mapped=new Set(local.map(clip=>data.publishKeys[pair(roomId,clip.id)]));
  const remote=await Promise.all((data.snapshots[roomId]?.clips ?? []).filter(clip=>!mapped.has(clip.momentKey)).map(async clip=>{
    const {momentKey,cacheKey,...media}=clip;
    const cached=cacheKey ? await offlineClip(cacheKey) : undefined;
    if (!cached && (media.uri.startsWith('blob:') || media.uri.startsWith('file:'))) return undefined;
    return {...media,uri:cached ?? media.uri,id:data.remoteIds[momentKey],roomId};
  }));
  return [...local,...remote.filter(item=>item!==undefined)].sort((a,b)=>a.capturedAt-b.capturedAt || a.id-b.id);
}

async function readRoomFeedback(roomId:number,momentId:number):Promise<RoomFeedback> {
  const local=await store.readRoomFeedback(roomId,momentId);
  if (!supabaseEnabled) return local;
  const data=await state();
  const key=remoteKey(data,roomId,momentId);
  const snapshot=data.snapshots[roomId];
  const pending=data.outbox.filter(job=>job.roomId===roomId && 'momentId' in job && job.momentId===momentId);
  const reactions=Object.fromEntries(snapshot?.feedback.filter(row=>row.momentKey===key).map(row=>[row.authorKey,row.reaction]) ?? {});
  const last=pending.findLast((job):job is Extract<Job,{kind:'react'}>=>job.kind==='react');
  const reaction=last ? last.reaction : snapshot && key ? reactions[snapshot.viewerKey] ?? null : local.reaction;
  if (last && snapshot) reactions[snapshot.viewerKey]=last.reaction;
  const counts:RoomFeedback['counts']={};
  for (const value of Object.values(reactions)) if (value) counts[value]=(counts[value] ?? 0)+1;
  const synced=snapshot?.feedback.filter(row=>row.momentKey===key).flatMap(row=>row.notes.map(note=>({
    id:note.noteKey,author:note.author,text:note.text,atMs:note.atMs,createdAt:note.createdAt,
  }))) ?? [];
  const known=new Set(synced.map(note=>note.id));
  const pendingNotes=pending.filter((job):job is Extract<Job,{kind:'note'}>=>job.kind==='note' && !known.has(job.id)).map(job=>({
    id:job.id,author:job.author,text:job.text,atMs:job.atMs,createdAt:job.createdAt,
  }));
  return {reaction,counts,notes:key ? [...synced,...pendingNotes].sort((a,b)=>a.createdAt-b.createdAt) : local.notes};
}

export const roomRepository:RoomRepository={
  listRooms:store.listRooms,
  listRoomMoments,readRoomFeedback,
  async createRoom(name) {
    const id=await store.createRoom(name);
    if (supabaseEnabled) {
      await ensureLinked(id,name);
      void refreshRoom(id);
    }
    return id;
  },
  async roomInvite(roomId) {
    if (!supabaseEnabled) return store.roomInvite(roomId);
    const current=(await state()).rooms[roomId];
    if (current) {void refreshRoom(roomId);return current.inviteCode;}
    const match=(await store.listRooms()).find(room=>room.id===roomId);
    if (!match) throw new Error('Комната не найдена.');
    await ensureLinked(roomId,match.name);
    void refreshRoom(roomId);
    return (await state()).rooms[roomId].inviteCode;
  },
  async findRoomByInvite(input) {
    const code=input.trim().toLowerCase();
    const local=await store.findRoomByInvite(code);
    if (!supabaseEnabled || local) return local;
    if (!/^[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}$/i.test(code)) return undefined;
    const matched=Object.entries((await state()).rooms).find(([,link])=>link.inviteCode===code);
    if (matched) return (await store.listRooms()).find(room=>room.id===Number(matched[0]));
    const id=await update(async data=>{
      const existing=Object.entries(data.rooms).find(([,link])=>link.inviteCode===code);
      if (existing) return Number(existing[0]);
      const id=await store.createRoom('Комната');
      data.rooms[id]={inviteCode:code,owned:false};
      data.outbox.push({kind:'join',id:randomUUID(),roomId:id});
      return id;
    });
    void refreshRoom(id);
    return (await store.listRooms()).find(room=>room.id===id);
  },
  async shareMoment(roomId,momentId) {
    await store.shareMoment(roomId,momentId);
    if (supabaseEnabled) {
      const room=(await store.listRooms()).find(item=>item.id===roomId);
      if (room) await ensureLinked(roomId,room.name);
      await enqueuePublications(roomId);
      void refreshRoom(roomId);
    }
  },
  async writeReaction(roomId,momentId,reaction) {
    if (!supabaseEnabled) return store.writeReaction(roomId,momentId,reaction);
    const moment=(await listRoomMoments(roomId)).find(item=>item.id===momentId);
    if (!moment) throw new Error('Момент недоступен.');
    if (moment.uri) await enqueuePublications(roomId);
    if (!remoteKey(await state(),roomId,momentId)) return store.writeReaction(roomId,momentId,reaction);
    await update(data=>{data.outbox.push({kind:'react',id:randomUUID(),roomId,momentId,reaction});});
    emit(roomId,'syncing');
    void refreshRoom(roomId);
  },
  async addRoomNote(roomId,momentId,text,atMs) {
    if (!supabaseEnabled) return store.addRoomNote(roomId,momentId,text,atMs);
    const moment=(await listRoomMoments(roomId)).find(item=>item.id===momentId);
    if (!moment) throw new Error('Момент недоступен.');
    if (moment.uri) await enqueuePublications(roomId);
    if (!remoteKey(await state(),roomId,momentId)) return store.addRoomNote(roomId,momentId,text,atMs);
    const note=normalizeNote(text,atMs,moment.duration);
    const author=localHandle((await store.readProfile()).name);
    await update(data=>{data.outbox.push({kind:'note',id:randomUUID(),roomId,momentId,...note,author,createdAt:Date.now()});});
    emit(roomId,'syncing');
    void refreshRoom(roomId);
  },
};
