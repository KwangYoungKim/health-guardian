import sys

filepath = 'C:\\Users\\user\\.gemini\\antigravity\\scratch\\AlarmApp\\app\\src\\main\\java\\com\\example\\alarmapp\\MemoScreen.kt'
with open(filepath, "r", encoding="utf-8") as f:
    content = f.read()

# Replace the LazyColumn content
old_lazy_content = """                itemsIndexed(blocks, key = { _, block -> block.id }) { index, block ->
                    if (block.type == "text") {"""

new_lazy_content = """                itemsIndexed(blocks, key = { _, block -> block.id }) { index, block ->
                    // Add Block Gap
                    Box(modifier = Modifier.fillMaxWidth().height(16.dp).clickable {
                        val newBlocks = blocks.toMutableList()
                        newBlocks.add(index, MemoBlock(type = "text", content = ""))
                        blocks = newBlocks
                    }, contentAlignment = Alignment.Center) {
                        if (index > 0) {
                            Icon(Icons.Filled.Add, contentDescription = "Insert Block", modifier = Modifier.size(16.dp), tint = Color(0x33FFFFFF))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .offset { IntOffset(0, if(draggedBlockId == block.id) dragOffset.roundToInt() else 0) }
                            .zIndex(if(draggedBlockId == block.id) 1f else 0f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Drag Handle
                        Icon(
                            imageVector = Icons.Filled.Menu,
                            contentDescription = "Drag Handle",
                            tint = Color.Gray,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .pointerInput(block.id) {
                                    detectDragGestures(
                                        onDragStart = { draggedBlockId = block.id; dragOffset = 0f },
                                        onDragEnd = { draggedBlockId = null; dragOffset = 0f },
                                        onDragCancel = { draggedBlockId = null; dragOffset = 0f },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffset += dragAmount.y
                                            if (dragOffset > 80f && index < blocks.size - 1) {
                                                val newBlocks = blocks.toMutableList()
                                                java.util.Collections.swap(newBlocks, index, index + 1)
                                                blocks = newBlocks
                                                dragOffset = 0f
                                            } else if (dragOffset < -80f && index > 0) {
                                                val newBlocks = blocks.toMutableList()
                                                java.util.Collections.swap(newBlocks, index, index - 1)
                                                blocks = newBlocks
                                                dragOffset = 0f
                                            }
                                        }
                                    )
                                }
                        )
                        
                        Box(modifier = Modifier.weight(1f)) {
                            if (block.type == "text") {"""

content = content.replace(old_lazy_content, new_lazy_content)

# Update the basic text field style
old_text_style = "textStyle = TextStyle(color = Color.White, fontSize = 18.sp, lineHeight = 26.sp),"
new_text_style = """textStyle = TextStyle(
                                color = Color.White, 
                                fontSize = block.fontSize.sp, 
                                fontWeight = if (block.isBold) FontWeight.Bold else FontWeight.Normal,
                                lineHeight = (block.fontSize + 8).sp
                            ),"""
content = content.replace(old_text_style, new_text_style)

# Also fix the closing braces for Box & Row after the block rendering
old_image_end = """                                }
                            }
                        }
                    }
                }
            }

            // Drawing Overlay"""

new_image_end = """                                }
                            }
                        }
                    }
                    } // End Box(weight=1f)
                    } // End Row
                }
                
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

            // Drawing Overlay"""
content = content.replace(old_image_end, new_image_end)

# Apply image widthScale
old_image_modifier = "modifier = Modifier.fillMaxWidth().background(Color(0x11FFFFFF), RoundedCornerShape(12.dp)).padding(8.dp)"
new_image_modifier = "modifier = Modifier.fillMaxWidth(block.widthScale).background(Color(0x11FFFFFF), RoundedCornerShape(12.dp)).padding(8.dp)"
content = content.replace(old_image_modifier, new_image_modifier)

with open(filepath, "w", encoding="utf-8") as f:
    f.write(content)
print("Replaced lazy column")
