import { getFcmAccessToken } from '../src/push-notifications.js';

// Server-side dry run. No device identifiers, notification delivery or token logging.
async function validate() {
  const absent = ['FCM_PROJECT_ID', 'FCM_CLIENT_EMAIL', 'FCM_PRIVATE_KEY']
    .filter(key => !process.env[key]?.trim());
  if (absent.length) {
    console.error('FCM preflight blocked. Missing ' + absent.join(', '));
    return false;
  }
  const access = await getFcmAccessToken();
  if (!access) return false;
  const project = encodeURIComponent(process.env.FCM_PROJECT_ID);
  const response = await fetch('https://fcm.googleapis.com/v1/projects/' + project + '/messages:send', {
    method: 'POST',
    signal: AbortSignal.timeout(10000),
    headers: { Authorization: 'Bearer ' + access, 'Content-Type': 'application/json' },
    body: JSON.stringify({
      validate_only: true,
      message: { topic: 'momento-validation', data: { check: 'configuration' } }
    })
  });
  await response.body?.cancel();
  console.log('FCM validate_only HTTP', response.status);
  return response.ok;
}
try {
  if (!await validate()) process.exitCode = 1;
} catch {
  console.error('FCM preflight failed. Check OAuth credentials and network access.');
  process.exitCode = 1;
}
