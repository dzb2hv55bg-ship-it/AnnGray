import test from 'node:test';
import assert from 'node:assert/strict';
import { generateKeyPairSync } from 'node:crypto';
import {isUuid,isVisibleRoom,publishRoom,attachMoment,setRoomSubscription,setAuthorSubscription,getSubscriptions,getSubscriptionUpdates,getPublicRoom,discoverAuthors} from '../src/live-vlogs.js';
const A='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const B='bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
const ROOM='cccccccc-cccc-4ccc-8ccc-cccccccccccc';
const MOMENT='dddddddd-dddd-4ddd-8ddd-dddddddddddd';
const result=(rows=[])=>({rows,rowCount:rows.length});
test('UUID path and ownership checks reject malformed and private public access',()=>{
 assert.equal(isUuid('../etc/passwd'),false);assert.equal(isUuid(ROOM),true);
 assert.equal(isVisibleRoom({owner_id:A,viewer_id:B,visibility:'PRIVATE',published_at:null}),false);
 assert.equal(isVisibleRoom({owner_id:A,viewer_id:B,visibility:'PUBLIC',published_at:null}),false);
 assert.equal(isVisibleRoom({owner_id:A,viewer_id:B,visibility:'PUBLIC',published_at:new Date()}),true);
});
test('publishing requires owned public room containing ready video',async()=>{
 const queries=[];
 const client={query:async(q,params)=>{
  queries.push(q);
  if(q==='BEGIN'||q==='COMMIT'||q==='ROLLBACK')return result();
  if(q.includes('SELECT id FROM spaces'))return result([{id:ROOM}]);
  if(q.includes('sr.permissions'))return result([{allowed:true}]);
  if(q.includes('UPDATE spaces')){assert.deepEqual(params,[ROOM]);return result([{id:ROOM,published_at:'now'}]);}
  return result();
 },release(){}};
 assert.deepEqual(await publishRoom({connect:async()=>client},A,ROOM),{room:{id:ROOM,published_at:'now'}});
 assert.ok(queries.some(q=>q.includes('room_updates')));
 const denied={query:async(q)=>q.includes('SELECT id FROM spaces')?result([{id:ROOM}]):result(),release(){}};
 assert.deepEqual(await publishRoom({connect:async()=>denied},A,ROOM),{error:'FORBIDDEN'});
});
test('attach is transactional, owner-bound, idempotent and emits public update',async()=>{
 const queries=[];const client={query:async(q)=>{queries.push(q);return q.includes('sr.permissions')?result([{allowed:true}]):q.includes('SELECT s.id')?result([{visibility:'PUBLIC',published_at:'now'}]):result();},release(){}};
 const db={connect:async()=>client};
 assert.deepEqual(await attachMoment(db,A,ROOM,MOMENT),{spaceId:ROOM,momentId:MOMENT});
 assert.ok(queries.some(q=>q.includes('ON CONFLICT DO NOTHING')));
 assert.ok(queries.some(q=>q.includes('room_updates')));
 assert.equal(queries.find(q=>q.includes('SELECT s.id')).includes('s.owner_id=$2'),false);
 assert.equal(queries.at(-1),'COMMIT');
});
test('private room moment cannot be attached by another account',async()=>{
 const queries=[];const client={query:async(q)=>{queries.push(q);return result();},release(){}};
 assert.deepEqual(await attachMoment({connect:async()=>client},B,ROOM,MOMENT),{error:'FORBIDDEN_OR_MISSING'});
 assert.equal(queries.at(-1),'ROLLBACK');
});
test('follow and unfollow room/author are idempotent and access-scoped',async()=>{
 const sql=[];const db={query:async(q)=>{sql.push(q);return q.includes('RETURNING')?result([{id:ROOM}]):result();}};
 assert.deepEqual(await setRoomSubscription(db,B,ROOM,true),{following:true});
 assert.deepEqual(await setRoomSubscription(db,B,ROOM,false),{following:false});
 assert.deepEqual(await setAuthorSubscription(db,B,A,true),{following:true});
 assert.deepEqual(await setAuthorSubscription(db,B,A,false),{following:false});
 assert.deepEqual(await setAuthorSubscription(db,A,A,true),{error:'SELF_SUBSCRIPTION'});
 assert.ok(sql.some(q=>q.includes('user_blocks')));
});
test('author discovery returns only public authors and excludes blocked accounts',async()=>{
  let captured;
  const db={query:async(q,params)=>{captured={q,params};return result([{id:A,display_name:'Public creator',public_room_count:2}]);}};
  assert.deepEqual(await discoverAuthors(db,B,'creator'),{items:[{id:A,display_name:'Public creator',public_room_count:2}]});
  assert.deepEqual(captured.params,[B,'creator',30]);
  assert.ok(captured.q.includes("s.visibility='PUBLIC'"));
  assert.ok(captured.q.includes('s.published_at IS NOT NULL'));
  assert.ok(captured.q.includes('user_blocks'));
  assert.deepEqual(await discoverAuthors(db,B,'x'.repeat(121)),{error:'INVALID_QUERY'});
 });
