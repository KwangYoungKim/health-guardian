package com.example.alarmapp

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import android.util.Log

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getIntExtra("ALARM_ID", -1)
        if (alarmId == -1) return

        val repo = AlarmRepository(context)
        val alarms = repo.getAlarms()
        val alarm = alarms.find { it.id == alarmId }

        if (alarm != null) {
            if (alarm.skipNext) {
                // 알람을 울리지 않고, skipNext 상태를 초기화한 뒤 다음 주기로 리스케줄
                val updatedAlarm = alarm.copy(skipNext = false)
                rescheduleAlarm(context, updatedAlarm, repo)
                return
            }

            val titleText = if (alarm.title.isNotEmpty()) "[${alarm.title}]" else "알람"
            val message = "${alarm.intervalMinutes}분 알람 시간이 되었습니다."
            
            showNotification(context, alarmId, titleText, message)
            
            val serviceIntent = Intent(context, AlarmSoundService::class.java).apply {
                putExtra("RINGTONE_URI", alarm.ringtoneUri)
            }
            context.startService(serviceIntent)
            
            // 알람이 발생했음을 UI에 알리기 위해 브로드캐스트 전송 (인앱 팝업용)
            val popupIntent = Intent("com.example.alarmapp.ALARM_TRIGGERED").apply {
                putExtra("ALARM_ID", alarmId)
                putExtra("ALARM_TITLE", titleText)
            }
            context.sendBroadcast(popupIntent)
            
            rescheduleAlarm(context, alarm, repo)
        }
    }

    private fun showNotification(context: Context, alarmId: Int, titleText: String, message: String) {
        val channelId = "alarm_channel"

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Alarm Notifications",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Channel for alarm notifications"
                enableVibration(true)
                setSound(null, null) // Sound is handled by AlarmSoundService
            }
            notificationManager.createNotificationChannel(channel)
        }

        val i = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, AlarmSoundService::class.java).apply {
            action = "STOP_SOUND"
        }
        val stopPendingIntent = PendingIntent.getService(
            context, alarmId, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(titleText)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(longArrayOf(1000, 1000, 1000, 1000, 1000))
            .setContentIntent(pendingIntent)
            .setDeleteIntent(stopPendingIntent)
            .addAction(android.R.drawable.ic_media_pause, "알람 끄기", stopPendingIntent)
            .setAutoCancel(true)

        try {
            notificationManager.notify(alarmId, builder.build())
        } catch (e: SecurityException) {
            Log.e("AlarmReceiver", "Missing POST_NOTIFICATIONS permission", e)
        }
    }

    private fun rescheduleAlarm(context: Context, alarm: AlarmItem, repo: AlarmRepository) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("ALARM_ID", alarm.id)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context, alarm.id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nextTime = System.currentTimeMillis() + (alarm.intervalMinutes * 60 * 1000L)
        val updatedAlarm = alarm.copy(
            nextTriggerTimeMillis = nextTime,
            isRunning = true,
            remainingTimeMillis = 0L
        )
        repo.updateAlarm(updatedAlarm)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        nextTime,
                        pendingIntent
                    )
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    nextTime,
                    pendingIntent
                )
            }
        } catch (e: SecurityException) {
            Log.e("AlarmReceiver", "Permission to schedule exact alarm denied", e)
        }
    }
}
