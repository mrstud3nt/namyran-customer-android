package ir.namyranservice.customer.domain
internal enum class TimelineState { COMPLETED, CURRENT, UPCOMING }
internal data class TimelineEntry(val id:String,val title:String,val done:Boolean,val active:Boolean,val time:String)
internal data class TimelineRow(val entry:TimelineEntry,val state:TimelineState)

internal fun displayTimeline(entries:List<TimelineEntry>, closed:Boolean):List<TimelineRow> {
    // Core can mark a confirmed milestone active while it waits for the next event.
    // The confirmation still counts as complete; do not infer an active future step.
    val current = if (closed) -1 else entries.indexOfLast { it.active && !it.done }
    return entries.mapIndexed { i,item ->
        TimelineRow(item,when {
            i==current -> TimelineState.CURRENT
            item.done -> TimelineState.COMPLETED
            else -> TimelineState.UPCOMING
        })
    }
}
