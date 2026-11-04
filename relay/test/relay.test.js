// node --test. Google's keys, OAuth, Firestore REST and FCM are faked in globalThis.fetch.
import { before, beforeEach, test } from 'node:test'
import assert from 'node:assert/strict'
import { exportJWK, exportPKCS8, generateKeyPair, SignJWT, UnsecuredJWT } from 'jose'
import worker from '../src/index.js'
import { apns } from '../src/apns.js'

const PROJECT = 'splitwise-9d8c08'
const ISSUER = `https://securetoken.google.com/${PROJECT}`
const DOCUMENTS = `/v1/projects/${PROJECT}/databases/(default)/documents`
const db = new Map() // document path -> plain fields (Date = timestamp)
const sent = [] // FCM messages that went out
const deadTokens = new Set() // tokens FCM reports UNREGISTERED
let googleKey
let otherKey
let env
let seq = 0
const uniq = (prefix) => `${prefix}${++seq}`

before(async () => {
  googleKey = (await generateKeyPair('RS256', { extractable: true }))
  otherKey = (await generateKeyPair('RS256')).privateKey
  const serviceAccount = await generateKeyPair('RS256', { extractable: true })
  env = {
    FIREBASE_PROJECT_ID: PROJECT,
    FIREBASE_SERVICE_ACCOUNT: JSON.stringify({
      client_email: 'relay@test.iam.gserviceaccount.com',
      private_key_id: 'sa1',
      private_key: await exportPKCS8(serviceAccount.privateKey),
    }),
  }
  const jwk = { ...(await exportJWK(googleKey.publicKey)), kid: 'k1', alg: 'RS256', use: 'sig' }
  globalThis.fetch = fakeGoogle(jwk)
})

beforeEach(() => {
  db.clear()
  sent.length = 0
  deadTokens.clear()
  for (const [uid, name] of [['alice', 'Alice'], ['bob', 'Bob'], ['carol', 'Carol'], ['dave', 'Dave']]) {
    db.set(`users/${uid}`, { id: uid, name, email: `${uid}@test.dev`, friendIds: [] })
    db.set(`users/${uid}/devices/${uid}-phone`, { token: `tok-${uid}`, platform: 'android', updatedAt: new Date() })
  }
  db.set('groups/trip', { id: 'trip', name: 'Weekend Trip', memberIds: ['alice', 'bob', 'carol', 'dave'], createdBy: 'alice', createdAt: new Date() })
})

/** Alice paid $90 for dinner in Weekend Trip, split three ways with Bob and Carol (Dave isn't in it). */
function seedExpense({ createdAt = new Date(), participants = ['alice', 'bob', 'carol'] } = {}) {
  const id = uniq('expense')
  db.set(`expenses/${id}`, {
    id, groupId: 'trip', title: 'Dinner', currency: 'USD', totalMinor: 9000, paidById: 'alice',
    splits: participants.map((memberId) => ({ memberId, amountMinor: 9000 / participants.length })),
    participantIds: participants, createdBy: 'alice', createdAt, version: 1, deleted: false, schemaVersion: 2,
  })
  return id
}

function idToken(uid, { key = googleKey.privateKey, audience = PROJECT, expires = '1h' } = {}) {
  return new SignJWT({}).setProtectedHeader({ alg: 'RS256', kid: 'k1' }).setSubject(uid).setIssuer(ISSUER)
    .setAudience(audience).setIssuedAt().setExpirationTime(expires).sign(key)
}

async function notify(body, token, { url = 'https://splitwise-relay.example.workers.dev/notify', environment = env } = {}) {
  const headers = { 'Content-Type': 'application/json', ...(token && { Authorization: `Bearer ${token}` }) }
  const res = await worker.fetch(new Request(url, { method: 'POST', headers, body: JSON.stringify(body) }), environment)
  return res.status
}

const sentTo = () => sent.map((m) => m.data.recipient).sort()

