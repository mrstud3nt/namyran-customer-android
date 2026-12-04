package ir.namyranservice.customer

import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

private val supportUtcFormat = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)
private val supportDisplayFormat = DateTimeFormatter.ofPattern("uuuu/MM/dd HH:mm", Locale.ROOT)

/** Core stores support message timestamps in UTC; invalid/missing values stay undisplayed. */
internal fun supportMessageLocalTime(value: String, zone: ZoneId = ZoneId.systemDefault()): String? = try {
    LocalDateTime.parse(value, supportUtcFormat).atOffset(ZoneOffset.UTC)
        .atZoneSameInstant(zone).format(supportDisplayFormat)
} catch (_: DateTimeException) {
    null
}
