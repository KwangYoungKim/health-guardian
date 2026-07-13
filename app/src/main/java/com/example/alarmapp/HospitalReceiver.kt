package com.example.alarmapp

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import android.util.Log

class HospitalReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val visitId = intent.getStringExtra("VISIT_ID") ?: return
        val isMorning = intent.getBooleanExtra("IS_MORNING", false)
        val note = intent.getStringExtra("NOTE") ?: ""
        val timeStr = intent.getStringExtra("TIME_STR") ?: ""

        val titleText = if (isMorning) "🏥 오늘 병원 방문 일정이 있습니다" else "🏥 곧 병원 예약 시간입니다!"
        val message = if (isMorning) {
            "오늘 $timeStr 병원 예약이 있습니다.\n내용: $note"
        } else {
            "2시간 뒤 ($timeStr) 병원 예약이 있습니다.\n내용: $note"
        }
        
        showNotification(context, visitId, isMorning, titleText, message)
        
        // 2시간 전 알람인 경우 벨소리 추가
        if (!isMorning) {
            val serviceIntent = Intent(context, HospitalSoundService::class.java)
            context.startService(serviceIntent)
            
            // UI popup
            val popupIntent = Intent("com.example.alarmapp.HOSPITAL_ALARM_TRIGGERED").apply {
                putExtra("TITLE", titleText)
                putExtra("MESSAGE", message)
            }
            context.sendBroadcast(popupIntent)
        }
    }

    private fun showNotification(context: Context, visitId: String, isMorning: Boolean, titleText: String, message: String) {
        val channelId = "hospital_alarm_channel"
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Hospital Notifications", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                if (isMorning) {
                    // 기본 알림음 사용
                } else {
                    setSound(null, null) // Sound handled by service
                }
            }
            notificationManager.createNotificationChannel(channel)
        }

        val i = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(context, visitId.hashCode() + (if(isMorning) 1 else 0), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(titleText)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(longArrayOf(1000, 1000, 1000))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        if (!isMorning) {
            val stopIntent = Intent(context, HospitalSoundService::class.java).apply { action = "STOP_SOUND" }
            val stopPendingIntent = PendingIntent.getService(
                context, visitId.hashCode() + 2, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.setDeleteIntent(stopPendingIntent)
            builder.addAction(android.R.drawable.ic_media_pause, "알람 끄기", stopPendingIntent)
        }

        try {
            notificationManager.notify(visitId.hashCode() + (if(isMorning) 1 else 0), builder.build())
        } catch (e: SecurityException) {
            Log.e("HospitalReceiver", "Permission denied", e)
        }
    }
}