test('subscriber feeds and room details scope reads to viewer and publication',async()=>{
 const sql=[];const db={query:async(q,params)=>{sql.push(q);assert.equal(params[0],B);return result();}};
 assert.deepEqual(await getSubscriptions(db,B),{rooms:[],authors:[]});
 assert.deepEqual(await getSubscriptionUpdates(db,B),{items:[]});
 assert.deepEqual(await getPublicRoom(db,B,ROOM),{error:'ROOM_UNAVAILABLE'});
 assert.ok(sql.some(q=>q.includes('published_at IS NOT NULL')));
 assert.ok(sql.some(q=>q.includes('author_subscriptions') && q.includes('user_blocks')));
});

import { roomSubscriberTokens, validatePushToken, sendFcmPush, getFcmAccessToken, getPushNotificationsEnabled, setPushNotificationsEnabled } from '../src/push-notifications.js';
import { setRoomSubscriptionNotifications, setAuthorSubscriptionNotifications } from '../src/live-vlogs.js';

test('push recipients include opted-in room and author followers, excluding publisher and blocked users', async () => {
  let captured;
  const tokens = await roomSubscriberTokens({ query: async (sql, params) => {
    captured = { sql, params };
    return result([{ fcm_token: 'device-token-1' }, { fcm_token: 'device-token-2' }]);
  } }, ROOM, A);
  assert.deepEqual(captured.params, [ROOM, A]);
  assert.match(captured.sql, /room_subscriptions rs[\s\S]*rs.notify = TRUE/);
  assert.match(captured.sql, /author_subscriptions aus[\s\S]*aus.notify = TRUE/);
  assert.match(captured.sql, /pt.user_id <> \$2::uuid/);
  assert.match(captured.sql, /user_blocks/);
  assert.match(captured.sql, /push_notifications_enabled = TRUE/);
  assert.match(captured.sql, /room.visibility = 'PUBLIC'/);
  assert.match(captured.sql, /room.published_at IS NOT NULL/);
  assert.deepEqual(tokens, ['device-token-1', 'device-token-2']);
});

test('push token validation rejects malformed device and token values', () => {
  assert.deepEqual(validatePushToken({ device_id: 'phone', fcm_token: 'x'.repeat(80) }), { deviceId: 'phone', fcmToken: 'x'.repeat(80) });
  assert.equal(validatePushToken({ device_id: '', fcm_token: 'x'.repeat(80) }).error, 'INVALID_DEVICE_ID');
  assert.equal(validatePushToken({ device_id: 'phone', fcm_token: 'bad' }).error, 'INVALID_FCM_TOKEN');
});