test('a missing or invalid ID token is rejected', async () => {
  const expenseId = seedExpense()
  const body = { type: 'expense_added', expenseId }
  assert.equal(await notify(body, null), 401, 'no token')
  assert.equal(await notify(body, 'not-a-jwt'), 401, 'garbage')
  assert.equal(await notify(body, await idToken('alice', { key: otherKey })), 401, 'signed by someone else')
  assert.equal(await notify(body, await idToken('alice', { audience: 'other-project' })), 401, 'another project')
  assert.equal(await notify(body, await idToken('alice', { expires: Math.floor(Date.now() / 1000) - 60 })), 401, 'expired')
  const unsigned = new UnsecuredJWT({}).setSubject('alice').setIssuer(ISSUER).setAudience(PROJECT).setIssuedAt().setExpirationTime('1h').encode()
  assert.equal(await notify(body, unsigned), 401, 'unsigned outside emulator mode')
  assert.deepEqual(sent, [])
})

test('a caller who is not the actor is rejected', async () => {
  const expenseId = seedExpense()
  assert.equal(await notify({ type: 'expense_added', expenseId }, await idToken('bob')), 403)
  const paymentId = uniq('payment')
  db.set(`settlements/${paymentId}`, {
    id: paymentId, groupId: '', currency: 'USD', amountMinor: 500, fromMemberId: 'bob', toMemberId: 'alice',
    participantIds: ['bob', 'alice'], createdBy: 'bob', createdAt: new Date(), schemaVersion: 2,
  })
  assert.equal(await notify({ type: 'payment_added', settlementId: paymentId }, await idToken('alice')), 403)
  assert.equal(await notify({ type: 'member_added', groupId: 'trip', memberId: 'dave' }, await idToken('bob')), 403, 'not the owner')
  assert.deepEqual(sent, [])
})

test('recipients are everyone involved but the caller, and nobody else', async () => {
  const expenseId = seedExpense()
  assert.equal(await notify({ type: 'expense_added', expenseId }, await idToken('alice')), 200)
  assert.deepEqual(sentTo(), ['bob', 'carol'], 'not Alice (the caller), not Dave (in the group but not in the expense)')
  const toBob = sent.find((m) => m.data.recipient === 'bob')
  assert.equal(toBob.token, 'tok-bob')
  assert.equal(toBob.android.priority, 'HIGH')
  assert.equal(toBob.notification, undefined, 'data-only')
  assert.deepEqual(toBob.data, {
    kind: 'expense_added', recipient: 'bob', expenseId, groupId: 'trip', groupName: 'Weekend Trip',
    title: 'Weekend Trip', body: 'Alice added "Dinner" ($90.00). You owe $30.00.', publicBody: 'New expense in Weekend Trip',
  })
})

test('ids the document lists but who left the group, and guests, hear nothing', async () => {
  const expenseId = seedExpense({ participants: ['alice', 'bob', 'mallory', 'guest_sam'] })
  assert.equal(await notify({ type: 'expense_added', expenseId }, await idToken('alice')), 200)
  assert.deepEqual(sentTo(), ['bob'])
})

test('an unknown type is rejected', async () => {
  const token = await idToken('alice')
  assert.equal(await notify({ type: 'launch_missiles' }, token), 400)
  assert.equal(await notify({ type: 'toString' }, token), 400, 'no prototype lookups')
  assert.equal(await notify({ type: 'expense_added', expenseId: '../users/bob' }, token), 400, 'no path injection')
  assert.deepEqual(sent, [])
})

test('a stale event sends nothing', async () => {
  const expenseId = seedExpense({ createdAt: new Date(Date.now() - 60 * 60_000) })
  assert.equal(await notify({ type: 'expense_added', expenseId }, await idToken('alice')), 409)
  assert.deepEqual(sent, [])
})

test('a token FCM reports unregistered is deleted', async () => {
  deadTokens.add('tok-carol')
  const expenseId = seedExpense()
  assert.equal(await notify({ type: 'expense_added', expenseId }, await idToken('alice')), 200)
  assert.deepEqual(sentTo(), ['bob'])
  assert.equal(db.has('users/carol/devices/carol-phone'), false, 'dead token removed')
  assert.equal(db.has('users/bob/devices/bob-phone'), true)
})

test('the same event twice sends once', async () => {
  const expenseId = seedExpense()
  const token = await idToken('alice')
  assert.equal(await notify({ type: 'expense_added', expenseId }, token), 200)
  assert.equal(await notify({ type: 'expense_added', expenseId }, token), 200)
  assert.deepEqual(sentTo(), ['bob', 'carol'])
})

