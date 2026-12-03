package com.ramachess.platform

/** The phone's photo picker; [done] gets a readable JPEG file path in the app's cache, or null (cancelled). */
expect fun platformPickImage(done: (path: String?) -> Unit)

/** The phone's file picker (PGN and other files); [done] gets a copy's path, or null. */
expect fun platformPickDocument(done: (path: String?) -> Unit)

/** The camera; the photo is written as JPEG to [outPath]. */
expect fun platformTakePhoto(outPath: String, done: (ok: Boolean) -> Unit)

/** Asks for an Android-named permission (CAMERA, RECORD_AUDIO, POST_NOTIFICATIONS); others count as granted. */
expect fun platformRequestPermission(permission: String, done: (granted: Boolean) -> Unit)
