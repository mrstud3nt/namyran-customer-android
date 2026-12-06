package ir.namyranservice.customer.notifications

import org.junit.Assert.*
import org.junit.Test

class PushNoticePolicyTest {
    @Test fun supportsOnlyWhitelistedGenericNotices() {
        assertNotNull(PushNoticePolicy.notice("service_update"))
        assertNotNull(PushNoticePolicy.notice("support_update"))
        assertNull(PushNoticePolicy.notice(null))
        assertNull(PushNoticePolicy.notice("private_text"))
        assertNull(PushNoticePolicy.notice("https://example.invalid"))
        assertNull(PushNoticePolicy.notice("MISSION_UPDATE"))
    }
}
