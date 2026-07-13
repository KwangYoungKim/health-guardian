import sys

filepath = 'C:\\Users\\user\\.gemini\\antigravity\\scratch\\AlarmApp\\app\\src\\main\\java\\com\\example\\alarmapp\\MemoScreen.kt'
with open(filepath, "r", encoding="utf-8") as f:
    content = f.read()

old_toolbar = """        // Bottom Toolbar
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
        }"""

new_toolbar = """        // Bottom Toolbar
        Column(
            modifier = Modifier.fillMaxWidth().background(Color(0xFF1E293B))
        ) {
            // Formatting Options (Contextual)
            if (activeBlockId != null) {
                val activeBlockIndex = blocks.indexOfFirst { it.id == activeBlockId }
                if (activeBlockIndex != -1) {
                    val activeBlock = blocks[activeBlockIndex]
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).background(Color(0x33000000), RoundedCornerShape(8.dp)),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeBlock.type == "text") {
                            IconButton(onClick = { 
                                val newBlocks = blocks.toMutableList()
                                newBlocks[activeBlockIndex] = activeBlock.copy(isBold = !activeBlock.isBold)
                                blocks = newBlocks
                            }) { Text("B", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = if(activeBlock.isBold) Color(0xFF00E5FF) else Color.White) }
                            
                            IconButton(onClick = { 
                                val newBlocks = blocks.toMutableList()
                                newBlocks[activeBlockIndex] = activeBlock.copy(fontSize = (activeBlock.fontSize - 2f).coerceAtLeast(10f))
                                blocks = newBlocks
                            }) { Text("A-", fontSize = 16.sp, color = Color.White) }
                            
                            IconButton(onClick = { 
                                val newBlocks = blocks.toMutableList()
                                newBlocks[activeBlockIndex] = activeBlock.copy(fontSize = (activeBlock.fontSize + 2f).coerceAtMost(48f))
                                blocks = newBlocks
                            }) { Text("A+", fontSize = 20.sp, color = Color.White) }
                        } else if (activeBlock.type == "image") {
                            Text("크기 조절:", color = Color.White, fontSize = 14.sp)
                            Slider(
                                value = activeBlock.widthScale,
                                onValueChange = { 
                                    val newBlocks = blocks.toMutableList()
                                    newBlocks[activeBlockIndex] = activeBlock.copy(widthScale = it)
                                    blocks = newBlocks
                                },
                                valueRange = 0.3f..1.0f,
                                modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFF00E5FF),
                                    activeTrackColor = Color(0xFF00E5FF)
                                )
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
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
            }
        }"""

if old_toolbar in content:
    content = content.replace(old_toolbar, new_toolbar)
    with open(filepath, "w", encoding="utf-8") as f:
        f.write(content)
    print("Replaced toolbar successfully!")
else:
    print("Failed to find toolbar")
