// Splitwise notification relay (docs/NOTIFICATIONS.md). Cloudflare Worker, free plan.
//
// POST /notify, Authorization: Bearer <Firebase ID token>, body { type, ...ids }. The app says only what it just did;
// the relay reads the documents with a service account, checks the caller really did it and that it is recent, picks
// the recipients (everyone involved but the caller), builds the text, and sends FCM messages to their devices: data-only
// to Android (the app builds the notification), a visible APNs alert plus the same data to iOS.
// Never log emails, phone numbers, tokens or document paths (invitation ids contain emails).

import { createRemoteJWKSet, importPKCS8, jwtVerify, SignJWT, UnsecuredJWT } from 'jose'

const JWKS_URL = 'https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com'
const TOKEN_URL = 'https://oauth2.googleapis.com/token'
const SCOPES = 'https://www.googleapis.com/auth/firebase.messaging https://www.googleapis.com/auth/datastore'
/** An event older than this (server time of the write) is stale: no push. */
const RECENT_MS = 10 * 60_000
/** Hosts `wrangler dev` answers on. A deployed Worker is reached on its own host name, never on these. */
const LOCAL_HOSTS = new Set(['localhost', '127.0.0.1', '0.0.0.0', '10.0.2.2'])

// Per-isolate caches, shared by requests on purpose (none of them holds request state). jose caches Google's keys.
const googleKeys = createRemoteJWKSet(new URL(JWKS_URL))
let accessTokenCache = null

class HttpError extends Error {
  constructor(status, message) {
    super(message)
    this.status = status
  }
}

/** A Google API or config failure. Its message is only a status code or a variable name, so it is safe to log. */
class UpstreamError extends Error {}

// The module's only export: workerd treats every named export of the main module as an entrypoint.
export default {
  async fetch(request, env) {
    const url = new URL(request.url)
    if (url.pathname !== '/notify') return reply(404, 'not found')
    if (request.method !== 'POST') return reply(405, 'POST only')
    // Emulator mode (unsigned Auth-emulator tokens, the Firestore emulator) only when explicitly switched on AND
    // reached on a local host name, so a stray EMULATOR var on the deployed Worker can't open it up.
    const emulator = env.EMULATOR === 'true' && LOCAL_HOSTS.has(url.hostname)
    let type = 'unknown'
    try {
      const uid = await verifyIdToken(request.headers.get('Authorization'), env.FIREBASE_PROJECT_ID, emulator)
      if (!allowCall(uid)) throw new HttpError(429, 'too many requests')
      if (Number(request.headers.get('Content-Length') ?? 0) > 4096) throw new HttpError(413, 'body too large')
      const body = await request.json().catch(() => null)
      const event = Object.hasOwn(EVENTS, body?.type ?? '') ? EVENTS[body.type] : null
      if (!event) throw new HttpError(400, 'unknown type')
      type = body.type
      const google = await googleApis(env, emulator)
      await deliver(google, await event(google, uid, body))
      // Nothing about the recipients goes back: the caller learns only that the event was accepted.
      return reply(200, 'ok')
    } catch (e) {
      if (e instanceof HttpError) return reply(e.status, e.message)
      // Anything else's message could quote data, so only its name is logged.
      console.error(JSON.stringify({ type, error: e instanceof UpstreamError ? e.message : e?.name ?? 'Error' }))
      return reply(500, 'internal error')
    }
  },
}

function reply(status, message) {
  return Response.json({ ok: status === 200, message }, { status })
}

// ---- Auth ----

/** The caller's uid from a Firebase ID token: RS256 by Google's securetoken keys, this project, not expired. */
async function verifyIdToken(header, projectId, emulator) {
  const token = /^Bearer (\S+)$/.exec(header ?? '')?.[1]
  if (!token) throw new HttpError(401, 'missing token')
  const claims = {
    issuer: `https://securetoken.google.com/${projectId}`,
    audience: projectId,
    requiredClaims: ['exp', 'iat', 'sub'],
  }
  try {
    const { payload } = emulator
      ? UnsecuredJWT.decode(token, claims) // the Auth emulator signs nothing (alg "none")
      : await jwtVerify(token, googleKeys, { ...claims, algorithms: ['RS256'] })
    if (!isId(payload.sub)) throw new Error('sub')
    return payload.sub
  } catch {
    throw new HttpError(401, 'invalid token')
  }
}

