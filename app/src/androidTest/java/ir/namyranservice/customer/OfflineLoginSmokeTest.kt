package ir.namyranservice.customer

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fresh, disconnected emulator only: no accounts, SMS, or live requests. */
@RunWith(AndroidJUnit4::class)
class OfflineLoginSmokeTest {
    @get:Rule val ui = createEmptyComposeRule()

    @Test fun googleFailureLeavesSmsLoginUsable() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val shell = instrumentation.uiAutomation
        fun getGlobalSetting(name: String): String =
            android.os.ParcelFileDescriptor.AutoCloseInputStream(
                shell.executeShellCommand("settings get global $name")
            ).bufferedReader().use { it.readText().trim() }

        assertEquals("Airplane mode required", "1", getGlobalSetting("airplane_mode_on"))
        assertEquals("Wi-Fi must be disabled", "0", getGlobalSetting("wifi_on"))
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            ui.onNodeWithText("شماره‌ام را به خاطر بسپار").assertDoesNotExist()
            ui.onNodeWithText("ورود با حساب Google").performScrollTo().performClick()
            ui.waitUntil(45_000) {
                ui.onAllNodesWithText("ورود با گوگل انجام نشد").fetchSemanticsNodes().isNotEmpty()
            }
            ui.onNodeWithText("بستن").performClick()
            ui.onNodeWithText("ورود با گوگل انجام نشد").assertDoesNotExist()
            ui.onNodeWithText("ورود با پیامک").performScrollTo().assertIsEnabled()
        } finally {
            scenario.close()
        }
    }
}
