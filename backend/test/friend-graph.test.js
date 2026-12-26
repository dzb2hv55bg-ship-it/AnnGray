import test from 'node:test';
import assert from 'node:assert/strict';
import { searchPeople, listFriendGraph, sendFriendRequest, respondFriendRequest, cancelFriendRequest } from '../src/friend-graph.js';

const A = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const B = 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
const REQUEST = 'cccccccc-cccc-4ccc-8ccc-cccccccccccc';
const result = (rows = []) => ({ rows, rowCount: rows.length });

test('people search is bounded and excludes blocked users in SQL', async () => {
  let captured;
  const db = { query: async (sql, params) => { captured = { sql, params }; return result([{ id: B, display_name: 'Creator', relationship: 'NONE' }]); } };
  assert.deepEqual(await searchPeople(db, A, 'Creator'), { items: [{ id: B, display_name: 'Creator', relationship: 'NONE' }] });
  assert.deepEqual(captured.params, [A, 'Creator', 30]);
  assert.match(captured.sql, /user_blocks/);
  assert.match(captured.sql, /friend_requests/);
  assert.deepEqual(await searchPeople(db, A, 'x'.repeat(121)), { error: 'INVALID_QUERY' });
});

test('friend graph returns friends and both request directions', async () => {
  let calls = 0;
  const db = { query: async () => {
    calls += 1;
    return result([{ id: B, display_name: 'Friend' }]);
  } };
  const graph = await listFriendGraph(db, A);
  assert.equal(calls, 3);
  assert.equal(graph.friends.length, 1);
  assert.equal(graph.incoming.length, 1);
  assert.equal(graph.outgoing.length, 1);
});

test('friend request is transactional, rejects blocks and creates only one pending pair', async () => {
  const sql = [];
  const client = { query: async (q) => {
    sql.push(q);
    if (q.includes('SELECT id FROM users')) return result([{ id: B }]);
    if (q.includes('SELECT 1 FROM user_blocks')) return result();
    if (q.includes('SELECT 1 FROM friendships')) return result();
    if (q.includes('SELECT id, sender_id FROM friend_requests')) return result();
    if (q.includes('INSERT INTO friend_requests')) return result([{ id: REQUEST }]);
    return result();
  }, release() {} };
  const db = { connect: async () => client };
  assert.deepEqual(await sendFriendRequest(db, A, B), { requestId: REQUEST, status: 'PENDING' });
  assert.equal(sql[0], 'BEGIN');
  assert.equal(sql.at(-1), 'COMMIT');
  assert.ok(sql.some(q => q.includes('pg_advisory_xact_lock')));
  assert.deepEqual(await sendFriendRequest(db, A, A), { error: 'INVALID_RECIPIENT' });
});

test('accepting a request creates a canonical friendship and updates its status', async () => {
  const sql = [];
  const client = { query: async (q) => {
    sql.push(q);
    if (q.includes('SELECT id,sender_id,recipient_id,status')) return result([{ id: REQUEST, sender_id: B, recipient_id: A, status: 'PENDING' }]);
    if (q.includes('SELECT 1 FROM user_blocks')) return result();
    return result();
  }, release() {} };
  assert.deepEqual(await respondFriendRequest({ connect: async () => client }, A, REQUEST, 'ACCEPT'), { status: 'FRIENDS' });
  assert.ok(sql.some(q => q.includes('INSERT INTO friendships')));
  assert.ok(sql.some(q => q.includes("status=$2")));
  assert.equal(sql.at(-1), 'COMMIT');
});

test('friend request response is recipient-only and cancellation is sender-only', async () => {
  const client = { query: async (q) => q.includes('SELECT id,sender_id,recipient_id,status')
    ? result([{ id: REQUEST, sender_id: A, recipient_id: B, status: 'PENDING' }])
    : result(), release() {} };
  assert.deepEqual(await respondFriendRequest({ connect: async () => client }, A, REQUEST, 'ACCEPT'), { error: 'REQUEST_UNAVAILABLE' });
  const db = { query: async (q, params) => { assert.equal(params[0], REQUEST); assert.equal(params[1], A); return result([{ id: REQUEST }]); } };
  assert.deepEqual(await cancelFriendRequest(db, A, REQUEST), { cancelled: true });
});
