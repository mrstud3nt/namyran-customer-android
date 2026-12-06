package ir.namyranservice.customer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ir.namyranservice.customer.data.MultipartBody
import ir.namyranservice.customer.domain.ServiceRecipientPolicy
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/** Real recipient form and review composables, only synthetic local values, no ViewModel or networking. */
@RunWith(AndroidJUnit4::class)
class OfflineRecipientSmokeTest {
    @get:Rule val ui = createComposeRule()

    @Test fun selfAndOtherFormReviewAndIntakeStaySeparate() {
        assertDisconnected()
        val ownerName = "صاحب حساب آزمایشی"
        val ownerMobile = "09120000000"
        val recipientName = "دریافت‌کننده آزمایشی"
        val recipientMobile = "09120000001"
        val feature = mutableStateOf(false)
        val other = mutableStateOf(false)
        val name = mutableStateOf("")
        val mobile = mutableStateOf("")
        val reviewing = mutableStateOf(false)
        val savedLabel = mutableStateOf("")
        ui.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (reviewing.value) {
                            ServiceRecipientReview(other.value, ownerName, ownerMobile, name.value, mobile.value, true) {
                                reviewing.value = false
                            }
                        } else {
                            ServiceRecipientForm(feature.value, other.value, false, name.value, mobile.value,
                                { other.value = it }, { name.value = it }, { mobile.value = ServiceRecipientPolicy.displayMobile(it) })
                            ServiceAccountAddressSave(other.value, locationConfirmed = true, validAddress = true,
                                busy = false, onSave = { savedLabel.value = it })
                        }
                    }
                }
            }
        }

        ui.onNodeWithTag("recipient-mode-other").assertDoesNotExist()
        val closed = ownerPayload(ownerName, ownerMobile)
        assertFalse(CustomerRecipientContract.attach(closed, true, false, recipientName, recipientMobile))
        assertFalse(closed.has("service_recipient"))

        ui.runOnIdle { feature.value = true }
        ui.onNodeWithTag("recipient-mode-self").performScrollTo().assertIsSelected()
        ui.onNodeWithTag("recipient-name").assertDoesNotExist()
        ui.onNodeWithTag("recipient-account-save-address").performScrollTo().assertIsEnabled().performClick()
        ui.runOnIdle { assertEquals("home", savedLabel.value); savedLabel.value = "" }
        val self = ownerPayload(ownerName, ownerMobile)
        assertTrue(CustomerRecipientContract.attach(self, false, true, "", ""))
        assertFalse(self.has("service_recipient"))
        ui.runOnIdle { reviewing.value = true }
        reviewContains("recipient-review-contact", ownerName, ownerMobile)
        ui.onNodeWithTag("recipient-review-owner").assertDoesNotExist()
        ui.runOnIdle { reviewing.value = false }

        ui.onNodeWithTag("recipient-mode-other").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithTag("recipient-name").performScrollTo().performTextReplacement(recipientName)
        ui.onNodeWithTag("recipient-mobile").performScrollTo().performTextReplacement("۰۹۱۲۰۰۰۰۰۰۱")
        ui.onNodeWithTag("recipient-account-save-address").assertDoesNotExist()

        val payload = ownerPayload(ownerName, ownerMobile)
        ui.runOnIdle {
            assertEquals(recipientName, name.value)
            assertEquals(recipientMobile, mobile.value)
            assertEquals("", savedLabel.value)
            assertTrue(CustomerRecipientContract.attach(payload, other.value, feature.value, name.value, mobile.value))
            reviewing.value = true
        }
        reviewContains("recipient-review-contact", recipientName, recipientMobile)
        reviewContains("recipient-review-owner", ownerName, ownerMobile)
        assertEquals(ownerName, payload.getString("customer_name"))
        assertEquals(ownerMobile, payload.getString("mobile"))
        val recipient = payload.getJSONObject("service_recipient")
        assertEquals(setOf("mode", "name", "mobile"), recipient.keys().asSequence().toSet())
        assertEquals("other", recipient.getString("mode"))
        assertEquals(recipientName, recipient.getString("name"))
        assertEquals(recipientMobile, recipient.getString("mobile"))
        assertEquals(recipientMobile, JSONObject(payload.toString()).getJSONObject("service_recipient").getString("mobile"))
        val wire = multipart(payload)
        val multipartField = JSONObject(wire.substringAfter("name=\"service_recipient\"\r\n\r\n").substringBefore("\r\n--"))
        assertEquals(recipientName, multipartField.getString("name"))
        assertEquals(recipientMobile, multipartField.getString("mobile"))
        assertTrue(wire.contains("name=\"mobile\"\r\n\r\n$ownerMobile\r\n"))

        val draft = CustomerRecipientContract.draftLocation(
            JSONObject().put("owner_mobile", ownerMobile).put("name", ownerName)
                .put("service_recipient", recipient),
            privateLocation = true, city = "test-city", area = "test-area", address = "synthetic-address",
            latitude = "1.25", longitude = "2.50", accuracy = "3.50",
        )
        assertFalse(draft.has("service_recipient"))
        assertEquals(ownerMobile, draft.getString("owner_mobile"))
        assertEquals(ownerName, draft.getString("name"))
        for (key in listOf("city", "area", "address", "latitude", "longitude", "accuracy")) {
            assertEquals("$key must not be stored for another recipient", "", draft.getString(key))
        }
        assertFalse(CustomerRecipientContract.canSaveAddress(true))

        ui.runOnIdle { reviewing.value = false }
        ui.onNodeWithTag("recipient-mode-self").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithTag("recipient-name").assertDoesNotExist()
        ui.onNodeWithTag("recipient-account-save-address").performScrollTo().assertIsEnabled()
        assertTrue(CustomerRecipientContract.attach(payload, false, true, recipientName, recipientMobile))
        assertFalse(payload.has("service_recipient"))
        assertFalse(multipart(payload).contains("name=\"service_recipient\""))
        assertEquals(ownerMobile, payload.getString("mobile"))
    }

    private fun reviewContains(tag: String, name: String, mobile: String) {
        ui.onNode(hasText("$name\n$mobile") and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed()
    }

    private fun ownerPayload(name: String, mobile: String) =
        JSONObject().put("customer_name", name).put("mobile", mobile).put("address", "synthetic-address")

    @Test fun confirmedServiceCityIsSeparateFromAddressInJsonAndMultipart() {
        val payload = JSONObject().put("address", "synthetic-address")
            .putConfirmedServiceCity("shiraz")
        val decoded = JSONObject(payload.toString())
        assertEquals("shiraz", decoded.getString("service_city"))
        assertEquals("synthetic-address", decoded.getString("address"))
        val wire = multipart(payload)
        assertTrue(wire.contains("name=\"service_city\"\r\n\r\nshiraz\r\n"))
    }

    private fun multipart(payload: JSONObject): String {
        val fields = payload.keys().asSequence().map { key -> key to payload.get(key).toString() }.toList()
        val syntheticBytes = byteArrayOf(1, 2, 3)
        val sample = MultipartBody("NamyranOfflineRecipient", fields,
            listOf(MultipartBody.Part("image-1.png", "image/png", syntheticBytes.size.toLong()) { syntheticBytes }))
        val output = ByteArrayOutputStream()
        sample.writeTo(output)
        assertEquals(sample.contentLength, output.size().toLong())
        return output.toString(Charsets.UTF_8.name())
    }

    private fun assertDisconnected() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        fun shell(command: String): String =
            android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
                .bufferedReader().use { it.readText().trim() }
        assertEquals("1", shell("settings get global airplane_mode_on"))
        assertEquals("Wifi is disabled", shell("cmd wifi status").lineSequence().first())
        assertEquals(listOf("Active default network: none"),
            shell("dumpsys connectivity").lineSequence().map(String::trim)
                .filter { it.startsWith("Active default network: ") }.toList())
    }
}
