import { avatarAccent } from './author-identity';
import { randomUUID } from 'expo-crypto';
import { localHandle, normalizeNote, type Reaction, type RoomFeedback, type RoomMoment } from './room-social';
import { Directory, File, Paths } from 'expo-file-system';
import { openDatabaseAsync } from 'expo-sqlite';
import { resolveFilmPreset, type FilmPreset } from './camera-presets';
import type { Capsule, Moment, Profile, Room } from './types';

async function initialize() {
  const db = await openDatabaseAsync('momento-expo.sqlite');
  await db.withExclusiveTransactionAsync(async (tx) => {
    const version = await tx.getFirstAsync<{user_version: number}>('PRAGMA user_version');
    if (version?.user_version === 0) {
      await tx.execAsync(`
        CREATE TABLE rooms (id INTEGER PRIMARY KEY, name TEXT NOT NULL);
        CREATE TABLE moments (id INTEGER PRIMARY KEY, uri TEXT NOT NULL UNIQUE, capturedAt INTEGER NOT NULL, duration REAL NOT NULL CHECK(duration BETWEEN 2 AND 5));
        PRAGMA user_version = 1;
      `);
    } else if (![1, 2, 3, 4, 5, 6].includes(version?.user_version ?? -1)) {
      throw new Error('Unsupported MOMENTO database version');
    }
    if ((version?.user_version ?? -1) < 2) await tx.execAsync(`
      ALTER TABLE moments ADD COLUMN roomId INTEGER REFERENCES rooms(id);
      CREATE TABLE profile (id INTEGER PRIMARY KEY CHECK(id=1), name TEXT NOT NULL, bio TEXT NOT NULL);
      CREATE TABLE capsules (id INTEGER PRIMARY KEY, title TEXT NOT NULL, momentId INTEGER NOT NULL REFERENCES moments(id), unlockAt INTEGER NOT NULL);
      PRAGMA user_version=2;
    `);
    if ((version?.user_version ?? -1) < 3) await tx.execAsync(`
      ALTER TABLE moments ADD COLUMN filterId TEXT NOT NULL DEFAULT 'natural';
      PRAGMA user_version=3;
    `);
    if ((version?.user_version ?? -1) < 4) await tx.execAsync(`
      ALTER TABLE rooms ADD COLUMN inviteCode TEXT;
      CREATE UNIQUE INDEX rooms_invite ON rooms(inviteCode);
      CREATE TABLE room_posts (roomId INTEGER NOT NULL REFERENCES rooms(id), momentId INTEGER NOT NULL REFERENCES moments(id), author TEXT NOT NULL, postedAt INTEGER NOT NULL, PRIMARY KEY(roomId,momentId));
      CREATE TABLE room_reactions (roomId INTEGER NOT NULL, momentId INTEGER NOT NULL, reaction TEXT NOT NULL CHECK(reaction IN ('heart','spark','pulse')), PRIMARY KEY(roomId,momentId));
      CREATE TABLE room_notes (id INTEGER PRIMARY KEY, roomId INTEGER NOT NULL, momentId INTEGER NOT NULL, text TEXT NOT NULL CHECK(length(text) BETWEEN 1 AND 120), atMs INTEGER NOT NULL, createdAt INTEGER NOT NULL);
      CREATE INDEX room_notes_moment ON room_notes(roomId,momentId,id);
      PRAGMA user_version=4;
    `);
    if ((version?.user_version ?? -1) < 5) await tx.execAsync(`
      CREATE TABLE room_sync_state (scope TEXT PRIMARY KEY, payload TEXT NOT NULL);
      PRAGMA user_version=5;
    `);
    if ((version?.user_version ?? -1) < 6) await tx.execAsync(`
      ALTER TABLE profile ADD COLUMN avatarColor TEXT NOT NULL DEFAULT 'blue';
      CREATE TABLE app_preferences (id INTEGER PRIMARY KEY CHECK(id=1), payload TEXT NOT NULL);
      PRAGMA user_version=6;
    `);
  });
  const directory = new Directory(Paths.document, 'moments');
  if (directory.exists) {
    for (const metadata of directory.list()) {
      if (!(metadata instanceof File)) continue;
      const match = /^moment-(\d+)\.json$/.exec(metadata.name);
      if (!match) continue;
      const file = new File(directory, 'moment-' + match[1] + '.mp4');
      const capturedAt = Number(match[1]);
      let duration: number;
      let roomId: number | null = null;
      let filterId: FilmPreset;
      try {
        const data = JSON.parse(await metadata.text());
        duration = Number(data.duration);
        if (Number.isSafeInteger(data.roomId)) roomId = data.roomId;
        filterId = resolveFilmPreset(data.filterId);
      } catch { continue; }
      if (!file.exists || !Number.isSafeInteger(capturedAt) || !Number.isFinite(duration) || duration < 2 || duration > 5) continue;
      await db.runAsync('INSERT OR IGNORE INTO moments(uri, capturedAt, duration, roomId, filterId) VALUES (?, ?, ?, ?, ?)', file.uri, capturedAt, duration, roomId, filterId);
      metadata.delete();
    }
  }
  return db;
}

