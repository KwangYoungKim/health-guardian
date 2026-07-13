package com.example.alarmapp

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityRecognitionResult
import com.google.android.gms.location.DetectedActivity
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StepCounterService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var stepSensor: Sensor? = null
    private lateinit var repo: HealthRepository

    private val CHANNEL_ID = "StepCounterChannel"
    private val NOTIFICATION_ID = 1002

    // --- Location Tracking Variables ---
    private var fusedLocationClient: FusedLocationProviderClient? = null
    private var locationCallback: LocationCallback? = null
    private var isTrackingLocation = false
    private var isHighAccuracyMode = true // true = Active (10s), false = Idle (60s)
    private var lastStepTime: Long = System.currentTimeMillis()
    private val serviceScope = CoroutineScope(Dispatchers.Default)
    private var idleCheckJob: Job? = null

    // --- Activity Recognition ---
    private val ACTION_ACTIVITY_UPDATE = "com.example.alarmapp.ACTIVITY_UPDATE"
    private val activityReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (ActivityRecognitionResult.hasResult(intent)) {
                val result = ActivityRecognitionResult.extractResult(intent)
                val mostProbableActivity = result?.mostProbableActivity
                if (mostProbableActivity != null) {
                    val isStill = mostProbableActivity.type == DetectedActivity.STILL
                    
                    if (!isStill) {
                        setLocationMode(isActive = true)
                        lastStepTime = System.currentTimeMillis() // Reset idle timer since we are moving
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repo = HealthRepository(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        
        createNotificationChannel()
        setupLocationCallback()
        setupActivityRecognition()
        startIdleChecker()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = createNotification()
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            }
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        
        stepSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        
        setLocationMode(isActive = true)
        
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onDestroy() {
        super.onDestroy()
        sensorManager.unregisterListener(this)
        
        // Stop location updates
        isTrackingLocation = false
        locationCallback?.let {
            fusedLocationClient?.removeLocationUpdates(it)
        }
        
        // Stop activity recognition
        try {
            val intent = Intent(ACTION_ACTIVITY_UPDATE)
            intent.setPackage(packageName)
            val pendingIntent = PendingIntent.getBroadcast(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            ActivityRecognition.getClient(this).removeActivityUpdates(pendingIntent)
            unregisterReceiver(activityReceiver)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        
        idleCheckJob?.cancel()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_STEP_COUNTER) {
            val totalStepsFromSensor = event.values[0].toInt()
            lastStepTime = System.currentTimeMillis()
            
            if (!isHighAccuracyMode) {
                setLocationMode(isActive = true)
            }
            
            val lastSensorValue = repo.getLastSensorValue()
            val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
            val currentStepData = repo.getStepData(todayDate)
            
            if (lastSensorValue == -1) {
                repo.saveLastSensorValue(totalStepsFromSensor)
                return
            }
            
            var delta = 0
            if (totalStepsFromSensor >= lastSensorValue) {
                delta = totalStepsFromSensor - lastSensorValue
            } else {
                delta = totalStepsFromSensor
            }
            
            if (delta > 0) {
                val newStepCount = currentStepData.steps + delta
                repo.saveStepData(currentStepData.copy(steps = newStepCount))
                repo.saveLastSensorValue(totalStepsFromSensor)
                updateNotification(newStepCount)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    // --- Location Tracking Logic ---
    
    private fun setupLocationCallback() {
        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                for (location in locationResult.locations) {
                    val threshold = if (isHighAccuracyMode) 100f else 200f
                    if (location.hasAccuracy() && location.accuracy > threshold) continue // Filter out extreme garbage
                    
                    val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                    repo.addPathPoint(
                        todayDate, 
                        PathPoint(location.latitude, location.longitude, System.currentTimeMillis())
                    )
                    
                    // Background Sync to Meet
                    val meetRepo = MeetRepository(applicationContext)
                    val participatingRooms = meetRepo.getParticipatingRooms()
                    for (roomCode in participatingRooms) {
                        meetRepo.updateLocation(roomCode, org.osmdroid.util.GeoPoint(location.latitude, location.longitude))
                    }
                }
            }
        }
    }

    private fun setLocationMode(isActive: Boolean) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return
        }

        val meetRepo = MeetRepository(applicationContext)
        val participatingRooms = meetRepo.getParticipatingRooms()
        
        // Force high accuracy tracking if participating in any Meet room
        val finalIsActive = isActive || participatingRooms.isNotEmpty()

        // Avoid re-registering if already in the desired mode
        if (isTrackingLocation && isHighAccuracyMode == finalIsActive) return

        isTrackingLocation = true
        isHighAccuracyMode = finalIsActive
        
        locationCallback?.let {
            fusedLocationClient?.removeLocationUpdates(it)
        }

        val builder = if (finalIsActive) {
            LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10000)
                .setMinUpdateIntervalMillis(5000)
                .setMinUpdateDistanceMeters(5f) // 5 meters
        } else {
            LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 60000)
                .setMinUpdateIntervalMillis(30000)
                .setMinUpdateDistanceMeters(50f) // 50 meters
        }

        locationCallback?.let {
            fusedLocationClient?.requestLocationUpdates(
                builder.build(),
                it,
                Looper.getMainLooper()
            )
        }
        
        updateNotification(-1)
    }

    private fun startIdleChecker() {
        idleCheckJob = serviceScope.launch {
            while (true) {
                delay(30000) // Check every 30 seconds
                // If more than 5 minutes have passed since the last movement/step, switch to IDLE mode
                if (System.currentTimeMillis() - lastStepTime > 300_000) {
                    if (isHighAccuracyMode) {
                        setLocationMode(isActive = false)
                    }
                }
            }
        }
    }

    private fun setupActivityRecognition() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED) {
            val intent = Intent(ACTION_ACTIVITY_UPDATE)
            intent.setPackage(packageName)
            val pendingIntent = PendingIntent.getBroadcast(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(activityReceiver, IntentFilter(ACTION_ACTIVITY_UPDATE), Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(activityReceiver, IntentFilter(ACTION_ACTIVITY_UPDATE))
            }
            
            ActivityRecognition.getClient(this).requestActivityUpdates(30000L, pendingIntent)
        }
    }

    // --- Notification Logic ---
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "만보기 및 경로 추적 서비스",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    private fun createNotification(steps: Int = -1): Notification {
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val displaySteps = if (steps == -1) repo.getStepData(todayDate).steps else steps
        
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val statusText = if (isHighAccuracyMode) "고정밀 이동 추적 중" else "배터리 절약 추적 중 (정지/탑승)"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("건강 만보기")
            .setContentText("오늘의 걸음 수: $displaySteps 걸음 | $statusText")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun updateNotification(steps: Int) {
        val notification = createNotification(steps)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }
}
