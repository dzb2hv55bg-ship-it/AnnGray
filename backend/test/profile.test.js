import test from 'node:test';
import assert from 'node:assert/strict';
import { validateDisplayName } from '../src/profile.js';
test('accepts trimmed unicode names', () => assert.equal(validateDisplayName({displayName:'  Маша  '}).value, 'Маша'));
test('rejects blank names', () => assert.equal(validateDisplayName({displayName:'  '}).error, 'INVALID_DISPLAY_NAME'));
test('rejects long names', () => assert.equal(validateDisplayName({displayName:'a'.repeat(61)}).error, 'INVALID_DISPLAY_NAME'));
test('rejects control characters', () => assert.equal(validateDisplayName({displayName:'Hi\nthere'}).error, 'INVALID_DISPLAY_NAME'));
test('rejects malformed payloads', () => assert.equal(validateDisplayName([]).error, 'INVALID_DISPLAY_NAME'));

import { validateProfileUpdate, getUserProfile } from '../src/profile.js';

test('profile update validates display name, bio, visibility and message policy', () => {
  assert.deepEqual(validateProfileUpdate({
    displayName: '  Андрей  ', bio: '  Коротко обо мне  ',
    profileVisibility: 'FRIENDS', dmPolicy: 'NOBODY',
  }), { value: { displayName: 'Андрей', bio: 'Коротко обо мне', profileVisibility: 'FRIENDS', dmPolicy: 'NOBODY' } });
  assert.equal(validateProfileUpdate({ bio: 'x'.repeat(161) }).error, 'INVALID_BIO');
  assert.equal(validateProfileUpdate({ profileVisibility: 'EVERYONE' }).error, 'INVALID_PROFILE_VISIBILITY');
  assert.equal(validateProfileUpdate({ dmPolicy: 'PUBLIC' }).error, 'INVALID_DM_POLICY');
  assert.equal(validateProfileUpdate({}).error, 'EMPTY_PROFILE_UPDATE');
});

test('profile read returns only the viewer-visible aggregate fields', async () => {
  let args;
  let queryText;
  const pool = { query: async (_sql, params) => {
    queryText = _sql;
    args = params;
    return { rowCount: 1, rows: [{
      id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', display_name: 'Creator', bio: 'About',
      profile_visibility: 'PUBLIC', dm_policy: 'FRIENDS', created_at: '2026-01-01T00:00:00Z',
      is_self: false, is_friend: false, blocked: false, moment_count: 7, room_count: 2, subscriber_count: 4,
    }] };
  } };
  const result = await getUserProfile(pool, 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb', 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa');
  assert.deepEqual(args, ['bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb', 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa']);
  assert.match(queryText, /m\.moderation='VISIBLE'/);
  assert.match(queryText, /s\.published_at IS NOT NULL/);
  assert.deepEqual(result.profile.stats, { moments: 7, rooms: 2, subscribers: 4 });
  assert.equal(result.profile.dmPolicy, null);
  assert.equal(result.profile.profileVisibility, 'PUBLIC');
});

test('private and blocked profiles fail closed; friends-only profiles require friendship', async () => {
  const makePool = row => ({ query: async () => ({ rowCount: 1, rows: [row] }) });
  const base = {
    id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', display_name: 'Creator', bio: '',
    profile_visibility: 'PRIVATE', dm_policy: 'NOBODY', created_at: new Date(),
    is_self: false, is_friend: false, blocked: false, moment_count: 0, room_count: 0, subscriber_count: 0,
  };
  assert.deepEqual(await getUserProfile(makePool(base), 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb', base.id), { error: 'PROFILE_PRIVATE' });
  assert.deepEqual(await getUserProfile(makePool({ ...base, blocked: true }), 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb', base.id), { error: 'PROFILE_NOT_FOUND' });
  assert.deepEqual(await getUserProfile(makePool({ ...base, profile_visibility: 'FRIENDS' }), 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbb', base.id), { error: 'PROFILE_PRIVATE' });
  const friend = await getUserProfile(makePool({ ...base, profile_visibility: 'FRIENDS', is_friend: true }), 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbb', base.id);
  assert.equal(friend.profile.displayName, 'Creator');
});

test('self profile can read private preferences and full counts', async () => {
  const pool = { query: async () => ({ rowCount: 1, rows: [{
    id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', display_name: 'Owner', bio: 'Private bio',
    profile_visibility: 'PRIVATE', dm_policy: 'NOBODY', created_at: new Date(),
    is_self: true, is_friend: false, blocked: false, moment_count: 99, room_count: 8, subscriber_count: 2,
  }] }) };
  const result = await getUserProfile(pool, 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa');
  assert.equal(result.profile.profileVisibility, 'PRIVATE');
  assert.equal(result.profile.dmPolicy, 'NOBODY');
  assert.equal(result.profile.stats.moments, 99);
});
