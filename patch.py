import os

filepath = r'C:\Users\user\.gemini\antigravity\scratch\AlarmApp\app\src\main\java\com\example\alarmapp\MemoScreen.kt'
with open(filepath, 'r', encoding='utf-8') as f:
    content = f.read()

# 1. Update Top Toolbar
top_toolbar_original = '''        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = handleBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            
            Row {
                IconButton(onClick = { 
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) {
                    Text("🖼️", fontSize = 20.sp)
                }
                IconButton(onClick = { 
                    val photoFile = File(context.cacheDir, "images/photo_.jpg")
                    photoFile.parentFile?.mkdirs()
                    val uri = FileProvider.getUriForFile(context, ".fileprovider", photoFile)
                    currentCameraUri = uri
                    cameraLauncher.launch(uri)
                }) {
                    Text("📷", fontSize = 20.sp)
                }
                IconButton(onClick = {
                    if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        isRecordingSpeech = true
                    } else {
                        recordAudioPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                    }
                }) {
                    Text("🎤", fontSize = 20.sp)
                }
                IconButton(onClick = { isDrawingMode = true }, modifier = Modifier.background(if(isDrawingMode) Color(0xFF00E5FF) else Color.Transparent, RoundedCornerShape(8.dp))) {
                    Icon(Icons.Filled.Create, contentDescription = "Draw", tint = if(isDrawingMode) Color.Black else Color.White)
                }
                if (initialMemo != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Color(0xFFFF5252))
                    }
                }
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
                }) {
                    Icon(Icons.Filled.Done, contentDescription = "Save", tint = Color(0xFF00E5FF))
                }
            }
        }'''

top_toolbar_new = '''        Row(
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
                androidx.compose.material3.TextButton(onClick = {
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
                }) {
                    Text("저장", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold)
                }
            }
        }'''

content = content.replace(top_toolbar_original, top_toolbar_new)

# 2. Update BasicTextField modifier
tf_mod_orig = '''                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused) {
                                        activeBlockId = block.id
                                        activeCursorPosition = textFieldValue.selection.start
                                    }
                                }
                                .padding(vertical = 4.dp),'''

tf_mod_new = '''                            modifier = Modifier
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
                                .padding(vertical = 4.dp),'''
content = content.replace(tf_mod_orig, tf_mod_new)

# 3. Text Block innerTextField wrapper
tf_inner_orig = '''                            decorationBox = { innerTextField ->
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    if (block.content.isEmpty() && blocks.size == 1) {
                                        Text("내용을 입력하거나 상단의 펜을 눌러 그림을 추가하세요...", color = Color.Gray, fontSize = 18.sp)
                                    }
                                    innerTextField()
                                    if (blocks.size > 1) {
                                        androidx.compose.foundation.layout.Row(
                                            modifier = Modifier.align(Alignment.TopEnd).padding(end = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (index > 0) {
                                                IconButton(
                                                    onClick = {
                                                        val newBlocks = blocks.toMutableList()
                                                        val temp = newBlocks[index]
                                                        newBlocks[index] = newBlocks[index - 1]
                                                        newBlocks[index - 1] = temp
                                                        blocks = newBlocks
                                                    },
                                                    modifier = Modifier.size(24.dp).background(Color(0x33000000), RoundedCornerShape(12.dp))
                                                ) {
                                                    Text("▲", color = Color.White, fontSize = 16.sp)
                                                }
                                            }
                                            if (index < blocks.size - 1) {
                                                IconButton(
                                                    onClick = {
                                                        val newBlocks = blocks.toMutableList()
                                                        val temp = newBlocks[index]
                                                        newBlocks[index] = newBlocks[index + 1]
                                                        newBlocks[index + 1] = temp
                                                        blocks = newBlocks
                                                    },
                                                    modifier = Modifier.size(24.dp).background(Color(0x33000000), RoundedCornerShape(12.dp))
                                                ) {
                                                    Text("▼", color = Color.White, fontSize = 16.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }'''

tf_inner_new = '''                            decorationBox = { innerTextField ->
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    if (block.content.isEmpty() && blocks.size == 1) {
                                        Text("내용을 입력하세요...", color = Color.Gray, fontSize = 18.sp)
                                    }
                                    innerTextField()
                                }
                            }'''
content = content.replace(tf_inner_orig, tf_inner_new)

# 4. Image Block Buttons
img_btns_orig = '''                            androidx.compose.foundation.layout.Row(
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (index > 0) {
                                    IconButton(
                                        onClick = {
                                            val newBlocks = blocks.toMutableList()
                                            val temp = newBlocks[index]
                                            newBlocks[index] = newBlocks[index - 1]
                                            newBlocks[index - 1] = temp
                                            blocks = newBlocks
                                        },
                                        modifier = Modifier.size(32.dp).background(Color(0x99000000), RoundedCornerShape(16.dp))
                                    ) {
                                        Text("▲", color = Color.White, fontSize = 16.sp)
                                    }
                                }
                                if (index < blocks.size - 1) {
                                    IconButton(
                                        onClick = {
                                            val newBlocks = blocks.toMutableList()
                                            val temp = newBlocks[index]
                                            newBlocks[index] = newBlocks[index + 1]
                                            newBlocks[index + 1] = temp
                                            blocks = newBlocks
                                        },
                                        modifier = Modifier.size(32.dp).background(Color(0x99000000), RoundedCornerShape(16.dp))
                                    ) {
                                        Text("▼", color = Color.White, fontSize = 16.sp)
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val newBlocks = blocks.toMutableList()
                                        newBlocks.removeAt(index)
                                        if (newBlocks.isEmpty()) {
                                            newBlocks.add(MemoBlock(type = "text", content = ""))
                                        }
                                        blocks = newBlocks
                                    },
                                    modifier = Modifier.size(32.dp).background(Color(0x99000000), RoundedCornerShape(16.dp))
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove Image", tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }'''

img_btns_new = '''                            androidx.compose.foundation.layout.Row(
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
                            }'''
content = content.replace(img_btns_orig, img_btns_new)

# 5. Add Bottom Toolbar
bottom_toolbar = '''            if (isRecordingSpeech) {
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
            
            // Bottom Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B))
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { 
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) {
                    Text("🖼️", fontSize = 24.sp)
                }
                IconButton(onClick = { 
                    val photoFile = File(context.cacheDir, "images/photo_.jpg")
                    photoFile.parentFile?.mkdirs()
                    val uri = FileProvider.getUriForFile(context, ".fileprovider", photoFile)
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
                    Icon(Icons.Filled.Create, contentDescription = "Draw", tint = if(isDrawingMode) Color.Black else Color.White)
                }
            }'''

# Replace the last if (isRecordingSpeech) { ... } block with ottom_toolbar
rec_orig = '''            if (isRecordingSpeech) {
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
            }'''

content = content.replace(rec_orig, bottom_toolbar)

with open(filepath, 'w', encoding='utf-8') as f:
    f.write(content)

print("Patch applied")
