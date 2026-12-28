#!/usr/bin/env python3
"""SQLite smoke test for the room schema migration, independent of Android SDK."""
import sqlite3
from pathlib import Path
source = (Path(__file__).resolve().parents[1] / 'app/src/main/java/ru/momento/app/data/LocalSpaceDatabase.kt').read_text()
assert 'DATABASE_VERSION = 9' in source
assert 'db.setForeignKeyConstraintsEnabled(true)' in source
assert 'if (oldVersion < 4) addRemoteMapping(db)' in source
assert 'if (oldVersion < 5) addPublishIntent(db)' in source
assert 'if (oldVersion < 6) addRoomIcon(db)' in source
assert 'if (oldVersion < 7) addSocial(db)' in source
assert 'if (oldVersion < 8) addSocialV2(db)' in source
assert 'if (oldVersion < 9) addRemoteTimelineCache(db)' in source
assert 'CREATE TABLE IF NOT EXISTS remote_room_moments' in source
assert 'index_remote_room_moments_order' in source
assert 'if (oldVersion < 3) addRoomMomentTable(db)' in source
assert 'if (oldVersion < 2) addRoomColumns(db)' in source
assert 'require(visibility in setOf("PRIVATE", "PUBLIC", "LINK"))' in source
with sqlite3.connect(':memory:') as db:
    db.execute('PRAGMA foreign_keys=ON')
    db.execute("CREATE TABLE spaces (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL CHECK(length(name) BETWEEN 1 AND 60), created_at_ms INTEGER NOT NULL, sync_state TEXT NOT NULL DEFAULT 'LOCAL_ONLY')")
    db.execute("INSERT INTO spaces VALUES ('legacy','Старая комната',100,'LOCAL_ONLY')")
    for name, definition in [('description', "TEXT NOT NULL DEFAULT ''"), ('visibility', "TEXT NOT NULL DEFAULT 'PRIVATE'"), ('status', "TEXT NOT NULL DEFAULT 'DRAFT'"), ('topic', "TEXT NOT NULL DEFAULT 'Другое'")]:
        db.execute(f'ALTER TABLE spaces ADD COLUMN {name} {definition}')
    db.execute("ALTER TABLE spaces ADD COLUMN remote_id TEXT")
    db.execute("CREATE UNIQUE INDEX spaces_remote_id_idx ON spaces(remote_id)")
    db.execute("ALTER TABLE spaces ADD COLUMN publication_requested INTEGER NOT NULL DEFAULT 0")
    row = db.execute('SELECT name, description, visibility, status, topic FROM spaces WHERE id=?', ('legacy',)).fetchone()
    assert row == ('Старая комната', '', 'PRIVATE', 'DRAFT', 'Другое'), row
    db.execute("INSERT INTO spaces (id,name,created_at_ms,sync_state,description,visibility,status,topic) VALUES ('new','Поездка',200,'LOCAL_ONLY','Воспоминания','PUBLIC','DRAFT','Путешествие')")
    assert db.execute('SELECT COUNT(*) FROM spaces').fetchone()[0] == 2
    db.execute("UPDATE spaces SET remote_id='server-uuid',publication_requested=1 WHERE id='new'")
    assert db.execute("SELECT remote_id,publication_requested FROM spaces WHERE id='new'").fetchone() == ('server-uuid',1)
    db.execute("""CREATE TABLE room_moments (room_id TEXT NOT NULL, moment_id TEXT NOT NULL UNIQUE,
        series TEXT NOT NULL DEFAULT 'День 1', position INTEGER NOT NULL,
        PRIMARY KEY(room_id, moment_id), FOREIGN KEY(room_id) REFERENCES spaces(id) ON DELETE CASCADE)""")
    db.execute("CREATE INDEX index_room_moments_order ON room_moments(room_id, position)")
    db.execute("INSERT INTO room_moments (room_id, moment_id, position) VALUES ('legacy', 'moment-1', 0)")
    db.execute("INSERT INTO room_moments (room_id, moment_id, series, position) VALUES ('legacy', 'moment-2', 'День 2', 1)")
    assert db.execute("SELECT moment_id, series FROM room_moments ORDER BY position").fetchall() == [
        ('moment-1', 'День 1'), ('moment-2', 'День 2')]
    db.execute("UPDATE room_moments SET position = 2 WHERE moment_id = 'moment-1'")
    assert db.execute("SELECT moment_id FROM room_moments ORDER BY position").fetchall()[0][0] == 'moment-2'
    db.execute("DELETE FROM room_moments WHERE moment_id = 'moment-1'")
    assert db.execute("SELECT COUNT(*) FROM room_moments").fetchone()[0] == 1
    db.execute("""CREATE TABLE remote_room_moments (
        room_id TEXT NOT NULL, remote_moment_id TEXT NOT NULL, owner_id TEXT NOT NULL,
        captured_at TEXT NOT NULL, duration_ms INTEGER NOT NULL CHECK(duration_ms BETWEEN 2000 AND 10000),
        caption TEXT, author_display_name TEXT NOT NULL, cached_at_ms INTEGER NOT NULL,
        PRIMARY KEY(room_id, remote_moment_id),
        FOREIGN KEY(room_id) REFERENCES spaces(id) ON DELETE CASCADE)""")
    db.execute("CREATE INDEX index_remote_room_moments_order ON remote_room_moments(room_id, captured_at DESC)")
    db.execute("""INSERT INTO remote_room_moments
        (room_id,remote_moment_id,owner_id,captured_at,duration_ms,caption,author_display_name,cached_at_ms)
        VALUES ('new','remote-1','author','2026-12-26T10:00:00Z',5000,'clip','Участник',300)""")
    assert db.execute("SELECT remote_moment_id,duration_ms FROM remote_room_moments WHERE room_id='new'").fetchone() == ('remote-1',5000)
    db.execute("DELETE FROM spaces WHERE id='new'")
    assert db.execute("SELECT COUNT(*) FROM remote_room_moments").fetchone()[0] == 0
print('Room migration smoke test OK: legacy rows, room moments, and remote timeline cache supported.')

# Exercise the exact query used on the Mine tab. More than 999 IDs must work
# without depending on SQLite variable limits or multiplying joined counts.
query = source.split('fun engagementScores()', 1)[1].split('"""', 2)[1]
with sqlite3.connect(':memory:') as scores:
    scores.execute('CREATE TABLE room_moments (room_id TEXT, moment_id TEXT UNIQUE)')
    for name in ('view_events', 'moment_reactions', 'moment_comments'):
        scores.execute(f'CREATE TABLE {name} (moment_id TEXT)')
    scores.executemany('INSERT INTO room_moments VALUES (?,?)', [('A', str(i)) for i in range(1200)] + [('B', 'b')])
    scores.executemany('INSERT INTO view_events VALUES (?)', [('1',), ('1',), ('1199',), ('b',), ('orphan',)])
    scores.execute("INSERT INTO moment_reactions VALUES ('1'),('1')")
    scores.execute("INSERT INTO moment_comments VALUES ('1'), ('1'), ('b')")
    assert dict(scores.execute(query)) == {'A': 19, 'B': 6}
print('Room engagement aggregation OK')