test('a payment reaches the other party, worded for them', async () => {
  const paymentId = uniq('payment')
  db.set(`settlements/${paymentId}`, {
    id: paymentId, groupId: '', currency: 'PKR', amountMinor: 120000, fromMemberId: 'bob', toMemberId: 'alice',
    participantIds: ['bob', 'alice'], createdBy: 'bob', createdAt: new Date(), schemaVersion: 2, note: '',
  })
  assert.equal(await notify({ type: 'payment_added', settlementId: paymentId }, await idToken('bob')), 200)
  assert.deepEqual(sentTo(), ['alice'])
  const { data } = sent[0]
  assert.equal(data.kind, 'payment_added')
  assert.equal(data.title, 'Bob')
  assert.match(data.body, /^Bob recorded paying you PKR\s1,200\.00\.$/)
  assert.equal(data.publicBody, 'New payment')
  assert.equal(data.settlementId, paymentId)
})

test('an edit reaches people taken out of the split too', async () => {
  const expenseId = seedExpense({ participants: ['alice', 'bob'] })
  const expense = db.get(`expenses/${expenseId}`)
  db.set(`expenses/${expenseId}`, { ...expense, version: 2, updatedBy: 'alice', updatedAt: new Date() })
  db.set(`expenses/${expenseId}/revisions/2`, {
    expenseId, version: 2, kind: 'EDITED', editedBy: 'alice', editedAt: new Date(), reason: 'Carol left early',
    before: { paidById: 'alice', splits: [{ memberId: 'alice', amountMinor: 3000 }, { memberId: 'bob', amountMinor: 3000 }, { memberId: 'carol', amountMinor: 3000 }] },
  })
  assert.equal(await notify({ type: 'expense_changed', expenseId }, await idToken('bob')), 403, 'Bob did not edit it')
  assert.equal(await notify({ type: 'expense_changed', expenseId }, await idToken('alice')), 200)
  assert.deepEqual(sentTo(), ['bob', 'carol'])
  assert.ok(sent.every((m) => m.data.kind === 'expense_edited'))
})

test('an invitation reaches the account with that email; the owner adding a member reaches them', async () => {
  const invitationId = 'trip__erin@test.dev'
  db.set('users/erin', { id: 'erin', name: 'Erin', email: 'erin@test.dev', friendIds: [] })
  db.set('users/erin/devices/erin-phone', { token: 'tok-erin', platform: 'android', updatedAt: new Date() })
  db.set(`invitations/${invitationId}`, {
    id: invitationId, email: 'erin@test.dev', groupId: 'trip', groupName: 'Weekend Trip', invitedBy: 'bob',
    inviterName: 'Bob', status: 'PENDING', createdAt: new Date(), schemaVersion: 2,
  })
  assert.equal(await notify({ type: 'invitation_sent', invitationId }, await idToken('bob')), 200)
  assert.deepEqual(sentTo(), ['erin'])
  assert.equal(sent[0].data.kind, 'group_invite')
  assert.equal(sent[0].data.body, 'Bob invited you to join "Weekend Trip".')

  sent.length = 0
  db.get('groups/trip').memberIds.push('erin')
  db.set('groups/trip/activity/ev1', { type: 'MEMBER_ADDED', actorId: 'alice', subjectId: 'erin', createdAt: new Date() })
  assert.equal(await notify({ type: 'member_added', groupId: 'trip', memberId: 'erin' }, await idToken('alice')), 200)
  assert.deepEqual(sentTo(), ['erin'])
  assert.equal(sent[0].data.kind, 'added_to_group')
})

