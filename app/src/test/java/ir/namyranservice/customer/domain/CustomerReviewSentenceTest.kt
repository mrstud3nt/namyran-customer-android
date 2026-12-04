package ir.namyranservice.customer.domain
import org.junit.Assert.*
import org.junit.Test
class CustomerReviewSentenceTest {
    @Test fun installationSentenceUsesHumanReadableSelections(){
        val text=customerReviewSentence("نصب و راه‌اندازی","صوتی و تصویری","تلویزیون","ال‌جی","NU85","۷۵ اینچ","VIP",listOf("کابل‌کشی","کابل‌کشی"))
        assertTrue(text.contains("تلویزیون ال‌جی مدل NU85 ۷۵ اینچ با پکیج «VIP»"))
        assertTrue(text.endsWith("خدمات تکمیلی: کابل‌کشی"))
    }
    @Test fun missingOptionalDataIsNotInvented(){
        val text=customerReviewSentence("تعمیر","","تلویزیون","","","","",emptyList())
        assertEquals("شما تعمیر تلویزیون را انتخاب کرده‌اید.",text)
    }
}
