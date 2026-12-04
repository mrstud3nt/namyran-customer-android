package ir.namyranservice.customer

import org.junit.Assert.*
import org.junit.Test

class CatalogSearchTextTest {
    @Test fun installationTelevisionMatchesServiceAndDevice() {
        val query = catalogSearchWords("نصب تلویزیون")
        val available = catalogSearchWords("نصب و راه‌اندازی") + catalogSearchWords("تلویزیون")
        assertTrue(catalogWordsMatch(query, available))
        assertFalse(catalogWordsMatch(catalogSearchWords("تعمیر تلویزیون"), available))
    }

    @Test fun normalizesArabicLettersMarksAndEnglishCase() {
        assertEquals(catalogSearchWords("کولر گازی"), catalogSearchWords("كولر گازي"))
        assertEquals(catalogSearchWords("Samsung TV"), catalogSearchWords("SAMSUNG tv"))
        assertEquals(catalogSearchWords("راهنما"), catalogSearchWords("رَاهنما"))
    }

    @Test fun zwnjAndWhitespaceBehaveTheSame() {
        assertEquals(catalogSearchWords("راه‌اندازی"), catalogSearchWords("راه اندازی"))
        assertFalse(catalogWordsMatch(emptySet(), catalogSearchWords("تلویزیون")))
    }
}
