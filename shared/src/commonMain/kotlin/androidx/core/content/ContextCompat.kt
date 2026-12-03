// Look-alikes of androidx.core.content.ContextCompat / FileProvider.
package androidx.core.content

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri

object ContextCompat {
    /** No runtime permissions are wired up yet: everything is "not granted". */
    fun checkSelfPermission(context: Context, permission: String): Int = PackageManager.PERMISSION_DENIED

    fun getColor(context: Context, id: Int): Int = 0
}

object FileProvider {
    fun getUriForFile(context: Context, authority: String, file: jcompat.io.File): Uri = Uri.fromFile(file)
}