test('an iOS device gets a visible APNs alert; Android devices of the same people get the unchanged data message', async () => {
  db.set('users/bob/devices/bob-phone', { token: 'tok-bob-ios', platform: 'ios', updatedAt: new Date() })
  db.set('users/carol/devices/carol-ipad', { token: 'tok-carol-ios', platform: 'ios', updatedAt: new Date() })
  db.set('users/carol/devices/carol-old', { token: 'tok-carol-old', updatedAt: new Date() }) // no platform: Android
  const expenseId = seedExpense()
  assert.equal(await notify({ type: 'expense_added', expenseId }, await idToken('alice')), 200)
  const to = (token) => sent.find((m) => m.token === token)
  assert.deepEqual(sent.map((m) => m.token).sort(), ['tok-bob-ios', 'tok-carol', 'tok-carol-ios', 'tok-carol-old'])

  const ios = to('tok-bob-ios')
  assert.equal(ios.android, undefined)
  assert.equal(ios.data.recipient, 'bob', 'data keys kept for the tap and the wrong-account check')
  assert.equal(ios.data.expenseId, expenseId)
  const { headers, payload } = ios.apns
  assert.equal(headers['apns-priority'], '10')
  assert.equal(headers['apns-push-type'], 'alert')
  assert.equal(headers['apns-collapse-id'], `expense:${expenseId}`)
  assert.ok(Math.abs(Number(headers['apns-expiration']) - (Date.now() / 1000 + 86400)) < 60)
  assert.deepEqual(payload.aps, {
    alert: { title: 'Weekend Trip', body: 'Alice added "Dinner" ($90.00). You owe $30.00.' }, sound: 'default', 'thread-id': 'trip',
  })

  for (const token of ['tok-carol', 'tok-carol-old']) {
    const android = to(token)
    assert.deepEqual(Object.keys(android), ['token', 'data', 'android'])
    assert.deepEqual(android.android, { priority: 'HIGH', ttl: '86400s' })
    assert.deepEqual(android.data, to('tok-carol-ios').data, 'same data on every device')
  }
})

test('iOS threads: a direct payment is "direct", a friend is "people"; tags follow the item', async () => {
  db.set('users/alice/devices/alice-phone', { token: 'tok-alice', platform: 'ios', updatedAt: new Date() })
  const paymentId = uniq('payment')
  db.set(`settlements/${paymentId}`, {
    id: paymentId, groupId: '', currency: 'USD', amountMinor: 500, fromMemberId: 'bob', toMemberId: 'alice',
    participantIds: ['bob', 'alice'], createdBy: 'bob', createdAt: new Date(), schemaVersion: 2,
  })
  assert.equal(await notify({ type: 'payment_added', settlementId: paymentId }, await idToken('bob')), 200)
  db.get('users/alice').friendIds.push('carol')
  db.get('users/carol').friendIds.push('alice')
  assert.equal(await notify({ type: 'friend_added', friendId: 'alice' }, await idToken('carol')), 200)
  assert.deepEqual(sent.map((m) => [m.apns.payload.aps['thread-id'], m.apns.headers['apns-collapse-id']]), [
    ['direct', `payment:${paymentId}`],
    ['people', 'person:carol'],
  ])
})

test('iOS collapse id: left out over 64 bytes, for an unknown kind or a missing id; the alert still goes', () => {
  const alert = { title: 'T', body: 'B' }
  const collapse = (data) => apns({ ...alert, ...data }).headers['apns-collapse-id']
  assert.equal(collapse({ kind: 'expense_added', expenseId: 'e'.repeat(56) }), `expense:${'e'.repeat(56)}`, '64 bytes fit')
  assert.equal(collapse({ kind: 'expense_added', expenseId: 'e'.repeat(57) }), undefined, '65 bytes')
  assert.equal(collapse({ kind: 'expense_added', expenseId: 'é'.repeat(29) }), undefined, 'bytes, not chars')
  assert.equal(collapse({ kind: 'expense_added' }), undefined, 'missing id')
  assert.equal(collapse({ kind: 'friend_added' }), undefined, 'missing person')
  assert.equal(collapse({ kind: 'expense_archived', expenseId: 'x1' }), undefined, 'unknown kind')
  assert.equal(collapse({ kind: 'constructor', personId: 'p' }), undefined, 'not a lookup into Object.prototype')
  const unknown = apns({ ...alert, kind: 'mystery', personId: 'p' })
  assert.deepEqual(unknown.payload.aps, { alert, sound: 'default', 'thread-id': 'direct' })
  assert.equal(unknown.headers['apns-push-type'], 'alert')
  // PushModel.kt: no group -> 'people' for every Groups-channel kind, 'direct' otherwise.
  const thread = (kind) => apns({ ...alert, kind, groupId: undefined }).payload.aps['thread-id']
  assert.deepEqual(['added_to_group', 'group_invite', 'friend_invite', 'payment_added'].map(thread), ['people', 'people', 'people', 'direct'])
})

