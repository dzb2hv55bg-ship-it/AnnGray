import test from 'node:test';
import assert from 'node:assert/strict';
import { validateSafetyReport, createSafetyReport, blockUser, unblockUser, listBlockedUsers, listSafetyReports, reviewSafetyReport } from '../src/safety.js';

const reporter = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const target = 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';

test('safety reports require exactly one valid target and an allowed reason', () => {
  assert.deepEqual(validateSafetyReport({ targetUserId: target, reason: 'HARASSMENT', details: '  Threats  ' }).value,
    { targetKey: 'targetUserId', targetId: target, reason: 'HARASSMENT', details: 'Threats' });
  assert.equal(validateSafetyReport({ targetUserId: target, targetSpaceId: target, reason: 'SPAM' }).error, 'INVALID_REPORT_TARGET');
  assert.equal(validateSafetyReport({ targetUserId: 'not-a-uuid', reason: 'SPAM' }).error, 'INVALID_REPORT_TARGET');
  assert.equal(validateSafetyReport({ targetMomentId: target, reason: 'UNKNOWN' }).error, 'INVALID_REPORT_REASON');
  assert.equal(validateSafetyReport({ targetMomentId: target, reason: 'OTHER', details: 'x'.repeat(1001) }).error, 'INVALID_REPORT_DETAILS');
});

test('safety report persists to the selected target column and rejects self-reporting', async () => {
  let queryText;
  let params;
  const pool = { query: async (sql, values) => {
    queryText = sql; params = values;
    return { rows: [{ id: 'cccccccc-cccc-4ccc-8ccc-cccccccccccc', status: 'OPEN', created_at: new Date() }] };
  } };
  const result = await createSafetyReport(pool, reporter, { targetSpaceId: target, reason: 'SPAM', details: 'Duplicate content' });
  assert.ok(result.report.id);
  assert.match(queryText, /target_space_id/);
  assert.deepEqual(params, [reporter, target, 'SPAM', 'Duplicate content']);
  assert.deepEqual(await createSafetyReport(pool, reporter, { targetUserId: reporter, reason: 'OTHER' }), { error: 'CANNOT_REPORT_SELF' });
});

test('blocking is idempotent and refuses missing accounts and self-blocking', async () => {
  let calls = 0;
  const pool = { query: async (sql) => {
    calls++;
    if (sql.includes('INSERT INTO user_blocks')) return { rowCount: 0, rows: [] };
    return { rowCount: 1, rows: [{}] };
  } };
  assert.deepEqual(await blockUser(pool, reporter, target), { blocked: true, userId: target });
  assert.equal(calls, 2);
  assert.deepEqual(await blockUser(pool, reporter, reporter), { error: 'INVALID_BLOCK_TARGET' });
});

test('unblocking and blocked-user listing use the requesting account as owner', async () => {
  const calls = [];
  const pool = { query: async (sql, params) => {
    calls.push({ sql, params });
    return { rowCount: 1, rows: [{ id: target, display_name: 'Blocked', created_at: new Date() }] };
  } };
  assert.deepEqual(await unblockUser(pool, reporter, target), { blocked: false, userId: target });
  const result = await listBlockedUsers(pool, reporter);
  assert.equal(result.items[0].id, target);
  assert.deepEqual(calls.map(x => x.params), [[reporter, target], [reporter]]);
});

test('moderator queue returns only open reports and enforces a bounded limit', async () => {
  let params;
  let queryText;
  const pool = { query: async (sql, values) => {
    queryText = sql; params = values;
    return { rows: [{ id: 'cccccccc-cccc-4ccc-8ccc-cccccccccccc', status: 'OPEN' }] };
  } };
  const result = await listSafetyReports(pool, 500);
  assert.equal(result.items[0].status, 'OPEN');
  assert.match(queryText, /WHERE r\.status='OPEN'/);
  assert.deepEqual(params, [100]);
});

test('moderator report resolution validates decision and resolves an open report once', async () => {
  const calls = [];
  const pool = { query: async (sql, params) => {
    calls.push({ sql, params });
    return { rowCount: 1, rows: [{ id: params[0], status: params[1], resolution_note: params[3] }] };
  } };
  const id = 'cccccccc-cccc-4ccc-8ccc-cccccccccccc';
  const result = await reviewSafetyReport(pool, reporter, id, 'RESOLVED', 'Reviewed by moderator');
  assert.equal(result.report.status, 'RESOLVED');
  assert.match(calls[0].sql, /status='OPEN'/);
  assert.deepEqual(calls[0].params, [id, 'RESOLVED', reporter, 'Reviewed by moderator']);
  assert.equal((await reviewSafetyReport(pool, reporter, id, 'DELETE')).error, 'INVALID_REPORT_DECISION');
});
