import { hasSpacePermission } from './space-permissions.js';

const styles = new Set(['CINEMATIC','FILM','DYNAMIC','CALM']);
const musicModes = new Set(['AUTO','NONE','TRACK']);
const transitions = new Set(['CUT','CROSSFADE']);
const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

export function validateRoomFilmInput(body) {
  const title = typeof body?.title === 'string' ? body.title.trim() : '';
  const style = body?.style;
  const musicMode = body?.musicMode;
  const musicTrackId = body?.musicTrackId ?? null;
  const expectedRevision = body?.expectedRevision;
  const clips = body?.clips;
  if (title.length < 1 || title.length > 80) return {error:'INVALID_FILM_TITLE'};
  if (!styles.has(style)) return {error:'INVALID_FILM_STYLE'};
  if (!musicModes.has(musicMode)) return {error:'INVALID_MUSIC_MODE'};
  if (!Number.isInteger(expectedRevision) || expectedRevision < 0) return {error:'INVALID_FILM_REVISION'};
  if (musicMode === 'TRACK' && (typeof musicTrackId !== 'string' || !uuidPattern.test(musicTrackId))) return {error:'INVALID_MUSIC_TRACK'};
  if (musicMode !== 'TRACK' && musicTrackId !== null) return {error:'INVALID_MUSIC_TRACK'};
  if (!Array.isArray(clips) || clips.length > 300) return {error:'INVALID_FILM_CLIPS'};
  const positions = new Set();
  const momentIds = new Set();
  const cleanClips = [];
  for (const clip of clips) {
    if (!clip || typeof clip !== 'object' || typeof clip.momentId !== 'string' || !uuidPattern.test(clip.momentId)) return {error:'INVALID_FILM_CLIP'};
    if (momentIds.has(clip.momentId)) return {error:'DUPLICATE_FILM_MOMENT'};
    momentIds.add(clip.momentId);
    if (!Number.isInteger(clip.position) || clip.position < 0 || clip.position > 299) return {error:'INVALID_FILM_POSITION'};
    const trackIndex = clip.trackIndex ?? 0;
    if (!Number.isInteger(trackIndex) || trackIndex < 0 || trackIndex > 3) return {error:'INVALID_FILM_TRACK'};
    const key = trackIndex+':'+clip.position;
    if (positions.has(key)) return {error:'DUPLICATE_FILM_POSITION'};
    positions.add(key);
    const trimStartMs = clip.trimStartMs ?? 0;
    const trimEndMs = clip.trimEndMs;
    if (!Number.isInteger(trimStartMs) || trimStartMs < 0 ||
        !Number.isInteger(trimEndMs) || trimEndMs <= trimStartMs) return {error:'INVALID_FILM_TRIM'};
    const transitionAfter = clip.transitionAfter ?? 'CUT';
    if (!transitions.has(transitionAfter)) return {error:'INVALID_FILM_TRANSITION'};
    cleanClips.push({momentId:clip.momentId,position:clip.position,trackIndex,trimStartMs,trimEndMs,transitionAfter});
  }
  return {value:{title,style,musicMode,musicTrackId,expectedRevision,clips:cleanClips}};
}

async function canViewFilm(db,userId,spaceId) {
  if(await hasSpacePermission(db,userId,spaceId,'film.view')) return true;
  const publicRoom=await db.query(
    `SELECT 1 FROM spaces WHERE id=$1 AND visibility='PUBLIC'
       AND published_at IS NOT NULL AND archived_at IS NULL AND completed_at IS NULL`,
    [spaceId],
  );
  return publicRoom.rowCount===1;
}

export async function getRoomFilm(pool,userId,spaceId) {
  if(!await canViewFilm(pool,userId,spaceId)) return {error:'FORBIDDEN'};
  const canEdit=await hasSpacePermission(pool,userId,spaceId,'film.edit');
  const projectResult=await pool.query(
    `SELECT p.id,p.space_id,p.title,p.style,p.music_mode,p.music_track_id,p.revision,
            p.created_by,p.updated_by,p.created_at,p.updated_at,
            t.title AS music_title,t.artist AS music_artist,t.license_code,t.license_url,t.attribution
       FROM room_film_projects p
       LEFT JOIN licensed_music_tracks t ON t.id=p.music_track_id
      WHERE p.space_id=$1`,
    [spaceId],
  );
  if(!projectResult.rowCount) return {project:null,clips:[],canEdit};
  const project=projectResult.rows[0];
  const clips=await pool.query(
    `SELECT c.id,c.moment_id,c.position,c.track_index,c.trim_start_ms,c.trim_end_ms,c.transition_after,
            m.duration_ms,m.captured_at,m.owner_id,u.display_name
       FROM room_film_clips c
       JOIN moments m ON m.id=c.moment_id AND m.deleted_at IS NULL AND m.moderation='VISIBLE'
       JOIN media_assets a ON a.id=m.media_asset_id AND a.status='READY' AND a.deleted_at IS NULL
       JOIN users u ON u.id=m.owner_id AND u.deleted_at IS NULL
      WHERE c.project_id=$1 AND c.space_id=$2
      ORDER BY c.track_index,c.position`,
    [project.id,spaceId],
  );
  return {project,clips:clips.rows,canEdit};
}

