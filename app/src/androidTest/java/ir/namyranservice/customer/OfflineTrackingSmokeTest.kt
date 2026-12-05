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
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicBoolean

/** Renders the actual tracking screen body with fabricated, entirely local data. */
@RunWith(AndroidJUnit4::class)
class OfflineTrackingSmokeTest {
    @get:Rule val ui = createComposeRule()

    @Test fun trackingShowsVerifiedStatusesAndHandlesCancellation() {
        val current = mutableStateOf(fixture("awaiting_technician_response"))
        val returned = AtomicBoolean(false)
        ui.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        TrackingContent(current.value, onBack = { returned.set(true) })
                    }
                }
            }
        }

        fun step(id: String, state: String) {
            ui.onNode(hasText(state) and hasAnyAncestor(hasTestTag("tracking-step-$id")),
                useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }

        step("registered", "انجام شد")
        step("technician", "مرحلهٔ فعلی")
        step("work", "در انتظار")
        ui.onNodeWithText("۱۰:۲۰").assertDoesNotExist()

        ui.runOnIdle { current.value = fixture("in_progress") }
        step("technician", "انجام شد")
        step("work", "انجام شد")
        step("end", "در انتظار")
        ui.onNodeWithText("۱۰:۲۰").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("۱۱:۰۰").assertDoesNotExist()

        ui.runOnIdle { current.value = fixture("cancelled") }
        step("end", "انجام نشده")
        ui.onNodeWithText("مرحلهٔ فعلی").assertDoesNotExist()
        ui.onNodeWithText("بازگشت به درخواست‌ها").performScrollTo().performClick()
        assertTrue(returned.get())
    }

    private fun fixture(status: String): JSONObject {
        val started = status == "in_progress" || status == "cancelled"
        val rows = JSONArray()
            .put(row("registered", "ثبت درخواست", done = true, active = true))
            .put(row("technician", "تخصیص تکنسین", done = started, active = true))
            .put(row("work", "شروع کار", done = started, active = status == "in_progress"))
            .put(row("end", "پایان کار", done = false, active = false))
        return JSONObject()
            .put("tracking_code", "OFFLINE-FIXTURE")
            .put("status", status)
            .put("created_at_jalali", "۱۰:۰۰")
            .put("workflow", rows)
            .put("work", if (started) JSONObject().put("started_at_label", "۱۰:۲۰") else JSONObject())
    }

    private fun row(id: String, label: String, done: Boolean, active: Boolean) =
        JSONObject().put("id", id).put("label", label).put("done", done).put("active", active)
}