test('emulator tokens work only in emulator mode on a local host', async () => {
  const expenseId = seedExpense()
  const unsigned = new UnsecuredJWT({}).setSubject('alice').setIssuer(ISSUER).setAudience(PROJECT).setIssuedAt().setExpirationTime('1h').encode()
  const emulator = { ...env, EMULATOR: 'true' }
  const body = { type: 'expense_added', expenseId }
  assert.equal(await notify(body, unsigned, { environment: emulator }), 401, 'deployed host name')
  assert.equal(await notify(body, unsigned, { environment: emulator, url: 'http://10.0.2.2:8787/notify' }), 200)
  assert.deepEqual(sentTo(), ['bob', 'carol'])
})

// ---- fake Google ----

function fakeGoogle(jwk) {
  return async (input, init = {}) => {
    const url = new URL(typeof input === 'string' ? input : input.url)
    const method = init.method ?? 'GET'
    if (url.hostname === 'www.googleapis.com') return Response.json({ keys: [jwk] })
    if (url.hostname === 'oauth2.googleapis.com') return Response.json({ access_token: 'access', expires_in: 3600 })
    if (url.hostname === 'fcm.googleapis.com') {
      assert.equal(init.headers.Authorization, 'Bearer access')
      const { message } = JSON.parse(init.body)
      if (deadTokens.has(message.token)) {
        return Response.json({ error: { status: 'NOT_FOUND', details: [{ errorCode: 'UNREGISTERED' }] } }, { status: 404 })
      }
      sent.push(message)
      return Response.json({ name: 'projects/p/messages/1' })
    }
    // Firestore REST (production or emulator host).
    const path = decodeURIComponent(url.pathname)
    assert.ok(path.startsWith(DOCUMENTS), `unexpected request ${method} ${url.href}`)
    const rest = path.slice(DOCUMENTS.length).replace(/^\//, '')
    if (method === 'DELETE') {
      db.delete(rest)
      return Response.json({})
    }
    if (rest.endsWith(':runQuery') || rest === ':runQuery') return Response.json(runQuery(rest.replace(/:runQuery$/, ''), JSON.parse(init.body).structuredQuery))
    if (rest.split('/').length % 2 === 1) return Response.json({ documents: children(rest).map(restDoc) })
    return db.has(rest) ? Response.json(restDoc(rest)) : Response.json({ error: { code: 404 } }, { status: 404 })
  }
}

function children(collectionPath) {
  const depth = collectionPath.split('/').length + 1
  return [...db.keys()].filter((p) => p.startsWith(`${collectionPath}/`) && p.split('/').length === depth)
}

function runQuery(parent, q) {
  const collection = parent ? `${parent}/${q.from[0].collectionId}` : q.from[0].collectionId
  const filters = q.where ? (q.where.compositeFilter?.filters ?? [q.where]).map((f) => f.fieldFilter) : []
  let paths = children(collection).filter((p) => filters.every((f) => db.get(p)[f.field.fieldPath] === f.value.stringValue))
  if (q.orderBy) paths = paths.sort((a, b) => db.get(b)[q.orderBy[0].field.fieldPath] - db.get(a)[q.orderBy[0].field.fieldPath])
  return [...paths.slice(0, q.limit).map((p) => ({ document: restDoc(p) })), { readTime: new Date().toISOString() }]
}

function restDoc(path) {
  return { name: `projects/${PROJECT}/databases/(default)/documents/${path}`, fields: encodeFields(db.get(path)) }
}

function encodeFields(data) {
  return Object.fromEntries(Object.entries(data).map(([k, v]) => [k, encode(v)]))
}

function encode(v) {
  if (v instanceof Date) return { timestampValue: v.toISOString() }
  if (typeof v === 'string') return { stringValue: v }
  if (typeof v === 'boolean') return { booleanValue: v }
  if (typeof v === 'number') return Number.isInteger(v) ? { integerValue: String(v) } : { doubleValue: v }
  if (Array.isArray(v)) return { arrayValue: { values: v.map(encode) } }
  if (v && typeof v === 'object') return { mapValue: { fields: encodeFields(v) } }
  return { nullValue: null }
}
