package jcompat.coroutines

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

// On the JVM Dispatchers.IO is a member, and a member always wins over an extension: the body
// below (and every use in shared code compiled for desktop) is the real kotlinx Dispatchers.IO.
@Suppress("EXTENSION_SHADOWED_BY_MEMBER")
actual val Dispatchers.IO: CoroutineDispatcher get() = Dispatchers.IO
