// iCloud key-value storage of the user's own Apple ID (entitlement com.apple.developer.ubiquity-kvstore-identifier).
package com.ramachess.app.data

import platform.Foundation.NSUbiquitousKeyValueStore

private object ICloudKeyValue : CloudStore {
    private val kv get() = NSUbiquitousKeyValueStore.defaultStore
    override fun get(key: String): String? = kv.stringForKey(key)
    override fun put(key: String, value: String?) {
        if (value == null) kv.removeObjectForKey(key) else kv.setString(value, key)
        kv.synchronize()
    }
}

actual fun platformCloudStore(): CloudStore? {
    NSUbiquitousKeyValueStore.defaultStore.synchronize()   // pulls what iCloud has for this Apple ID
    return ICloudKeyValue
}
