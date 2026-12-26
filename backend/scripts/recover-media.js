import pg from 'pg';
import { readdir, lstat, unlink } from 'node:fs/promises';
import { join, resolve, basename } from 'node:path';

const { Pool } = pg;
const mediaDir = resolve(process.env.MOMENTO_MEDIA_DIR || '/data/media');
const apply = process.argv.includes('--apply');
const minAgeMs = 24 * 60 * 60 * 1000;
const UUID = '[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}';
const staleTemp = new RegExp('^\\.momento-upload-' + UUID + '\\.tmp$','i');
const orphanVideo = new RegExp('^' + UUID + '\\.mp4$','i');

if (!process.env.DATABASE_URL) throw new Error('DATABASE_URL is required');
if (!process.env.MOMENTO_MEDIA_DIR) throw new Error('MOMENTO_MEDIA_DIR is required; refusing to guess the media path');

const pool = new Pool({ connectionString: process.env.DATABASE_URL, max: 1, connectionTimeoutMillis: 10000 });
const client = await pool.connect();
try {
  await client.query('SELECT pg_advisory_lock(hashtext($1))', ['momento_media_recovery_v1']);
  const referenced = await client.query(`
    SELECT storage_key FROM media_assets WHERE storage_key IS NOT NULL
    UNION
    SELECT storage_key FROM custom_emojis WHERE storage_key IS NOT NULL
  `);
  const keys = new Set(referenced.rows.map(row => row.storage_key));
  const now = Date.now();
  let examined = 0, eligible = 0, removed = 0;

  for (const name of await readdir(mediaDir)) {
    if (!staleTemp.test(name) && !orphanVideo.test(name)) continue;
    const fullPath = join(mediaDir, name);
    let info;
    try { info = await lstat(fullPath); } catch (error) {
      if (error.code === 'ENOENT') continue;
      throw error;
    }
    examined++;
    // Never follow symlinks, directories, or non-regular files.
    if (!info.isFile() || info.isSymbolicLink() || now - info.mtimeMs < minAgeMs) continue;
    if (orphanVideo.test(name) && keys.has(name)) continue;
    eligible++;
    if (apply) {
      // Recheck the DB immediately before deletion. A media row always wins.
      if (orphanVideo.test(name)) {
        const check = await client.query(
          'SELECT 1 FROM media_assets WHERE storage_key=$1 UNION ALL SELECT 1 FROM custom_emojis WHERE storage_key=$1 LIMIT 1',
          [name],
        );
        if (check.rowCount) continue;
      }
      try { await unlink(fullPath); removed++; }
      catch (error) { if (error.code !== 'ENOENT') throw error; }
    } else {
      process.stdout.write('DRY-RUN ' + name + '\\n');
    }
  }

  process.stdout.write(JSON.stringify({
    mode: apply ? 'apply' : 'dry-run',
    mediaDir,
    minAgeHours: 24,
    examined,
    eligible,
    removed,
  }) + '\\n');
  if (!apply) process.stdout.write('No files were deleted. Pass --apply after reviewing the dry-run output.\\n');
} finally {
  try { await client.query('SELECT pg_advisory_unlock(hashtext($1))', ['momento_media_recovery_v1']); } catch {}
  client.release();
  await pool.end();
}
