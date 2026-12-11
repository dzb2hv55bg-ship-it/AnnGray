import { Directory, File, Paths } from 'expo-file-system';
import { openDatabaseAsync } from 'expo-sqlite';
import type { Moment, Room } from './types';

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
    } else if (version?.user_version !== 1) {
      throw new Error('Unsupported MOMENTO database version');
    }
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
      try { duration = Number(JSON.parse(await metadata.text()).duration); }
      catch { continue; }
      if (!file.exists || !Number.isSafeInteger(capturedAt) || !Number.isFinite(duration) || duration < 2 || duration > 5) continue;
      await db.runAsync('INSERT OR IGNORE INTO moments(uri, capturedAt, duration) VALUES (?, ?, ?)', file.uri, capturedAt, duration);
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
export async function saveMoment(uri: string, capturedAt: number, duration: number) {
  await (await database()).runAsync('INSERT OR IGNORE INTO moments(uri, capturedAt, duration) VALUES (?, ?, ?)', uri, capturedAt, duration);
}
