package com.example.alarmapp

import android.app.Service
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper

class AlarmSoundService : Service() {
    private var mediaPlayer: MediaPlayer? = null
    private var playCount = 0
    private val MAX_PLAY_COUNT = 5
    private val handler = Handler(Looper.getMainLooper())
    private val stopRunnable = Runnable { stopSelf() }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP_SOUND") {
            stopSelf()
            return START_NOT_STICKY
        }
        
        mediaPlayer?.release()
        handler.removeCallbacks(stopRunnable)
        playCount = 0

        val ringtoneUriStr = intent?.getStringExtra("RINGTONE_URI")
        val uri = if (!ringtoneUriStr.isNullOrEmpty()) {
            Uri.parse(ringtoneUriStr)
        } else {
            android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM)
                ?: android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
        }

        try {
            mediaPlayer = MediaPlayer.create(this, uri)
            mediaPlayer?.isLooping = false
            
            val duration = mediaPlayer?.duration ?: 5000
            val timeout = (duration * MAX_PLAY_COUNT).toLong() + 2000L
            val finalTimeout = if (timeout > 60000L || timeout <= 0) 60000L else timeout
            
            handler.postDelayed(stopRunnable, finalTimeout)

            mediaPlayer?.setOnCompletionListener {
                playCount++
                if (playCount < MAX_PLAY_COUNT) {
                    it.start()
                } else {
                    stopSelf()
                }
            }
            mediaPlayer?.start()
        } catch (e: Exception) {
            e.printStackTrace()
            stopSelf()
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(stopRunnable)
        mediaPlayer?.release()
        mediaPlayer = null
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
