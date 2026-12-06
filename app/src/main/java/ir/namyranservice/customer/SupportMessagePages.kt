package ir.namyranservice.customer

/** Merge a fetched page without discarding history already loaded by the user. */
internal fun <T> mergeSupportPages(existing: List<T>, incoming: List<T>, id: (T) -> Long): List<T> =
    (incoming + existing).distinctBy(id).sortedBy(id)
