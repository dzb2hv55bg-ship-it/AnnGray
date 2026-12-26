-- Shared, revisioned room film projects. Music entries are usable only when
-- a license record is present and the track is explicitly enabled.
CREATE TABLE licensed_music_tracks (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  title VARCHAR(100) NOT NULL,
  artist VARCHAR(100),
  duration_ms INTEGER NOT NULL CHECK(duration_ms > 0),
  storage_key TEXT NOT NULL UNIQUE,
  license_code VARCHAR(24) NOT NULL CHECK(license_code IN ('CC0','CC_BY','CC_BY_SA','PUBLIC_DOMAIN','ORIGINAL')),
  license_url TEXT NOT NULL,
  attribution TEXT,
  is_active BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (length(btrim(title)) BETWEEN 1 AND 100),
  CHECK (length(btrim(license_url)) BETWEEN 8 AND 2048),
  CHECK (license_url ~ '^https://')
);
CREATE INDEX licensed_music_active_idx ON licensed_music_tracks(is_active,title) WHERE is_active=TRUE;

CREATE TABLE room_film_projects (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  space_id UUID NOT NULL UNIQUE REFERENCES spaces(id) ON DELETE CASCADE,
  title VARCHAR(80) NOT NULL DEFAULT 'Фильм комнаты',
  style VARCHAR(16) NOT NULL DEFAULT 'CINEMATIC'
    CHECK(style IN ('CINEMATIC','FILM','DYNAMIC','CALM')),
  music_mode VARCHAR(12) NOT NULL DEFAULT 'AUTO'
    CHECK(music_mode IN ('AUTO','NONE','TRACK')),
  music_track_id UUID REFERENCES licensed_music_tracks(id) ON DELETE RESTRICT,
  revision INTEGER NOT NULL DEFAULT 1 CHECK(revision > 0),
  created_by UUID NOT NULL REFERENCES users(id),
  updated_by UUID NOT NULL REFERENCES users(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE(space_id,id),
  CHECK(length(btrim(title)) BETWEEN 1 AND 80),
  CHECK((music_mode='TRACK' AND music_track_id IS NOT NULL) OR (music_mode<>'TRACK' AND music_track_id IS NULL))
);
CREATE INDEX room_film_projects_updated_idx ON room_film_projects(updated_at DESC);

-- Migration 005 created a legacy consent table with the same name.
-- Preserve its records and FK to room_films before introducing the revisioned timeline schema.
DO $momento_migration$
BEGIN
  IF to_regclass('public.room_film_clips') IS NOT NULL
     AND EXISTS (
       SELECT 1 FROM information_schema.columns
        WHERE table_schema='public' AND table_name='room_film_clips' AND column_name='film_id'
     )
     AND NOT EXISTS (
       SELECT 1 FROM information_schema.columns
        WHERE table_schema='public' AND table_name='room_film_clips' AND column_name='project_id'
     ) THEN
    ALTER TABLE room_film_clips RENAME TO room_film_clip_consents_legacy;
  END IF;
END $momento_migration$;

CREATE TABLE room_film_clips (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  space_id UUID NOT NULL,
  project_id UUID NOT NULL,
  moment_id UUID NOT NULL,
  position INTEGER NOT NULL CHECK(position BETWEEN 0 AND 299),
  track_index SMALLINT NOT NULL DEFAULT 0 CHECK(track_index BETWEEN 0 AND 3),
  trim_start_ms INTEGER NOT NULL DEFAULT 0 CHECK(trim_start_ms >= 0),
  trim_end_ms INTEGER NOT NULL CHECK(trim_end_ms > trim_start_ms),
  transition_after VARCHAR(12) NOT NULL DEFAULT 'CUT'
    CHECK(transition_after IN ('CUT','CROSSFADE')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  FOREIGN KEY(space_id,project_id) REFERENCES room_film_projects(space_id,id) ON DELETE CASCADE,
  FOREIGN KEY(moment_id,space_id) REFERENCES moment_audiences(moment_id,space_id) ON DELETE CASCADE,
  UNIQUE(project_id,track_index,position)
);
CREATE INDEX room_film_clips_timeline_idx ON room_film_clips(project_id,track_index,position);

CREATE TABLE room_film_events (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  project_id UUID NOT NULL REFERENCES room_film_projects(id) ON DELETE CASCADE,
  revision INTEGER NOT NULL,
  actor_id UUID NOT NULL REFERENCES users(id),
  action VARCHAR(16) NOT NULL CHECK(action IN ('CREATED','UPDATED')),
  clip_count INTEGER NOT NULL CHECK(clip_count BETWEEN 0 AND 300),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE(project_id,revision)
);
