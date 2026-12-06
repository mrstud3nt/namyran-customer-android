package ir.namyranservice.customer

import java.util.Locale

/** Normalize spelling variants without replacing or inventing Core catalog data. */
internal fun catalogSearchWords(text: String): Set<String> = text
    .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
    .replace('\u200C', ' ').replace('\u200D', ' ')
    .replace(Regex("\\p{M}+"), "")
    .lowercase(Locale.ROOT)
    .split(Regex("[^\\p{L}\\p{N}]+"))
    .filter { it.isNotBlank() }
    .toSet()

internal fun catalogWordsMatch(query: Set<String>, candidate: Set<String>): Boolean =
    query.isNotEmpty() && query.all { word -> candidate.any { it.startsWith(word) } }
