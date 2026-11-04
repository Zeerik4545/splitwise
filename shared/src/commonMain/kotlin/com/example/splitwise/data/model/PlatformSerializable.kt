package com.example.splitwise.data.model

/** java.io.Serializable on Android, so rememberSaveable can keep a category in the saved state; nothing on iOS. */
expect interface PlatformSerializable
