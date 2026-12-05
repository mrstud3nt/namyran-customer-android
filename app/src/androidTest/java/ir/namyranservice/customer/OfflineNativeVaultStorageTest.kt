package ir.namyranservice.customer

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ir.namyranservice.customer.data.EncryptedNativeCustomerVault
import ir.namyranservice.customer.data.NativeCustomerPair
import ir.namyranservice.customer.data.NativeCustomerSessionRecord
import ir.namyranservice.customer.data.NativeCustomerSessionWire
import org.json.JSONObject
import ir.namyranservice.customer.data.SecureStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Disposable disconnected emulator. No app activity, account, credential exchange, or network. */
@RunWith(AndroidJUnit4::class)
class OfflineNativeVaultStorageTest {
    @Test fun encryptedPairRestoresAndClearsAsOneRecord() {
        assertDisconnected()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = "09120000000"
        val id = "a".repeat(32)
        val access = "nsca1.$id.${"b".repeat(64)}"
        val refresh = "nscr1.$id.${"c".repeat(64)}"
        val pair = requireNotNull(NativeCustomerPair.parse(access, refresh, 1_800_000_100, 1_830_000_000))
        val vault = EncryptedNativeCustomerVault(SecureStore(context))
        val prefs = context.getSharedPreferences("customer_private", Context.MODE_PRIVATE)
        val slot = "native_customer_session_v1"
        try {
            vault.replace(NativeCustomerSessionRecord(owner, pair))
            val ciphertext = requireNotNull(prefs.getString(slot, null))
            assertTrue(ciphertext.isNotBlank())
            assertFalse(ciphertext.contains(owner))
            assertFalse(ciphertext.contains(access))
            assertFalse(ciphertext.contains(refresh))
            val loaded = requireNotNull(EncryptedNativeCustomerVault(SecureStore(context)).load())
            assertEquals(owner, loaded.owner)
            assertEquals(access, loaded.pair.accessToken)
            assertEquals(refresh, loaded.pair.refreshToken)
            assertEquals(pair.accessExpiresAt, loaded.pair.accessExpiresAt)
            assertEquals(pair.absoluteExpiresAt, loaded.pair.absoluteExpiresAt)
        } finally {
            vault.replace(null)
        }
        assertFalse(prefs.contains(slot))
        assertNull(EncryptedNativeCustomerVault(SecureStore(context)).load())
    }
    @Test fun strictServerTimeParsesNestedOtpAndDirectRefreshOnly() {
        assertDisconnected()
        val id = "a".repeat(32)
        val now = 1_800_000_000L
        val deadline = now + NativeCustomerPair.CUSTOMER_ABSOLUTE_SECONDS
        fun pair(at: Long = now) = JSONObject()
            .put("access_token", "nsca1.$id.${"b".repeat(64)}")
            .put("refresh_token", "nscr1.$id.${"c".repeat(64)}")
            .put("access_expires_at", at + NativeCustomerPair.ACCESS_MAX_SECONDS)
            .put("absolute_expires_at", deadline).put("server_time", at)
        fun otp(wire: JSONObject) = JSONObject().put("success", true)
            .put("purpose", "customer_service").put("native_session", wire)

        val issued = requireNotNull(NativeCustomerSessionWire.issuedByOtp(otp(JSONObject(pair().toString()))))
        assertEquals(now, issued.serverEpochSeconds)
        assertEquals(deadline, issued.pair.absoluteExpiresAt)
        val refreshed = requireNotNull(NativeCustomerSessionWire.refreshed(pair(now + 20)))
        assertEquals(now + 20, refreshed.serverEpochSeconds)
        assertEquals(deadline, refreshed.pair.absoluteExpiresAt)
        assertNull(NativeCustomerSessionWire.issuedByOtp(pair()))
        assertNull(NativeCustomerSessionWire.refreshed(otp(pair())))
        assertNull(NativeCustomerSessionWire.issuedByOtp(otp(pair()).put("success", "true")))
        assertNull(NativeCustomerSessionWire.issuedByOtp(otp(pair()).put("purpose", "technician")))
        assertNull(NativeCustomerSessionWire.issuedByOtp(otp(pair()).put("verification_token", "synthetic-legacy")))
        assertNull(NativeCustomerSessionWire.refreshed(pair().put("server_time", now.toString())))
        assertNull(NativeCustomerSessionWire.refreshed(pair().put("server_time", now.toDouble())))
        assertNull(NativeCustomerSessionWire.refreshed(pair().put("server_time", 0)))
        val missing = pair().apply { remove("server_time") }
        assertNull(NativeCustomerSessionWire.issuedByOtp(otp(missing)))
    }

    private fun assertDisconnected() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        fun shell(command: String): String = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(command)
        ).bufferedReader().use { it.readText().trim() }
        assertEquals("1", shell("settings get global airplane_mode_on"))
        assertEquals("Wifi is disabled", shell("cmd wifi status").lineSequence().first())
        assertEquals(listOf("Active default network: none"), shell("dumpsys connectivity").lineSequence()
            .map(String::trim).filter { it.startsWith("Active default network: ") }.toList())
    }

}
