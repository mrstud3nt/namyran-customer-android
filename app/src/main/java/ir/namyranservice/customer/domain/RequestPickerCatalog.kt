package ir.namyranservice.customer.domain

import java.util.Locale

internal enum class RequestArtKind { AV, WASH, COLD, COOK, AIR, SMALL, TV, DISPLAY, BAR, CINEMA, SPEAKER }

private fun catalogText(s: String) = s.lowercase(Locale.ROOT).replace('ي','ی')
    .replace('ك','ک').replace('ى','ی')
    .map { c -> when(c) {
        in '۰'..'۹' -> ('0'.code+c.code-'۰'.code).toChar()
        in '٠'..'٩' -> ('0'.code+c.code-'٠'.code).toChar()
        else -> c
    }}.filter(Char::isLetterOrDigit).joinToString("")

internal fun groupArtKind(title: String): RequestArtKind? = with(catalogText(title)) {
    when {
        contains("صوتیوتصویری") || this in setOf("صوتیتصویری","av") -> RequestArtKind.AV
        contains("شستوشو") || contains("شستشو") || this=="wash" -> RequestArtKind.WASH
        contains("یخچال") || contains("فریزر") -> RequestArtKind.COLD
        contains("پختوپز") || this=="پختپز" -> RequestArtKind.COOK
        contains("سرمایش") || contains("گرمایش") || contains("تهویه") -> RequestArtKind.AIR
        contains("لوازمخانگیکوچک") -> RequestArtKind.SMALL
        else -> null
    }
}

internal fun deviceArtKind(icon: String, title: String): RequestArtKind? {
    val label=catalogText(title)
    val key=catalogText(icon)
    return when {
        label.contains("ساندبار") || key=="soundbar" -> RequestArtKind.BAR
        label.contains("سینمایخانگی") || key in setOf("hometheater","homecinema") -> RequestArtKind.CINEMA
        label.contains("مانیتور") || key=="monitor" -> RequestArtKind.DISPLAY
        label.contains("اسپیکر") || label.contains("بلندگو") || key=="speaker" -> RequestArtKind.SPEAKER
        label.contains("تلویزیون") || key in setOf("television","tv") -> RequestArtKind.TV
        label.contains("لباسشویی") || label.contains("ظرفشویی") || key in setOf("washer","washingmachine","dishwasher") -> RequestArtKind.WASH
        label.contains("یخچال") || label.contains("فریزر") || key in setOf("fridge","freezer","refrigerator") -> RequestArtKind.COLD
        label.contains("کولر") || label.contains("اسپلیت") || key in setOf("airconditioner","split") -> RequestArtKind.AIR
        label.contains("اجاق") || label.contains("مایکرو") || key in setOf("oven","stove","microwave") -> RequestArtKind.COOK
        label.contains("جارو") || label.contains("غذاساز") || key in setOf("vacuum","smallappliance") -> RequestArtKind.SMALL
        else -> null
    }
}

private val brandAliases = listOf(
    listOf("ال‌جی","LG"), listOf("سامسونگ","Samsung"), listOf("سونی","Sony"),
    listOf("شیائومی","Xiaomi"), listOf("دوو","Daewoo"),
    listOf("ایکس‌ویژن","X.Vision","XVision"), listOf("جی‌پلاس","GPlus","G Plus"),
    listOf("تی‌سی‌ال","TCL"), listOf("هایسنس","Hisense")
).map { labels -> labels.map(::catalogText).toSet() }

internal fun matchesRequestPicker(title: String, query: String, brands: Boolean): Boolean {
    val wanted=catalogText(query)
    if(wanted.isBlank()) return true
    val current=catalogText(title)
    return wanted in current || (brands && brandAliases.any { current in it && it.any { alias -> wanted in alias } })
}
