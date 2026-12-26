import pg from 'pg';
import { createHash } from 'node:crypto';
import { readdir, readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const { Pool } = pg;
const directory = join(fileURLToPath(new URL('.', import.meta.url)), '../db/migrations');
if (!process.env.DATABASE_URL) throw new Error('DATABASE_URL is required');

const pool = new Pool({ connectionString: process.env.DATABASE_URL, max: 1, connectionTimeoutMillis: 10000 });
const lockName = 'momento_schema_migrations_v1';

try {
  const client = await pool.connect();
  try {
    await client.query('SELECT pg_advisory_lock(hashtext($1))', [lockName]);
    await client.query(`
      CREATE TABLE IF NOT EXISTS momento_schema_migrations (
        filename TEXT PRIMARY KEY,
        sha256 CHAR(64) NOT NULL,
        applied_at TIMESTAMPTZ NOT NULL DEFAULT now()
      )
    `);
    const files = (await readdir(directory))
      .filter(name => /^\\d{3}_[a-z0-9_]+\\.sql$/.test(name))
      .sort();

    for (const filename of files) {
      const sql = await readFile(join(directory, filename), 'utf8');
      const checksum = createHash('sha256').update(sql).digest('hex');
      const existing = await client.query(
        'SELECT sha256 FROM momento_schema_migrations WHERE filename=$1',
        [filename],
      );
      if (existing.rowCount) {
        if (existing.rows[0].sha256.trim() !== checksum) {
          throw new Error(`Migration checksum changed after application: ${filename}. Manual review is required; refusing to continue.`);
        }
        process.stdout.write(`SKIP ${filename} (already applied)\\n`);
        continue;
      }

      process.stdout.write(`APPLY ${filename}\\n`);
      await client.query('BEGIN');
      try {
        await client.query(sql);
        await client.query(
          'INSERT INTO momento_schema_migrations(filename,sha256) VALUES($1,$2)',
          [filename, checksum],
        );
        await client.query('COMMIT');
      } catch (error) {
        await client.query('ROLLBACK');
        throw error;
      }
    }
    await client.query('SELECT pg_advisory_unlock(hashtext($1))', [lockName]);
  } finally {
    client.release();
  }
} finally {
  await pool.end();
}
