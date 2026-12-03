package com.ramachess.platform

/** Desktop = the test build on the Windows laptop: the iPhone look. */
actual val isIosLook: Boolean = true
actual val isDesktopApp: Boolean = true
actual fun platformCpuHasAvx2(): Boolean = false
