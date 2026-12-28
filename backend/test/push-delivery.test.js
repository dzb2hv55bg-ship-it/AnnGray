import test from 'node:test';
import assert from 'node:assert/strict';
import { sendFcmPush } from '../src/push-notifications.js';

test('FCM uses bounded concurrency, one send per token and a deadline', async t => {
  const prior = process.env;
  process.env = { FCM_PROJECT_ID: 'test-project' };
  t.after(() => { process.env = prior; });
  let active = 0, peak = 0;
  const seen = [];
  t.mock.method(globalThis, 'fetch', async (_, options) => {
    const { message } = JSON.parse(options.body);
    seen.push(message.token);
    assert.ok(options.signal instanceof AbortSignal);
    peak = Math.max(peak, ++active);
    await new Promise(resolve => setImmediate(resolve));
    active--;
    if (message.token === 'bad') throw new Error('offline');
    return new Response(null, {status: message.token === 'gone' ? 404 : 200});
  });
  const tokens = [...Array.from({ length: 20 }, (_, i) => String(i)), 'bad', 'gone', '1'];
  assert.equal(await sendFcmPush('test', tokens, 'title', 'body', null), 20);
  assert.equal(seen.length, 22);
  assert.ok(peak >= 2 && peak <= 4);
});
