package com.example.splitwise.data.sync

import platform.Foundation.NSUserDefaults

/** iOS [KeyValueStore]: one NSUserDefaults suite per Android prefs file ("settings", "sync"), so keys never collide. */
class UserDefaultsStore(suiteName: String) : KeyValueStore {
    private val defaults = NSUserDefaults(suiteName = suiteName)
    override fun get(key: String): String? = defaults.stringForKey(key)
    override fun put(key: String, value: String?) = if (value == null) defaults.removeObjectForKey(key) else defaults.setObject(value, key)
}
