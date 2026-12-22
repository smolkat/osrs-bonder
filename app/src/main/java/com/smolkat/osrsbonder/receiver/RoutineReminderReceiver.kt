package com.smolkat.osrsbonder.receiver

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.smolkat.osrsbonder.MainActivity
import com.smolkat.osrsbonder.R

class RoutineReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
        }

        val id = intent.getIntExtra(EXTRA_NOTIF_ID, 1)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "OSRS Bonder"
        val text = intent.getStringExtra(EXTRA_TEXT) ?: "A quick bond routine is ready when you have a free minute."

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(nm)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingOpen = PendingIntent.getActivity(context, id, openIntent, piFlags)

        val notif = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bond)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pendingOpen)
            .build()

        nm.notify(BASE_ID + (id and 0x0FFF), notif)
    }

    companion object {
        const val CHANNEL_ID = "bonder_gentle_reminders"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_TEXT = "extra_text"
        private const val BASE_ID = 5200

        fun ensureChannel(nm: NotificationManager) {
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Gentle Bond Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Quiet-hours-safe alerts when routines or 4h GE limits are ready"
                }
                nm.createNotificationChannel(ch)
            }
        }
    }
}
