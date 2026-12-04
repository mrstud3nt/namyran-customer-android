package ir.namyranservice.customer.domain
internal enum class TimelineState { COMPLETED, CURRENT, UPCOMING }
internal data class TimelineEntry(val id:String,val title:String,val done:Boolean,val active:Boolean,val time:String)
internal data class TimelineRow(val entry:TimelineEntry,val state:TimelineState)

internal fun displayTimeline(entries:List<TimelineEntry>, closed:Boolean):List<TimelineRow> {
    val current=if(closed)-1 else entries.indexOfLast { it.active && !it.done }
        .takeIf{it>=0} ?: entries.indexOfLast { it.active }
    return entries.mapIndexed { i,item ->
        TimelineRow(item,when {
            i==current -> TimelineState.CURRENT
            item.done -> TimelineState.COMPLETED
            else -> TimelineState.UPCOMING
        })
    }
}
