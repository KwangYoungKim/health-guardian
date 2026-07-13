package com.example.alarmapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicationScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repo = remember { HealthRepository(context) }
    var meds by remember { mutableStateOf(repo.getMedications()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingMed by remember { mutableStateOf<MedicationItem?>(null) }

    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    var todayDate by remember { mutableStateOf(sdf.format(Date())) }
    var logs by remember { mutableStateOf(repo.getLogs(todayDate)) }

    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000L) // Poll every second for simplicity to catch background updates
            val newDate = sdf.format(Date())
            if (newDate != todayDate) {
                todayDate = newDate
            }
            logs = repo.getLogs(todayDate)
            meds = repo.getMedications() // Refresh meds as well just in case
        }
    }

    var selectedTab by remember { mutableStateOf(0) }
    
    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("💊 약 복용 관리", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF00E5FF))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val meetRepo = remember { MeetRepository(context) }
                val nickname = meetRepo.getUserName()
                val displayNick = if (nickname.length > 10) nickname.take(10) else nickname
                Text("👤 $displayNick", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 6.dp))
                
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
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF00E5FF))
                        .clickable { showAddDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Text("➕", fontSize = 16.sp)
                }
            }
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.Transparent,
            contentColor = Color(0xFF00E5FF),
            modifier = Modifier.padding(bottom = 16.dp)
        ) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) { Text("오늘 현황", modifier = Modifier.padding(12.dp)) }
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }) { Text("월간 캘린더", modifier = Modifier.padding(12.dp)) }
        }

        if (selectedTab == 0) {
            // Medication List for Today
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(meds.filter { it.createdAt <= todayDate }) { med ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .background(Color(0x1AFFFFFF), shape = RoundedCornerShape(16.dp))
                            .border(1.dp, Color(0x22FFFFFF), shape = RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(med.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Row {
                                    TextButton(onClick = { editingMed = med }) { Text("수정", color = Color(0xFF00E5FF)) }
                                    TextButton(onClick = { 
                                        val currentMeds = repo.getMedications().toMutableList()
                                        currentMeds.removeAll { it.id == med.id }
                                        repo.saveMedications(currentMeds)
                                        cancelMedicationAlarms(context, med)
                                        meds = currentMeds
                                    }) { Text("삭제", color = Color(0xFFFF5252)) }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("알람 시간: ${med.times.joinToString(", ")}", color = Color(0xAAFFFFFF))
                            
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("오늘 ($todayDate) 복용 현황", color = Color.White, fontWeight = FontWeight.Bold)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                med.times.forEach { timeStr ->
                                    val log = logs.find { it.pillId == med.id && it.time == timeStr }
                                    val isTaken = log?.isTaken ?: false
                                    val isMissed = log != null && !log.isTaken
                                    
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(timeStr, fontSize = 12.sp, color = Color.White)
                                        Button(
                                            onClick = {
                                                repo.setLog(todayDate, med.id, timeStr, !isTaken)
                                                logs = repo.getLogs(todayDate)
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isTaken) Color(0xFF4CAF50) else if (isMissed) Color(0xFFFF5252) else Color(0x44FFFFFF)
                                            ),
                                            contentPadding = PaddingValues(4.dp),
                                            modifier = Modifier.size(48.dp),
                                            shape = RoundedCornerShape(24.dp)
                                        ) {
                                            Text(if (isTaken) "O" else if (isMissed) "X" else "-", color = Color.White, fontSize = 16.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Monthly Calendar View
            MonthlyCalendarView(repo, meds)
        }
    }

    if (showAddDialog) {
        var pillName by remember { mutableStateOf("") }
        var timesInput by remember { mutableStateOf("") }
        var createdAtInput by remember { mutableStateOf(todayDate) }
        Dialog(onDismissRequest = { showAddDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B), shape = RoundedCornerShape(24.dp))
                    .padding(24.dp)
            ) {
                Column {
                    Text("새로운 약 추가", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = pillName,
                        onValueChange = { pillName = it },
                        label = { Text("약 이름") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = timesInput,
                        onValueChange = { timesInput = it },
                        label = { Text("시간 설정 (예: 08:00, 13:00)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = createdAtInput,
                        onValueChange = { createdAtInput = it },
                        label = { Text("복용 시작일 (YYYY-MM-DD)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showAddDialog = false }) { Text("취소", color = Color.White) }
                        Button(
                            onClick = {
                                val timesList = timesInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                if (pillName.isNotEmpty() && timesList.isNotEmpty()) {
                                    val newMed = MedicationItem(UUID.randomUUID().toString(), pillName, timesList, createdAtInput)
                                    val currentMeds = repo.getMedications().toMutableList()
                                    currentMeds.add(newMed)
                                    repo.saveMedications(currentMeds)
                                    meds = repo.getMedications()
                                    scheduleMedicationAlarms(context, newMed)
                                    showAddDialog = false
                                }
                            }
                        ) { Text("추가") }
                    }
                }
            }
        }
    }

    editingMed?.let { medToEdit ->
        var editName by remember { mutableStateOf(medToEdit.name) }
        var editTimes by remember { mutableStateOf(medToEdit.times.joinToString(", ")) }
        var editCreatedAt by remember { mutableStateOf(medToEdit.createdAt) }
        Dialog(onDismissRequest = { editingMed = null }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B), shape = RoundedCornerShape(24.dp))
                    .padding(24.dp)
            ) {
                Column {
                    Text("약 정보 수정", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("약 이름") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editTimes,
                        onValueChange = { editTimes = it },
                        label = { Text("시간 설정 (예: 08:00, 13:00)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editCreatedAt,
                        onValueChange = { editCreatedAt = it },
                        label = { Text("복용 시작일 (YYYY-MM-DD)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { editingMed = null }) { Text("취소", color = Color.White) }
                        Button(
                            onClick = {
                                val timesList = editTimes.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                if (editName.isNotEmpty() && timesList.isNotEmpty()) {
                                    val currentMeds = repo.getMedications().toMutableList()
                                    val idx = currentMeds.indexOfFirst { it.id == medToEdit.id }
                                    if (idx != -1) {
                                        cancelMedicationAlarms(context, medToEdit)
                                        repo.updateMedicationTimeInLogs(medToEdit.id, medToEdit.times, timesList)
                                        val updatedMed = medToEdit.copy(name = editName, times = timesList, createdAt = editCreatedAt)
                                        currentMeds[idx] = updatedMed
                                        repo.saveMedications(currentMeds)
                                        scheduleMedicationAlarms(context, updatedMed)
                                        meds = currentMeds
                                    }
                                    editingMed = null
                                }
                            }
                        ) { Text("저장") }
                    }
                }
            }
        }
    }
}

fun scheduleMedicationAlarms(context: Context, med: MedicationItem) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    
    med.times.forEach { timeStr ->
        val parts = timeStr.split(":")
        if (parts.size == 2) {
            val hour = parts[0].toIntOrNull() ?: 0
            val min = parts[1].toIntOrNull() ?: 0
            
            val calendar = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, min)
                set(Calendar.SECOND, 0)
                if (before(Calendar.getInstance())) {
                    add(Calendar.DAY_OF_MONTH, 1)
                }
            }
            
            val intent = Intent(context, MedicationReceiver::class.java).apply {
                putExtra("PILL_ID", med.id)
                putExtra("PILL_NAME", med.name)
                putExtra("TIME_STR", timeStr)
            }
            
            val pendingIntent = PendingIntent.getBroadcast(
                context, (med.id.hashCode() + timeStr.hashCode()), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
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
                e.printStackTrace()
            }
        }
    }
}

@Composable
fun MonthlyCalendarView(repo: HealthRepository, meds: List<MedicationItem>) {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val monthSdf = SimpleDateFormat("yyyy년 MM월", Locale.getDefault())
    
    var currentMonth by remember { mutableStateOf(Calendar.getInstance()) }
    var selectedDate by remember { mutableStateOf<String?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }
    
    val daysInMonth = currentMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOfMonth = Calendar.getInstance().apply {
        time = currentMonth.time
        set(Calendar.DAY_OF_MONTH, 1)
    }.get(Calendar.DAY_OF_WEEK) - 1 // 0 = Sunday
    
    val days = (1..daysInMonth).toList()
    val paddingDays = List(firstDayOfMonth) { 0 }
    val allDays = paddingDays + days
    
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { 
                val newCal = currentMonth.clone() as Calendar
                newCal.add(Calendar.MONTH, -1)
                currentMonth = newCal 
            }) { Text("◀", color = Color.White) }
            
            Text(monthSdf.format(currentMonth.time), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            
            IconButton(onClick = { 
                val newCal = currentMonth.clone() as Calendar
                newCal.add(Calendar.MONTH, 1)
                currentMonth = newCal 
            }) { Text("▶", color = Color.White) }
        }
        
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("일", "월", "화", "수", "목", "금", "토").forEach {
                Text(it, color = Color(0xAAFFFFFF), modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        
        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            modifier = Modifier.fillMaxWidth().height(300.dp)
        ) {
            items(allDays) { day ->
                if (day == 0) {
                    Box(modifier = Modifier.aspectRatio(1f))
                } else {
                    val dateCal = currentMonth.clone() as Calendar
                    dateCal.set(Calendar.DAY_OF_MONTH, day)
                    val dateStr = sdf.format(dateCal.time)
                    val todayStr = sdf.format(Date())
                    // Just reading refreshTrigger to force recompose when it changes
                    val r = refreshTrigger
                    val logs = repo.getLogs(dateStr)
                    
                    val validMeds = meds.filter { it.createdAt <= dateStr }
                    val expectedLogs = validMeds.sumOf { it.times.size }
                    
                    // Count only logs that correspond to valid medications and their scheduled times
                    val takenLogs = logs.count { log -> 
                        log.isTaken && validMeds.any { it.id == log.pillId && it.times.contains(log.time) }
                    }
                    
                    val boxColor = if (dateStr > todayStr || expectedLogs == 0) Color.Transparent
                                  else if (takenLogs >= expectedLogs) Color(0xFF4CAF50) // All taken
                                  else if (takenLogs > 0) Color(0xFFFFB74D) // Partially taken
                                  else Color(0xFFFF5252) // None taken
                    
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .padding(2.dp)
                            .background(if (dateStr == selectedDate) Color(0x44FFFFFF) else Color.Transparent, RoundedCornerShape(8.dp))
                            .clickable { selectedDate = dateStr },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(day.toString(), color = Color.White, fontSize = 14.sp)
                            if (expectedLogs > 0 && dateStr <= todayStr) {
                                Box(modifier = Modifier.size(6.dp).background(boxColor, RoundedCornerShape(3.dp)))
                            }
                        }
                    }
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        selectedDate?.let { date ->
            Text("$date 복용 기록", color = Color(0xFF00E5FF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            val r = refreshTrigger
            val logs = repo.getLogs(date)
            LazyColumn {
                items(meds.filter { it.createdAt <= date }) { med ->
                    Text(med.name, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        med.times.forEach { t ->
                            val log = logs.find { l -> l.pillId == med.id && l.time == t }
                            val isTaken = log?.isTaken ?: false
                            val isMissed = log != null && !log.isTaken
                            
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(t, fontSize = 12.sp, color = Color.White)
                                Button(
                                    onClick = {
                                        repo.setLog(date, med.id, t, !isTaken)
                                        refreshTrigger++
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isTaken) Color(0xFF4CAF50) else if (isMissed) Color(0xFFFF5252) else Color(0x44FFFFFF)
                                    ),
                                    contentPadding = PaddingValues(4.dp),
                                    modifier = Modifier.size(48.dp),
                                    shape = RoundedCornerShape(24.dp)
                                ) {
                                    Text(if (isTaken) "O" else if (isMissed) "X" else "-", color = Color.White, fontSize = 16.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun cancelMedicationAlarms(context: Context, med: MedicationItem) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    med.times.forEach { timeStr ->
        val intent = Intent(context, MedicationReceiver::class.java).apply {
            putExtra("PILL_ID", med.id)
            putExtra("PILL_NAME", med.name)
            putExtra("TIME_STR", timeStr)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context, (med.id.hashCode() + timeStr.hashCode()), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }
}
