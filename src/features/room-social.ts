import type { AvatarAccent } from './author-identity';
import type { Moment, Room } from './types';

export const reactions = [
  { id:'heart', glyph:'♥', label:'Сердце' },
  { id:'spark', glyph:'✨', label:'Огонёк' },
  { id:'pulse', glyph:'🙌', label:'Поддержка' },
] as const;
export type Reaction = typeof reactions[number]['id'];
export type RoomMoment = Moment & { author: string; postedAt: number; authorKey?:string; avatarColor?:AvatarAccent };
export type RoomNote = { id: number | string; author?:string; text: string; atMs: number; createdAt: number };
export type RoomFeedback = { reaction: Reaction | null; notes: RoomNote[]; counts?: Partial<Record<Reaction,number>> };

export interface RoomRepository {
  listRooms(): Promise<Room[]>;
  createRoom(name: string): Promise<number>;
  roomInvite(roomId: number): Promise<string>;
  findRoomByInvite(code: string): Promise<Room | undefined>;
  listRoomMoments(roomId: number): Promise<RoomMoment[]>;
  shareMoment(roomId: number, momentId: number): Promise<void>;
  readRoomFeedback(roomId: number, momentId: number): Promise<RoomFeedback>;
  writeReaction(roomId: number, momentId: number, reaction: Reaction | null): Promise<void>;
  addRoomNote(roomId: number, momentId: number, text: string, atMs: number): Promise<void>;
}

// Remote identities and permissions belong to the authenticated adapter.
// Local SQLite IDs and file URIs must never become remote IDs or playback URLs.
export interface RoomSyncAdapter {
  updateIdentity(input:{name:string;avatarColor:AvatarAccent}):Promise<void>;
  createRoom(input: { name: string; mutationId: string; inviteCode: string }): Promise<{ roomKey: string; inviteCode: string }>;
  acceptInvite(code: string): Promise<{ roomKey: string; name: string }>;
  publish(input: { roomKey: string; mutationId: string; sourceUri: string; author: string; clip: Pick<Moment,'capturedAt'|'duration'|'filterId'> }): Promise<{ momentKey: string }>;
  react(input: { roomKey: string; momentKey: string; mutationId: string; reaction: Reaction | null }): Promise<void>;
  reply(input: { roomKey: string; momentKey: string; mutationId: string; text: string; atMs: number; author: string }): Promise<void>;
  readRoom(roomKey: string, cursor?: string): Promise<{
    cursor?: string;
    viewerKey: string;
    clips: Array<Omit<RoomMoment,'id'|'roomId'> & { momentKey: string; cacheKey?:string }>;
    feedback: Array<{ momentKey: string; authorKey: string; reaction: Reaction | null; notes: (Omit<RoomNote,'id'> & {noteKey:string;author:string})[] }>;
  }>;
}

export function localHandle(name: string) {
  return '@' + (name.trim().replace(/^@/,'').replace(/\s+/g,'_') || 'я');
}

export function normalizeNote(text:string, atMs:number, duration:number) {
  const clean=text.trim();
  if (!clean || clean.length>120 || !Number.isFinite(atMs)) throw new Error('Некорректная заметка.');
  return {text:clean, atMs:Math.round(Math.min(Math.max(0,atMs),duration*1000))};
}
