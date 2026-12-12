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
    } else if (![1, 2, 3].includes(version?.user_version ?? -1)) {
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
export async function createRoom(name: string) { await (await database()).runAsync('INSERT INTO rooms(name) VALUES (?)', name); }
export async function listMoments() { return (await database()).getAllAsync<Moment>('SELECT * FROM moments ORDER BY capturedAt DESC, id DESC'); }
export async function saveMoment(uri: string, capturedAt: number, duration: number, roomId: number | null = null, filterId: FilmPreset = 'natural') {
  await (await database()).runAsync('INSERT OR IGNORE INTO moments(uri, capturedAt, duration, roomId, filterId) VALUES (?, ?, ?, ?, ?)', uri, capturedAt, duration, roomId, filterId);
}

export async function readProfile(): Promise<Profile> {
  return await (await database()).getFirstAsync<Profile>('SELECT name,bio FROM profile WHERE id=1') ?? {name:'',bio:''};
}
export async function writeProfile(profile: Profile) {
  await (await database()).runAsync('INSERT INTO profile VALUES (1,?,?) ON CONFLICT(id) DO UPDATE SET name=excluded.name,bio=excluded.bio', profile.name, profile.bio);
}
export async function listCapsules() { return (await database()).getAllAsync<Capsule>('SELECT * FROM capsules ORDER BY unlockAt'); }
export async function createCapsule(title: string, momentId: number, unlockAt: number) {
  if (!Number.isSafeInteger(unlockAt) || unlockAt <= Date.now()) throw new Error('Invalid release date');
  const result = await (await database()).runAsync('INSERT INTO capsules(title,momentId,unlockAt) SELECT ?,id,? FROM moments WHERE id=?', title, unlockAt, momentId);
  if (!result.changes) throw new Error('Missing moment');
}
