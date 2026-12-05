package ir.namyranservice.customer

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineCostReviewSmokeTest {
    @get:Rule val ui = createComposeRule()
    @Test fun requiresExplicitConfirmationAndBuildsOnlyBoundDecision() {
        val config=JSONObject("""{"customerMobile":{"features":{"versioned_cost_decision":true}}}""")
        val track=JSONObject("""{"tracking_session_token":"fixture-session","customer_action_tokens":{"/namyran-service/v1/cost/decision":"fixture-action"},"request":{"customer_authenticated":true,"status":"in_progress","cost":{"id":81,"total_label":"۲۵۰ تومان","status":"approved","can_decide":true}}}""")
        assertNull(trackingEstimate(null,track))
        val quote=checkNotNull(trackingEstimate(config,track))
        var actions=0
        var sent:JSONObject?=null
        ui.setContent { MaterialTheme { EstimateReviewCard(quote,false) { approve,note ->
            actions++
            sent=estimateDecisionPayload(track,quote.id,approve,note,"fixture-client","fixture-owner")
        } } }
        ui.onNodeWithText("مبلغ اعلام‌شده: ۲۵۰ تومان").assertExists()
        ui.onNodeWithText("بررسی برای تأیید").performClick()
        ui.onNodeWithText("انصراف").performClick()
        ui.runOnIdle { assertEquals(0,actions) }
        ui.onNodeWithText("بررسی برای تأیید").performClick()
        ui.onNodeWithText("تأیید همین مبلغ").performClick()
        ui.runOnIdle {
            assertEquals(1,actions)
            val body=checkNotNull(sent)
            assertEquals(81L,body.getLong("estimate_id"))
            assertEquals("approve",body.getString("decision"))
            assertEquals("fixture-owner",body.getString("verification_token"))
            assertEquals("fixture-action",body.getString("action_token"))
            assertFalse(body.has("payment_method"))
        }
        assertNull(estimateDecisionPayload(track,quote.id,false,"a","fixture-client","fixture-owner"))
    }
}
