package com.example.alarmapp

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import android.util.Log

class MedicationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pillId = intent.getStringExtra("PILL_ID") ?: return
        val pillName = intent.getStringExtra("PILL_NAME") ?: "약"
        val timeStr = intent.getStringExtra("TIME_STR") ?: return

        val titleText = "💊 약 복용 시간: $pillName"
        val message = "$timeStr 복용 알람입니다.\n알람을 멈추면 복용 완료로 처리됩니다."
        
        showNotification(context, pillId, timeStr, titleText, message)
        
        val serviceIntent = Intent(context, MedicationSoundService::class.java).apply {
            putExtra("PILL_ID", pillId)
            putExtra("TIME_STR", timeStr)
        }
        context.startService(serviceIntent)
        
        // Broadcast for UI popup
        val popupIntent = Intent("com.example.alarmapp.MED_ALARM_TRIGGERED").apply {
            putExtra("PILL_ID", pillId)
            putExtra("PILL_NAME", pillName)
            putExtra("TIME_STR", timeStr)
        }
        context.sendBroadcast(popupIntent)
        
        // Reschedule exact alarm for the next day
        rescheduleNextDay(context, pillId, pillName, timeStr)
    }

    private fun rescheduleNextDay(context: Context, pillId: String, pillName: String, timeStr: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val parts = timeStr.split(":")
        if (parts.size == 2) {
            val hour = parts[0].toIntOrNull() ?: 0
            val min = parts[1].toIntOrNull() ?: 0
            
            val calendar = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, hour)
                set(java.util.Calendar.MINUTE, min)
                set(java.util.Calendar.SECOND, 0)
                add(java.util.Calendar.DAY_OF_MONTH, 1)
            }
            
            val intent = Intent(context, MedicationReceiver::class.java).apply {
                putExtra("PILL_ID", pillId)
                putExtra("PILL_NAME", pillName)
                putExtra("TIME_STR", timeStr)
            }
            
            val pendingIntent = PendingIntent.getBroadcast(
                context, (pillId.hashCode() + timeStr.hashCode()), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent)
                    } else {
                        alarmManager.setExact(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent)
                    }
                } else {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent)
                }
            } catch (e: SecurityException) {
                Log.e("MedicationReceiver", "Permission denied for exact alarm", e)
            }
        }
    }

    private fun showNotification(context: Context, pillId: String, timeStr: String, titleText: String, message: String) {
        val channelId = "med_alarm_channel"
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Medication Notifications", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                setSound(null, null)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val i = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(context, pillId.hashCode() + timeStr.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val stopIntent = Intent(context, MedicationSoundService::class.java).apply {
            action = "STOP_AND_MARK_TAKEN"
            putExtra("PILL_ID", pillId)
            putExtra("TIME_STR", timeStr)
        }
        val stopPendingIntent = PendingIntent.getService(
            context, pillId.hashCode() + timeStr.hashCode() + 1, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(titleText)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(longArrayOf(1000, 1000, 1000))
            .setContentIntent(pendingIntent)
            .setDeleteIntent(stopPendingIntent)
            .addAction(android.R.drawable.ic_media_pause, "먹음 (알람 끄기)", stopPendingIntent)
            .setAutoCancel(true)

        try {
            notificationManager.notify(pillId.hashCode() + timeStr.hashCode(), builder.build())
        } catch (e: SecurityException) {
            Log.e("MedicationReceiver", "Permission denied", e)
        }
    }
}
