package ir.namyranservice.customer.domain
import org.junit.Assert.*
import org.junit.Test
class DraftServicePointTest {
    @Test fun weakStaleAndInvalidFixesAreRejected(){
        assertNull(DraftServicePoint.fromFix(29.59,52.58,101f,100))
        assertNull(DraftServicePoint.fromFix(29.59,52.58,10f,30001))
        assertNull(DraftServicePoint.fromFix(100.0,52.58,20f,100))
        assertEquals(31,DraftServicePoint.fromFix(29.59,52.58,31.07551f,100)?.accuracyMeters)
        assertNull(DraftServicePoint.fromSearch(29.59,52.58)?.accuracyMeters)
    }
    @Test fun areaSuggestionUsesKnownWholeComponent(){
        assertEquals("قصر دشت",closestArea("شیراز، قصر دشت، خیابان نمونه",listOf("قصر دشت","ارم")))
        assertNull(closestArea("شیراز، خیابان ارم",listOf("ارم")))
        assertNull(closestArea("شیراز، ارم، قصر دشت",listOf("ارم","قصر دشت")))
    }
}
