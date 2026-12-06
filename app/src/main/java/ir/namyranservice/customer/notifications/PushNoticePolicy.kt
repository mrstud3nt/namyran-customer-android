package ir.namyranservice.customer.notifications

/** Only a generic cue is shown; server-controlled text and links are never displayed. */
internal object PushNoticePolicy {
    fun notice(kind: String?): String? = when (kind) {
        "service_update" -> "برای مشاهده وضعیت درخواست وارد برنامه شوید."
        "support_update" -> "برای مشاهده پیام پشتیبانی وارد برنامه شوید."
        else -> null
    }
}
