package jcompat.util

// iOS port look-alike of java.util.Currency: the code and a symbol for the common ones.
class Currency private constructor(val currencyCode: String) {
    val symbol: String get() = SYMBOLS[currencyCode] ?: "$currencyCode "

    companion object {
        private val SYMBOLS = mapOf("INR" to "₹", "USD" to "$", "EUR" to "€", "GBP" to "£", "JPY" to "¥", "CNY" to "¥",
            "KRW" to "₩", "RUB" to "₽", "TRY" to "₺", "BRL" to "R$", "AUD" to "A$", "CAD" to "CA$", "BDT" to "৳", "PKR" to "Rs ")
        fun getInstance(code: String): Currency = Currency(code.uppercase())
    }
}
