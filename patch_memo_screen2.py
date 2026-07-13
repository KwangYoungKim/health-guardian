import sys
import re

filepath = 'C:\\Users\\user\\.gemini\\antigravity\\scratch\\AlarmApp\\app\\src\\main\\java\\com\\example\\alarmapp\\MemoScreen.kt'

with open(filepath, "r", encoding="utf-8") as f:
    content = f.read()

# 1. Add drag state variables
if "var draggedBlockId by remember { mutableStateOf<String?>(null) }" not in content:
    target_state = "    var activeCursorPosition by remember { mutableIntStateOf(0) }"
    new_state = "    var activeCursorPosition by remember { mutableIntStateOf(0) }\n    var draggedBlockId by remember { mutableStateOf<String?>(null) }\n    var dragOffset by remember { mutableFloatStateOf(0f) }"
    content = content.replace(target_state, new_state)

# 2. Add formatting tools to the Bottom Toolbar
target_toolbar = "                        IconButton(onClick = { cameraLauncher.launch(currentCameraUri!!) }) {\n                            Icon(Icons.Filled.Create, contentDescription = \"Camera\", tint = Color.White)\n                        }"

# The toolbar is inside ottomBar = { Surface(...) { Row { ... } } }
# Wait, let's look for ottomBar = { in the previous version... wait, I added bottom toolbar inside Scaffold? No, I added it manually at the bottom of the screen.
# Let's check how the bottom toolbar is rendered.
