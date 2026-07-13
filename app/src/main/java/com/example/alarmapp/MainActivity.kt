package com.example.alarmapp

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff

class MainActivity : ComponentActivity() {
    private lateinit var repo: AlarmRepository
    private lateinit var meetRepo: MeetRepository
    
    private var selectedRingtoneUri by mutableStateOf<Uri?>(null)
    
    // State for in-app popup
    private val ringingAlarmState = mutableStateOf<Pair<Int, String>?>(null)
    
    // State for pending meet invites
    private var pendingRoomCode by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val roomCode = intent.getStringExtra("join_room_code")
        if (roomCode != null) {
            pendingRoomCode = roomCode
        }
    }

    private fun showInviteNotification(roomCode: String) {
        val channelId = "meet_invites"
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(channelId, "초대 알림", android.app.NotificationManager.IMPORTANCE_HIGH)
            notificationManager.createNotificationChannel(channel)
        }
        
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("join_room_code", roomCode)
        }
        val pendingIntent = PendingIntent.getActivity(this, roomCode.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        
        val builder = androidx.core.app.NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("새로운 Meet 초대!")
            .setContentText("누군가 방 [$roomCode]에 초대했습니다. 터치하여 입장하세요.")
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            
        notificationManager.notify(roomCode.hashCode(), builder.build())
    }

    private val alarmPopupReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == "com.example.alarmapp.ALARM_TRIGGERED") {
                val alarmId = intent.getIntExtra("ALARM_ID", -1)
                val title = intent.getStringExtra("ALARM_TITLE") ?: "알람"
                if (alarmId != -1) {
                    ringingAlarmState.value = Pair(alarmId, title)
                }
            }
        }
    }

    private val medPopupReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == "com.example.alarmapp.MED_ALARM_TRIGGERED") {
                val pillId = intent.getStringExtra("PILL_ID") ?: return
                val title = intent.getStringExtra("PILL_NAME") ?: "약"
                val timeStr = intent.getStringExtra("TIME_STR") ?: return
                ringingAlarmState.value = Pair(title.hashCode(), "💊 $title ($timeStr)\n알람을 멈추면 복용 완료 처리됩니다.")
            }
        }
    }

    private val hospitalPopupReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == "com.example.alarmapp.HOSPITAL_ALARM_TRIGGERED") {
                val title = intent.getStringExtra("TITLE") ?: "병원 일정"
                val message = intent.getStringExtra("MESSAGE") ?: ""
                ringingAlarmState.value = Pair(title.hashCode(), "$title\n$message")
            }
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (!isGranted) {
            Toast.makeText(this, "Notification permission is required", Toast.LENGTH_SHORT).show()
        }
    }

    private val ringtonePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val uri: Uri? = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            selectedRingtoneUri = uri
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = AlarmRepository(this)
        meetRepo = MeetRepository(applicationContext)
        meetRepo.signInAnonymously { success ->
            if (success) {
                android.util.Log.d("MainActivity", "Firebase Auth Success")
                meetRepo.listenForInvites { roomCode ->
                    showInviteNotification(roomCode)
                }
            }
        }
        
        val initialRoom = intent.getStringExtra("join_room_code")
        if (initialRoom != null) {
            pendingRoomCode = initialRoom
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        // Register receivers
        val filter1 = IntentFilter("com.example.alarmapp.ALARM_TRIGGERED")
        val filter2 = IntentFilter("com.example.alarmapp.MED_ALARM_TRIGGERED")
        val filter3 = IntentFilter("com.example.alarmapp.HOSPITAL_ALARM_TRIGGERED")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(alarmPopupReceiver, filter1, Context.RECEIVER_NOT_EXPORTED)
            registerReceiver(medPopupReceiver, filter2, Context.RECEIVER_NOT_EXPORTED)
            registerReceiver(hospitalPopupReceiver, filter3, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(alarmPopupReceiver, filter1)
            registerReceiver(medPopupReceiver, filter2)
            registerReceiver(hospitalPopupReceiver, filter3)
        }

        setContent {
            var hasProfile by remember { mutableStateOf(meetRepo.hasProfile()) }
            var selectedTab by remember { mutableStateOf(0) }
            var isEditingMemo by remember { mutableStateOf(false) }
            val tabs = listOf("알람", "약 복용", "병원", "걷기", "메모", "Meet")

            // if we have a pending room code, force tab to Meet
            LaunchedEffect(pendingRoomCode, hasProfile) {
                if (pendingRoomCode != null && hasProfile) {
                    selectedTab = 5
                }
            }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF00E5FF),
                    background = Color(0xFF0F172A),
                    surface = Color(0x33FFFFFF),
                    onSurface = Color.White
                )
            ) {
                if (!hasProfile) {
                    val context = LocalContext.current
                    ProfileSetupScreen(context = context, meetRepo = meetRepo, onProfileSaved = { name -> 
                        meetRepo.setUserName(name)
                        hasProfile = true
                    })
                } else {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        bottomBar = {
                            if (!isEditingMemo) {
                                NavigationBar(containerColor = Color(0xFF1E293B)) {
                                    tabs.forEachIndexed { index, title ->
                                        NavigationBarItem(
                                            selected = selectedTab == index,
                                            onClick = { selectedTab = index },
                                            icon = {
                                                Text(
                                                    when(index) {
                                                        0 -> "⏳"
                                                        1 -> "💊"
                                                        2 -> "🏥"
                                                        3 -> "👟"
                                                        4 -> "📝"
                                                        else -> "🤝"
                                                    }, fontSize = 20.sp
                                                )
                                            },
                                            label = { Text(title, color = if (selectedTab == index) Color(0xFF00E5FF) else Color.Gray) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = Color(0xFF00E5FF),
                                                unselectedIconColor = Color.Gray,
                                                indicatorColor = Color(0x44FFFFFF)
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color(0xFF0F2027), Color(0xFF203A43), Color(0xFF2C5364))
                                )
                            )
                    ) {
                        when (selectedTab) {
                            0 -> AlarmScreen()
                            1 -> MedicationScreen()
                            2 -> HospitalScreen()
                            3 -> WalkingScreen()
                            4 -> MemoScreen(onEditingChange = { isEditingMemo = it })
                            5 -> MeetScreen(meetRepo = meetRepo, initialRoomCode = pendingRoomCode, onRoomJoined = { pendingRoomCode = null })
                        }
                        
                        // Global ringing popup overlay
                        ringingAlarmState.value?.let { (id, title) ->
                            AlarmRingingDialog(title = title, onConfirm = {
                                stopAllSounds()
                                ringingAlarmState.value = null
                            })
                        }
                    }
                }
            }
        }
    }
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(alarmPopupReceiver)
        unregisterReceiver(medPopupReceiver)
        unregisterReceiver(hospitalPopupReceiver)
    }

    override fun onResume() {
        super.onResume()
    }
    
    private fun stopAllSounds() {
        startService(Intent(this, AlarmSoundService::class.java).apply { action = "STOP_SOUND" })
        startService(Intent(this, MedicationSoundService::class.java).apply { action = "STOP_AND_MARK_TAKEN" })
        startService(Intent(this, HospitalSoundService::class.java).apply { action = "STOP_SOUND" })
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun AlarmScreen(modifier: Modifier = Modifier) {
        var minuteInput by remember { mutableStateOf("") }
        var titleInput by remember { mutableStateOf("") }
        var alarms by remember { mutableStateOf(repo.getAlarms()) }
        var showDialog by remember { mutableStateOf(false) }
        var currentTime by remember { mutableStateOf(System.currentTimeMillis()) }

        LaunchedEffect(Unit) {
            while (true) {
                delay(1000L)
                currentTime = System.currentTimeMillis()
                alarms = repo.getAlarms()
            }
        }

        var showAddAlarmCard by remember { mutableStateOf(false) }

        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "다중알람",
                    fontSize = 20.sp,
                    color = Color(0xFF00E5FF),
                    fontWeight = FontWeight.ExtraBold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val nickname = (LocalContext.current as MainActivity).meetRepo.getUserName()
                    val displayNick = if (nickname.length > 10) nickname.take(10) else nickname
                    Text("👤 $displayNick", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 6.dp))
                    
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF4285F4))
                            .clickable { showAddAlarmCard = !showAddAlarmCard },
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = if (showAddAlarmCard) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = "Toggle Add Alarm",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFFF5252))
                            .clickable { stopAllSounds() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🔕", fontSize = 16.sp)
                    }
                }
            }

            // Glassmorphic Card for input
            if (showAddAlarmCard) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp)
                        .background(Color(0x22FFFFFF), shape = RoundedCornerShape(16.dp))
                        .border(1.dp, Color(0x33FFFFFF), shape = RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        OutlinedTextField(
                            value = titleInput,
                            onValueChange = { titleInput = it },
                            label = { Text("알람 제목 (예: 휴식, 회의)", color = Color(0xAAFFFFFF)) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF00E5FF),
                                unfocusedBorderColor = Color(0x55FFFFFF),
                                focusedLabelColor = Color(0xAAFFFFFF),
                                unfocusedLabelColor = Color(0xAAFFFFFF)
                            ),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            singleLine = true
                        )
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = minuteInput,
                                onValueChange = { minuteInput = it },
                                label = { Text("알람 추가 (분)", color = Color(0xAAFFFFFF)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFF00E5FF),
                                    unfocusedBorderColor = Color(0x55FFFFFF),
                                    focusedLabelColor = Color(0xAAFFFFFF),
                                    unfocusedLabelColor = Color(0xAAFFFFFF)
                                ),
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { openRingtonePicker() },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF00E5FF))
                            ) {
                                Text(if (selectedRingtoneUri != null) "🎵 벨소리 선택됨" else "🎵 벨소리 선택")
                            }
                            Button(
                                onClick = {
                                    val mins = minuteInput.toIntOrNull()
                                    if (mins != null && mins > 0) {
                                        addAlarm(mins, titleInput, selectedRingtoneUri?.toString() ?: "")
                                        alarms = repo.getAlarms()
                                        minuteInput = ""
                                        titleInput = ""
                                        selectedRingtoneUri = null
                                        showAddAlarmCard = false // Hide after adding
                                    } else {
                                        Toast.makeText(this@MainActivity, "올바른 분(숫자)을 입력하세요", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF), contentColor = Color.Black),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("알람 추가", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Text("설정된 알람 목록", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start).padding(bottom = 12.dp), color = Color(0xAAFFFFFF))

            if (alarms.isEmpty()) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text("설정된 알람이 없습니다.", color = Color(0x77FFFFFF), fontSize = 16.sp)
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(alarms, key = { it.id }) { alarm ->
                        AlarmRow(
                            alarm = alarm,
                            currentTime = currentTime,
                            onCancel = {
                                cancelAlarm(alarm.id)
                                alarms = repo.getAlarms()
                            },
                            onToggleSkip = {
                                val updated = alarm.copy(skipNext = !alarm.skipNext)
                                repo.updateAlarm(updated)
                                alarms = repo.getAlarms()
                            },
                            onToggleRunning = {
                                toggleRunning(alarm.id)
                                alarms = repo.getAlarms()
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Button(
                    onClick = { showDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x44FFFFFF), contentColor = Color.White)
                ) {
                    Text("진행창 보기", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { finish() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x44FFFFFF), contentColor = Color.White)
                ) {
                    Text("닫기", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (showDialog) {
            OngoingAlarmsDialog(alarms, currentTime, onDismiss = { showDialog = false }, onCancel = { alarmId ->
                cancelAlarm(alarmId)
                alarms = repo.getAlarms()
            })
        }
    }

    private fun openRingtonePicker() {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        }
        ringtonePickerLauncher.launch(intent)
    }

    @Composable
    fun AlarmRow(alarm: AlarmItem, currentTime: Long, onCancel: () -> Unit, onToggleSkip: () -> Unit, onToggleRunning: () -> Unit) {
        val remaining = if (alarm.isRunning) {
            maxOf(0L, alarm.nextTriggerTimeMillis - currentTime)
        } else {
            alarm.remainingTimeMillis
        }
        val mins = remaining / 60000
        val secs = (remaining % 60000) / 1000
        val timeString = String.format("%02d:%02d", mins, secs)
        val titleText = if (alarm.title.isNotEmpty()) "[${alarm.title}] " else ""

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .background(Color(0x1AFFFFFF), shape = RoundedCornerShape(16.dp))
                .border(1.dp, Color(0x22FFFFFF), shape = RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            "⏰ $titleText${alarm.intervalMinutes}분 알람", 
                            fontSize = 18.sp, 
                            fontWeight = FontWeight.Bold, 
                            color = Color.White,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        
                        val statusText = if (!alarm.isRunning) "일시정지됨" else if (alarm.skipNext) "이번 건너뛰기됨" else ""
                        Text(
                            text = "남은 시간: $timeString" + if (statusText.isNotEmpty()) " ($statusText)" else "",
                            fontSize = 14.sp,
                            color = if (!alarm.isRunning) Color(0xFFFF5252) else if (alarm.skipNext) Color(0xFFFFB74D) else Color(0xFF00E5FF),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onToggleRunning) {
                            Text(if (alarm.isRunning) "⏸" else "▶", fontSize = 28.sp, color = Color.White)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onCancel,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("해제", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Switch(
                        checked = alarm.skipNext,
                        onCheckedChange = { onToggleSkip() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFFFFB74D)
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "이번 알람 건너뛰기",
                        color = Color(0xAAFFFFFF),
                        fontSize = 14.sp
                    )
                }
            }
        }
    }

    @Composable
    fun OngoingAlarmsDialog(alarms: List<AlarmItem>, currentTime: Long, onDismiss: () -> Unit, onCancel: (Int) -> Unit) {
        Dialog(onDismissRequest = onDismiss) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xE61E293B), shape = RoundedCornerShape(24.dp))
                    .border(1.dp, Color(0x33FFFFFF), shape = RoundedCornerShape(24.dp))
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("⏳ 진행 중인 알람", color = Color(0xFF00E5FF), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        TextButton(onClick = onDismiss) {
                            Text("✖", color = Color.White, fontSize = 20.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (alarms.isEmpty()) {
                        Text("진행 중인 알람이 없습니다.", color = Color(0xAAFFFFFF))
                    } else {
                        LazyColumn {
                            items(alarms, key = { it.id }) { alarm ->
                                val remaining = if (alarm.isRunning) {
                                    maxOf(0L, alarm.nextTriggerTimeMillis - currentTime)
                                } else {
                                    alarm.remainingTimeMillis
                                }
                                val mins = remaining / 60000
                                val secs = (remaining % 60000) / 1000
                                val timeString = String.format("%02d:%02d", mins, secs)
                                val titleText = if (alarm.title.isNotEmpty()) "[${alarm.title}]" else ""

                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("$titleText ${alarm.intervalMinutes}분", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                        if (!alarm.isRunning) {
                                            Text("일시정지됨", color = Color(0xFFFF5252), fontSize = 12.sp)
                                        } else if (alarm.skipNext) {
                                            Text("건너뛰기 예정", color = Color(0xFFFFB74D), fontSize = 12.sp)
                                        }
                                    }
                                    Text(timeString, color = if (!alarm.isRunning) Color(0xFFFF5252) else Color(0xFF00E5FF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    
    @Composable
    fun AlarmRingingDialog(title: String, onConfirm: () -> Unit) {
        Dialog(onDismissRequest = { /* Require explicit confirm */ }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B), shape = RoundedCornerShape(24.dp))
                    .border(2.dp, Color(0xFF00E5FF), shape = RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("⏰ 알람 발생!", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color(0xFF00E5FF))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(title, fontSize = 20.sp, color = Color.White)
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF), contentColor = Color.Black),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("확인 (소리 끄기)", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp))
                    }
                }
            }
        }
    }

    private fun addAlarm(intervalMinutes: Int, title: String, ringtoneUri: String) {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val alarmId = System.currentTimeMillis().toInt()
        val nextTime = System.currentTimeMillis() + (intervalMinutes * 60 * 1000L)

        val alarmItem = AlarmItem(alarmId, intervalMinutes, nextTime, title, ringtoneUri, false)
        repo.addAlarm(alarmItem)

        val intent = Intent(this, AlarmReceiver::class.java).apply {
            putExtra("ALARM_ID", alarmId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            this, alarmId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTime, pendingIntent)
                } else {
                    val intent2 = Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    startActivity(intent2)
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTime, pendingIntent)
            }
            Toast.makeText(this, "알람이 추가되었습니다", Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(this, "권한이 거부되었습니다", Toast.LENGTH_SHORT).show()
        }
    }

    private fun cancelAlarm(alarmId: Int) {
        repo.removeAlarm(alarmId)
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, AlarmReceiver::class.java).apply {
            putExtra("ALARM_ID", alarmId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            this, alarmId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }

    private fun toggleRunning(alarmId: Int) {
        val alarm = repo.getAlarms().find { it.id == alarmId } ?: return
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, AlarmReceiver::class.java).apply { putExtra("ALARM_ID", alarmId) }
        val pendingIntent = PendingIntent.getBroadcast(
            this, alarmId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (alarm.isRunning) {
            // Pause it
            val remaining = maxOf(0L, alarm.nextTriggerTimeMillis - System.currentTimeMillis())
            val updated = alarm.copy(isRunning = false, remainingTimeMillis = remaining)
            repo.updateAlarm(updated)
            alarmManager.cancel(pendingIntent)
        } else {
            // Resume it
            val nextTime = System.currentTimeMillis() + alarm.remainingTimeMillis
            val updated = alarm.copy(isRunning = true, remainingTimeMillis = 0L, nextTriggerTimeMillis = nextTime)
            repo.updateAlarm(updated)
            
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTime, pendingIntent)
                    }
                } else {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTime, pendingIntent)
                }
            } catch (e: SecurityException) {
                // Ignore
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSetupScreen(
    context: Context,
    meetRepo: MeetRepository,
    onProfileSaved: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0F172A)), contentAlignment = Alignment.Center) {
        Card(
            modifier = Modifier.padding(32.dp).fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0x3300E5FF))
        ) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("환영합니다!", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 16.dp))
                Text("닉네임과 PIN 번호를 입력해주세요.\n기존 계정이 있다면 데이터가 자동 복구됩니다.", color = Color.Gray, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 24.dp))
                
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 10) name = it },
                    label = { Text("닉네임 (최대 10자)", color = Color.White) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00E5FF),
                        unfocusedBorderColor = Color.Gray,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                )

                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text("PIN 번호 (4자리 이상)", color = Color.White) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00E5FF),
                        unfocusedBorderColor = Color.Gray,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
                )

                if (errorMessage.isNotEmpty()) {
                    Text(errorMessage, color = Color.Red, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
                }
                
                Button(
                    onClick = {
                        if (name.isNotBlank() && pin.length >= 4) {
                            isLoading = true
                            errorMessage = ""
                            coroutineScope.launch {
                                try {
                                    val authReq = AuthRequest(name, pin)
                                    val response = ApiClient.instance.login(authReq)
                                    val userId = if (response.isSuccessful && response.body() != null) {
                                        // User exists, login successful
                                        val u = response.body()!!
                                        // Save UUID to meetRepo
                                        meetRepo.saveUserId(u.id)
                                        
                                        // Restore Data from server
                                        val memoRes = ApiClient.instance.getRichMemos(u.id)
                                        if (memoRes.isSuccessful) {
                                            val memoStorage = MemoStorage(context)
                                            memoStorage.saveAllMemos(memoRes.body() ?: emptyList())
                                        }
                                        val stepRes = ApiClient.instance.getSteps(u.id)
                                        if (stepRes.isSuccessful) {
                                            val healthRepo = HealthRepository(context)
                                            stepRes.body()?.forEach { healthRepo.saveStepData(it) }
                                        }
                                        val alarmRes = ApiClient.instance.getAlarms(u.id)
                                        if (alarmRes.isSuccessful) {
                                            val alarmRepo = AlarmRepository(context)
                                            alarmRes.body()?.forEach { alarmRepo.addAlarm(it) }
                                        }

                                        val healthRepo = HealthRepository(context)
                                        val locMemoRes = ApiClient.instance.getMemos(u.id)
                                        if (locMemoRes.isSuccessful) {
                                            val locMemos = locMemoRes.body() ?: emptyList()
                                            if (locMemos.isNotEmpty()) {
                                                healthRepo.saveMemosInitial(locMemos)
                                            }
                                        }
                                        val hospRes = ApiClient.instance.getHospitals(u.id)
                                        if (hospRes.isSuccessful) {
                                            val visits = hospRes.body() ?: emptyList()
                                            if (visits.isNotEmpty()) {
                                                healthRepo.saveVisits(visits)
                                            }
                                        }
                                        val medRes = ApiClient.instance.getMedications(u.id)
                                        if (medRes.isSuccessful) {
                                            val medsMap = medRes.body() ?: emptyMap()
                                            try {
                                                val gson = com.google.gson.Gson()
                                                val itemsJson = gson.toJson(medsMap["items"])
                                                val logsJson = gson.toJson(medsMap["logs"])
                                                
                                                val itemsType = object : com.google.gson.reflect.TypeToken<List<MedicationItem>>() {}.type
                                                val logsType = object : com.google.gson.reflect.TypeToken<List<MedicationLog>>() {}.type
                                                
                                                val items: List<MedicationItem> = gson.fromJson(itemsJson, itemsType) ?: emptyList()
                                                val logs: List<MedicationLog> = gson.fromJson(logsJson, logsType) ?: emptyList()
                                                
                                                if (items.isNotEmpty()) {
                                                    healthRepo.saveMedications(items)
                                                }
                                                // Logs are saved per date in HealthData
                                                val logsByDate = logs.groupBy { it.date }
                                                for ((date, dateLogs) in logsByDate) {
                                                    healthRepo.saveLogs(date, dateLogs)
                                                }
                                            } catch (e: Exception) {
                                                e.printStackTrace()
                                            }
                                        }

                                        u.id
                                    } else {
                                        // User does not exist or wrong pin, try register
                                        val newId = meetRepo.getUserId() // current local UUID
                                        val newUser = UserResponse(newId, name, pin)
                                        val regRes = ApiClient.instance.register(newUser)
                                        if (regRes.isSuccessful) {
                                            newId
                                        } else {
                                            val errorBody = regRes.errorBody()?.string() ?: ""
                                            if (errorBody.contains("already exists", ignoreCase = true) || regRes.code() == 400) {
                                                errorMessage = "이미 사용 중인 닉네임입니다.\n본인 계정이라면 올바른 PIN을 입력하시고,\n새로 가입하시려면 다른 닉네임을 사용해 주세요."
                                            } else {
                                                errorMessage = "서버 통신 실패. 잠시 후 다시 시도해 주세요."
                                            }
                                            null
                                        }
                                    }

                                    if (userId != null) {
                                        onProfileSaved(name)
                                    }
                                } catch (e: Exception) {
                                    errorMessage = "서버 연결 오류: ${e.message}"
                                } finally {
                                    isLoading = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                    enabled = name.isNotBlank() && pin.length >= 4 && !isLoading
                ) {
                    Text(if (isLoading) "처리 중..." else "시작하기", color = Color.Black, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