// ponytail: per-isolate memory. Cloudflare runs many isolates and recycles them, so a determined caller gets more
// than LIMIT; move to the Workers Rate Limiting binding (or a Durable Object) if abuse shows up.
const LIMIT = 30
const WINDOW_MS = 60_000
const calls = new Map() // uid -> call times within the window

function allowCall(uid, now = Date.now()) {
  if (calls.size > 10_000) calls.clear() // bounded memory
  const recent = (calls.get(uid) ?? []).filter((t) => now - t < WINDOW_MS)
  const allowed = recent.length < LIMIT
  if (allowed) recent.push(now)
  calls.set(uid, recent)
  return allowed
}

// The same event twice (a retry, a replay) sends once per isolate; devices also collapse repeats by tag.
const delivered = new Map() // event key -> expiry

function firstDelivery(key, now = Date.now()) {
  if (delivered.size > 10_000) delivered.clear()
  if ((delivered.get(key) ?? 0) > now) return false
  delivered.set(key, now + RECENT_MS)
  return true
}

// ---- Google APIs (Firestore REST + FCM v1) ----

async function googleApis(env, emulator) {
  const projectId = env.FIREBASE_PROJECT_ID
  const account = env.FIREBASE_SERVICE_ACCOUNT ? JSON.parse(env.FIREBASE_SERVICE_ACCOUNT) : null
  if (!account && !emulator) throw new UpstreamError('FIREBASE_SERVICE_ACCOUNT is not set')
  const bearer = account ? await accessToken(account) : null
  const root = emulator ? `http://${env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8080'}/v1` : 'https://firestore.googleapis.com/v1'
  const documents = `projects/${projectId}/databases/(default)/documents`
  // The emulator's "owner" token bypasses the rules, like the service account does in production.
  const headers = { Authorization: emulator ? 'Bearer owner' : `Bearer ${bearer}`, 'Content-Type': 'application/json' }
  const at = (path) => `${root}/${documents}/${path.split('/').map(encodeURIComponent).join('/')}`

  return {
    /** The document's fields (plain JS values), or null when it doesn't exist. */
    async get(path) {
      const res = await fetch(at(path), { headers })
      if (res.status === 404) return null
      if (!res.ok) throw new UpstreamError(`firestore get ${res.status}`)
      return fields((await res.json()).fields)
    },
    /** Every document of a (small) collection, as { name, data }. */
    async list(path) {
      const res = await fetch(`${at(path)}?pageSize=50`, { headers })
      if (!res.ok) throw new UpstreamError(`firestore list ${res.status}`)
      return ((await res.json()).documents ?? []).map((d) => ({ name: d.name, data: fields(d.fields) }))
    },
    /** Documents of [collection] under [parent] ('' = root) where every [equal] field matches, in [orderBy]. */
    async query(parent, collection, equal, { orderBy, limit = 20 } = {}) {
      const filters = Object.entries(equal).map(([field, value]) => ({
        fieldFilter: { field: { fieldPath: field }, op: 'EQUAL', value: { stringValue: value } },
      }))
      const structuredQuery = {
        from: [{ collectionId: collection }],
        ...(filters.length && { where: filters.length === 1 ? filters[0] : { compositeFilter: { op: 'AND', filters } } }),
        ...(orderBy && { orderBy: [{ field: { fieldPath: orderBy }, direction: 'DESCENDING' }] }),
        limit,
      }
      const url = parent ? `${at(parent)}:runQuery` : `${root}/${documents}:runQuery`
      const res = await fetch(url, { method: 'POST', headers, body: JSON.stringify({ structuredQuery }) })
      if (!res.ok) throw new UpstreamError(`firestore query ${res.status}`)
      return (await res.json()).filter((r) => r.document).map((r) => fields(r.document.fields))
    },
    async remove(name) {
      const res = await fetch(`${root}/${name}`, { method: 'DELETE', headers })
      if (!res.ok && res.status !== 404) throw new UpstreamError(`firestore delete ${res.status}`)
    },
    /** 'sent', 'unregistered' (the token is dead), or 'skipped' (emulator without credentials). */
    async send(message) {
      if (!bearer) {
        console.log(JSON.stringify({ dryRun: message.data.kind }))
        return 'skipped'
      }
      const res = await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${bearer}`, 'Content-Type': 'application/json' },
        body: JSON.stringify({ message }),
      })
      if (res.ok) return 'sent'
      const error = (await res.json().catch(() => ({}))).error ?? {}
      if (error.status === 'NOT_FOUND' || (error.details ?? []).some((d) => d.errorCode === 'UNREGISTERED')) return 'unregistered'
      throw new UpstreamError(`fcm ${res.status}`)
    },
  }
}

/** A Google OAuth access token for the service account (FCM + Datastore), cached until a minute before expiry. */
async function accessToken(account) {
  if (accessTokenCache?.email === account.client_email && accessTokenCache.expiresAt - 60_000 > Date.now()) {
    return accessTokenCache.token
  }
  const now = Math.floor(Date.now() / 1000)
  const assertion = await new SignJWT({ scope: SCOPES })
    .setProtectedHeader({ alg: 'RS256', typ: 'JWT', kid: account.private_key_id })
    .setIssuer(account.client_email)
    .setAudience(TOKEN_URL)
    .setIssuedAt(now)
    .setExpirationTime(now + 3600)
    .sign(await importPKCS8(account.private_key, 'RS256'))
  const res = await fetch(TOKEN_URL, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion }),
  })
  if (!res.ok) throw new UpstreamError(`oauth ${res.status}`)
  const { access_token: token, expires_in: seconds } = await res.json()
  accessTokenCache = { email: account.client_email, token, expiresAt: Date.now() + seconds * 1000 }
  return token
}

/** Firestore REST values -> plain JS (timestamps as epoch millis). */
function decode(v) {
  if ('stringValue' in v) return v.stringValue
  if ('integerValue' in v) return Number(v.integerValue)
  if ('doubleValue' in v) return v.doubleValue
  if ('booleanValue' in v) return v.booleanValue
  if ('timestampValue' in v) return Date.parse(v.timestampValue)
  if ('arrayValue' in v) return (v.arrayValue.values ?? []).map(decode)
  if ('mapValue' in v) return fields(v.mapValue.fields)
  return null
}

function fields(map = {}) {
  return Object.fromEntries(Object.entries(map).map(([k, v]) => [k, decode(v)]))
}

// ---- Events: what the caller did -> who hears about it, and what each of them reads ----

/** A document id from the request: a string without '/' (path injection), 1-300 chars. */
function isId(value) {
  return typeof value === 'string' && /^[^/\s]{1,300}$/.test(value) && value !== '.' && value !== '..'
}

function id(body, field) {
  if (!isId(body[field])) throw new HttpError(400, `${field} missing`)
  return body[field]
}

async function existing(db, path) {
  const doc = await db.get(path)
  if (!doc) throw new HttpError(404, 'not found')
  return doc
}

function requireActor(isActor) {
  if (!isActor) throw new HttpError(403, 'not the actor')
}

function requireRecent(millis) {
  if (!(Date.now() - millis <= RECENT_MS)) throw new HttpError(409, 'not recent')
}

async function nameOf(db, uid) {
  return (await db.get(`users/${uid}`))?.name || 'Someone'
}

/** Registered users only (guests are group-scoped names), never the caller, each once. */
function people(ids, caller) {
  return [...new Set(ids)].filter((uid) => isId(uid) && uid !== caller && !uid.startsWith('guest_'))
}

/** A group item reaches only the group's current members, whatever ids the document lists. */
function inGroup(ids, group) {
  return group ? ids.filter((uid) => group.memberIds?.includes(uid)) : ids
}

const EXPENSE_REVISION_KINDS = { EDITED: 'expense_edited', DELETED: 'expense_deleted', RESTORED: 'expense_restored' }

const EVENTS = {
  /** { expenseId }: the caller created it (createdBy), just now. Everyone who paid or has a share hears. */
  async expense_added(db, caller, body) {
    const expenseId = id(body, 'expenseId')
    const expense = await existing(db, `expenses/${expenseId}`)
    requireActor(expense.createdBy === caller)
    requireRecent(expense.createdAt)
    if (expense.deleted) throw new HttpError(409, 'deleted')
    const group = expense.groupId ? await db.get(`groups/${expense.groupId}`) : null
    const actor = await nameOf(db, caller)
    return {
      key: `expense:${expenseId}:${expense.version ?? 1}`,
      recipients: inGroup(people(expense.participantIds ?? [], caller), group),
      message: (to) => expenseMessage('expense_added', expenseId, expense, group, actor, to),
    }
  },

  /** { expenseId }: the caller edited, deleted or restored it just now; its newest revision says which. */
  async expense_changed(db, caller, body) {
    const expenseId = id(body, 'expenseId')
    const expense = await existing(db, `expenses/${expenseId}`)
    requireActor(expense.updatedBy === caller)
    requireRecent(expense.updatedAt)
    const revision = await existing(db, `expenses/${expenseId}/revisions/${expense.version}`)
    requireActor(revision.editedBy === caller)
    const kind = EXPENSE_REVISION_KINDS[revision.kind]
    if (!kind) throw new HttpError(409, 'unknown revision')
    const before = revision.before ?? {}
    const involved = [...(expense.participantIds ?? []), before.paidById, ...(before.splits ?? []).map((s) => s.memberId)]
    const group = expense.groupId ? await db.get(`groups/${expense.groupId}`) : null
    const actor = await nameOf(db, caller)
    return {
      key: `expense:${expenseId}:${expense.version}`,
      recipients: inGroup(people(involved, caller), group),
      message: (to) => expenseMessage(kind, expenseId, expense, group, actor, to),
    }
  },

  /** { settlementId }: the caller recorded this payment (or reversal) just now. The other party hears. */
  async payment_added(db, caller, body) {
    const settlementId = id(body, 'settlementId')
    const payment = await existing(db, `settlements/${settlementId}`)
    requireActor(payment.createdBy === caller)
    requireRecent(payment.createdAt)
    const group = payment.groupId ? await db.get(`groups/${payment.groupId}`) : null
    const actor = await nameOf(db, caller)
    return {
      key: `payment:${settlementId}`,
      recipients: inGroup(people(payment.participantIds ?? [], caller), group),
      message: (to) => paymentMessage(settlementId, payment, group, actor, caller, to),
    }
  },

  /** { groupId }: the caller created the group just now: the members they added, and registered users they invited. */
  async group_created(db, caller, body) {
    const groupId = id(body, 'groupId')
    const group = await existing(db, `groups/${groupId}`)
    requireActor(group.createdBy === caller)
    requireRecent(group.createdAt)
    const members = people(group.memberIds ?? [], caller)
    const invites = (await db.query('', 'invitations', { groupId }))
      .filter((i) => i.invitedBy === caller && i.status === 'PENDING' && Date.now() - i.createdAt <= RECENT_MS)
    const invited = people(await registeredUsers(db, invites.map((i) => i.email)), caller).filter((u) => !members.includes(u))
    const actor = await nameOf(db, caller)
    return {
      key: `group:${groupId}:created`,
      recipients: [...members, ...invited],
      message: (to) => groupMessage(members.includes(to) ? 'added_to_group' : 'group_invite', group, groupId, actor),
    }
  },

  /** { groupId, memberId }: the owner (caller) added memberId just now; the group's log has that MEMBER_ADDED. */
  async member_added(db, caller, body) {
    const groupId = id(body, 'groupId')
    const memberId = id(body, 'memberId')
    const group = await existing(db, `groups/${groupId}`)
    requireActor(group.createdBy === caller && memberId !== caller)
    if (!group.memberIds?.includes(memberId)) throw new HttpError(409, 'not a member')
    const events = await db.query(`groups/${groupId}`, 'activity', {}, { orderBy: 'createdAt' })
    const added = events.find((e) => e.type === 'MEMBER_ADDED' && e.actorId === caller && e.subjectId === memberId)
    if (!added) throw new HttpError(403, 'not the actor')
    requireRecent(added.createdAt)
    const actor = await nameOf(db, caller)
    return {
      key: `member:${groupId}:${memberId}:${added.createdAt}`,
      recipients: people([memberId], caller),
      message: () => groupMessage('added_to_group', group, groupId, actor),
    }
  },

  /** { invitationId }: the caller sent this invitation just now. Its email's account, if any, hears. */
  async invitation_sent(db, caller, body) {
    const invitationId = id(body, 'invitationId')
    const invitation = await existing(db, `invitations/${invitationId}`)
    requireActor(invitation.invitedBy === caller)
    requireRecent(invitation.createdAt)
    if (invitation.status !== 'PENDING') throw new HttpError(409, 'not pending')
    const group = invitation.groupId ? await existing(db, `groups/${invitation.groupId}`) : null
    const invitee = people(await registeredUsers(db, [invitation.email]), caller)
      .filter((u) => !group?.memberIds?.includes(u))
    const actor = await nameOf(db, caller)
    return {
      key: `invite:${invitationId}`,
      recipients: invitee,
      message: () => group
        ? groupMessage('group_invite', group, invitation.groupId, actor)
        : { kind: 'friend_invite', title: actor, body: `${actor} invited you to be friends.`, publicBody: 'New friend invitation', personId: caller },
    }
  },

  /** { friendId }: the caller and friendId are now friends both ways (users.friendIds). */
  async friend_added(db, caller, body) {
    const friendId = id(body, 'friendId')
    const me = await existing(db, `users/${caller}`)
    const friend = await existing(db, `users/${friendId}`)
    requireActor(friendId !== caller && me.friendIds?.includes(friendId) && friend.friendIds?.includes(caller))
    // ponytail: friend links carry no timestamp, so recency can't be checked; the per-isolate de-duplication and
    // rate limit bound repeats. Add a linkedAt map to users if replays become a problem.
    const actor = me.name || 'Someone'
    return {
      key: `friend:${caller}:${friendId}`,
      recipients: people([friendId], caller),
      message: () => ({ kind: 'friend_added', title: actor, body: `${actor} added you as a friend.`, publicBody: 'New friend', personId: caller }),
    }
  },
}

/** uids of the accounts with these (lowercased) emails. One query per email. */
async function registeredUsers(db, emails) {
  const found = await Promise.all(emails.map((email) => db.query('', 'users', { email }, { limit: 1 })))
  return found.flat().map((u) => u.id)
}

// ---- Text (English; the app builds the notification around it) ----

/**
 * Minor units in the money's currency. Every supported currency has 2 minor digits (docs/FIRESTORE_SCHEMA.md), even
 * where CLDR says otherwise (PKR: 0), so the digits are fixed like the app's Formatters.money.
 */
function money(minor, currency) {
  return new Intl.NumberFormat('en-US', { style: 'currency', currency, minimumFractionDigits: 2, maximumFractionDigits: 2 })
    .format(minor / 100)
}

const PUBLIC = {
  expense_added: 'New expense',
  expense_edited: 'Expense edited',
  expense_deleted: 'Expense deleted',
  expense_restored: 'Expense restored',
  payment_added: 'New payment',
  payment_reversed: 'Payment reversed',
}

/** Title and lock-screen text of a ledger item: the group's name, else the actor's (a direct item). */
function ledgerFrame(kind, group, actor) {
  return {
    title: group?.name ?? actor,
    publicBody: group ? `${PUBLIC[kind]} in ${group.name}` : PUBLIC[kind],
    ...(group && { groupId: group.id, groupName: group.name }),
  }
}

function expenseMessage(kind, expenseId, e, group, actor, to) {
  const verb = { expense_added: 'added', expense_edited: 'edited', expense_deleted: 'deleted', expense_restored: 'restored' }[kind]
  let body = `${actor} ${verb} "${e.title}" (${money(e.totalMinor, e.currency)}).`
  if (kind !== 'expense_deleted') {
    const share = (e.splits ?? []).find((s) => s.memberId === to)?.amountMinor ?? 0
    const net = (e.paidById === to ? e.totalMinor : 0) - share
    if (net > 0) body += ` You get back ${money(net, e.currency)}.`
    if (net < 0) body += ` You owe ${money(-net, e.currency)}.`
  }
  return { kind, ...ledgerFrame(kind, group, actor), body, expenseId }
}

function paymentMessage(settlementId, p, group, actor, caller, to) {
  const amount = money(p.amountMinor, p.currency)
  const kind = p.reversalOf ? 'payment_reversed' : 'payment_added'
  const body = p.reversalOf
    ? `${actor} reversed a ${amount} payment${p.reason ? `: ${p.reason}` : '.'}`
    : p.fromMemberId === caller && p.toMemberId === to
      ? `${actor} recorded paying you ${amount}.`
      : `${actor} recorded that you paid them ${amount}.`
  return { kind, ...ledgerFrame(kind, group, actor), body, settlementId }
}

function groupMessage(kind, group, groupId, actor) {
  const added = kind === 'added_to_group'
  return {
    kind,
    title: group.name,
    body: added ? `${actor} added you to "${group.name}".` : `${actor} invited you to join "${group.name}".`,
    publicBody: added ? 'You were added to a group' : 'New group invitation',
    groupId,
    groupName: group.name,
  }
}

/** Every device of every recipient, in parallel; dead tokens are deleted. */
async function deliver(db, { key, recipients, message }) {
  if (recipients.length === 0 || !firstDelivery(key)) return
  // ponytail: one Firestore list per recipient + one FCM call per device. The free plan allows 50 subrequests per
  // request, so a group of ~20+ people with several devices each loses the tail; batch with a collection-group
  // query on a uid field (needs an index override) if groups get that big.
  const results = await Promise.allSettled(recipients.map(async (to) => {
    const data = strings({ ...message(to), recipient: to })
    const devices = await db.list(`users/${to}/devices`)
    await Promise.all(devices.filter((d) => typeof d.data.token === 'string').map(async (device) => {
      // Docs without a platform (or an unknown one) are Android: that is what every pre-iOS doc holds.
      const fcm = device.data.platform === 'ios'
        ? { token: device.data.token, data, apns: apns(data) }
        : { token: device.data.token, data, android: { priority: 'HIGH', ttl: '86400s' } }
      if (await db.send(fcm) === 'unregistered') await db.remove(device.name)
    }))
  }))
  const failed = results.filter((r) => r.status === 'rejected').length
  if (failed) console.error(JSON.stringify({ failedRecipients: failed, of: recipients.length }))
}

/**
 * iOS shows the alert itself (even when the app is killed), so the relay sets what Android's Push.show decides on the
 * device: the per-item tag (a later push about the item replaces the earlier one) and the per-group bundle. Both are
 * ported from PushMessage.parse in app/.../notifications/PushModel.kt: tag lines 82-108, bundle line 116. The data
 * keys ride along as custom payload for the tap's deep link and the wrong-account check.
 */
function apns(data) {
  const { kind, groupId, expenseId, settlementId, personId } = data
  const tag = kind.startsWith('expense_') ? `expense:${expenseId}`
    : kind.startsWith('payment_') ? `payment:${settlementId}`
    : kind === 'added_to_group' ? `group:${groupId}`
    : kind === 'group_invite' ? `invite:${groupId}`
    : `person:${personId}` // friend_added, friend_invite
  // Group-channel kinds (added_to_group, group_invite, friend_*) bundle under 'people' when there is no group.
  const bundle = groupId ?? (kind.startsWith('friend_') ? 'people' : 'direct')
  return {
    headers: {
      'apns-priority': '10',
      'apns-push-type': 'alert',
      'apns-expiration': String(Math.floor(Date.now() / 1000) + 86400), // Android's ttl
      // APNs refuses a collapse id over 64 bytes; better no collapsing than a truncated id that merges two items.
      ...(new TextEncoder().encode(tag).length <= 64 && { 'apns-collapse-id': tag }),
    },
    payload: { aps: { alert: { title: data.title, body: data.body }, sound: 'default', 'thread-id': bundle } },
  }
}

/** FCM data values must be strings; empty ones are dropped. */
function strings(data) {
  return Object.fromEntries(Object.entries(data).filter(([, v]) => v != null && v !== '').map(([k, v]) => [k, String(v)]))
}
