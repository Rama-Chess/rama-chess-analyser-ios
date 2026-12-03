package android.database

/** A one-row cursor (what ContentResolver.query gives for a picked file). */
class Cursor internal constructor(private val row: List<Any?>) : AutoCloseable {
    private var at = -1
    fun moveToFirst(): Boolean { at = 0; return row.isNotEmpty() }
    fun moveToNext(): Boolean { at++; return at == 0 }
    fun getString(i: Int): String? = row.getOrNull(i)?.toString()
    fun getLong(i: Int): Long = (row.getOrNull(i) as? Number)?.toLong() ?: row.getOrNull(i)?.toString()?.toLongOrNull() ?: 0L
    fun getInt(i: Int): Int = getLong(i).toInt()
    fun isNull(i: Int): Boolean = row.getOrNull(i) == null
    fun getColumnIndex(name: String): Int = -1
    val count: Int get() = 1
    override fun close() {}
}
