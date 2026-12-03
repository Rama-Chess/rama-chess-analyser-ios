// iCloud key-value storage of the user's own Apple ID (entitlement com.apple.developer.ubiquity-kvstore-identifier).
package com.ramachess.app.data

import platform.Foundation.NSFileManager
import platform.Foundation.NSUbiquitousKeyValueStore

private object ICloudKeyValue : CloudStore {
    private val kv get() = NSUbiquitousKeyValueStore.defaultStore
    override fun get(key: String): String? = kv.stringForKey(key)
    override fun put(key: String, value: String?) {
        if (value == null) kv.removeObjectForKey(key) else kv.setString(value, key)
        // no synchronize(): iOS sends the change to iCloud by itself at a good moment
    }
}

/** null when this iPhone has no iCloud account signed in (or the build has no iCloud entitlement): backup off. */
actual fun platformCloudStore(): CloudStore? =
    if (NSFileManager.defaultManager.ubiquityIdentityToken == null) null else ICloudKeyValue
