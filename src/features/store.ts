import { avatarAccent } from './author-identity';
import { randomUUID } from 'expo-crypto';
import { localHandle, normalizeNote, type Reaction, type RoomFeedback, type RoomMoment } from './room-social';
import type { Capsule, Moment, Profile, Room } from './types';

type StoredRoom = Room & {inviteCode:string};
type WebState = {
  rooms: StoredRoom[];
  posts: Record<string,{author:string;postedAt:number}>;
  feedback: Record<string,RoomFeedback>;
  profile: Profile;
  demoMoments: Moment[];
};
const key='momento.local.rooms.v1';
const capsules: Capsule[] = [];
const fixture = process.env.EXPO_PUBLIC_MOMENTO_PREVIEWS === '1' ?
  (globalThis as typeof globalThis & { __momentoPreview?: { rooms: Room[]; moments: (Moment & {author?:string})[] } }).__momentoPreview : undefined;
function read():WebState {
  const saved=typeof localStorage === 'undefined' ? null : localStorage.getItem(key);
  return saved ? JSON.parse(saved) as WebState : {
    rooms:[],posts:{},feedback:{},profile:{name:'',bio:''},demoMoments:[],
  };
}
function write(state:WebState) {
  localStorage.setItem(key,JSON.stringify(state));
}
const pair=(roomId:number,momentId:number)=>roomId+':'+momentId;

export async function listRooms() { return [...(fixture?.rooms ?? []), ...read().rooms]; }
export async function createRoom(name:string) {
  const state=read();
  const id=Math.max(99,...state.rooms.map(room=>room.id))+1;
  state.rooms.unshift({id,name,inviteCode:randomUUID()});
  write(state);
  return id;
}
export async function listMoments():Promise<(Moment & {author?:string})[]> {
  const demo = process.env.EXPO_PUBLIC_MOMENTO_PREVIEWS === '1' ? read().demoMoments : [];
  return [...demo,...(fixture?.moments ?? [])];
}
export function saveDemoMoment(moment: Omit<Moment,'id'|'uri'>) {
  if (process.env.EXPO_PUBLIC_MOMENTO_PREVIEWS !== '1') return;
  const state=read();
  const id=Math.min(0,...state.demoMoments.map(item=>item.id))-1;
  state.demoMoments.unshift({...moment,id,uri:''});
  write(state);
}
export async function readProfile() { return read().profile; }
export async function writeProfile(profile:Profile) { write({...read(),profile}); }
export async function listCapsules() { return [...capsules]; }
export async function createCapsule(title:string,momentId:number,unlockAt:number) {
  if (unlockAt<=Date.now() || !(await listMoments()).some(moment=>moment.id===momentId)) throw new Error('Invalid capsule');
  capsules.push({id:capsules.length+1,title,momentId,unlockAt});
}
export async function roomInvite(roomId:number) {
  const match=read().rooms.find(room=>room.id===roomId);
  if (!match) throw new Error('Код для этой комнаты недоступен.');
  return match.inviteCode;
}
export async function findRoomByInvite(code:string) { return read().rooms.find(room=>room.inviteCode===code); }
export async function listRoomMoments(roomId:number):Promise<RoomMoment[]> {
  const state=read();
  if (!(await listRooms()).some(room=>room.id===roomId)) return [];
  return (await listMoments()).filter(moment=>moment.roomId===roomId || state.posts[pair(roomId,moment.id)])
    .map(moment=>({...moment,author:moment.author ?? localHandle(state.profile.name),authorKey:moment.author ?? 'local',avatarColor:moment.author ? undefined : avatarAccent(state.profile.avatarColor),postedAt:state.posts[pair(roomId,moment.id)]?.postedAt??moment.capturedAt}))
    .sort((a,b)=>a.capturedAt-b.capturedAt || a.id-b.id);
}
export async function shareMoment(roomId:number,momentId:number) {
  if (!(await listRooms()).some(room=>room.id===roomId) || !(await listMoments()).some(moment=>moment.id===momentId)) {
    throw new Error('Комната или момент недоступны.');
  }
  const state=read();
  state.posts[pair(roomId,momentId)] ??= {author:localHandle(state.profile.name),postedAt:Date.now()};
  write(state);
}
export async function readRoomFeedback(roomId:number,momentId:number):Promise<RoomFeedback> {
  return read().feedback[pair(roomId,momentId)] ?? {reaction:null,notes:[]};
}
async function requireRoomMoment(roomId:number,momentId:number) {
  const moment=(await listRoomMoments(roomId)).find(item=>item.id===momentId);
  if (!moment) throw new Error('Момент недоступен в этой комнате.');
  return moment;
}
export async function writeReaction(roomId:number,momentId:number,reaction:Reaction|null) {
  await requireRoomMoment(roomId,momentId);
  const state=read();
  const id=pair(roomId,momentId);
  state.feedback[id]={reaction,notes:state.feedback[id]?.notes ?? []};
  write(state);
}
export async function addRoomNote(roomId:number,momentId:number,text:string,atMs:number) {
  const note=normalizeNote(text,atMs,(await requireRoomMoment(roomId,momentId)).duration);
  const state=read();
  const id=pair(roomId,momentId);
  const feedback=state.feedback[id] ?? {reaction:null,notes:[]};
  const notes=[...feedback.notes,{...note,id:Number(feedback.notes.at(-1)?.id??0)+1,createdAt:Date.now()}];
  state.feedback[id]={...feedback,notes};
  write(state);
}

export async function readRoomSync(scope:string) {
  return typeof localStorage==='undefined' ? null : localStorage.getItem('momento.room-sync.'+scope);
}
export async function writeRoomSync(scope:string,payload:string) {
  localStorage.setItem('momento.room-sync.'+scope,payload);
}
export async function renameRoom(id:number,name:string) {
  const state=read();
  const room=state.rooms.find(item=>item.id===id);
  if (room) { room.name=name; write(state); }
}

export async function readAppPreferences() {
  return typeof localStorage==='undefined' ? null : localStorage.getItem('momento.app-preferences.v1');
}
export async function writeAppPreferences(value:string) {
  localStorage.setItem('momento.app-preferences.v1',value);
}
