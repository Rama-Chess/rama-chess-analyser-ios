package com.ramachess.platform

/**
 * The 3D sets this platform offers (owner nov05, iPhone: "3D board, good-looking only"). Null = every set in the
 * catalog (Android, desktop). Applied once, where the catalog is read (Sets3d.parse), so the Store, Options and the
 * Battle picker all show the same list. A set already on the device stays usable either way.
 */
expect fun platformSets3dAllowed(): Set<String>?
