package com.example.alarmapp

import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Menu
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.draw.rotate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.speech.SpeechRecognizer
import android.speech.RecognitionListener
import android.os.Bundle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.canhub.cropper.CropImageContract
import com.canhub.cropper.CropImageContractOptions
import com.canhub.cropper.CropImageOptions
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType

fun getWeekString(timestamp: Long): String {
    val cal = java.util.Calendar.getInstance()
    cal.timeInMillis = timestamp
    val year = cal.get(java.util.Calendar.YEAR)
    val month = cal.get(java.util.Calendar.MONTH) + 1
    val week = cal.get(java.util.Calendar.WEEK_OF_MONTH)
    return "${year}년 ${month}월 ${week}주차"
}

@Composable
fun MemoScreen(modifier: Modifier = Modifier, onEditingChange: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val storage = remember { MemoStorage(context) }
    var memos by remember { mutableStateOf(storage.getAllMemos()) }
    var currentMemo by remember { mutableStateOf<RichMemo?>(null) }
    var isEditingNew by remember { mutableStateOf(false) }
    var memoToDelete by remember { mutableStateOf<RichMemo?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var collapsedGroups by remember { mutableStateOf(setOf<String>()) }

    if (memoToDelete != null) {
        AlertDialog(
            onDismissRequest = { memoToDelete = null },
            title = { Text("삭제 확인", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold) },
            text = { Text("정말 삭제하시겠습니까?", color = Color.White) },
            confirmButton = {
                TextButton(onClick = {
                    val memo = memoToDelete!!
                    storage.deleteMemo(memo.id)
                    memos = storage.getAllMemos()
                    memoToDelete = null
                    
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        try {
                            val userId = context.getSharedPreferences("user_prefs", android.content.Context.MODE_PRIVATE).getString("user_id", "")
                            if (!userId.isNullOrEmpty()) {
                                ApiClient.instance.deleteRichMemo(userId, memo.id)
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }) { Text("삭제", color = Color(0xFFFF5252)) }
            },
            dismissButton = {
                TextButton(onClick = { memoToDelete = null }) { Text("취소", color = Color.White) }
            },
            containerColor = Color(0xFF1E293B)
        )
    }

    LaunchedEffect(currentMemo, isEditingNew) {
        onEditingChange(currentMemo != null || isEditingNew)
    }

    if (currentMemo == null && !isEditingNew) {
        // List View
        Scaffold(
            containerColor = Color.Transparent,
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { isEditingNew = true },
                    containerColor = Color(0xFF00E5FF)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Memo", tint = Color.Black)
                }
            }
        ) { padding ->
            Column(modifier = modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                var showBackupSettings by remember { mutableStateOf(false) }

                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "메모",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF00E5FF)
                    )
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val meetRepo = remember { MeetRepository(context) }
                        val nickname = meetRepo.getUserName()
                        val displayNick = if (nickname.length > 10) nickname.take(10) else nickname
                        Text("👤 $displayNick", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 6.dp))
                        
                        Box {
                            var showMenu by remember { mutableStateOf(false) }
                            IconButton(onClick = { showMenu = true }, modifier = Modifier.size(36.dp)) {
                                Icon(androidx.compose.material.icons.Icons.Filled.MoreVert, contentDescription = "메뉴", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            modifier = Modifier.background(Color(0xFF1E293B))
                        ) {
                            DropdownMenuItem(
                                text = { Text("서버 동기화 (가져오기/보내기)", color = Color.White) },
                                onClick = {
                                    showMenu = false
                                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                        val success = storage.syncWithServer { progressMsg ->
                                            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                                                android.widget.Toast.makeText(context, progressMsg, android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                            if (success) {
                                                android.widget.Toast.makeText(context, "동기화가 완료되었습니다!", android.widget.Toast.LENGTH_LONG).show()
                                                memos = storage.getAllMemos()
                                            } else {
                                                android.widget.Toast.makeText(context, "동기화에 실패했습니다.", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("백업 설정", color = Color.White) },
                                onClick = {
                                    showMenu = false
                                    showBackupSettings = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("기기 사진 복사", color = Color.White) },
                                onClick = {
                                    showMenu = false
                                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                        try {
                                            val sourceDir = java.io.File(context.filesDir, "memo_images")
                                            if (sourceDir.exists() && sourceDir.isDirectory) {
                                                val destDir = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "DrBackup")
                                                if (!destDir.exists()) destDir.mkdirs()
                                                
                                                var count = 0
                                                sourceDir.listFiles()?.forEach { file ->
                                                    file.copyTo(java.io.File(destDir, file.name), overwrite = true)
                                                    count++
                                                }
                                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                    android.widget.Toast.makeText(context, "Download/DrBackup 폴더로 ${count}장 백업 완료!", android.widget.Toast.LENGTH_LONG).show()
                                                }
                                            } else {
                                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                    android.widget.Toast.makeText(context, "백업할 사진이 없습니다.", android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        } catch (e: Exception) {
                                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                android.widget.Toast.makeText(context, "백업 실패: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    } // Closes Box
                } // Closes Inner Row
                    
                if (showBackupSettings) {
                        val prefs = context.getSharedPreferences("image_sync_prefs", android.content.Context.MODE_PRIVATE)
                        var selectedHour by remember { mutableStateOf(prefs.getInt("backup_hour", 2).toString()) }

                        AlertDialog(
                            onDismissRequest = { showBackupSettings = false },
                            title = { Text("자동 서버 백업 설정", color = Color(0xFF00E5FF)) },
                            text = {
                                Column {
                                    Text("매일 지정된 새벽 시간에 새로운 사진들을 서버로 조용히 백업합니다.", color = Color.White)
                                    Spacer(modifier = Modifier.height(16.dp))
                                    
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("백업 시간: 새벽 ", color = Color.LightGray)
                                        TextField(
                                            value = selectedHour,
                                            onValueChange = { 
                                                val h = it.toIntOrNull()
                                                if (h != null && h in 0..23) selectedHour = it
                                            },
                                            modifier = Modifier.width(60.dp),
                                            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                            colors = TextFieldDefaults.colors(
                                                unfocusedTextColor = Color.White,
                                                focusedTextColor = Color.White,
                                                unfocusedContainerColor = Color(0x33FFFFFF)
                                            )
                                        )
                                        Text(" 시", color = Color.LightGray)
                                    }
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    val h = selectedHour.toIntOrNull() ?: 2
                                    prefs.edit().putInt("backup_hour", h).apply()
                                    ImageSyncWorker.scheduleImageSync(context, h)
                                    showBackupSettings = false
                                }) { Text("저장") }
                            },
                            dismissButton = {
                                TextButton(onClick = { showBackupSettings = false }) { Text("취소") }
                            },
                            containerColor = Color(0xFF1E293B)
                        )
                    }
                }

                val filteredMemos = memos.filter { memo ->
                    val query = searchQuery.lowercase()
                    if (query.isBlank()) return@filter true
                    if (memo.title.lowercase().contains(query)) return@filter true
                    
                    try {
                        val blocks = org.json.JSONArray(memo.contentJson)
                        for (i in 0 until blocks.length()) {
                            val block = blocks.getJSONObject(i)
                            if (block.optString("type") == "text") {
                                if (block.optString("content").lowercase().contains(query)) {
                                    return@filter true
                                }
                            }
                        }
                    } catch (e: Exception) {}
                    false
                }

                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("제목으로 메모 검색...", color = Color.Gray) },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFF334155),
                        unfocusedContainerColor = Color(0xFF334155),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    shape = RoundedCornerShape(8.dp)
                )

                if (filteredMemos.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("저장된 메모가 없습니다.", color = Color.Gray)
                    }
                } else {
                    val pinnedMemos = filteredMemos.filter { it.pinned }
                    val unpinnedMemos = filteredMemos.filter { !it.pinned }
                    val groups = unpinnedMemos.groupBy { getWeekString(it.createdAt) }
                    
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        if (pinnedMemos.isNotEmpty()) {
                            item {
                                Text("📌 고정된 메모", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
                            }
                            items(
                                count = pinnedMemos.size,
                                key = { index -> pinnedMemos[index].id }
                            ) { index ->
                                MemoCard(
                                    memo = pinnedMemos[index],
                                    storage = storage,
                                    context = context,
                                    onDeleteClick = { memoToDelete = it },
                                    onClick = { currentMemo = it },
                                    onUpdate = { memos = it }
                                )
                            }
                        }
                        
                        groups.forEach { (weekStr, weekMemos) ->
                            val isCollapsed = collapsedGroups.contains(weekStr)
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            collapsedGroups = if (isCollapsed) collapsedGroups - weekStr else collapsedGroups + weekStr
                                        }
                                        .padding(vertical = 12.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("📅 $weekStr (${weekMemos.size}개)", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold)
                                    Text(if (isCollapsed) "▼" else "▲", color = Color.Gray, fontSize = 12.sp)
                                }
                            }
                            
                            if (!isCollapsed) {
                                items(
                                    count = weekMemos.size,
                                    key = { index -> weekMemos[index].id }
                                ) { index ->
                                    MemoCard(
                                        memo = weekMemos[index],
                                        storage = storage,
                                        context = context,
                                        onDeleteClick = { memoToDelete = it },
                                        onClick = { currentMemo = it },
                                        onUpdate = { memos = it }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        // Edit View
        NativeMemoEditorScreen(
            initialMemo = currentMemo,
            onSave = { title, blocksJson, createdAt ->
                if (currentMemo != null) {
                    storage.updateMemo(currentMemo!!.id, title, blocksJson, createdAt)
                } else {
                    storage.addMemo(title, blocksJson, createdAt)
                }
                memos = storage.getAllMemos()
                currentMemo = null
                isEditingNew = false
            },
            onDelete = {
                if (currentMemo != null) {
                    val memoId = currentMemo!!.id
                    storage.deleteMemo(memoId)
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        try {
                            val userId = context.getSharedPreferences("user_prefs", android.content.Context.MODE_PRIVATE).getString("user_id", "")
                            if (!userId.isNullOrEmpty()) {
                                ApiClient.instance.deleteRichMemo(userId, memoId)
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
                memos = storage.getAllMemos()
                currentMemo = null
                isEditingNew = false
            },
            onBack = {
                currentMemo = null
                isEditingNew = false
            }
        )
    }
}

@Composable
fun MemoCard(memo: RichMemo, storage: MemoStorage, context: android.content.Context, onDeleteClick: (RichMemo) -> Unit, onClick: (RichMemo) -> Unit, onUpdate: (List<RichMemo>) -> Unit) {
    val sdf = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
    val dateStr = sdf.format(java.util.Date(memo.createdAt))
    var isPinned by remember(memo.pinned) { mutableStateOf(memo.pinned) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clickable { onClick(memo) },
        colors = CardDefaults.cardColors(containerColor = Color(0x33FFFFFF)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (memo.title.isBlank()) "제목 없음" else memo.title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = dateStr, color = Color.Gray, fontSize = 12.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    isPinned = !isPinned
                    val newPinnedStatus = isPinned
                    
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        storage.updateMemo(memo.id, memo.title, memo.contentJson, memo.createdAt, newPinnedStatus)
                        val allMemos = storage.getAllMemos()
                        withContext(kotlinx.coroutines.Dispatchers.Main) {
                            onUpdate(allMemos)
                        }
                        try {
                            val userId = context.getSharedPreferences("user_prefs", android.content.Context.MODE_PRIVATE).getString("user_id", "")
                            if (!userId.isNullOrEmpty()) {
                                val updatedMemo = memo.copy(pinned = newPinnedStatus, lastModified = System.currentTimeMillis())
                                ApiClient.instance.syncRichMemos(userId, listOf(updatedMemo))
                            }
                        } catch (e: Exception) {}
                    }
                }) {
                    Text(
                        "📌", 
                        fontSize = 20.sp, 
                        modifier = Modifier
                            .alpha(if (isPinned) 1f else 0.3f)
                            .rotate(if (isPinned) 45f else 0f)
                    )
                }
                TextButton(onClick = { onDeleteClick(memo) }) {
                    Text("삭제", color = Color(0xFFFF5252))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeMemoEditorScreen(
    initialMemo: RichMemo?,
    onSave: (String, String, Long) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit
) {
    var title by remember { mutableStateOf(initialMemo?.title ?: "") }
    var createdAt by remember { mutableStateOf(initialMemo?.createdAt ?: System.currentTimeMillis()) }
    
    var blocks by remember { 
        mutableStateOf(
            if (initialMemo != null) {
                MemoStorage.deserializeBlocks(initialMemo.contentJson)
            } else {
                listOf(MemoBlock(type = "text", content = ""))
            }
        )
    }

    var blockToFocus by remember { mutableStateOf<String?>(null) }
    var draggedBlockId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var activeBlockId by remember { mutableStateOf<String?>(null) }
    var activeCursorPosition by remember { mutableIntStateOf(0) }
    
    val context = LocalContext.current
    var isEditing by remember { mutableStateOf(initialMemo == null) }
    var showExitDialog by remember { mutableStateOf(false) }
    val handleBack = {
        if (isEditing) {
            showExitDialog = true
        } else {
            onBack()
        }
    }
    
    androidx.activity.compose.BackHandler(onBack = handleBack)

    val insertImageAtCursor = { imagePath: String ->
        val newBlocks = blocks.toMutableList()
        val activeIndex = newBlocks.indexOfFirst { it.id == activeBlockId }
        
        if (activeIndex != -1 && newBlocks[activeIndex].type == "text") {
            val activeBlock = newBlocks[activeIndex]
            val text = activeBlock.content
            val cursor = activeCursorPosition.coerceIn(0, text.length)
            
            val textBefore = text.substring(0, cursor)
            val textAfter = text.substring(cursor)
            
            newBlocks[activeIndex] = activeBlock.copy(content = textBefore)
            newBlocks.add(activeIndex + 1, MemoBlock(type = "image", content = imagePath))
            val newTextBlock = MemoBlock(type = "text", content = textAfter)
            newBlocks.add(activeIndex + 2, newTextBlock)
            
            blocks = newBlocks
            blockToFocus = newTextBlock.id
            activeBlockId = newTextBlock.id
            activeCursorPosition = 0
        } else {
            val lastBlock = newBlocks.lastOrNull()
            if (lastBlock?.type == "text" && lastBlock.content.isEmpty()) {
                newBlocks[newBlocks.size - 1] = MemoBlock(type = "image", content = imagePath)
            } else {
                newBlocks.add(MemoBlock(type = "image", content = imagePath))
            }
            val newTextBlock = MemoBlock(type = "text", content = "")
            newBlocks.add(newTextBlock)
            blocks = newBlocks
            blockToFocus = newTextBlock.id
            activeBlockId = newTextBlock.id
            activeCursorPosition = 0
        }
    }
    
    val insertTextAtCursor = { insertedText: String ->
        val newBlocks = blocks.toMutableList()
        val activeIndex = newBlocks.indexOfFirst { it.id == activeBlockId }
        if (activeIndex != -1 && newBlocks[activeIndex].type == "text") {
            val activeBlock = newBlocks[activeIndex]
            val text = activeBlock.content
            val cursor = activeCursorPosition.coerceIn(0, text.length)
            
            val separator = if (cursor > 0 && text[cursor-1] != '\n') "\n" else ""
            val actualInsert = separator + insertedText + "\n"
            
            val newText = text.substring(0, cursor) + actualInsert + text.substring(cursor)
            newBlocks[activeIndex] = activeBlock.copy(content = newText)
            activeCursorPosition = cursor + actualInsert.length
            blocks = newBlocks
        } else {
            val lastBlock = newBlocks.lastOrNull()
            if (lastBlock?.type == "text") {
                val separator = if (lastBlock.content.isEmpty() || lastBlock.content.endsWith("\n")) "" else "\n"
                newBlocks[newBlocks.size - 1] = lastBlock.copy(content = lastBlock.content + separator + insertedText)
            } else {
                newBlocks.add(MemoBlock(type = "text", content = insertedText))
            }
            blocks = newBlocks
        }
    }
    
    // Image Cropper integration
    val imageCropLauncher = rememberLauncherForActivityResult(CropImageContract()) { result ->
        if (result.isSuccessful) {
            val uriContent = result.uriContent
            if (uriContent != null) {
                try {
                    val inputStream = context.contentResolver.openInputStream(uriContent)
                    val originalBitmap = BitmapFactory.decodeStream(inputStream)
                    inputStream?.close()
                    
                    if (originalBitmap != null) {
                        var bitmapToUse = originalBitmap
                        context.contentResolver.openInputStream(uriContent)?.use { stream ->
                            val exif = ExifInterface(stream)
                            val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                            val matrix = Matrix()
                            when (orientation) {
                                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                            }
                            if (orientation != ExifInterface.ORIENTATION_NORMAL) {
                                bitmapToUse = Bitmap.createBitmap(originalBitmap, 0, 0, originalBitmap.width, originalBitmap.height, matrix, true)
                            }
                        }

                        val maxWidth = 1024f
                        val scale = if (bitmapToUse.width > maxWidth) maxWidth / bitmapToUse.width else 1f
                        val scaledBitmap = if (scale < 1f) Bitmap.createScaledBitmap(bitmapToUse, (bitmapToUse.width * scale).toInt(), (bitmapToUse.height * scale).toInt(), true) else bitmapToUse
                        
                        val imagePath = MemoStorage.saveBitmapToFile(context, scaledBitmap)
                        
                        insertImageAtCursor(imagePath)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }
    
    // Custom Camera implementation using FileProvider
    var currentCameraUri by remember { mutableStateOf<Uri?>(null) }
    
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success && currentCameraUri != null) {
            imageCropLauncher.launch(
                CropImageContractOptions(
                    uri = currentCameraUri,
                    cropImageOptions = CropImageOptions(
                        imageSourceIncludeGallery = false,
                        imageSourceIncludeCamera = false,
                        fixAspectRatio = false,
                        multiTouchEnabled = true,
                        autoZoomEnabled = true,
                        initialCropWindowPaddingRatio = 0f
                    )
                )
            )
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        uris.forEach { uri ->
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val originalBitmap = BitmapFactory.decodeStream(inputStream)
                inputStream?.close()
                if (originalBitmap != null) {
                    var bitmapToUse = originalBitmap
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val exif = ExifInterface(stream)
                        val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                        val matrix = Matrix()
                        when (orientation) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                        }
                        if (orientation != ExifInterface.ORIENTATION_NORMAL) {
                            bitmapToUse = Bitmap.createBitmap(originalBitmap, 0, 0, originalBitmap.width, originalBitmap.height, matrix, true)
                        }
                    }

                    val maxWidth = 1024f
                    val scale = if (bitmapToUse.width > maxWidth) maxWidth / bitmapToUse.width else 1f
                    val scaledBitmap = if (scale < 1f) Bitmap.createScaledBitmap(bitmapToUse, (bitmapToUse.width * scale).toInt(), (bitmapToUse.height * scale).toInt(), true) else bitmapToUse
                    
                    val imagePath = MemoStorage.saveBitmapToFile(context, scaledBitmap)
                    insertImageAtCursor(imagePath)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    // Manual SpeechRecognizer
    var isRecordingSpeech by remember { mutableStateOf(false) }
    var speechFullText by remember { mutableStateOf("") }
    var speechPartialText by remember { mutableStateOf("") }
    val speechRecognizer = remember { SpeechRecognizer.createSpeechRecognizer(context) }
    
    val startListening = {
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        try { speechRecognizer.startListening(intent) } catch (e: Exception) {}
    }

    DisposableEffect(Unit) {
        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                if (isRecordingSpeech) {
                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        startListening()
                    }
                }
            }
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    val text = matches[0]
                    speechFullText += if (speechFullText.isEmpty()) text else " $text"
                    speechPartialText = ""
                }
                if (isRecordingSpeech) {
                    startListening()
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    speechPartialText = matches[0]
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
        speechRecognizer.setRecognitionListener(listener)
        onDispose {
            speechRecognizer.destroy()
        }
    }

    LaunchedEffect(isRecordingSpeech) {
        if (isRecordingSpeech) {
            speechFullText = ""
            speechPartialText = ""
            startListening()
        } else {
            speechRecognizer.stopListening()
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        if (isGranted) {
            isRecordingSpeech = true
        } else {
            android.widget.Toast.makeText(context, "마이크 권한이 필요합니다.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    
    var isDrawingMode by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0F172A))) {
        // Toolbar
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = handleBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            
            Row {
                if (initialMemo != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Color(0xFFFF5252))
                    }
                }
                if (isEditing) {
                    IconButton(onClick = {
                        val finalBlocks = blocks.map { block ->
                            if (block.type == "image" && !block.content.startsWith("/")) {
                                try {
                                    val imageBytes = android.util.Base64.decode(block.content, android.util.Base64.DEFAULT)
                                    val bitmap = android.graphics.BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                                    if (bitmap != null) {
                                        val newPath = MemoStorage.saveBitmapToFile(context, bitmap)
                                        block.copy(content = newPath)
                                    } else {
                                        block
                                    }
                                } catch (e: Exception) {
                                    block
                                }
                            } else {
                                block
                            }
                        }
                        val json = MemoStorage.serializeBlocks(finalBlocks)
                        onSave(title, json, createdAt)
                        isEditing = false
                    }) {
                        Icon(Icons.Filled.Done, contentDescription = "Save", tint = Color(0xFF00E5FF))
                    }
                } else {
                    IconButton(onClick = { isEditing = true }) {
                        Icon(Icons.Filled.Create, contentDescription = "Edit", tint = Color(0xFF00E5FF))
                    }
                }
            }
        }

        // Title Input
        if (isEditing) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("제목", color = Color.Gray) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                textStyle = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
        } else {
            Text(
                text = title.ifEmpty { "제목 없는 문서" },
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 16.dp)
            )
        }
        
        val sdf = java.text.SimpleDateFormat("yyyy년 MM월 dd일 HH:mm", java.util.Locale.getDefault())
        val dateStr = sdf.format(java.util.Date(createdAt))
        val datePickerDialog = android.app.DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val cal = java.util.Calendar.getInstance()
                cal.timeInMillis = createdAt
                cal.set(year, month, dayOfMonth)
                createdAt = cal.timeInMillis
            },
            java.util.Calendar.getInstance().apply { timeInMillis = createdAt }.get(java.util.Calendar.YEAR),
            java.util.Calendar.getInstance().apply { timeInMillis = createdAt }.get(java.util.Calendar.MONTH),
            java.util.Calendar.getInstance().apply { timeInMillis = createdAt }.get(java.util.Calendar.DAY_OF_MONTH)
        )
        Text(
            text = "📅 작성일자: ${dateStr}",
            color = Color.Gray,
            fontSize = 14.sp,
            modifier = Modifier
                .padding(horizontal = if (isEditing) 16.dp else 32.dp, vertical = 4.dp)
                .clickable(enabled = isEditing) { datePickerDialog.show() }
        )

        HorizontalDivider(color = Color(0x33FFFFFF), modifier = Modifier.padding(horizontal = 16.dp))

        // Block Editor List
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                itemsIndexed(blocks, key = { _, block -> block.id }) { index, block ->
                    // Add Block Gap
                    if (isEditing) {
                        Box(modifier = Modifier.fillMaxWidth().height(16.dp).clickable {
                            val newBlocks = blocks.toMutableList()
                            newBlocks.add(index, MemoBlock(type = "text", content = ""))
                            blocks = newBlocks
                        }, contentAlignment = Alignment.Center) {
                            if (index > 0) {
                                Icon(Icons.Filled.Add, contentDescription = "Insert Block", modifier = Modifier.size(16.dp), tint = Color(0x33FFFFFF))
                            }
                        }
                    } else if (index > 0) {
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .offset { IntOffset(0, if(draggedBlockId == block.id) dragOffset.roundToInt() else 0) }
                            .zIndex(if(draggedBlockId == block.id) 1f else 0f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Drag Handle replaced with Up/Down Buttons
                        if (isEditing) {
                            Column(modifier = Modifier.padding(end = 8.dp)) {
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val newBlocks = blocks.toMutableList()
                                            java.util.Collections.swap(newBlocks, index, index - 1)
                                            blocks = newBlocks
                                        }
                                    },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp, contentDescription = "Move Up", tint = Color.Gray)
                                }
                                IconButton(
                                    onClick = {
                                        if (index < blocks.size - 1) {
                                            val newBlocks = blocks.toMutableList()
                                            java.util.Collections.swap(newBlocks, index, index + 1)
                                            blocks = newBlocks
                                        }
                                    },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown, contentDescription = "Move Down", tint = Color.Gray)
                                }
                            }
                        }
                        
                        Box(modifier = Modifier.weight(1f)) {
                            if (block.type == "text") {
                                if (isEditing) {
                                    val focusRequester = remember { FocusRequester() }
                                    
                                    LaunchedEffect(blockToFocus) {
                                        if (blockToFocus == block.id) {
                                            focusRequester.requestFocus()
                                            blockToFocus = null
                                        }
                                    }

                                    var textFieldValue by remember { 
                                        mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(text = block.content)) 
                                    }
                                    
                                    LaunchedEffect(block.content) {
                                        if (textFieldValue.text != block.content) {
                                            textFieldValue = textFieldValue.copy(text = block.content)
                                        }
                                    }

                                    BasicTextField(
                                        value = textFieldValue,
                                        onValueChange = { newTextFieldValue ->
                                            textFieldValue = newTextFieldValue
                                            if (block.content != newTextFieldValue.text) {
                                                val newBlocks = blocks.toMutableList()
                                                newBlocks[index] = block.copy(content = newTextFieldValue.text)
                                                blocks = newBlocks
                                            }
                                            activeBlockId = block.id
                                            activeCursorPosition = newTextFieldValue.selection.start
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequester)
                                            .onFocusChanged { focusState ->
                                                if (focusState.isFocused) {
                                                    activeBlockId = block.id
                                                    activeCursorPosition = textFieldValue.selection.start
                                                }
                                            }
                                            .onKeyEvent { keyEvent ->
                                                if (keyEvent.key == Key.Backspace && textFieldValue.text.isEmpty() && blocks.size > 1) {
                                                    if (keyEvent.type == KeyEventType.KeyUp) {
                                                        val newBlocks = blocks.toMutableList()
                                                        newBlocks.removeAt(index)
                                                        blocks = newBlocks
                                                        if (index > 0) {
                                                            blockToFocus = newBlocks[index - 1].id
                                                        }
                                                        true
                                                    } else false
                                                } else false
                                            }
                                            .padding(vertical = 4.dp),
                                        textStyle = TextStyle(
                                            color = Color.White, 
                                            fontSize = block.fontSize.sp, 
                                            fontWeight = if (block.isBold) FontWeight.Bold else FontWeight.Normal,
                                            lineHeight = (block.fontSize + 8).sp
                                        ),
                                        cursorBrush = SolidColor(Color(0xFF00E5FF)),
                                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                        decorationBox = { innerTextField ->
                                            Box(modifier = Modifier.fillMaxWidth()) {
                                                if (block.content.isEmpty() && blocks.size == 1) {
                                                    Text("내용을 입력하세요...", color = Color.Gray, fontSize = 18.sp)
                                                }
                                                innerTextField()
                                            }
                                        }
                                    )
                                } else {
                                    Text(
                                        text = block.content.ifEmpty { " " },
                                        color = Color.White,
                                        fontSize = block.fontSize.sp,
                                        fontWeight = if (block.isBold) FontWeight.Bold else FontWeight.Normal,
                                        lineHeight = (block.fontSize + 8).sp,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 12.dp)
                                    )
                                }
                    } else if (block.type == "image") {
                        var bitmap by remember(block.content) { mutableStateOf(loadImageContent(context, block.content)) }
                        
                        LaunchedEffect(block.content) {
                            if (bitmap == null && (block.content.startsWith("/") || block.content.startsWith("web_"))) {
                                val filename = java.io.File(block.content).name
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    try {
                                        val response = ApiClient.instance.downloadImage(filename)
                                        if (response.isSuccessful && response.body() != null) {
                                            val destDir = java.io.File(context.filesDir, "memo_images")
                                            if (!destDir.exists()) destDir.mkdirs()
                                            val destFile = java.io.File(destDir, filename)
                                            val tmpFile = java.io.File(destDir, "$filename.tmp")
                                            response.body()!!.byteStream().use { input ->
                                                java.io.FileOutputStream(tmpFile).use { output ->
                                                    input.copyTo(output)
                                                }
                                            }
                                            tmpFile.renameTo(destFile)
                                            val downloadedBitmap = android.graphics.BitmapFactory.decodeFile(destFile.absolutePath)
                                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                bitmap = downloadedBitmap
                                            }
                                        }
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                }
                            }
                        }

                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            val currentBitmap = bitmap
                            if (currentBitmap != null) {
                                Image(
                                    bitmap = currentBitmap.asImageBitmap(),
                                    contentDescription = "Handwritten image",
                                    modifier = Modifier.fillMaxWidth(if(isEditing) block.widthScale else 1.0f).background(Color(0x11FFFFFF), RoundedCornerShape(12.dp)).padding(if(isEditing) 8.dp else 0.dp)
                                )
                            }
                            if (isEditing) {
                                androidx.compose.foundation.layout.Row(
                                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    IconButton(
                                        onClick = {
                                            val newBlocks = blocks.toMutableList()
                                            newBlocks.removeAt(index)
                                            if (newBlocks.isEmpty()) {
                                                newBlocks.add(MemoBlock(type = "text", content = ""))
                                            }
                                            blocks = newBlocks
                                        },
                                        modifier = Modifier.size(28.dp).background(Color(0x66000000), RoundedCornerShape(14.dp))
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove Image", tint = Color.White, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                    }
                    } // End Row
                    if (isEditing && activeBlockId == block.id) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).background(Color(0xFF1E293B), RoundedCornerShape(8.dp)),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (block.type == "text") {
                                IconButton(onClick = { 
                                    val newBlocks = blocks.toMutableList()
                                    newBlocks[index] = block.copy(isBold = !block.isBold)
                                    blocks = newBlocks
                                }) { Text("B", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = if(block.isBold) Color(0xFF00E5FF) else Color.White) }
                                
                                IconButton(onClick = { 
                                    val newBlocks = blocks.toMutableList()
                                    newBlocks[index] = block.copy(fontSize = (block.fontSize - 2f).coerceAtLeast(10f))
                                    blocks = newBlocks
                                }) { Text("A-", fontSize = 16.sp, color = Color.White) }
                                
                                IconButton(onClick = { 
                                    val newBlocks = blocks.toMutableList()
                                    newBlocks[index] = block.copy(fontSize = (block.fontSize + 2f).coerceAtMost(48f))
                                    blocks = newBlocks
                                }) { Text("A+", fontSize = 20.sp, color = Color.White) }
                            } else if (block.type == "image") {
                                Text("크기:", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(start = 16.dp))
                                androidx.compose.material3.Slider(
                                    value = block.widthScale,
                                    onValueChange = { 
                                        val newBlocks = blocks.toMutableList()
                                        newBlocks[index] = block.copy(widthScale = it)
                                        blocks = newBlocks
                                    },
                                    valueRange = 0.3f..1.0f,
                                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                                    colors = androidx.compose.material3.SliderDefaults.colors(
                                        thumbColor = Color(0xFF00E5FF),
                                        activeTrackColor = Color(0xFF00E5FF)
                                    )
                                )
                            }
                        }
                    }
                }
                
                if (isEditing) {
                    // Final Add gap at the very bottom
                    item {
                        Box(modifier = Modifier.fillMaxWidth().height(48.dp).clickable {
                            val newBlocks = blocks.toMutableList()
                            newBlocks.add(MemoBlock(type = "text", content = ""))
                            blocks = newBlocks
                        }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Add, contentDescription = "Insert Block", modifier = Modifier.size(24.dp), tint = Color(0x66FFFFFF))
                        }
                    }
                }
            }

            // Drawing Overlay
            if (isDrawingMode) {
                DrawingOverlayFast(
                    onComplete = { imagePath ->
                        if (imagePath != null) {
                            insertImageAtCursor(imagePath)
                        }
                        isDrawingMode = false
                    },
                    onCancel = {
                        isDrawingMode = false
                    }
                )
            }
            
            if (isRecordingSpeech) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.8f)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
                    Column(modifier = Modifier.fillMaxWidth(0.9f).background(Color(0xFF1E293B), RoundedCornerShape(16.dp)).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🗣️ 음성 기록 중... (수동 정지)", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(16.dp))
                        val displayText = speechFullText + (if(speechFullText.isNotEmpty() && speechPartialText.isNotEmpty()) " " else "") + speechPartialText
                        Box(modifier = Modifier.fillMaxWidth().height(150.dp).background(Color(0xFF0F172A), RoundedCornerShape(8.dp)).padding(12.dp)) {
                            Text(
                                text = if (displayText.isEmpty()) "말씀을 기다리고 있습니다..." else displayText,
                                color = Color.LightGray,
                                fontSize = 16.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                            Button(onClick = { 
                                isRecordingSpeech = false 
                            }, colors = ButtonDefaults.buttonColors(containerColor = Color.Gray)) {
                                Text("취소")
                            }
                            Button(onClick = { 
                                isRecordingSpeech = false 
                                val finalText = speechFullText + (if(speechFullText.isNotEmpty() && speechPartialText.isNotEmpty()) " " else "") + speechPartialText
                                if (finalText.trim().isNotEmpty()) {
                                    insertTextAtCursor(finalText.trim())
                                }
                            }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))) {
                                Text("입력 완료", color = Color.Black)
                            }
                        }
                    }
                }
            }
        }        // Bottom Toolbar
        if (isEditing) {
            Column(
                modifier = Modifier.fillMaxWidth().background(Color(0xFF1E293B))
            ) {
            // Media & Input Toolbar

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { 
                    imageCropLauncher.launch(
                        CropImageContractOptions(
                            uri = null,
                            cropImageOptions = CropImageOptions(
                                imageSourceIncludeGallery = true,
                                imageSourceIncludeCamera = false,
                                fixAspectRatio = false,
                                multiTouchEnabled = true,
                                autoZoomEnabled = true
                            )
                        )
                    )
                }) {
                    Text("🖼️", fontSize = 24.sp)
                }
                IconButton(onClick = { 
                    val photoFile = File(context.cacheDir, "images/photo_.jpg")
                    photoFile.parentFile?.mkdirs()
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
                    currentCameraUri = uri
                    cameraLauncher.launch(uri)
                }) {
                    Text("📷", fontSize = 24.sp)
                }
                IconButton(onClick = {
                    if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        isRecordingSpeech = true
                    } else {
                        recordAudioPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                    }
                }) {
                    Text("🎤", fontSize = 24.sp)
                }
                IconButton(onClick = { isDrawingMode = true }, modifier = Modifier.background(if(isDrawingMode) Color(0xFF00E5FF) else Color.Transparent, RoundedCornerShape(8.dp))) {
                }
            }
        }
        }
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("저장 확인", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold) },
            text = { Text("작성 중인 메모를 저장하지 않고 나가시겠습니까?", color = Color.White) },
            confirmButton = {
                TextButton(onClick = { 
                    showExitDialog = false
                    onBack() 
                }) { Text("나가기", color = Color(0xFFFF5252)) }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) { Text("취소", color = Color.White) }
            },
            containerColor = Color(0xFF1E293B)
        )
    }
}

