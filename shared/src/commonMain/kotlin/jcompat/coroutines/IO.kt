// Dispatchers.IO cannot be named in shared code (it is a member on the JVM and an extension on
// iOS). This gives shared code one name for both; files that say Dispatchers.IO import it.
package jcompat.coroutines

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** The dispatcher for blocking work (files, engine pipes): the platform's own Dispatchers.IO. */
expect val Dispatchers.IO: CoroutineDispatcher
