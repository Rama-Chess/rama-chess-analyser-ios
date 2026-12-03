// iOS port: liquid glass - which look the shared screens wear.
package com.ramachess.platform

/**
 * True = the iPhone "Liquid Glass" look (iOS 26): Home, Profile and the tab bar wear translucent,
 * blurred glass (com.ramachess.app.ui.theme.LiquidGlass). False = the Android app's flat look.
 *   iOS:     always true
 *   desktop: true, unless RAMACHESS_ANDROID_LOOK=1 (to compare both looks on the Windows laptop)
 */
expect val isIosLook: Boolean

/** True in the Windows app (owner nov07): the Analyser lets the user pick cores + memory up to the whole PC. */
expect val isDesktopApp: Boolean

/** Windows app: true when the processor has AVX2 (picks the fast engine build). Phones: false. */
expect fun platformCpuHasAvx2(): Boolean
