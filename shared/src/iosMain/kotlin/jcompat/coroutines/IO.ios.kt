// NEVER COMPILED on the Windows laptop - to be checked on the Mac runner.
package jcompat.coroutines

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO as kotlinxNativeIO

// On Kotlin/Native kotlinx.coroutines offers Dispatchers.IO as the extension kotlinx.coroutines.IO.
// It is imported under another name so that this property does not call itself.
actual val Dispatchers.IO: CoroutineDispatcher get() = Dispatchers.kotlinxNativeIO
