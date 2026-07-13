package com.example.alarmapp

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class AlarmItem(
    val id: Int,
    val intervalMinutes: Int,
    val nextTriggerTimeMillis: Long,
    val title: String = "",
    val ringtoneUri: String = "",
    val skipNext: Boolean = false,
    val isRunning: Boolean = true,
    val remainingTimeMillis: Long = 0L
)

class AlarmRepository(private val context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("alarms_prefs", Context.MODE_PRIVATE)

    fun getAlarms(): List<AlarmItem> {
        val jsonString = prefs.getString("alarms_json", "[]") ?: "[]"
        val list = mutableListOf<AlarmItem>()
        try {
            val array = JSONArray(jsonString)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    AlarmItem(
                        id = obj.getInt("id"),
                        intervalMinutes = obj.getInt("intervalMinutes"),
                        nextTriggerTimeMillis = obj.getLong("nextTriggerTimeMillis"),
                        title = obj.optString("title", ""),
                        ringtoneUri = obj.optString("ringtoneUri", ""),
                        skipNext = obj.optBoolean("skipNext", false),
                        isRunning = obj.optBoolean("isRunning", true),
                        remainingTimeMillis = obj.optLong("remainingTimeMillis", 0L)
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    fun saveAlarms(alarms: List<AlarmItem>) {
        val array = JSONArray()
        alarms.forEach {
            val obj = JSONObject()
            obj.put("id", it.id)
            obj.put("intervalMinutes", it.intervalMinutes)
            obj.put("nextTriggerTimeMillis", it.nextTriggerTimeMillis)
            obj.put("title", it.title)
            obj.put("ringtoneUri", it.ringtoneUri)
            obj.put("skipNext", it.skipNext)
            obj.put("isRunning", it.isRunning)
            obj.put("remainingTimeMillis", it.remainingTimeMillis)
            array.put(obj)
        }
        prefs.edit().putString("alarms_json", array.toString()).apply()
        
        // Sync with backend
        val userId = context.getSharedPreferences("meet_prefs", Context.MODE_PRIVATE).getString("uuid", "") ?: ""
        if (userId.isNotBlank()) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    ApiClient.instance.syncAlarms(userId, alarms)
                } catch (e: Exception) { Log.e("Sync", "Alarm sync failed", e) }
            }
        }
    }

    fun addAlarm(alarm: AlarmItem) {
        val alarms = getAlarms().toMutableList()
        alarms.add(alarm)
        saveAlarms(alarms)
    }

    fun removeAlarm(id: Int) {
        val alarms = getAlarms().toMutableList()
        alarms.removeAll { it.id == id }
        saveAlarms(alarms)
    }

    fun updateAlarm(alarm: AlarmItem) {
        val alarms = getAlarms().toMutableList()
        val index = alarms.indexOfFirst { it.id == alarm.id }
        if (index != -1) {
            alarms[index] = alarm
            saveAlarms(alarms)
        }
    }
}
