// Profile input validation and privacy-aware public profile reads.
const visibilityValues = new Set(['PUBLIC', 'FRIENDS', 'PRIVATE']);
const dmValues = new Set(['EVERYONE', 'FRIENDS', 'NOBODY']);
const hasControlCharacters = value => [...value].some(character => {
  const code = character.codePointAt(0);
  return code <= 0x1f || code === 0x7f;
});

export function validateDisplayName(body) {
  if (!body || typeof body !== 'object' || Array.isArray(body) ||
      typeof body.displayName !== 'string') return { error: 'INVALID_DISPLAY_NAME' };
  const name = body.displayName.trim().normalize('NFC');
  if (!name || [...name].length > 60 || hasControlCharacters(name)) {
    return { error: 'INVALID_DISPLAY_NAME' };
  }
  return { value: name };
}

export function validateProfileUpdate(body) {
  if (!body || typeof body !== 'object' || Array.isArray(body)) return { error: 'INVALID_PROFILE' };
  const value = {};
  if (Object.hasOwn(body, 'displayName')) {
    const parsed = validateDisplayName({ displayName: body.displayName });
    if (parsed.error) return parsed;
    value.displayName = parsed.value;
  }
  if (Object.hasOwn(body, 'bio')) {
    if (typeof body.bio !== 'string') return { error: 'INVALID_BIO' };
    const bio = body.bio.trim().normalize('NFC');
    if ([...bio].length > 160 || hasControlCharacters(bio)) return { error: 'INVALID_BIO' };
    value.bio = bio;
  }
  if (Object.hasOwn(body, 'profileVisibility')) {
    if (!visibilityValues.has(body.profileVisibility)) return { error: 'INVALID_PROFILE_VISIBILITY' };
    value.profileVisibility = body.profileVisibility;
  }
  if (Object.hasOwn(body, 'dmPolicy')) {
    if (!dmValues.has(body.dmPolicy)) return { error: 'INVALID_DM_POLICY' };
    value.dmPolicy = body.dmPolicy;
  }
  if (!Object.keys(value).length) return { error: 'EMPTY_PROFILE_UPDATE' };
  return { value };
}

export async function getUserProfile(pool, viewerId, targetId = viewerId) {
  const result = await pool.query(
    `SELECT u.id,u.display_name,u.bio,u.profile_visibility,u.dm_policy,u.created_at,
       (u.id=$1) AS is_self,
       EXISTS(SELECT 1 FROM friendships f
         WHERE f.user_low=LEAST($1::uuid,u.id) AND f.user_high=GREATEST($1::uuid,u.id)) AS is_friend,
       EXISTS(SELECT 1 FROM user_blocks b
         WHERE (b.blocker_id=$1 AND b.blocked_id=u.id) OR (b.blocker_id=u.id AND b.blocked_id=$1)) AS blocked,
       (SELECT count(*)::int FROM moments m WHERE m.owner_id=u.id AND m.deleted_at IS NULL AND m.moderation='VISIBLE'
          AND (u.id=$1 OR EXISTS(SELECT 1 FROM moment_audiences ma JOIN spaces s ON s.id=ma.space_id
               WHERE ma.moment_id=m.id AND s.visibility='PUBLIC' AND s.published_at IS NOT NULL AND s.archived_at IS NULL))) AS moment_count,
       (SELECT count(*)::int FROM spaces s WHERE s.owner_id=u.id AND s.archived_at IS NULL
          AND (u.id=$1 OR (s.visibility='PUBLIC' AND s.published_at IS NOT NULL))) AS room_count,
       (SELECT count(*)::int FROM author_subscriptions a WHERE a.author_id=u.id
          AND (u.id=$1 OR NOT EXISTS(SELECT 1 FROM user_blocks b WHERE
            (b.blocker_id=$1 AND b.blocked_id=a.user_id) OR (b.blocker_id=a.user_id AND b.blocked_id=$1)))) AS subscriber_count
      FROM users u WHERE u.id=$2 AND u.deleted_at IS NULL`,
    [viewerId, targetId],
  );
  if (!result.rowCount) return { error: 'PROFILE_NOT_FOUND' };
  const profile = result.rows[0];
  if (profile.blocked) return { error: 'PROFILE_NOT_FOUND' };
  if (!profile.is_self && profile.profile_visibility === 'PRIVATE') return { error: 'PROFILE_PRIVATE' };
  if (!profile.is_self && profile.profile_visibility === 'FRIENDS' && !profile.is_friend) return { error: 'PROFILE_PRIVATE' };
  return { profile: {
    id: profile.id,
    displayName: profile.display_name,
    bio: profile.bio,
    profileVisibility: profile.is_self ? profile.profile_visibility : 'PUBLIC',
    dmPolicy: profile.is_self ? profile.dm_policy : null,
    createdAt: profile.created_at,
    isSelf: profile.is_self,
    isFriend: profile.is_friend,
    stats: { moments: profile.moment_count, rooms: profile.room_count, subscribers: profile.subscriber_count },
  } };
}
