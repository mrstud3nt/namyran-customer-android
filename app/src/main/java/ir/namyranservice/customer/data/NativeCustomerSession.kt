package ir.namyranservice.customer.data

/** Dormant until an explicitly advertised, scoped Core resource transport is wired. */
internal class NativeCustomerPair private constructor(
    val accessToken: String,
    val refreshToken: String,
    val accessExpiresAt: Long,
    val absoluteExpiresAt: Long,
    val sessionId: String,
) {
    companion object {
        const val ACCESS_MAX_SECONDS = 900L
        const val CUSTOMER_ABSOLUTE_SECONDS = 365L * 24L * 60L * 60L
        private val accessPattern = Regex("nsca1\\.([a-f0-9]{32})\\.[a-f0-9]{64}")
        private val refreshPattern = Regex("nscr1\\.([a-f0-9]{32})\\.[a-f0-9]{64}")

        fun parse(access: String, refresh: String, accessExpiresAt: Long, absoluteExpiresAt: Long): NativeCustomerPair? {
            val id = accessPattern.matchEntire(access)?.groupValues?.get(1) ?: return null
            if (refreshPattern.matchEntire(refresh)?.groupValues?.get(1) != id ||
                accessExpiresAt <= 0L || absoluteExpiresAt < accessExpiresAt) return null
            return NativeCustomerPair(access, refresh, accessExpiresAt, absoluteExpiresAt, id)
        }
    }

    fun canAcceptIssuedAt(trustedServerNow: Long): Boolean =
        trustedServerNow > 0L && accessExpiresAt > trustedServerNow &&
            accessExpiresAt - trustedServerNow <= ACCESS_MAX_SECONDS &&
            absoluteExpiresAt - trustedServerNow <= CUSTOMER_ABSOLUTE_SECONDS
}

internal class NativeCustomerSessionRecord(val owner: String, val pair: NativeCustomerPair) {
    companion object {
        /** App-local ownership check only; never included in refresh or revocation requests. */
        fun validOwner(owner: String) = owner.matches(Regex("09[0-9]{9}"))
    }
}

internal interface NativeCustomerVault {
    fun load(): NativeCustomerSessionRecord?
    /** A single atomic durable slot. Throw on a failed or uncertain write. */
    fun replace(record: NativeCustomerSessionRecord?)
}

internal class NativeCustomerIssuedPair(val pair: NativeCustomerPair, val serverEpochSeconds: Long)

internal fun interface NativeCustomerRefresh {
    /** One request, no retry. Return a trusted server timestamp with any successful pair. */
    fun rotate(refreshToken: String): NativeCustomerIssuedPair?
}

/**
 * Use one coordinator per account store/process, not one per request.
 * No normal app call site: native credentials cannot be opted into while Core resource auth is absent.
 */
internal class NativeCustomerSessionCoordinator(
    private val vault: NativeCustomerVault,
    private val refresh: NativeCustomerRefresh,
) {
    @Synchronized
    fun installAfterInteractive(owner: String, issued: NativeCustomerIssuedPair): Boolean {
        if (!NativeCustomerSessionRecord.validOwner(owner) || !issued.pair.canAcceptIssuedAt(issued.serverEpochSeconds))
            return false
        return replace(NativeCustomerSessionRecord(owner, issued.pair))
    }

    @Synchronized
    fun usableAccess(owner: String, trustedServerNow: Long): String? {
        if (trustedServerNow <= 0L || !NativeCustomerSessionRecord.validOwner(owner)) return null
        val current = load() ?: return null
        if (current.owner != owner) return null
        val prior = current.pair
        if (prior.absoluteExpiresAt <= trustedServerNow ||
            prior.absoluteExpiresAt - trustedServerNow > NativeCustomerPair.CUSTOMER_ABSOLUTE_SECONDS) {
            replace(null)
            return null
        }
        if (prior.accessExpiresAt > trustedServerNow) {
            val remaining = prior.accessExpiresAt - trustedServerNow
            if (remaining > NativeCustomerPair.ACCESS_MAX_SECONDS) return null
            if (remaining > 30L) return prior.accessToken
        }

        // Save no usable old pair before sending the single-use refresh. A process
        // kill or lost response at any later point cannot retry a possibly spent pair.
        if (!replace(null)) return null
        val next = try { refresh.rotate(prior.refreshToken) } catch (_: Exception) { null } ?: return null
        val pair = next.pair
        if (next.serverEpochSeconds < trustedServerNow || !pair.canAcceptIssuedAt(next.serverEpochSeconds) ||
            pair.sessionId != prior.sessionId || pair.absoluteExpiresAt != prior.absoluteExpiresAt ||
            pair.accessToken == prior.accessToken || pair.refreshToken == prior.refreshToken) return null
        return if (replace(NativeCustomerSessionRecord(owner, pair))) pair.accessToken else null
    }

    @Synchronized
    fun clearLocal(): Boolean = replace(null)

    private fun load() = try { vault.load() } catch (_: Exception) { null }
    private fun replace(record: NativeCustomerSessionRecord?): Boolean = try {
        vault.replace(record)
        true
    } catch (_: Exception) { false }
}
