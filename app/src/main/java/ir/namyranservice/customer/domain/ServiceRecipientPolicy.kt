package ir.namyranservice.customer.domain

/** The account identity is not part of this optional, per-service contact. */
internal object ServiceRecipientPolicy {
    const val NAME_MAX = 100
    private val serviceName = Regex("""[\p{L}\p{M}][\p{L}\p{M}\p{Zs}\u200C\u200D'\u2019-]*""")
    private val iranMobile = Regex("09[0-9]{9}")

    fun enabled(value: Any?): Boolean = value is Boolean && value

    fun displayName(input: String): String {
        if (input.codePointCount(0, input.length) <= NAME_MAX) return input
        return input.substring(0, input.offsetByCodePoints(0, NAME_MAX))
    }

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
        if (rawMobile.length > 24 || name.codePointCount(0, name.length) !in 2..NAME_MAX ||
            name.toByteArray(Charsets.UTF_8).size > 400 || !serviceName.matches(name) ||
            !iranMobile.matches(mobile)) return null
        return Contact(name, mobile)
    }
}
