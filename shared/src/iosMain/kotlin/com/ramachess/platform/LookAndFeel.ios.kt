// iOS port: liquid glass - the iPhone always wears the glass look.
package com.ramachess.platform

actual val isIosLook: Boolean = true

actual val isDesktopApp: Boolean = false

actual fun platformCpuHasAvx2(): Boolean = false
