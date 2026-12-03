package com.ramachess.platform

// The desktop build is only a test bed for the shared code: every picker answers "cancelled".
actual fun platformPickImage(done: (path: String?) -> Unit) = done(null)
actual fun platformPickDocument(done: (path: String?) -> Unit) = done(null)
actual fun platformTakePhoto(outPath: String, done: (ok: Boolean) -> Unit) = done(false)
actual fun platformRequestPermission(permission: String, done: (granted: Boolean) -> Unit) = done(true)
