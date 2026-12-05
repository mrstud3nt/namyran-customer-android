package ir.namyranservice.customer

import org.junit.Assert.*
import org.junit.Test

class PartnerContactPolicyTest {
    @Test fun allowsOnlyValidPhone() {
        assertEquals("09120000011", PartnerContactPolicy.phone("09120000011"))
        assertNull(PartnerContactPolicy.phone("tel:09120000011"))
        assertNull(PartnerContactPolicy.phone(""))
    }
    @Test fun acceptsValidMapCoordinatesAndRejectsMalformedValues() {
        assertNotNull(PartnerContactPolicy.coordinates(29.61, 52.53))
        assertNull(PartnerContactPolicy.coordinates(Double.NaN, 52.53))
        assertNull(PartnerContactPolicy.coordinates(91.0, 52.53))
        assertNull(PartnerContactPolicy.coordinates(29.61, -181.0))
    }
}
