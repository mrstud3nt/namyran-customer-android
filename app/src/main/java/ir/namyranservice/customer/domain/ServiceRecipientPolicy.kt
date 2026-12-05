package ir.namyranservice.customer.domain

/** The account identity is not part of this optional, per-service contact. */
internal object ServiceRecipientPolicy {
    const val NAME_MAX = 120
    private val iranMobile = Regex("09[0-9]{9}")

    fun enabled(value: Any?): Boolean = value is Boolean && value

    fun displayMobile(input: String): String = input.take(25).map {
        when (it) {
            in '۰'..'۹' -> '0' + (it - '۰')
            in '٠'..'٩' -> '0' + (it - '٠')
            else -> it
        }
    }.joinToString("")

    class Contact internal constructor(val name: String, val mobile: String) {
        fun requestFields(): Map<String, String> =
            mapOf("mode" to "other", "name" to name, "mobile" to mobile)
    }

    fun contact(rawName: String, rawMobile: String): Contact? {
        val name = rawName.trim()
        val mobile = displayMobile(rawMobile).trim()
        if (rawMobile.length > 24 || name.length !in 3..NAME_MAX ||
            name.any { it.isISOControl() || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' } ||
            name.count(Char::isLetter) < 2 || !iranMobile.matches(mobile)) return null
        return Contact(name, mobile)
    }
}
