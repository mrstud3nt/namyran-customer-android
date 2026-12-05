package ir.namyranservice.customer.data

import org.json.JSONObject

/** New private slot; does not read or modify the legacy customer session or auth cookie. */
internal class EncryptedNativeCustomerVault(private val secureStore: SecureStore) : NativeCustomerVault {
    private val key = "native_customer_session_v1"

    override fun load(): NativeCustomerSessionRecord? {
        val record = secureStore.read(key) ?: return null
        if (record.opt("schema") != 1) return null
        val owner = record.opt("owner") as? String ?: return null
        if (!NativeCustomerSessionRecord.validOwner(owner)) return null
        val access = record.opt("access_token") as? String ?: return null
        val refresh = record.opt("refresh_token") as? String ?: return null
        val accessExpiresAt = epoch(record.opt("access_expires_at")) ?: return null
        val absoluteExpiresAt = epoch(record.opt("absolute_expires_at")) ?: return null
        val pair = NativeCustomerPair.parse(access, refresh, accessExpiresAt, absoluteExpiresAt) ?: return null
        return NativeCustomerSessionRecord(owner, pair)
    }

    override fun replace(record: NativeCustomerSessionRecord?) {
        secureStore.write(key, record?.let {
            check(NativeCustomerSessionRecord.validOwner(it.owner))
            JSONObject().put("schema", 1).put("owner", it.owner)
                .put("access_token", it.pair.accessToken).put("refresh_token", it.pair.refreshToken)
                .put("access_expires_at", it.pair.accessExpiresAt).put("absolute_expires_at", it.pair.absoluteExpiresAt)
        })
    }

    private fun epoch(value: Any?): Long? = when (value) {
        is Int -> value.toLong()
        is Long -> value
        else -> null
    }
}