let pending: ReturnType<typeof initialize> | undefined;
function database() {
  pending ??= initialize().catch((error) => { pending = undefined; throw error; });
  return pending;
}
export async function listRooms() { return (await database()).getAllAsync<Room>('SELECT * FROM rooms ORDER BY id DESC'); }
export async function createRoom(name: string) {
  const result=await (await database()).runAsync('INSERT INTO rooms(name,inviteCode) VALUES (?,?)',name,randomUUID());
  return result.lastInsertRowId;
}
export async function listMoments() { return (await database()).getAllAsync<Moment>('SELECT * FROM moments ORDER BY capturedAt DESC, id DESC'); }
export async function saveMoment(uri: string, capturedAt: number, duration: number, roomId: number | null = null, filterId: FilmPreset = 'natural') {
  await (await database()).runAsync('INSERT OR IGNORE INTO moments(uri, capturedAt, duration, roomId, filterId) VALUES (?, ?, ?, ?, ?)', uri, capturedAt, duration, roomId, filterId);
}

export async function readProfile(): Promise<Profile> {
  return await (await database()).getFirstAsync<Profile>('SELECT name,bio,avatarColor FROM profile WHERE id=1') ?? {name:'',bio:'',avatarColor:'blue'};
}
export async function writeProfile(profile: Profile) {
  await (await database()).runAsync('INSERT INTO profile(id,name,bio,avatarColor) VALUES (1,?,?,?) ON CONFLICT(id) DO UPDATE SET name=excluded.name,bio=excluded.bio,avatarColor=excluded.avatarColor', profile.name, profile.bio,avatarAccent(profile.avatarColor));
}
export async function listCapsules() { return (await database()).getAllAsync<Capsule>('SELECT * FROM capsules ORDER BY unlockAt'); }
export async function createCapsule(title: string, momentId: number, unlockAt: number) {
  if (!Number.isSafeInteger(unlockAt) || unlockAt <= Date.now()) throw new Error('Invalid release date');
  const result = await (await database()).runAsync('INSERT INTO capsules(title,momentId,unlockAt) SELECT ?,id,? FROM moments WHERE id=?', title, unlockAt, momentId);
  if (!result.changes) throw new Error('Missing moment');
}

const roomMomentSql = `SELECT m.*, COALESCE(p.author, ?) AS author, COALESCE(p.postedAt,m.capturedAt) AS postedAt FROM moments m
  LEFT JOIN room_posts p ON p.momentId=m.id AND p.roomId=?
  WHERE (m.roomId=? OR p.roomId IS NOT NULL) AND EXISTS(SELECT 1 FROM rooms WHERE id=?)`;

export async function listRoomMoments(roomId:number) {
  const profile=await readProfile();
  const author=localHandle(profile.name);
  const items=await (await database()).getAllAsync<RoomMoment>(
    roomMomentSql + ' ORDER BY m.capturedAt ASC,m.id ASC',author,roomId,roomId,roomId);
  return items.map(item=>({...item,author,authorKey:'local',avatarColor:avatarAccent(profile.avatarColor)}));
}

