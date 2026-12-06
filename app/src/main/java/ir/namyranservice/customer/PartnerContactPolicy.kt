package ir.namyranservice.customer

/** Only safe contact actions from the public Warranty directory. */
internal object PartnerContactPolicy {
    fun phone(value: String): String? =
        value.takeIf { it.matches(Regex("^\\+?[0-9]{5,15}$")) }

    fun coordinates(latitude: Double, longitude: Double): Pair<Double, Double>? =
        if (latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 &&
            longitude in -180.0..180.0) latitude to longitude else null
}
