package ir.namyranservice.customer.domain
import org.junit.Assert.*
import org.junit.Test
class RequestTimelineTest {
    private val entries=listOf(TimelineEntry("registered","registered",true,true,""),
        TimelineEntry("technician","assignment",false,true,""),TimelineEntry("route","enroute",false,false,""))
    @Test fun neverTicksAnUnconfirmedAssignment(){
        assertEquals(listOf(TimelineState.COMPLETED,TimelineState.CURRENT,TimelineState.UPCOMING),
            displayTimeline(entries,false).map{it.state})
    }
    @Test fun confirmedActiveMilestoneStaysCompletedWhileWaitingForNextEvent(){
        val confirmed = listOf(
            TimelineEntry("registered", "registered", true, false, "10:00"),
            TimelineEntry("technician", "assignment", true, true, "10:10"),
            TimelineEntry("route", "enroute", false, false, "")
        )
        val timeline = displayTimeline(confirmed, false)
        assertEquals(listOf(TimelineState.COMPLETED, TimelineState.COMPLETED, TimelineState.UPCOMING),
            timeline.map { it.state })
        assertEquals("10:10", timeline[1].entry.time)
    }
    @Test fun newPendingRequestStillShowsRegistrationAsCompleted(){
        assertEquals(listOf(TimelineState.COMPLETED, TimelineState.UPCOMING),
            displayTimeline(listOf(entries[0], entries[1].copy(active = false)), false).map { it.state })
    }
    @Test fun cancelledRequestDoesNotMarkNewStagesComplete(){
        assertEquals(listOf(TimelineState.COMPLETED,TimelineState.UPCOMING,TimelineState.UPCOMING),
            displayTimeline(entries,true).map{it.state})
    }
}
