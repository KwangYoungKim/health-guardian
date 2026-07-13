package com.example.alarmapp

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.osmdroid.config.Configuration
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import androidx.compose.ui.viewinterop.AndroidView
import androidx.preference.PreferenceManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalkingScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val repo = remember { HealthRepository(context) }
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val todayDate = sdf.format(Date())
    
    var stepData by remember { mutableStateOf(repo.getStepData(todayDate)) }
    var currentSteps by remember { mutableIntStateOf(stepData.steps) }
    var goalSteps by remember { mutableIntStateOf(stepData.goal) }
    
    var showGoalDialog by remember { mutableStateOf(false) }
    var showFitSyncDialog by remember { mutableStateOf(false) }
    var showMemoDialog by remember { mutableStateOf(false) }
    var showMapDialog by remember { mutableStateOf(false) }
    var showEditMemoDialog by remember { mutableStateOf(false) }
    var editingMemo by remember { mutableStateOf<LocationMemo?>(null) }
    
    var healthConnectSteps by remember { mutableIntStateOf(0) }
    var calendarRefreshTrigger by remember { mutableIntStateOf(0) }
    
    var selectedCalendarDate by remember { mutableStateOf(todayDate) }
    var memosForSelectedDate by remember { mutableStateOf(repo.getMemos(selectedCalendarDate)) }

    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    
    // Sensor Logic
    val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    var permissionGranted by remember { mutableStateOf(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    )}
    
    val requestPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        permissionGranted = isGranted
    }

    LaunchedEffect(Unit) {
        if (!permissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            requestPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        }
    }

    LaunchedEffect(permissionGranted) {
        if (permissionGranted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(Intent(context, StepCounterService::class.java))
            } else {
                context.startService(Intent(context, StepCounterService::class.java))
            }
        }
    }
    
    // Poll repo for step updates
    LaunchedEffect(Unit) {
        while (true) {
            val newData = repo.getStepData(todayDate)
            if (newData.steps != currentSteps) {
                currentSteps = newData.steps
                stepData = newData
                calendarRefreshTrigger++ // force calendar refresh when today's steps increase
            }
            kotlinx.coroutines.delay(1000)
        }
    }

    // Health Connect Setup
    val healthConnectClient = remember {
        if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
            HealthConnectClient.getOrCreate(context)
        } else null
    }

    val healthPermissions = setOf(HealthPermission.getReadPermission(StepsRecord::class))
    
    val healthPermissionLauncher = rememberLauncherForActivityResult(
        androidx.health.connect.client.PermissionController.createRequestPermissionResultContract()
    ) { grantedPermissions ->
        if (healthPermissions.all { it in grantedPermissions }) {
            // query health connect
            coroutineScope.launch {
                try {
                    val startOfDay = LocalDateTime.now().truncatedTo(ChronoUnit.DAYS).atZone(ZoneId.systemDefault()).toInstant()
                    val endOfDay = Instant.now()
                    val response = healthConnectClient?.aggregate(
                        AggregateRequest(
                            metrics = setOf(StepsRecord.COUNT_TOTAL),
                            timeRangeFilter = TimeRangeFilter.between(startOfDay, endOfDay)
                        )
                    )
                    healthConnectSteps = (response?.get(StepsRecord.COUNT_TOTAL) ?: 0L).toInt()
                    showFitSyncDialog = true
                } catch (e: Exception) {
                    Toast.makeText(context, "헬스 커넥트 쿼리 실패: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            Toast.makeText(context, "구글 핏 동기화를 위한 권한이 거부되었습니다. 설정에서 권한을 켜주세요.", Toast.LENGTH_LONG).show()
            try {
                val intent = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
                context.startActivity(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            showMemoDialog = true
        } else {
            Toast.makeText(context, "위치 권한이 필요합니다.", Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        val addMemoAction: () -> Unit = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                showMemoDialog = true
            } else {
                locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("👟 걷기 만보기", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF00E5FF))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val meetRepo = remember { MeetRepository(context) }
                val nickname = meetRepo.getUserName()
                val displayNick = if (nickname.length > 10) nickname.take(10) else nickname
                Text("👤 $displayNick", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 6.dp))
                
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF4285F4))
                        .clickable { addMemoAction() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("📍", fontSize = 16.sp)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFFF5252))
                        .clickable {
                            context.startService(Intent(context, AlarmSoundService::class.java).apply { action = "STOP_SOUND" })
                            context.startService(Intent(context, MedicationSoundService::class.java).apply { action = "STOP_AND_MARK_TAKEN" })
                            context.startService(Intent(context, HospitalSoundService::class.java).apply { action = "STOP_SOUND" })
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("🔕", fontSize = 16.sp)
                }
            }
        }
        
        val syncFitAction: () -> Unit = {
            if (healthConnectClient != null) {
                coroutineScope.launch {
                    val granted = healthConnectClient.permissionController.getGrantedPermissions()
                    if (granted.containsAll(healthPermissions)) {
                        try {
                            val startOfDay = LocalDateTime.now().truncatedTo(ChronoUnit.DAYS).atZone(ZoneId.systemDefault()).toInstant()
                            val endOfDay = Instant.now()
                            val response = healthConnectClient.aggregate(
                                AggregateRequest(
                                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                                    timeRangeFilter = TimeRangeFilter.between(startOfDay, endOfDay)
                                )
                            )
                            healthConnectSteps = (response.get(StepsRecord.COUNT_TOTAL) ?: 0L).toInt()
                            showFitSyncDialog = true
                        } catch (e: Exception) {
                            Toast.makeText(context, "헬스 커넥트 쿼리 실패", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        healthPermissionLauncher.launch(healthPermissions)
                    }
                }
            } else {
                Toast.makeText(context, "기기에 헬스 커넥트(Health Connect) 앱이 설치되어 있지 않습니다.", Toast.LENGTH_LONG).show()
            }
        }

        LazyColumn(modifier = Modifier.fillMaxWidth()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0x1AFFFFFF), shape = RoundedCornerShape(24.dp))
                        .border(1.dp, Color(0x33FFFFFF), shape = RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                        Text("오늘의 걸음 수", color = Color(0xAAFFFFFF), fontSize = 14.sp)
                        val isGoalReached = currentSteps > 0 && currentSteps >= goalSteps
                        val progressColor = if (isGoalReached) Color(0xFFFFD700) else Color(0xFF00E5FF)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (isGoalReached) "⭐ $currentSteps" else "$currentSteps",
                                fontSize = 48.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = progressColor
                            )
                            IconButton(onClick = syncFitAction, modifier = Modifier.padding(start = 4.dp)) {
                                Text("🔄", fontSize = 24.sp)
                            }
                        }
                        Text(
                            "/ $goalSteps 걸음", 
                            color = Color.White, 
                            fontSize = 16.sp,
                            modifier = Modifier.clickable { showGoalDialog = true }.padding(vertical = 4.dp, horizontal = 8.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { (currentSteps.toFloat() / goalSteps).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = progressColor,
                            trackColor = Color(0x33FFFFFF)
                        )
                    }
                }
            }
            
            item {
                var isWeekly by remember { mutableStateOf(true) }
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("기록 캘린더", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Button(onClick = { isWeekly = !isWeekly }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), modifier = Modifier.height(32.dp)) {
                        Text(if (isWeekly) "월간 보기" else "주간 보기", color = Color.White, fontSize = 12.sp)
                    }
                }
                CalendarView(
                    repo = repo, 
                    selectedDate = selectedCalendarDate, 
                    onDateSelected = { 
                        selectedCalendarDate = it 
                        memosForSelectedDate = repo.getMemos(it)
                        if (repo.getDailyPath(it).isNotEmpty() || memosForSelectedDate.isNotEmpty()) {
                            showMapDialog = true
                        }
                    },
                    refreshTrigger = calendarRefreshTrigger,
                    isWeekly = isWeekly
                )
            }
            
            item {
                Text("$selectedCalendarDate 메모", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 24.dp, bottom = 12.dp))
            }
            
            items(memosForSelectedDate) { memo ->
                Box(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).background(Color(0xFF1E293B), shape = RoundedCornerShape(12.dp)).padding(16.dp)
                ) {
                    Column {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("🕒 ${memo.time}", color = Color(0xFF00E5FF), fontSize = 14.sp)
                            Text("위치: ${String.format("%.4f", memo.lat)}, ${String.format("%.4f", memo.lng)}", color = Color.Gray, fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(memo.memo, color = Color.White, fontSize = 16.sp)
                    }
                }
            }
        }
    }
    
    if (showGoalDialog) {
        var goalInput by remember { mutableStateOf(goalSteps.toString()) }
        Dialog(onDismissRequest = { showGoalDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B), shape = RoundedCornerShape(24.dp))
                    .padding(24.dp)
            ) {
                Column {
                    Text("하루 목표 설정", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = goalInput,
                        onValueChange = { goalInput = it },
                        label = { Text("목표 걸음 수") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Button(onClick = { showGoalDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = Color.Gray)) {
                            Text("취소", color = Color.White)
                        }
                        Button(onClick = { 
                            goalSteps = goalInput.toIntOrNull() ?: repo.getDefaultStepGoal()
                            val newData = stepData.copy(goal = goalSteps)
                            repo.setDefaultStepGoal(goalSteps)
                            repo.saveStepData(newData)
                            stepData = newData
                            showGoalDialog = false 
                        }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))) {
                            Text("저장", color = Color.Black)
                        }
                    }
                }
            }
        }
    }
    
    if (showFitSyncDialog) {
        Dialog(onDismissRequest = { showFitSyncDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B), shape = RoundedCornerShape(24.dp))
                    .padding(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🔄 구글 핏 동기화", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("실제 구글 피트니스의 걸음 수 데이터를 가져왔습니다. 동기화하시겠습니까?", color = Color(0xDDFFFFFF), fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Box(modifier = Modifier.background(Color(0x1AFFFFFF), RoundedCornerShape(8.dp)).padding(12.dp).fillMaxWidth()) {
                        Column {
                            Text("현재 앱 걸음 수: $currentSteps 걸음", color = Color.White)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("구글 핏 걸음 수: $healthConnectSteps 걸음", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold)
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Button(onClick = { showFitSyncDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = Color.Gray)) {
                            Text("취소", color = Color.White)
                        }
                        Button(onClick = { 
                            currentSteps = healthConnectSteps
                            val newData = stepData.copy(steps = currentSteps)
                            repo.saveStepData(newData)
                            stepData = newData
                            calendarRefreshTrigger++
                            showFitSyncDialog = false 
                        }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4285F4))) {
                            Text("동기화", color = Color.White)
                        }
                    }
                }
            }
        }
    }
    
    if (showMemoDialog) {
        var memoInput by remember { mutableStateOf("") }
        var showExitConfirm by remember { mutableStateOf(false) }

        val attemptDismiss = {
            if (memoInput.isNotEmpty()) {
                showExitConfirm = true
            } else {
                showMemoDialog = false
            }
        }

        Dialog(
            onDismissRequest = attemptDismiss,
            properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B), shape = RoundedCornerShape(24.dp))
                    .padding(24.dp)
            ) {
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("📍 현위치 메모 남기기", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        IconButton(onClick = attemptDismiss) {
                            Text("❌", color = Color.White)
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = memoInput,
                        onValueChange = { memoInput = it },
                        label = { Text("메모 내용") },
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Button(onClick = attemptDismiss, colors = ButtonDefaults.buttonColors(containerColor = Color.Gray)) {
                            Text("취소", color = Color.White)
                        }
                        Button(onClick = { 
                            @SuppressLint("MissingPermission")
                            fusedLocationClient.lastLocation.addOnSuccessListener { location: Location? ->
                                if (location != null && location.hasAccuracy() && location.accuracy > 50f) {
                                    Toast.makeText(context, "위치가 부정확하여 저장할 수 없습니다.", Toast.LENGTH_SHORT).show()
                                    return@addOnSuccessListener
                                }
                                val lat = location?.latitude ?: 0.0
                                val lng = location?.longitude ?: 0.0
                                val timeSdf = SimpleDateFormat("HH:mm", Locale.getDefault())
                                val memo = LocationMemo(
                                    id = System.currentTimeMillis(),
                                    date = todayDate,
                                    lat = lat,
                                    lng = lng,
                                    memo = memoInput,
                                    time = timeSdf.format(Date())
                                )
                                repo.saveMemo(memo)
                                if (selectedCalendarDate == todayDate) {
                                    memosForSelectedDate = repo.getMemos(todayDate)
                                }
                                showMemoDialog = false
                                Toast.makeText(context, "메모가 저장되었습니다.", Toast.LENGTH_SHORT).show()
                            }.addOnFailureListener {
                                Toast.makeText(context, "위치를 가져올 수 없습니다.", Toast.LENGTH_SHORT).show()
                                showMemoDialog = false
                            }
                        }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))) {
                            Text("저장", color = Color.Black)
                        }
                    }
                }
            }
        }
    if (showExitConfirm) {
        AlertDialog(
                onDismissRequest = { showExitConfirm = false },
                title = { Text("저장 확인", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold) },
                text = { Text("작성 중인 메모를 저장하지 않고 나가시겠습니까?", color = Color.White) },
                confirmButton = {
                    TextButton(onClick = { 
                        showExitConfirm = false
                        showMemoDialog = false 
                    }) { Text("나가기", color = Color(0xFFFF5252)) }
                },
                dismissButton = {
                    TextButton(onClick = { showExitConfirm = false }) { Text("취소", color = Color.White) }
                },
                containerColor = Color(0xFF1E293B)
            )
        }
    }
    
    if (showMapDialog) {
        var pathPoints by remember { mutableStateOf(repo.getDailyPath(selectedCalendarDate)) }
        
        LaunchedEffect(selectedCalendarDate) {
            while (true) {
                kotlinx.coroutines.delay(5000)
                pathPoints = repo.getDailyPath(selectedCalendarDate)
                memosForSelectedDate = repo.getMemos(selectedCalendarDate)
            }
        }

        Dialog(onDismissRequest = { showMapDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(500.dp)
                    .background(Color(0xFF1E293B), shape = RoundedCornerShape(24.dp))
                    .padding(16.dp)
            ) {
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${selectedCalendarDate} 걷기 경로", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { showMapDialog = false }) {
                            Text("❌", color = Color.White)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    if (memosForSelectedDate.isEmpty() && pathPoints.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("기록된 경로 및 메모가 없습니다.", color = Color.Gray)
                        }
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                Configuration.getInstance().load(ctx, PreferenceManager.getDefaultSharedPreferences(ctx))
                                MapView(ctx).apply {
                                    clipToOutline = true
                                    setMultiTouchControls(true)
                                    val mapController = controller
                                    mapController.setZoom(17.0)
                                }
                            },
                            update = { view ->
                                view.overlays.clear()
                                val mapController = view.controller
                                
                                // 1. Draw Path Polylines by Speed
                                if (pathPoints.isNotEmpty()) {
                                    // Filter GPS spikes (bounces)
                                    val filteredPoints = mutableListOf(pathPoints[0])
                                    var lastValidIdx = 0
                                    for (i in 1 until pathPoints.size - 1) {
                                        val p0 = pathPoints[lastValidIdx]
                                        val p1 = pathPoints[i]
                                        val p2 = pathPoints[i+1]
                                        
                                        val res01 = FloatArray(1)
                                        android.location.Location.distanceBetween(p0.lat, p0.lng, p1.lat, p1.lng, res01)
                                        val d01 = res01[0]
                                        
                                        val res12 = FloatArray(1)
                                        android.location.Location.distanceBetween(p1.lat, p1.lng, p2.lat, p2.lng, res12)
                                        val d12 = res12[0]
                                        
                                        val res02 = FloatArray(1)
                                        android.location.Location.distanceBetween(p0.lat, p0.lng, p2.lat, p2.lng, res02)
                                        val d02 = res02[0]
                                        
                                        val t01 = (p1.timestamp - p0.timestamp) / 1000f
                                        val speed01 = if (t01 > 0) d01 / t01 else 0f
                                        
                                        // Spike condition: P1 jumps out and P2 comes back, forming a sharp V at high speed.
                                        if (speed01 > 11.11f && (d01 + d12) > d02 * 2 && d01 > 20f) {
                                            continue
                                        }
                                        
                                        filteredPoints.add(p1)
                                        lastValidIdx = i
                                    }
                                    if (pathPoints.size > 1) {
                                        filteredPoints.add(pathPoints.last())
                                    }

                                    var currentSegment = mutableListOf<GeoPoint>()
                                    var isCurrentDriving = false
                                    
                                    for (i in 0 until filteredPoints.size) {
                                        val p1 = filteredPoints[i]
                                        val gp1 = GeoPoint(p1.lat, p1.lng)
                                        
                                        if (i == 0) {
                                            currentSegment.add(gp1)
                                            continue
                                        }
                                        
                                        val p0 = filteredPoints[i-1]
                                        val results = FloatArray(1)
                                        android.location.Location.distanceBetween(p0.lat, p0.lng, p1.lat, p1.lng, results)
                                        val distance = results[0]
                                        val timeDiffSec = (p1.timestamp - p0.timestamp) / 1000f
                                        val speedMs = if (timeDiffSec > 0) distance / timeDiffSec else 0f
                                        
                                        // 40km/h = 11.11 m/s
                                        val isDriving = speedMs > 11.11f
                                        
                                        if (i == 1) {
                                            isCurrentDriving = isDriving
                                        }
                                        
                                        if (isDriving == isCurrentDriving) {
                                            currentSegment.add(gp1)
                                        } else {
                                            if (currentSegment.size > 1) {
                                                val polyline = Polyline()
                                                polyline.setPoints(currentSegment)
                                                polyline.outlinePaint.color = if (isCurrentDriving) android.graphics.Color.RED else android.graphics.Color.BLUE
                                                polyline.outlinePaint.strokeWidth = 12f
                                                view.overlays.add(polyline)
                                            }
                                            // Connect continuously
                                            currentSegment = mutableListOf(GeoPoint(p0.lat, p0.lng), gp1)
                                            isCurrentDriving = isDriving
                                        }
                                    }
                                    
                                    if (currentSegment.size > 1) {
                                        val polyline = Polyline()
                                        polyline.setPoints(currentSegment)
                                        polyline.outlinePaint.color = if (isCurrentDriving) android.graphics.Color.RED else android.graphics.Color.BLUE
                                        polyline.outlinePaint.strokeWidth = 12f
                                        view.overlays.add(polyline)
                                    }
                                }

                                // 2. Draw Memos
                                memosForSelectedDate.forEach { memo ->
                                    val point = GeoPoint(memo.lat, memo.lng)
                                    val marker = Marker(view)
                                    marker.position = point
                                    marker.title = memo.time
                                    marker.snippet = memo.memo
                                    marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                    
                                    marker.infoWindow = MemoInfoWindow(
                                        R.layout.marker_info_window,
                                        view,
                                        memo,
                                        onEditClick = { m ->
                                            editingMemo = m
                                            showEditMemoDialog = true
                                        },
                                        onDeleteClick = { m ->
                                            repo.deleteMemo(m.date, m.id)
                                            memosForSelectedDate = repo.getMemos(selectedCalendarDate)
                                            showMapDialog = false
                                            Toast.makeText(context, "메모가 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                    view.overlays.add(marker)
                                }
                                
                                // Center map
                                if (pathPoints.isNotEmpty()) {
                                    val lastPoint = pathPoints.last()
                                    mapController.setCenter(GeoPoint(lastPoint.lat, lastPoint.lng)) // Center on latest path point
                                } else if (memosForSelectedDate.isNotEmpty()) {
                                    mapController.setCenter(GeoPoint(memosForSelectedDate.last().lat, memosForSelectedDate.last().lng))
                                }
                                
                                view.invalidate()
                            },
                            modifier = Modifier.fillMaxSize().border(2.dp, Color(0xFF00E5FF), RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp))
                        )
                    }
                }
            }
        }
    }
    if (showEditMemoDialog && editingMemo != null) {
        var editMemoInput by remember { mutableStateOf(editingMemo!!.memo) }
        Dialog(onDismissRequest = { showEditMemoDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B), shape = RoundedCornerShape(24.dp))
                    .padding(24.dp)
            ) {
                Column {
                    Text("📍 메모 수정", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = editMemoInput,
                        onValueChange = { editMemoInput = it },
                        label = { Text("메모 내용") },
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Button(onClick = { showEditMemoDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = Color.Gray)) {
                            Text("취소", color = Color.White)
                        }
                        Button(onClick = { 
                            repo.updateMemo(editingMemo!!.date, editingMemo!!.id, editMemoInput)
                            memosForSelectedDate = repo.getMemos(selectedCalendarDate)
                            showEditMemoDialog = false
                            showMapDialog = false // Close map to refresh view next time
                            Toast.makeText(context, "메모가 수정되었습니다.", Toast.LENGTH_SHORT).show()
                        }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))) {
                            Text("저장", color = Color.Black)
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun CalendarView(repo: HealthRepository, selectedDate: String, onDateSelected: (String) -> Unit, onMapClicked: (String) -> Unit = {}, refreshTrigger: Int = 0, isWeekly: Boolean = true) {
    val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
    val selectedCal = java.util.Calendar.getInstance().apply {
        try { time = sdf.parse(selectedDate)!! } catch(e: Exception){}
    }
    
    var viewingMonthCal by androidx.compose.runtime.remember { 
        androidx.compose.runtime.mutableStateOf(
            java.util.Calendar.getInstance().apply {
                time = selectedCal.time
                set(java.util.Calendar.DAY_OF_MONTH, 1)
            }
        ) 
    }
    
    var viewingWeekStart by androidx.compose.runtime.remember { 
        androidx.compose.runtime.mutableStateOf(
            java.util.Calendar.getInstance().apply {
                time = selectedCal.time
                set(java.util.Calendar.DAY_OF_WEEK, java.util.Calendar.SUNDAY)
            }
        ) 
    }
    
    androidx.compose.runtime.LaunchedEffect(selectedDate) {
        val c = java.util.Calendar.getInstance()
        try { c.time = sdf.parse(selectedDate)!! } catch(e: Exception){}
        c.set(java.util.Calendar.DAY_OF_WEEK, java.util.Calendar.SUNDAY)
        viewingWeekStart = c
        
        val c2 = java.util.Calendar.getInstance()
        try { c2.time = sdf.parse(selectedDate)!! } catch(e: Exception){}
        c2.set(java.util.Calendar.DAY_OF_MONTH, 1)
        viewingMonthCal = c2
    }

    Column(modifier = Modifier.fillMaxWidth().background(Color(0x1AFFFFFF), RoundedCornerShape(12.dp)).padding(16.dp)) {
        val monthStr = if (isWeekly) {
            java.text.SimpleDateFormat("yyyy년 M월", java.util.Locale.getDefault()).format(viewingWeekStart.time)
        } else {
            java.text.SimpleDateFormat("yyyy년 M월", java.util.Locale.getDefault()).format(viewingMonthCal.time)
        }
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                if (isWeekly) {
                    val newWeek = java.util.Calendar.getInstance().apply {
                        time = viewingWeekStart.time
                        add(java.util.Calendar.WEEK_OF_YEAR, -1)
                    }
                    viewingWeekStart = newWeek
                } else {
                    val newMonth = java.util.Calendar.getInstance().apply {
                        time = viewingMonthCal.time
                        add(java.util.Calendar.MONTH, -1)
                    }
                    viewingMonthCal = newMonth
                }
            }) {
                Text("◀", color = Color.White, fontSize = 20.sp)
            }
            
            Text(monthStr, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            
            IconButton(onClick = {
                if (isWeekly) {
                    val newWeek = java.util.Calendar.getInstance().apply {
                        time = viewingWeekStart.time
                        add(java.util.Calendar.WEEK_OF_YEAR, 1)
                    }
                    viewingWeekStart = newWeek
                } else {
                    val newMonth = java.util.Calendar.getInstance().apply {
                        time = viewingMonthCal.time
                        add(java.util.Calendar.MONTH, 1)
                    }
                    viewingMonthCal = newMonth
                }
            }) {
                Text("▶", color = Color.White, fontSize = 20.sp)
            }
        }
        
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("일", "월", "화", "수", "목", "금", "토").forEach { day ->
                Text(day, color = if(day == "일") Color.Red else if(day == "토") Color(0xFF4285F4) else Color.White, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        
        val daysToRender = mutableListOf<java.util.Calendar?>()
        if (isWeekly) {
            for (i in 0 until 7) {
                daysToRender.add(java.util.Calendar.getInstance().apply {
                    time = viewingWeekStart.time
                    add(java.util.Calendar.DAY_OF_MONTH, i)
                })
            }
        } else {
            val firstDayOfWeek = viewingMonthCal.get(java.util.Calendar.DAY_OF_WEEK) - 1
            val daysInMonth = viewingMonthCal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
            for (i in 0 until firstDayOfWeek) { daysToRender.add(null) }
            for (i in 1..daysInMonth) {
                daysToRender.add(java.util.Calendar.getInstance().apply {
                    time = viewingMonthCal.time
                    set(java.util.Calendar.DAY_OF_MONTH, i)
                })
            }
        }
        
        val rows = daysToRender.chunked(7)
        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (i in 0 until 7) {
                    val dayCal = row.getOrNull(i)
                    if (dayCal != null) {
                        val fullDate = sdf.format(dayCal.time)
                        val dayStr = dayCal.get(java.util.Calendar.DAY_OF_MONTH).toString()
                        
                        val dummy = refreshTrigger
                        val stepData = repo.getStepData(fullDate)
                        val steps = stepData.steps
                        val dailyGoal = if (stepData.goal > 0) stepData.goal else repo.getDefaultStepGoal()
                        val progress = (steps.toFloat() / dailyGoal).coerceIn(0f, 1f)
                        val hasMemos = repo.getMemos(fullDate).isNotEmpty()
                        val hasPath = repo.getDailyPath(fullDate).isNotEmpty()
                        val isSelected = fullDate == selectedDate
                        
                        val sizeMod = if (isWeekly) 40.dp else 24.dp
                        val textMod = if (isWeekly) 14.sp else 12.sp
                        val isGoalReached = steps > 0 && steps >= dailyGoal
                        val cellColor = if (isGoalReached) Color(0xFFFFD700) else Color(0xFF00E5FF)
                        
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .background(if (isSelected) Color(0x3300E5FF) else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickable { onDateSelected(fullDate) }
                                .padding(vertical = if (isWeekly) 8.dp else 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(dayStr, color = Color.White, fontSize = textMod)
                            Spacer(modifier = Modifier.height(if (isWeekly) 8.dp else 2.dp))
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(sizeMod)) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxSize(),
                                    color = cellColor,
                                    trackColor = Color(0x33FFFFFF),
                                    strokeWidth = if (isWeekly) 4.dp else 2.dp
                                )
                                if (hasMemos || hasPath) {
                                    Box(modifier = Modifier.size(if (isWeekly) 8.dp else 6.dp).background(if (hasPath) Color(0xFF4285F4) else Color(0xFFFFB74D), androidx.compose.foundation.shape.CircleShape).align(Alignment.BottomEnd))
                                }
                            }
                            if (isWeekly) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    if (isGoalReached) "⭐ $steps" else "$steps",
                                    color = if (steps > 0) cellColor else Color.Gray,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