export async function shareMoment(roomId:number,momentId:number) {
  const db=await database();
  const author=localHandle((await readProfile()).name);
  await db.runAsync(`INSERT OR IGNORE INTO room_posts(roomId,momentId,author,postedAt)
    SELECT r.id,m.id,?,? FROM rooms r CROSS JOIN moments m WHERE r.id=? AND m.id=?`,author,Date.now(),roomId,momentId);
  await requireRoomMoment(roomId,momentId);
}

export async function roomInvite(roomId:number) {
  const db=await database();
  await db.runAsync('UPDATE rooms SET inviteCode=? WHERE id=? AND inviteCode IS NULL',randomUUID(),roomId);
  const room=await db.getFirstAsync<{inviteCode:string}>('SELECT inviteCode FROM rooms WHERE id=?',roomId);
  if (!room) throw new Error('Комната не найдена.');
  return room.inviteCode;
}

export async function findRoomByInvite(code:string) {
  return await (await database()).getFirstAsync<Room>('SELECT id,name FROM rooms WHERE inviteCode=?',code) ?? undefined;
}

async function requireRoomMoment(roomId:number,momentId:number) {
  const moment=await (await database()).getFirstAsync<Moment>(roomMomentSql+' AND m.id=?','',roomId,roomId,roomId,momentId);
  if (!moment) throw new Error('Момент недоступен в этой комнате.');
  return moment;
}

export async function readRoomFeedback(roomId:number,momentId:number):Promise<RoomFeedback> {
  const db=await database();
  const [reaction,notes]=await Promise.all([
    db.getFirstAsync<{reaction:Reaction}>('SELECT reaction FROM room_reactions WHERE roomId=? AND momentId=?',roomId,momentId),
    db.getAllAsync<RoomFeedback['notes'][number]>('SELECT id,text,atMs,createdAt FROM room_notes WHERE roomId=? AND momentId=? ORDER BY id',roomId,momentId),
  ]);
  return {reaction:reaction?.reaction??null,notes};
}

export async function writeReaction(roomId:number,momentId:number,reaction:Reaction|null) {
  await requireRoomMoment(roomId,momentId);
  const db=await database();
  if (!reaction) await db.runAsync('DELETE FROM room_reactions WHERE roomId=? AND momentId=?',roomId,momentId);
  else await db.runAsync('INSERT INTO room_reactions VALUES (?,?,?) ON CONFLICT(roomId,momentId) DO UPDATE SET reaction=excluded.reaction',roomId,momentId,reaction);
}

export async function addRoomNote(roomId:number,momentId:number,text:string,atMs:number) {
  const note=normalizeNote(text,atMs,(await requireRoomMoment(roomId,momentId)).duration);
  await (await database()).runAsync('INSERT INTO room_notes(roomId,momentId,text,atMs,createdAt) VALUES (?,?,?,?,?)',roomId,momentId,note.text,note.atMs,Date.now());
}

export async function readRoomSync(scope:string) {
  return (await (await database()).getFirstAsync<{payload:string}>('SELECT payload FROM room_sync_state WHERE scope=?',scope))?.payload ?? null;
}
export async function writeRoomSync(scope:string,payload:string) {
  await (await database()).runAsync('INSERT INTO room_sync_state VALUES (?,?) ON CONFLICT(scope) DO UPDATE SET payload=excluded.payload',scope,payload);
}
export async function renameRoom(id:number,name:string) {
  await (await database()).runAsync('UPDATE rooms SET name=? WHERE id=?',name,id);
}

export async function readAppPreferences() {
  return (await (await database()).getFirstAsync<{payload:string}>('SELECT payload FROM app_preferences WHERE id=1'))?.payload ?? null;
}
export async function writeAppPreferences(payload:string) {
  await (await database()).runAsync('INSERT INTO app_preferences VALUES (1,?) ON CONFLICT(id) DO UPDATE SET payload=excluded.payload',payload);
}
