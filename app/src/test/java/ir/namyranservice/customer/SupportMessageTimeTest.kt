package ir.namyranservice.customer

import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class SupportMessageTimeTest {
    @Test fun convertsServerUtcToLocalTimeIncludingHalfHourZones() {
        assertEquals("2026/01/01 03:30", supportMessageLocalTime("2026-01-01 00:00:00", ZoneId.of("Asia/Tehran")))
        assertEquals("2026/01/01 01:00", supportMessageLocalTime("2026-01-01 00:00:00", ZoneId.of("Europe/Berlin")))
    }

    @Test fun doesNotInventTimesForMissingOrInvalidInput() {
        assertNull(supportMessageLocalTime("", ZoneId.of("UTC")))
        assertNull(supportMessageLocalTime("2026-02-30 12:00:00", ZoneId.of("UTC")))
    }
}
