package ir.namyranservice.customer.data

import org.json.JSONObject

/** Dormant decoder only. Does not issue a request or opt any login into native mode. */
internal object NativeCustomerSessionWire {
    fun issuedByOtp(response: JSONObject): NativeCustomerIssuedPair? {
        if (response.opt("success") != true || response.opt("purpose") != "customer_service" ||
            response.has("verification_token")) return null
        return decode(response.optJSONObject("native_session") ?: return null)
    }

    /** The refresh prototype returns a direct pair, not an ordinary Web OTP response. */
    fun refreshed(response: JSONObject): NativeCustomerIssuedPair? = decode(response)

    private fun decode(record: JSONObject): NativeCustomerIssuedPair? {
        if (record.has("verification_token")) return null
        val access = record.opt("access_token") as? String ?: return null
        val refresh = record.opt("refresh_token") as? String ?: return null
        val accessExpires = epoch(record.opt("access_expires_at")) ?: return null
        val deadline = epoch(record.opt("absolute_expires_at")) ?: return null
        val serverTime = epoch(record.opt("server_time")) ?: return null
        val pair = NativeCustomerPair.parse(access, refresh, accessExpires, deadline) ?: return null
        if (!pair.canAcceptIssuedAt(serverTime)) return null
        return NativeCustomerIssuedPair(pair, serverTime)
    }

    // JSONObject.optLong would coerce numeric strings and decimal input.
    private fun epoch(value: Any?): Long? = when (value) {
        is Int -> value.toLong()
        is Long -> value
        else -> null
    }
}
