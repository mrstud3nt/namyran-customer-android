package ir.namyranservice.customer

import org.junit.Assert.*
import org.junit.Test

class SupportMessagePagesTest {
    private data class Message(val id: Long, val text: String)

    @Test fun pollingNewestPageKeepsHistoryAndDoesNotDuplicateMessages() {
        val older = listOf(Message(1, "old"), Message(2, "old"))
        val newest = listOf(Message(2, "updated"), Message(3, "new"))
        assertEquals(listOf(Message(1, "old"), Message(2, "updated"), Message(3, "new")),
            mergeSupportPages(older, newest) { it.id })
    }

    @Test fun earlierPageIsInsertedBeforeTheCurrentPage() {
        val current = listOf(Message(4, "current"), Message(5, "current"))
        val earlier = listOf(Message(2, "earlier"), Message(3, "earlier"))
        assertEquals(listOf(2L, 3L, 4L, 5L), mergeSupportPages(current, earlier) { it.id }.map { it.id })
    }
}
