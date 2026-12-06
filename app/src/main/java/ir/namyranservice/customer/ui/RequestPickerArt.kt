package ir.namyranservice.customer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ir.namyranservice.customer.R
import ir.namyranservice.customer.domain.RequestArtKind
import ir.namyranservice.customer.domain.deviceArtKind
import ir.namyranservice.customer.domain.groupArtKind

data class RequestPickerVisual(val artwork: Int, val description: String? = null)

private fun art(kind: RequestArtKind) = when(kind) {
    RequestArtKind.AV -> R.drawable.request_art_av
    RequestArtKind.WASH -> R.drawable.request_art_wash
    RequestArtKind.COLD -> R.drawable.request_art_cold
    RequestArtKind.COOK -> R.drawable.request_art_cook
    RequestArtKind.AIR -> R.drawable.request_art_air
    RequestArtKind.SMALL -> R.drawable.request_art_small
    RequestArtKind.TV -> R.drawable.request_art_tv
    RequestArtKind.DISPLAY -> R.drawable.request_art_display
    RequestArtKind.BAR -> R.drawable.request_art_bar
    RequestArtKind.CINEMA -> R.drawable.request_art_cinema
    RequestArtKind.SPEAKER -> R.drawable.request_art_speaker
}

internal fun groupPickerVisual(title: String): RequestPickerVisual? {
    val kind=groupArtKind(title) ?: return null
    val description=when(kind) {
        RequestArtKind.AV -> "تلویزیون، مانیتور، ساندبار و سیستم‌های صوتی"
        RequestArtKind.WASH -> "دستگاه‌های شست‌وشوی لباس و ظروف"
        RequestArtKind.COLD -> "انواع یخچال و فریزر خانگی"
        RequestArtKind.COOK -> "دستگاه‌های پخت‌وپز و گرم‌کردن غذا"
        RequestArtKind.AIR -> "دستگاه‌های سرمایشی، گرمایشی و تهویه"
        RequestArtKind.SMALL -> "دستگاه‌های کوچک آشپزخانه و نظافت"
        else -> return null
    }
    return RequestPickerVisual(art(kind),description)
}

internal fun devicePickerVisual(icon: String, title: String): RequestPickerVisual? =
    deviceArtKind(icon,title)?.let { RequestPickerVisual(art(it)) }

@Composable
internal fun RequestPickerArt(visual: RequestPickerVisual?, fallback: ImageVector, size: Dp) {
    if (visual != null) {
        Image(painterResource(visual.artwork),null,Modifier.size(size))
    } else {
        val scheme=MaterialTheme.colorScheme
        Surface(shape=RoundedCornerShape(13.dp),color=scheme.secondaryContainer) {
            Box(Modifier.size(size),contentAlignment=Alignment.Center) {
                Icon(fallback,null,tint=scheme.onSecondaryContainer,modifier=Modifier.size(21.dp))
            }
        }
    }
}
