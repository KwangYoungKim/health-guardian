import sys

filepath = 'C:\\Users\\user\\.gemini\\antigravity\\scratch\\AlarmApp\\app\\src\\main\\java\\com\\example\\alarmapp\\MemoScreen.kt'
with open(filepath, "r", encoding="utf-8") as f:
    content = f.read()

# 1. State updates
content = content.replace(
    "var blockToFocus by remember { mutableStateOf<String?>(null) }",
    "var blockToFocus by remember { mutableStateOf<String?>(null) }\n    var draggedBlockId by remember { mutableStateOf<String?>(null) }\n    var dragOffset by remember { mutableFloatStateOf(0f) }"
)

# 2. Add pointer input import
if "import androidx.compose.ui.input.pointer.pointerInput" not in content:
    content = content.replace("import androidx.compose.ui.Modifier", "import androidx.compose.ui.Modifier\nimport androidx.compose.ui.input.pointer.pointerInput\nimport androidx.compose.foundation.gestures.detectDragGestures\nimport androidx.compose.ui.zIndex\nimport androidx.compose.material.icons.filled.Menu\nimport androidx.compose.material.icons.filled.Remove\nimport androidx.compose.ui.unit.IntOffset\nimport kotlin.math.roundToInt")

with open(filepath, "w", encoding="utf-8") as f:
    f.write(content)
print("Phase 1 done")
