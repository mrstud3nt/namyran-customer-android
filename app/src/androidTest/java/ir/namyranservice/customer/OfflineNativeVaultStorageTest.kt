package ir.namyranservice.customer

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ir.namyranservice.customer.data.EncryptedNativeCustomerVault
import ir.namyranservice.customer.data.NativeCustomerPair
import ir.namyranservice.customer.data.NativeCustomerSessionRecord
import ir.namyranservice.customer.data.SecureStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Disposable disconnected emulator. No app activity, account, credential exchange, or network. */
@RunWith(AndroidJUnit4::class)
class OfflineNativeVaultStorageTest {
    @Test fun encryptedPairRestoresAndClearsAsOneRecord() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        fun shell(command: String): String = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(command)
        ).bufferedReader().use { it.readText().trim() }
        assertEquals("1", shell("settings get global airplane_mode_on"))
        assertEquals("Wifi is disabled", shell("cmd wifi status").lineSequence().first())
        assertEquals(listOf("Active default network: none"), shell("dumpsys connectivity").lineSequence()
            .map(String::trim).filter { it.startsWith("Active default network: ") }.toList())

        val context = instrumentation.targetContext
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
}
