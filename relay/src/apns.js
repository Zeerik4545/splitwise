// Its own module so the tests can import it: the Worker's main module may export nothing but its handler.

/**
 * iOS shows the alert itself (even when the app is killed), so the relay sets what Android's Push.show decides on the
 * device: the per-item tag (a later push about the item replaces the earlier one) and the per-group bundle. Both are
 * ported from PushMessage.parse in app/.../notifications/PushModel.kt. Where parse drops the push (an unknown kind or
 * a missing id), the alert still goes, just without a collapse id. The data keys ride along as custom payload for the
 * tap's deep link and the wrong-account check.
 */
export function apns(data) {
  const { kind, groupId } = data
  // kind -> [tag prefix, id, on the Groups channel]
  const kinds = {
    expense_added: ['expense', data.expenseId],
    expense_edited: ['expense', data.expenseId],
    expense_restored: ['expense', data.expenseId],
    expense_deleted: ['expense', data.expenseId],
    payment_added: ['payment', data.settlementId],
    payment_reversed: ['payment', data.settlementId],
    added_to_group: ['group', groupId, true],
    group_invite: ['invite', groupId, true],
    friend_added: ['person', data.personId, true],
    friend_invite: ['person', data.personId, true],
  }
  const [prefix, id, groupsChannel] = Object.hasOwn(kinds, kind ?? '') ? kinds[kind] : []
  const tag = id ? `${prefix}:${id}` : null
  // No group: Groups-channel kinds bundle under 'people', the rest under 'direct' (PushModel.kt's bundle).
  const bundle = groupId ?? (groupsChannel ? 'people' : 'direct')
  return {
    headers: {
      'apns-priority': '10',
      'apns-push-type': 'alert',
      'apns-expiration': String(Math.floor(Date.now() / 1000) + 86400), // Android's ttl
      // APNs refuses a collapse id over 64 bytes; better no collapsing than a truncated id that merges two items.
      ...(tag && new TextEncoder().encode(tag).length <= 64 && { 'apns-collapse-id': tag }),
    },
    payload: { aps: { alert: { title: data.title, body: data.body }, sound: 'default', 'thread-id': bundle } },
  }
}
