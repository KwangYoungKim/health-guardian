package com.example.alarmapp

import android.app.Service
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MedicationSoundService : Service() {
    private var mediaPlayer: MediaPlayer? = null
    private var playCount = 0
    private val MAX_PLAY_COUNT = 10
    private val handler = Handler(Looper.getMainLooper())
    
    private var currentPillId: String? = null
    private var currentTimeStr: String? = null
    
    private val stopRunnable = Runnable { stopSelfAndMark(false) }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == "STOP_AND_MARK_TAKEN") {
            val pillId = intent.getStringExtra("PILL_ID")
            val timeStr = intent.getStringExtra("TIME_STR")
            if (pillId != null && timeStr != null) {
                markLog(pillId, timeStr, true)
            } else if (currentPillId != null && currentTimeStr != null) {
                markLog(currentPillId!!, currentTimeStr!!, true)
            }
            stopSelf()
            return START_NOT_STICKY
        }
        
        currentPillId = intent?.getStringExtra("PILL_ID")
        currentTimeStr = intent?.getStringExtra("TIME_STR")

        mediaPlayer?.release()
        handler.removeCallbacks(stopRunnable)
        playCount = 0

        val uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM)
            ?: android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)

        try {
            mediaPlayer = MediaPlayer.create(this, uri)
            mediaPlayer?.isLooping = false
            
            val duration = mediaPlayer?.duration ?: 5000
            val timeout = (duration * MAX_PLAY_COUNT).toLong() + 2000L
            val finalTimeout = if (timeout > 120000L || timeout <= 0) 120000L else timeout
            
            // Auto-stop after max duration and mark missed
            handler.postDelayed(stopRunnable, finalTimeout)

            mediaPlayer?.setOnCompletionListener {
                playCount++
                if (playCount < MAX_PLAY_COUNT) {
                    it.start()
                } else {
                    stopSelfAndMark(false) // 10회 도달 시 자동 종료 및 안 먹음 처리
                }
            }
            mediaPlayer?.start()
        } catch (e: Exception) {
            e.printStackTrace()
            stopSelfAndMark(false)
        }

        return START_NOT_STICKY
    }

    private fun stopSelfAndMark(isTaken: Boolean) {
        if (currentPillId != null && currentTimeStr != null) {
            markLog(currentPillId!!, currentTimeStr!!, isTaken)
        }
        stopSelf()
    }
    
    private fun markLog(pillId: String, timeStr: String, isTaken: Boolean) {
        val repo = HealthRepository(this)
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val dateStr = sdf.format(Date())
        repo.setLog(dateStr, pillId, timeStr, isTaken)
        
        // Notify UI to update
        val updateIntent = Intent("com.example.alarmapp.LOG_UPDATED")
        sendBroadcast(updateIntent)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(stopRunnable)
        mediaPlayer?.release()
        mediaPlayer = null
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
