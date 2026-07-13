package com.example.alarmapp

import android.content.Context
import android.util.JsonWriter
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.util.UUID

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class MemoBlock(
    val id: String = UUID.randomUUID().toString(),
    val type: String, // "text" or "image"
    var content: String,
    var fontSize: Float = 18f,
    var isBold: Boolean = false,
    var widthScale: Float = 1.0f
)

data class RichMemo(
    val id: String,
    var title: String,
    var contentJson: String,
    var lastModified: Long,
    var createdAt: Long,
    var pinned: Boolean = false
)

class MemoStorage(private val context: Context) {
    private val memoFile = File(context.filesDir, "native_memos.json")
    private var cachedMemos: MutableList<RichMemo>? = null

    init {
        if (!memoFile.exists()) {
            memoFile.writeText("[]")
        }
        cleanupOrphanedImages()
    }

    private fun cleanupOrphanedImages() {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                val memos = getAllMemos()
                val referencedImages = mutableSetOf<String>()
                memos.forEach { memo ->
                    val blocks = deserializeBlocks(memo.contentJson)
                    blocks.forEach { block ->
                        if (block.type == "image" && block.content.isNotEmpty()) {
                            referencedImages.add(File(block.content).name)
                        }
                    }
                }
                
                val imageDir = File(context.filesDir, "memo_images")
                if (imageDir.exists() && imageDir.isDirectory) {
                    imageDir.listFiles()?.forEach { file ->
                        if (!referencedImages.contains(file.name)) {
                            file.delete()
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun getAllMemos(): List<RichMemo> {
        if (cachedMemos != null) {
            return cachedMemos!!.sortedByDescending { it.createdAt }
        }
        val list = mutableListOf<RichMemo>()
        var needsSave = false
        try {
            val jsonString = memoFile.readText()
            var jsonArray: JSONArray? = null
            try {
                jsonArray = JSONArray(jsonString)
            } catch (e: Exception) {
                // The file might be corrupted/truncated. Attempt to recover using Regex.
                val recoveredList = recoverCorruptedMemos(jsonString)
                list.addAll(recoveredList)
                // If we recovered anything, we should save it back as valid JSON
                if (list.isNotEmpty()) {
                    needsSave = true
                }
            }

            if (jsonArray != null) {
                for (i in 0 until jsonArray.length()) {
                    try {
                        val obj = jsonArray.getJSONObject(i)
                        var contentJson = obj.optString("contentJson", "[]")
                        
                        if (contentJson.contains("\"type\":\"image\"")) {
                            val blocks = deserializeBlocks(contentJson)
                            var migrated = false
                            val newBlocks = blocks.map { b ->
                                if (b.type == "image" && !b.content.startsWith("/")) {
                                    try {
                                        val bytes = android.util.Base64.decode(b.content, android.util.Base64.DEFAULT)
                                        val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                        if (bmp != null) {
                                            val path = saveBitmapToFile(context, bmp)
                                            migrated = true
                                            b.copy(content = path)
                                        } else b
                                    } catch(e:Exception) { b }
                                } else b
                            }
                            if (migrated) {
                                contentJson = serializeBlocks(newBlocks)
                                needsSave = true
                            }
                        }
                        
                        list.add(
                            RichMemo(
                                id = obj.getString("id"),
                                title = obj.getString("title"),
                                contentJson = contentJson,
                                lastModified = obj.getLong("lastModified"),
                                createdAt = obj.optLong("createdAt", obj.getLong("lastModified")),
                                pinned = obj.optBoolean("pinned", false)
                            )
                        )
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        
        cachedMemos = list
        if (needsSave) {
            saveAllMemos(list)
        }
        return list.sortedByDescending { it.createdAt }
    }


    private fun recoverCorruptedMemos(corruptedJson: String): List<RichMemo> {
        val recovered = mutableListOf<RichMemo>()
        try {
            // Match from {"id": up to closing brace, allowing extra fields.
            val regex = Regex("\\{\"id\":\"([^\"]+)\",\"title\":\"(.*?)\",\"contentJson\":\"(.*?)\",\"lastModified\":(\\d+).*?\\}")
            val matches = regex.findAll(corruptedJson)
            for (match in matches) {
                try {
                    val id = match.groupValues[1]
                    val title = match.groupValues[2]
                    val rawContentJson = match.groupValues[3]
                    val contentJson = rawContentJson.replace("\\\"", "\"").replace("\\\\", "\\")
                    val lastModified = match.groupValues[4].toLong()
                    val createdAt = lastModified // Fallback for recovered
                    val pinned = false // Fallback
                    recovered.add(RichMemo(id, title, contentJson, lastModified, createdAt, pinned))
                } catch (e: Exception) {}
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return recovered
    }

    fun saveAllMemos(memos: List<RichMemo>) {
        Thread {
            val atomicFile = androidx.core.util.AtomicFile(memoFile)
            var fileStream: java.io.FileOutputStream? = null
            try {
                fileStream = atomicFile.startWrite()
                val jsonWriter = JsonWriter(OutputStreamWriter(fileStream, "UTF-8"))
                jsonWriter.beginArray()
                for (memo in memos) {
                    jsonWriter.beginObject()
                    jsonWriter.name("id").value(memo.id)
                    jsonWriter.name("title").value(memo.title)
                    jsonWriter.name("contentJson").value(memo.contentJson)
                    jsonWriter.name("lastModified").value(memo.lastModified)
                    jsonWriter.name("createdAt").value(memo.createdAt)
                    jsonWriter.name("pinned").value(memo.pinned)
                    jsonWriter.endObject()
                }
                jsonWriter.endArray()
                jsonWriter.close()
                atomicFile.finishWrite(fileStream)
            } catch (e: Exception) {
                if (fileStream != null) {
                    atomicFile.failWrite(fileStream)
                }
                e.printStackTrace()
            }
            
            // Push to backend
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val meetRepo = MeetRepository(context)
                    val userId = meetRepo.getUserId()
                    if (userId.isNotBlank()) {
                        ApiClient.instance.syncRichMemos(userId, memos)
                    }
                } catch (e: Exception) {
                    Log.e("Sync", "Failed to sync memos: ${e.message}")
                }
            }
        }.start()
    }

    suspend fun syncWithServer(onProgress: (String) -> Unit = {}): Boolean {
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            try {
                val meetRepo = MeetRepository(context)
                val userId = meetRepo.getUserId()
                if (userId.isBlank()) return@withContext false

                // Process pending deletions first before fetching server memos
                val deletedIds = getDeletedMemoIds()
                for (id in deletedIds) {
                    try {
                        val delRes = ApiClient.instance.deleteRichMemo(userId, id)
                        if (delRes.isSuccessful) {
                            removeDeletedMemoId(id)
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                onProgress("서버에서 메모 가져오는 중...")
                val response = ApiClient.instance.getRichMemos(userId)
                if (!response.isSuccessful || response.body() == null) return@withContext false

                val serverMemos = response.body()!!
                val localMemos = getAllMemos().toMutableList()
                val mergedMemos = mutableListOf<RichMemo>()
                val localMap = localMemos.associateBy { it.id }
                
                var hasChanges = false

                // Merge server into local
                // Even if removed from getDeletedMemoIds() above, we should also check the captured deletedIds 
                // just in case they were fetched beforehand or concurrent changes occurred.
                serverMemos.forEach { serverMemo ->
                    if (!deletedIds.contains(serverMemo.id) && !getDeletedMemoIds().contains(serverMemo.id)) {
                        val local = localMap[serverMemo.id]
                        if (local == null || serverMemo.lastModified > local.lastModified) {
                            mergedMemos.add(serverMemo)
                            hasChanges = true
                        } else {
                            mergedMemos.add(local)
                        }
                    }
                }

                // Add local that are not on server
                val serverIds = serverMemos.map { it.id }.toSet()
                localMemos.forEach { local ->
                    if (!serverIds.contains(local.id)) {
                        mergedMemos.add(local)
                        hasChanges = true
                    }
                }

                if (hasChanges) {
                    onProgress("로컬 메모 업데이트 중...")
                    cachedMemos = mergedMemos
                    
                    // Save to file without triggering another push loop
                    val atomicFile = androidx.core.util.AtomicFile(memoFile)
                    var fileStream: java.io.FileOutputStream? = null
                    try {
                        fileStream = atomicFile.startWrite()
                        val jsonWriter = JsonWriter(OutputStreamWriter(fileStream, "UTF-8"))
                        jsonWriter.beginArray()
                        for (memo in mergedMemos) {
                            jsonWriter.beginObject()
                            jsonWriter.name("id").value(memo.id)
                            jsonWriter.name("title").value(memo.title)
                            jsonWriter.name("contentJson").value(memo.contentJson)
                            jsonWriter.name("lastModified").value(memo.lastModified)
                            jsonWriter.name("createdAt").value(memo.createdAt)
                            jsonWriter.name("pinned").value(memo.pinned)
                            jsonWriter.endObject()
                        }
                        jsonWriter.endArray()
                        jsonWriter.close()
                        atomicFile.finishWrite(fileStream)
                    } catch (e: Exception) {
                        if (fileStream != null) {
                            atomicFile.failWrite(fileStream)
                        }
                        e.printStackTrace()
                    }
                }

                onProgress("서버에 최신 메모 동기화 중...")
                ApiClient.instance.syncRichMemos(userId, mergedMemos)
                
                onProgress("이미지 업로드 중...")
                val sourceDir = File(context.filesDir, "memo_images")
                if (sourceDir.exists() && sourceDir.isDirectory) {
                    val prefs = context.getSharedPreferences("image_sync_prefs", Context.MODE_PRIVATE)
                    // 강제 동기화 시 서버에 누락된 이미지를 모두 복구하기 위해 업로드 기록 초기화
                    prefs.edit().clear().apply()
                    val files = sourceDir.listFiles()
                    files?.forEach { file ->
                        if (file.isFile && !prefs.getBoolean(file.name, false)) {
                            try {
                                val requestFile = okhttp3.RequestBody.create(okhttp3.MediaType.parse("image/*"), file)
                                val body = okhttp3.MultipartBody.Part.createFormData("file", file.name, requestFile)
                                val filenameBody = okhttp3.RequestBody.create(okhttp3.MediaType.parse("text/plain"), file.name)
                                val res = ApiClient.instance.uploadImage(body, filenameBody)
                                if (res.isSuccessful) {
                                    prefs.edit().putBoolean(file.name, true).apply()
                                }
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                    }
                }
                
                true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }
    }

    fun addMemo(title: String, contentJson: String, createdAt: Long): RichMemo {
        val memos = getAllMemos().toMutableList()
        val newMemo = RichMemo(
            id = UUID.randomUUID().toString(),
            title = title,
            contentJson = contentJson,
            lastModified = System.currentTimeMillis(),
            createdAt = createdAt
        )
        memos.add(newMemo)
        cachedMemos = memos
        saveAllMemos(memos)
        return newMemo
    }

    fun updateMemo(id: String, title: String, contentJson: String, createdAt: Long, pinned: Boolean = false) {
        val memos = getAllMemos().toMutableList()
        val index = memos.indexOfFirst { it.id == id }
        if (index != -1) {
            memos[index] = memos[index].copy(
                title = title,
                contentJson = contentJson,
                lastModified = System.currentTimeMillis(),
                createdAt = createdAt,
                pinned = pinned
            )
            cachedMemos = memos
            saveAllMemos(memos)
        }
    }

    fun deleteMemo(id: String) {
        val memos = getAllMemos().toMutableList()
        val memoToDelete = memos.find { it.id == id }
        if (memoToDelete != null) {
            val blocks = deserializeBlocks(memoToDelete.contentJson)
            blocks.forEach { block ->
                if (block.type == "image" && block.content.startsWith(context.filesDir.absolutePath)) {
                    val file = File(block.content)
                    if (file.exists()) {
                        file.delete()
                    }
                }
            }
        }
        memos.removeAll { it.id == id }
        cachedMemos = memos
        saveAllMemos(memos)
        addDeletedMemoId(id)
    }

    private fun addDeletedMemoId(id: String) {
        val prefs = context.getSharedPreferences("deleted_memos_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean(id, true).apply()
    }
    
    private fun removeDeletedMemoId(id: String) {
        val prefs = context.getSharedPreferences("deleted_memos_prefs", Context.MODE_PRIVATE)
        prefs.edit().remove(id).apply()
    }
    
    private fun getDeletedMemoIds(): Set<String> {
        val prefs = context.getSharedPreferences("deleted_memos_prefs", Context.MODE_PRIVATE)
        return prefs.all.keys
    }

    companion object {
        fun saveBitmapToFile(context: Context, bitmap: android.graphics.Bitmap): String {
            val dir = File(context.filesDir, "memo_images")
            if (!dir.exists()) {
                dir.mkdirs()
            }
            val file = File(dir, "img_${UUID.randomUUID()}.jpg")
            file.outputStream().use { out ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, out)
            }
            return file.absolutePath
        }
        fun serializeBlocks(blocks: List<MemoBlock>): String {
            val arr = JSONArray()
            blocks.forEach { b ->
                val obj = JSONObject()
                obj.put("id", b.id)
                obj.put("type", b.type)
                obj.put("content", b.content)
                obj.put("fontSize", b.fontSize.toDouble())
                obj.put("isBold", b.isBold)
                obj.put("widthScale", b.widthScale.toDouble())
                arr.put(obj)
            }
            return arr.toString()
        }

        fun deserializeBlocks(json: String): List<MemoBlock> {
            val list = mutableListOf<MemoBlock>()
            try {
                val arr = JSONArray(json)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    list.add(
                        MemoBlock(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            type = obj.getString("type"),
                            content = obj.getString("content"),
                            fontSize = obj.optDouble("fontSize", 18.0).toFloat(),
                            isBold = obj.optBoolean("isBold", false),
                            widthScale = obj.optDouble("widthScale", 1.0).toFloat()
                        )
                    )
                }
            } catch (e: Exception) {
                // Return empty or fallback
            }
            if (list.isEmpty()) {
                list.add(MemoBlock(type = "text", content = ""))
            }
            return list
        }
    }
}
