package com.example.alarmapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.util.Calendar
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HospitalScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repo = remember { HealthRepository(context) }
    var visits by remember { mutableStateOf(repo.getVisits().sortedBy { it.date + it.visitTime }) }
    var showAddDialog by remember { mutableStateOf(false) }

    var showEditDialog by remember { mutableStateOf(false) }
    var editingVisit by remember { mutableStateOf<HospitalVisit?>(null) }

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🏥 병원 일정 관리", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF00E5FF))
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

        LazyColumn(modifier = Modifier.weight(1f)) {
            items(visits) { visit ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .background(Color(0x1AFFFFFF), shape = RoundedCornerShape(16.dp))
                        .border(1.dp, Color(0x22FFFFFF), shape = RoundedCornerShape(16.dp))
                        .clickable {
                            editingVisit = visit
                            showEditDialog = true
                        }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("예약 날짜: ${visit.date}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text("방문: ${visit.visitTime}", color = Color(0xFFFFB74D), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("오전 알림: ${visit.morningAlarmTime}", color = Color(0xAAFFFFFF))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("내용: ${visit.note}", color = Color.White)
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var dateInput by remember { mutableStateOf("") }
        var timeInput by remember { mutableStateOf("") }
        var morningInput by remember { mutableStateOf("08:00") }
        var noteInput by remember { mutableStateOf("") }

        Dialog(onDismissRequest = { showAddDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B), shape = RoundedCornerShape(24.dp))
                    .padding(24.dp)
            ) {
                Column {
                    Text("새 병원 일정 추가", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = dateInput,
                        onValueChange = { dateInput = it },
                        label = { Text("날짜 (예: 2026-06-25)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = timeInput,
                        onValueChange = { timeInput = it },
                        label = { Text("예약 시간 (예: 14:30)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = morningInput,
                        onValueChange = { morningInput = it },
                        label = { Text("당일 오전 알림 시간 (예: 08:00)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("내용 (예: 정기 검진)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showAddDialog = false }) { Text("취소", color = Color.White) }
                        Button(
                            onClick = {
                                if (dateInput.isNotEmpty() && timeInput.isNotEmpty()) {
                                    val newVisit = HospitalVisit(UUID.randomUUID().toString(), dateInput, timeInput, morningInput, noteInput)
                                    val currentVisits = repo.getVisits().toMutableList()
                                    currentVisits.add(newVisit)
                                    repo.saveVisits(currentVisits)
                                    visits = repo.getVisits().sortedBy { it.date + it.visitTime }
                                    scheduleHospitalAlarms(context, newVisit)
                                    showAddDialog = false
                                }
                            }
                        ) { Text("추가") }
                    }
                }
            }
        }
    }
    
    if (showEditDialog && editingVisit != null) {
        var dateInput by remember { mutableStateOf(editingVisit!!.date) }
        var timeInput by remember { mutableStateOf(editingVisit!!.visitTime) }
        var morningInput by remember { mutableStateOf(editingVisit!!.morningAlarmTime) }
        var noteInput by remember { mutableStateOf(editingVisit!!.note) }

        Dialog(onDismissRequest = { showEditDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B), shape = RoundedCornerShape(24.dp))
                    .padding(24.dp)
            ) {
                Column {
                    Text("병원 일정 수정", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = dateInput,
                        onValueChange = { dateInput = it },
                        label = { Text("날짜 (예: 2026-06-25)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = timeInput,
                        onValueChange = { timeInput = it },
                        label = { Text("예약 시간 (예: 14:30)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = morningInput,
                        onValueChange = { morningInput = it },
                        label = { Text("당일 오전 알림 시간 (예: 08:00)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("내용 (예: 정기 검진)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Button(
                            onClick = {
                                // Delete
                                val currentVisits = repo.getVisits().toMutableList()
                                currentVisits.removeAll { it.id == editingVisit!!.id }
                                repo.saveVisits(currentVisits)
                                visits = repo.getVisits().sortedBy { it.date + it.visitTime }
                                
                                // Cancel alarms
                                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                                val intent = Intent(context, HospitalReceiver::class.java)
                                val pi1 = PendingIntent.getBroadcast(context, editingVisit!!.id.hashCode() + 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                                val pi2 = PendingIntent.getBroadcast(context, editingVisit!!.id.hashCode() + 2, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                                alarmManager.cancel(pi1)
                                alarmManager.cancel(pi2)
                                
                                showEditDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252))
                        ) { Text("삭제") }
                        
                        Row {
                            TextButton(onClick = { showEditDialog = false }) { Text("취소", color = Color.White) }
                            Button(
                                onClick = {
                                    if (dateInput.isNotEmpty() && timeInput.isNotEmpty()) {
                                        val updatedVisit = editingVisit!!.copy(
                                            date = dateInput,
                                            visitTime = timeInput,
                                            morningAlarmTime = morningInput,
                                            note = noteInput
                                        )
                                        val currentVisits = repo.getVisits().toMutableList()
                                        val index = currentVisits.indexOfFirst { it.id == updatedVisit.id }
                                        if (index != -1) {
                                            currentVisits[index] = updatedVisit
                                            repo.saveVisits(currentVisits)
                                            visits = repo.getVisits().sortedBy { it.date + it.visitTime }
                                            scheduleHospitalAlarms(context, updatedVisit) // this will overwrite the old alarm if id matches
                                        }
                                        showEditDialog = false
                                    }
                                }
                            ) { Text("저장") }
                        }
                    }
                }
            }
        }
    }
}

fun scheduleHospitalAlarms(context: Context, visit: HospitalVisit) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val dateParts = visit.date.split("-")
    if (dateParts.size != 3) return
    val year = dateParts[0].toIntOrNull() ?: return
    val month = (dateParts[1].toIntOrNull() ?: return) - 1
    val day = dateParts[2].toIntOrNull() ?: return

    // Morning Alarm
    val morningParts = visit.morningAlarmTime.split(":")
    if (morningParts.size == 2) {
        val mHour = morningParts[0].toIntOrNull() ?: 8
        val mMin = morningParts[1].toIntOrNull() ?: 0
        val mCalendar = Calendar.getInstance().apply {
            set(year, month, day, mHour, mMin, 0)
        }
        val intent = Intent(context, HospitalReceiver::class.java).apply {
            putExtra("VISIT_ID", visit.id)
            putExtra("IS_MORNING", true)
            putExtra("TIME_STR", visit.visitTime)
            putExtra("NOTE", visit.note)
        }
        val pi = PendingIntent.getBroadcast(context, visit.id.hashCode() + 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        try { alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, mCalendar.timeInMillis, pi) } catch (e: Exception) {}
    }

    // 2-Hour Before Alarm
    val timeParts = visit.visitTime.split(":")
    if (timeParts.size == 2) {
        val tHour = timeParts[0].toIntOrNull() ?: 12
        val tMin = timeParts[1].toIntOrNull() ?: 0
        val tCalendar = Calendar.getInstance().apply {
            set(year, month, day, tHour, tMin, 0)
            add(Calendar.HOUR_OF_DAY, -2) // 2 hours before
        }
        val intent = Intent(context, HospitalReceiver::class.java).apply {
            putExtra("VISIT_ID", visit.id)
            putExtra("IS_MORNING", false)
            putExtra("TIME_STR", visit.visitTime)
            putExtra("NOTE", visit.note)
        }
        val pi = PendingIntent.getBroadcast(context, visit.id.hashCode() + 2, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        try { alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, tCalendar.timeInMillis, pi) } catch (e: Exception) {}
    }
}
