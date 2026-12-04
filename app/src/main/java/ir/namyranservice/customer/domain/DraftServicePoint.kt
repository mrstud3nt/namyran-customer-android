package ir.namyranservice.customer.domain

import kotlin.math.roundToInt

internal data class DraftServicePoint private constructor(
    val latitude:Double, val longitude:Double, val accuracyMeters:Int?
) {
    companion object {
        fun fromFix(latitude:Double, longitude:Double, accuracy:Float, ageMillis:Long):DraftServicePoint? {
            if(!accuracy.isFinite() || accuracy <= 0f || accuracy > 100f || ageMillis !in 0L..30_000L) return null
            return fromCoordinates(latitude,longitude,accuracy.roundToInt().coerceAtLeast(1))
        }
        fun fromSearch(latitude:Double,longitude:Double):DraftServicePoint? = fromCoordinates(latitude,longitude,null)
        private fun fromCoordinates(latitude:Double,longitude:Double,accuracy:Int?):DraftServicePoint? =
            if(latitude in -90.0..90.0 && longitude in -180.0..180.0 && (latitude!=0.0||longitude!=0.0))
                DraftServicePoint(latitude,longitude,accuracy) else null
    }
}
internal fun locationKey(value:String):String= value.replace('ي','ی').replace('ك','ک')
    .replace('\u200C',' ').trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+")," ")

internal fun closestArea(suggestedAddress:String, titles:List<String>):String? {
    val parts=suggestedAddress.split('،',',').map(::locationKey).toSet()
    val matches=titles.distinct().filter { locationKey(it) in parts }
    return matches.singleOrNull()
}
