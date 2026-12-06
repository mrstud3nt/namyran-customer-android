package ir.namyranservice.customer.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import ir.namyranservice.customer.MainActivity

/**
 * Disabled in the manifest until device ownership, opt-in and server delivery are ready.
 * This receiver never displays remote text, URLs, account identifiers or a token.
 */
internal class SafeFirebaseMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val text = PushNoticePolicy.notice(message.data["kind"]) ?: return
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (!manager.areNotificationsEnabled()) return
        val channel = "namyran_updates"
        manager.createNotificationChannel(NotificationChannel(channel, "اطلاع‌رسانی خدمات", NotificationManager.IMPORTANCE_DEFAULT))
        if (manager.getNotificationChannel(channel).importance == NotificationManager.IMPORTANCE_NONE) return
        val intent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(if (message.data["kind"] == "service_update") 1701 else 1702, Notification.Builder(this, channel)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("نامیران سرویس")
            .setContentText(text)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build())
    }
}
