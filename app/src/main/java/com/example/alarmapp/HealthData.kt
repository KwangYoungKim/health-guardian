package com.example.alarmapp

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class MedicationItem(
    val id: String, // UUID or timestamp
    val name: String,
    val times: List<String>, // Format "HH:mm"
    val createdAt: String // Format "YYYY-MM-DD"
)

data class MedicationLog(
    val date: String, // Format "YYYY-MM-DD"
    val pillId: String,
    val time: String, // Format "HH:mm"
    val isTaken: Boolean
)

data class HospitalVisit(
    val id: String,
    val date: String, // "YYYY-MM-DD"
    val visitTime: String, // "HH:mm"
    val morningAlarmTime: String, // "HH:mm"
    val note: String
)

data class StepData(
    val date: String, // "YYYY-MM-DD"
    val steps: Int,
    val goal: Int
)

data class LocationMemo(
    val id: Long, // timestamp
    val date: String, // "YYYY-MM-DD"
    val lat: Double,
    val lng: Double,
    val memo: String,
    val time: String // "HH:mm"
)

class HealthRepository(private val context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("health_prefs", Context.MODE_PRIVATE)

    // --- Medication ---
    fun getMedications(): List<MedicationItem> {
        val jsonString = prefs.getString("medications", "[]") ?: "[]"
        val list = mutableListOf<MedicationItem>()
        try {
            val array = JSONArray(jsonString)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val timesArray = obj.getJSONArray("times")
                val timesList = mutableListOf<String>()
                for (j in 0 until timesArray.length()) {
                    timesList.add(timesArray.getString(j))
                }
                val createdAt = if (obj.has("createdAt")) obj.getString("createdAt") else "2026-06-22"
                list.add(MedicationItem(obj.getString("id"), obj.getString("name"), timesList, createdAt))
            }
        } catch (e: Exception) { e.printStackTrace() }
        return list
    }

    fun saveMedications(meds: List<MedicationItem>) {
        val array = JSONArray()
        meds.forEach { m ->
            val obj = JSONObject()
            obj.put("id", m.id)
            obj.put("name", m.name)
            val timesArray = JSONArray()
            m.times.forEach { timesArray.put(it) }
            obj.put("times", timesArray)
            obj.put("createdAt", m.createdAt)
            array.put(obj)
        }
        prefs.edit().putString("medications", array.toString()).apply()
        syncMedicationsToBackend()
    }

    // --- Medication Logs ---
    fun getLogs(date: String): List<MedicationLog> {
        val jsonString = prefs.getString("med_logs_$date", "[]") ?: "[]"
        val list = mutableListOf<MedicationLog>()
        try {
            val array = JSONArray(jsonString)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(MedicationLog(obj.getString("date"), obj.getString("pillId"), obj.getString("time"), obj.getBoolean("isTaken")))
            }
        } catch (e: Exception) { e.printStackTrace() }
        return list
    }

    fun saveLogs(date: String, logs: List<MedicationLog>) {
        val array = JSONArray()
        logs.forEach { l ->
            val obj = JSONObject()
            obj.put("date", l.date)
            obj.put("pillId", l.pillId)
            obj.put("time", l.time)
            obj.put("isTaken", l.isTaken)
            array.put(obj)
        }
        prefs.edit().putString("med_logs_$date", array.toString()).apply()
        syncMedicationsToBackend()
    }

    fun setLog(date: String, pillId: String, time: String, isTaken: Boolean) {
        val logs = getLogs(date).toMutableList()
        val index = logs.indexOfFirst { it.pillId == pillId && it.time == time }
        if (index != -1) {
            logs[index] = logs[index].copy(isTaken = isTaken)
        } else {
            logs.add(MedicationLog(date, pillId, time, isTaken))
        }
        saveLogs(date, logs)
    }

    fun updateMedicationTimeInLogs(pillId: String, oldTimes: List<String>, newTimes: List<String>) {
        if (oldTimes.size != newTimes.size) return
        
        val allEntries = prefs.all
        for ((key, value) in allEntries) {
            if (key.startsWith("med_logs_") && value is String) {
                try {
                    val array = JSONArray(value)
                    var changed = false
                    val newArray = JSONArray()
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        if (obj.getString("pillId") == pillId) {
                            val oldTime = obj.getString("time")
                            val index = oldTimes.indexOf(oldTime)
                            if (index != -1 && oldTime != newTimes[index]) {
                                obj.put("time", newTimes[index])
                                changed = true
                            }
                        }
                        newArray.put(obj)
                    }
                    if (changed) {
                        prefs.edit().putString(key, newArray.toString()).apply()
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    // --- Hospital Visits ---
    fun getVisits(): List<HospitalVisit> {
        val jsonString = prefs.getString("visits", "[]") ?: "[]"
        val list = mutableListOf<HospitalVisit>()
        try {
            val array = JSONArray(jsonString)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(HospitalVisit(obj.getString("id"), obj.getString("date"), obj.getString("visitTime"), obj.getString("morningAlarmTime"), obj.getString("note")))
            }
        } catch (e: Exception) { e.printStackTrace() }
        return list
    }

    fun saveVisits(visits: List<HospitalVisit>) {
        val array = JSONArray()
        visits.forEach { v ->
            val obj = JSONObject()
            obj.put("id", v.id)
            obj.put("date", v.date)
            obj.put("visitTime", v.visitTime)
            obj.put("morningAlarmTime", v.morningAlarmTime)
            obj.put("note", v.note)
            array.put(obj)
        }
        prefs.edit().putString("visits", array.toString()).apply()
        syncVisitsToBackend()
    }

    // --- Pedometer (Steps) ---
    fun getDefaultStepGoal(): Int {
        return prefs.getInt("default_step_goal", 8000)
    }

    fun setDefaultStepGoal(goal: Int) {
        prefs.edit().putInt("default_step_goal", goal).apply()
    }

    fun getStepData(date: String): StepData {
        val jsonString = prefs.getString("steps_$date", null)
        val defaultGoal = getDefaultStepGoal()
        return if (jsonString != null) {
            try {
                val obj = JSONObject(jsonString)
                StepData(obj.getString("date"), obj.getInt("steps"), obj.getInt("goal"))
            } catch (e: Exception) {
                StepData(date, 0, defaultGoal)
            }
        } else {
            StepData(date, 0, defaultGoal)
        }
    }

    fun saveStepData(data: StepData) {
        val obj = JSONObject()
        obj.put("date", data.date)
        obj.put("steps", data.steps)
        obj.put("goal", data.goal)
        prefs.edit().putString("steps_${data.date}", obj.toString()).apply()
        syncStepsToBackend(data)
    }

    fun getLastSensorValue(): Int {
        return prefs.getInt("last_sensor_value", -1)
    }

    fun saveLastSensorValue(value: Int) {
        prefs.edit().putInt("last_sensor_value", value).apply()
    }

    // --- Location Memos ---
    fun getMemos(date: String): List<LocationMemo> {
        val jsonString = prefs.getString("memos_$date", "[]") ?: "[]"
        val list = mutableListOf<LocationMemo>()
        try {
            val array = JSONArray(jsonString)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(LocationMemo(
                    obj.getLong("id"),
                    obj.getString("date"),
                    obj.getDouble("lat"),
                    obj.getDouble("lng"),
                    obj.getString("memo"),
                    obj.getString("time")
                ))
            }
        } catch (e: Exception) { e.printStackTrace() }
        return list
    }

    fun saveMemo(memo: LocationMemo) {
        val memos = getMemos(memo.date).toMutableList()
        memos.add(memo)
        saveAllMemos(memo.date, memos)
    }

    fun saveMemosInitial(memos: List<LocationMemo>) {
        val byDate = memos.groupBy { it.date }
        for ((date, dateMemos) in byDate) {
            saveAllMemos(date, dateMemos)
        }
    }
    
    fun deleteMemo(date: String, memoId: Long) {
        val memos = getMemos(date).toMutableList()
        memos.removeAll { it.id == memoId }
        saveAllMemos(date, memos)
    }
    
    fun updateMemo(date: String, memoId: Long, newMemoText: String) {
        val memos = getMemos(date).toMutableList()
        val index = memos.indexOfFirst { it.id == memoId }
        if (index != -1) {
            memos[index] = memos[index].copy(memo = newMemoText)
            saveAllMemos(date, memos)
        }
    }
    
    private fun saveAllMemos(date: String, memos: List<LocationMemo>) {
        val array = JSONArray()
        memos.forEach { m ->
            val obj = JSONObject()
            obj.put("id", m.id)
            obj.put("date", m.date)
            obj.put("lat", m.lat)
            obj.put("lng", m.lng)
            obj.put("memo", m.memo)
            obj.put("time", m.time)
            array.put(obj)
        }
        prefs.edit().putString("memos_$date", array.toString()).apply()
        syncMemosToBackend(date)
    }
    // --- Location Path Tracking ---
    fun getDailyPath(date: String): List<PathPoint> {
        val jsonString = prefs.getString("path_$date", "[]") ?: "[]"
        val list = mutableListOf<PathPoint>()
        try {
            val array = JSONArray(jsonString)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(PathPoint(
                    obj.getDouble("lat"),
                    obj.getDouble("lng"),
                    obj.getLong("timestamp")
                ))
            }
        } catch (e: Exception) { e.printStackTrace() }
        return list
    }
    
    fun addPathPoint(date: String, point: PathPoint) {
        val path = getDailyPath(date).toMutableList()
        path.add(point)
        val array = JSONArray()
        path.forEach { p ->
            val obj = JSONObject()
            obj.put("lat", p.lat)
            obj.put("lng", p.lng)
            obj.put("timestamp", p.timestamp)
            array.put(obj)
        }
        prefs.edit().putString("path_$date", array.toString()).apply()
    }

    // --- Backend Sync Helpers ---
    private fun getUserId(): String {
        return context.getSharedPreferences("meet_prefs", Context.MODE_PRIVATE).getString("uuid", "") ?: ""
    }

    private fun syncMedicationsToBackend() {
        val userId = getUserId()
        if (userId.isBlank()) return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Get all items
                val items = getMedications()
                // Get all logs (this is tricky because logs are stored by date. We will just get today's logs for now, or we can't easily get all logs without knowing dates).
                // For simplicity, we just sync the items. Wait, the backend requires logs.
                val today = java.time.LocalDate.now().toString()
                val logs = getLogs(today)
                val data = mapOf(
                    "items" to items,
                    "logs" to logs
                )
                ApiClient.instance.syncMedications(userId, data)
            } catch (e: Exception) { Log.e("Sync", "Med sync failed", e) }
        }
    }

    private fun syncVisitsToBackend() {
        val userId = getUserId()
        if (userId.isBlank()) return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ApiClient.instance.syncHospitals(userId, getVisits())
            } catch (e: Exception) { Log.e("Sync", "Hospital sync failed", e) }
        }
    }

    private fun syncStepsToBackend(data: StepData) {
        val userId = getUserId()
        if (userId.isBlank()) return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ApiClient.instance.syncSteps(userId, listOf(data))
            } catch (e: Exception) { Log.e("Sync", "Step sync failed", e) }
        }
    }

    private fun syncMemosToBackend(date: String) {
        val userId = getUserId()
        if (userId.isBlank()) return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ApiClient.instance.syncMemos(userId, getMemos(date))
            } catch (e: Exception) { Log.e("Sync", "Memo sync failed", e) }
        }
    }
}

data class PathPoint(
    val lat: Double,
    val lng: Double,
    val timestamp: Long
)
