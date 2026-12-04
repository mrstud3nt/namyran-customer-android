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
    @Test fun cancelledRequestDoesNotMarkNewStagesComplete(){
        assertEquals(listOf(TimelineState.COMPLETED,TimelineState.UPCOMING,TimelineState.UPCOMING),
            displayTimeline(entries,true).map{it.state})
    }
}
