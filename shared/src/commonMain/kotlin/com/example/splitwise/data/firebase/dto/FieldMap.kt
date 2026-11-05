package com.example.splitwise.data.firebase.dto

import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.ServerTimestampBehavior

/**
 * The document's fields as the Android SDK's `getData(behavior)` returns them (empty when the document doesn't exist):
 * integers as Long, doubles as Double, timestamps as GitLive's [dev.gitlive.firebase.firestore.Timestamp], nested
 * lists and maps as they are. GitLive has no untyped read, and its typed one coerces 10.0 into a Long field, so the
 * hand-written mappers read this instead (docs/IOS_PORT.md, gap 3).
 */
expect fun DocumentSnapshot.fieldMap(behavior: ServerTimestampBehavior = ServerTimestampBehavior.NONE): Map<String, Any?>
