package androidx.core.content.res

import android.content.Context
import android.graphics.Typeface
import com.ramachess.app.ResTable
import com.ramachess.platform.platformReadResource

object ResourcesCompat {
    private val cache = HashMap<Int, Typeface?>()

    fun getFont(context: Context, id: Int): Typeface? = cache.getOrPut(id) {
        val path = ResTable.fontPath(id)
        Typeface.fromBytes(path?.let { platformReadResource(it) }, path?.contains("bold") == true)
    }
}
