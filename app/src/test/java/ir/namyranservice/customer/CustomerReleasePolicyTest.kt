package ir.namyranservice.customer

import org.junit.Assert.*
import org.junit.Test

class CustomerReleasePolicyTest {
    @Test fun acceptsOnlyNewValidRelease() {
        val hash = "a".repeat(64)
        assertTrue(CustomerReleasePolicy.valid(26,25,"2.0.0",hash,"https://namyranservice.ir/app.apk","namyranservice.ir"))
        assertFalse(CustomerReleasePolicy.valid(25,25,"2.0.0",hash,"https://namyranservice.ir/app.apk","namyranservice.ir"))
        assertFalse(CustomerReleasePolicy.valid(26,25,"2.0.0","bad","https://namyranservice.ir/app.apk","namyranservice.ir"))
    }
    @Test fun rejectsUntrustedUrls() {
        val host="namyranservice.ir"
        for (url in listOf("http://namyranservice.ir/app.apk", "https://namyranservice.ir.evil.example/app.apk", "https://evil.example/app.apk", "https://user@namyranservice.ir/app.apk", "https://namyranservice.ir/app.apk?redirect=x", "https://namyranservice.ir/app.zip")) {
            assertFalse(url, CustomerReleasePolicy.allowedUrl(url,host))
        }
    }
}
