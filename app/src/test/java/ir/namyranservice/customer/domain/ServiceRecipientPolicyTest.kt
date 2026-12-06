package ir.namyranservice.customer.domain

import org.junit.Assert.*
import org.junit.Test

class ServiceRecipientPolicyTest {
    @Test fun flagMustBeExplicitBoolean() {
        assertTrue(ServiceRecipientPolicy.enabled(true))
        assertFalse(ServiceRecipientPolicy.enabled(false))
        assertFalse(ServiceRecipientPolicy.enabled(null))
        assertFalse(ServiceRecipientPolicy.enabled("true"))
        assertFalse(ServiceRecipientPolicy.enabled(1))
    }

    @Test fun contactNormalizesPersianAndArabicDigitsWithoutOwnerFields() {
        val name = "سارا نمونه"
        val phone = "09120000000"
        val expected = mapOf("mode" to "other", "name" to name, "mobile" to phone)
        val contact = ServiceRecipientPolicy.contact("  $name  ", " ۰۹۱۲۰۰۰۰۰۰۰ ")!!
        assertEquals(expected, contact.requestFields())
        assertEquals(expected, ServiceRecipientPolicy.contact(name, "٠٩١٢٠٠٠٠٠٠٠")!!.requestFields())
        assertFalse(contact.toString().contains(name))
        assertFalse(contact.toString().contains(phone))
    }

    @Test fun rejectsIncompleteAndAmbiguousContact() {
        for (number in listOf("", "0912000000", "091200000000", "02120000000",
            "+989120000000", "0912-0000000", "0912 0000000", "09120000000 x9")) {
            assertNull(ServiceRecipientPolicy.contact("سارا نمونه", number))
        }
        for (name in listOf("", "a", "123", "سارا نمونه42", "سارا<نمونه>", "ن\nام آزمون", "a\u202Eb", "س".repeat(101))) {
            assertNull(ServiceRecipientPolicy.contact(name, "09120000000"))
        }
        assertNotNull(ServiceRecipientPolicy.contact("سارا نمونه‌پور", "09120000000"))
        assertNotNull(ServiceRecipientPolicy.contact("آر", "09120000000"))
        assertNotNull(ServiceRecipientPolicy.contact("Anne-Marie O’Connor", "09120000000"))
        assertEquals(100, ServiceRecipientPolicy.displayName("س".repeat(101)).length)
    }
}