test('FCM delivery safely no-ops when project credentials or recipients are missing', async () => {
  const previous = process.env.FCM_PROJECT_ID;
  delete process.env.FCM_PROJECT_ID;
  try {
    assert.equal(await sendFcmPush('access', ['token'], 'title', 'body', null), 0);
    assert.equal(await sendFcmPush('access', [], 'title', 'body', null), 0);
  } finally {
    if (previous === undefined) delete process.env.FCM_PROJECT_ID;
    else process.env.FCM_PROJECT_ID = previous;
  }
});

test('notification preference changes update only an existing room or author subscription', async () => {
  const calls = [];
  const db = { query: async (sql, params) => {
    calls.push({ sql, params });
    return result([{ notify: params[2] }]);
  } };
  assert.deepEqual(await setRoomSubscriptionNotifications(db, B, ROOM, false), { notify: false });
  assert.deepEqual(await setAuthorSubscriptionNotifications(db, B, A, true), { notify: true });
  assert.deepEqual(calls.map(x => x.params), [[B, ROOM, false], [B, A, true]]);
  assert.equal((await setRoomSubscriptionNotifications(db, B, ROOM, 'false')).error, 'INVALID_NOTIFY_PREFERENCE');
});

test('FCM service-account OAuth exchanges and caches short-lived access tokens', async () => {
  const { privateKey } = generateKeyPairSync('rsa', {
    modulusLength: 2048,
    privateKeyEncoding: { type: 'pkcs8', format: 'pem' },
    publicKeyEncoding: { type: 'spki', format: 'pem' }
  });
  const previous = {
    email: process.env.FCM_CLIENT_EMAIL,
    key: process.env.FCM_PRIVATE_KEY,
    token: process.env.FCM_ACCESS_TOKEN,
    fetch: globalThis.fetch
  };
  let requests = 0;
  process.env.FCM_CLIENT_EMAIL = 'momento-push@example.iam.gserviceaccount.com';
  process.env.FCM_PRIVATE_KEY = privateKey;
  delete process.env.FCM_ACCESS_TOKEN;
  globalThis.fetch = async (url, options) => {
    requests += 1;
    assert.equal(url, 'https://oauth2.googleapis.com/token');
    assert.equal(options.method, 'POST');
    const form = new URLSearchParams(options.body);
    assert.equal(form.get('grant_type'), 'urn:ietf:params:oauth:grant-type:jwt-bearer');
    assert.equal(form.get('assertion').split('.').length, 3);
    return { ok: true, json: async () => ({ access_token: 'fresh-fcm-token', expires_in: 3600 }) };
  };
  try {
    assert.equal(await getFcmAccessToken(), 'fresh-fcm-token');
    assert.equal(await getFcmAccessToken(), 'fresh-fcm-token');
    assert.equal(requests, 1);
  } finally {
    globalThis.fetch = previous.fetch;
    if (previous.email === undefined) delete process.env.FCM_CLIENT_EMAIL; else process.env.FCM_CLIENT_EMAIL = previous.email;
    if (previous.key === undefined) delete process.env.FCM_PRIVATE_KEY; else process.env.FCM_PRIVATE_KEY = previous.key;
    if (previous.token === undefined) delete process.env.FCM_ACCESS_TOKEN; else process.env.FCM_ACCESS_TOKEN = previous.token;
  }
});

test('global push preference is server-backed and rejects non-boolean values', async () => {
  const calls = [];
  const db = { query: async (sql, params) => {
    calls.push({ sql, params });
    return { rowCount: 1, rows: [{ enabled: params?.[1] ?? true }] };
  } };
  assert.deepEqual(await getPushNotificationsEnabled(db, B), { enabled: true });
  assert.deepEqual(await setPushNotificationsEnabled(db, B, false), { enabled: false });
  assert.deepEqual(calls.map(call => call.params), [[B], [B, false]]);
  assert.equal((await setPushNotificationsEnabled(db, B, 'false')).error, 'INVALID_NOTIFY_PREFERENCE');
});