export async function saveRoomFilm(pool,userId,spaceId,input) {
  const client=await pool.connect();
  try {
    await client.query('BEGIN');
    const room=await client.query(
      'SELECT id FROM spaces WHERE id=$1 AND archived_at IS NULL AND completed_at IS NULL FOR UPDATE',
      [spaceId],
    );
    if(!room.rowCount){await client.query('ROLLBACK');return {error:'ROOM_NOT_EDITABLE'};}
    if(!await hasSpacePermission(client,userId,spaceId,'film.edit')) {
      await client.query('ROLLBACK');
      return {error:'FORBIDDEN'};
    }
    let project=await client.query('SELECT id,revision FROM room_film_projects WHERE space_id=$1 FOR UPDATE',[spaceId]);
    if(project.rowCount && project.rows[0].revision!==input.expectedRevision) {
      await client.query('ROLLBACK');
      return {error:'FILM_REVISION_CONFLICT',currentRevision:project.rows[0].revision};
    }
    if(!project.rowCount && input.expectedRevision!==0) {
      await client.query('ROLLBACK');
      return {error:'FILM_REVISION_CONFLICT',currentRevision:0};
    }
    if(input.clips.length) {
      const ids=input.clips.map(x=>x.momentId);
      const valid=await client.query(
        `SELECT m.id,m.duration_ms FROM moments m
          JOIN moment_audiences ma ON ma.moment_id=m.id AND ma.space_id=$1
          JOIN media_assets a ON a.id=m.media_asset_id AND a.status='READY' AND a.deleted_at IS NULL
         WHERE m.id=ANY($2::UUID[]) AND m.deleted_at IS NULL AND m.moderation='VISIBLE'`,
        [spaceId,ids],
      );
      if(valid.rowCount!==ids.length) {await client.query('ROLLBACK');return {error:'FILM_MOMENT_NOT_AVAILABLE'};}
      const durations=new Map(valid.rows.map(x=>[x.id,x.duration_ms]));
      if(input.clips.some(x=>x.trimEndMs>durations.get(x.momentId))) {
        await client.query('ROLLBACK');return {error:'FILM_TRIM_OUT_OF_RANGE'};
      }
    }
    if(input.musicMode==='TRACK') {
      const track=await client.query('SELECT 1 FROM licensed_music_tracks WHERE id=$1 AND is_active=TRUE',[input.musicTrackId]);
      if(!track.rowCount){await client.query('ROLLBACK');return {error:'MUSIC_TRACK_UNAVAILABLE'};}
    }
    const action=project.rowCount?'UPDATED':'CREATED';
    if(!project.rowCount) {
      project=await client.query(
        `INSERT INTO room_film_projects(space_id,title,style,music_mode,music_track_id,revision,created_by,updated_by)
         VALUES($1,$2,$3,$4,$5,1,$6,$6) RETURNING id,revision`,
        [spaceId,input.title,input.style,input.musicMode,input.musicTrackId,userId],
      );
    } else {
      project=await client.query(
        `UPDATE room_film_projects SET title=$2,style=$3,music_mode=$4,music_track_id=$5,
             revision=revision+1,updated_by=$6,updated_at=now()
          WHERE id=$1 RETURNING id,revision`,
        [project.rows[0].id,input.title,input.style,input.musicMode,input.musicTrackId,userId],
      );
    }
    const projectId=project.rows[0].id;
    const revision=project.rows[0].revision;
    await client.query('DELETE FROM room_film_clips WHERE project_id=$1',[projectId]);
    for(const clip of input.clips) {
      await client.query(
        `INSERT INTO room_film_clips(space_id,project_id,moment_id,position,track_index,trim_start_ms,trim_end_ms,transition_after)
         VALUES($1,$2,$3,$4,$5,$6,$7,$8)`,
        [spaceId,projectId,clip.momentId,clip.position,clip.trackIndex,clip.trimStartMs,clip.trimEndMs,clip.transitionAfter],
      );
    }
    await client.query(
      'INSERT INTO room_film_events(project_id,revision,actor_id,action,clip_count) VALUES($1,$2,$3,$4,$5)',
      [projectId,revision,userId,action,input.clips.length],
    );
    await client.query('COMMIT');
    return await getRoomFilm(pool,userId,spaceId);
  } catch(error) {
    await client.query('ROLLBACK');
    if(error.code==='23505') return {error:'FILM_REVISION_CONFLICT'};
    throw error;
  } finally {client.release();}
}