@Composable
fun DrawingOverlayFast(onComplete: (String?) -> Unit, onCancel: () -> Unit) {
    var drawColor by remember { mutableStateOf(Color.White) }
    var strokeWidth by remember { mutableStateOf(12f) }
    var drawingViewRef by remember { mutableStateOf<FastDrawingView?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEE000000))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Text("빈 공간은 자동으로 잘려서 저장됩니다.", color = Color.Gray, fontSize = 14.sp)
            }
            
            // Fast Native Drawing View
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { ctx ->
                    FastDrawingView(ctx).apply {
                        setDrawColor(drawColor.toArgb())
                        setStrokeWidth(strokeWidth)
                        drawingViewRef = this
                    }
                },
                update = { view ->
                    view.setDrawColor(drawColor.toArgb())
                    view.setStrokeWidth(strokeWidth)
                }
            )

            // Drawing controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B))
                    .padding(16.dp)
            ) {
                // Stroke width slider
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("굵기", color = Color.White, fontSize = 14.sp)
                    Slider(
                        value = strokeWidth,
                        onValueChange = { strokeWidth = it },
                        valueRange = 2f..50f,
                        modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF00E5FF),
                            activeTrackColor = Color(0xFF00E5FF)
                        )
                    )
                }
                
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Color.White, Color(0xFFFF5252), Color(0xFF00E5FF), Color(0xFFFFD700)).forEach { color ->
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(color, RoundedCornerShape(16.dp))
                                    .border(2.dp, if (drawColor == color) Color.White else Color.Transparent, RoundedCornerShape(16.dp))
                                    .clickable { drawColor = color }
                            )
                        }
                    }
                    
                    Row {
                        TextButton(onClick = { 
                            if (drawingViewRef?.hasDrawing() == true) {
                                drawingViewRef?.clear()
                            } else {
                                onCancel()
                            }
                        }) {
                            Text("지우기/취소", color = Color.White)
                        }
                        Button(
                            onClick = {
                                val bitmap = drawingViewRef?.getCroppedBitmap()
                                if (bitmap != null) {
                                    val ctx = drawingViewRef?.context
                                    if (ctx != null) {
                                        val imagePath = MemoStorage.saveBitmapToFile(ctx, bitmap)
                                        onComplete(imagePath)
                                    } else {
                                        onComplete(null)
                                    }
                                } else {
                                    onComplete(null)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
                        ) {
                            Text("완료 및 삽입", color = Color.Black)
                        }
                    }
                }
            }
        }
    }
}

fun loadImageContent(context: android.content.Context, content: String): Bitmap? {
    if (content.isEmpty()) return null
    try {
        if (content.startsWith("/") && File(content).exists()) {
            return BitmapFactory.decodeFile(content)
        }
        val filename = File(content).name
        val localFile = File(context.filesDir, "memo_images/$filename")
        if (localFile.exists()) {
            return BitmapFactory.decodeFile(localFile.absolutePath)
        }
        val imageBytes = Base64.decode(content, Base64.DEFAULT)
        return BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
    } catch (e: Exception) {
        e.printStackTrace()
        return null
    }
}