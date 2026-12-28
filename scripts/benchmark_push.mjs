// Synthetic HTTP latency only. This harness never makes a network request.
import { sendFcmPush } from '../backend/src/push-notifications.js';
process.env.FCM_PROJECT_ID = 'synthetic';
delete process.env.FCM_PRIVATE_KEY;
let peak = 0;
let active = 0;
globalThis.fetch = async () => {
  peak = Math.max(peak, ++active);
  await new Promise(resolve => setTimeout(resolve, 10));
  active--;
  return new Response(null);
};
const elapsed = [];
for (let i = 0; i < 5; i++) {
  const before = performance.now();
  const tokens = Array.from({length: 40}, (_, index) => String(index));
  if (await sendFcmPush('test', tokens, 'test', 'test', null) !== tokens.length) throw Error('count');
  elapsed.push(Math.round(performance.now() - before));
}
console.log({peak, elapsed});
