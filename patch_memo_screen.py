import sys

def modify_file(filepath):
    with open(filepath, "r", encoding="utf-8") as f:
        content = f.read()

    # Add new imports
    imports_to_add = [
        "import androidx.compose.foundation.gestures.detectDragGestures",
        "import androidx.compose.ui.input.pointer.pointerInput",
        "import androidx.compose.ui.zIndex",
        "import androidx.compose.material.icons.filled.Menu",
        "import androidx.compose.material.icons.filled.Remove",
        "import androidx.compose.ui.unit.IntOffset",
        "import kotlin.math.roundToInt"
    ]
    for imp in imports_to_add:
        if imp not in content:
            # find first import
            idx = content.find("import ")
            content = content[:idx] + imp + "\n" + content[idx:]

    # Fix OutlinedTextField inside MemoScreen? Wait, that's already BasicTextField.
    
    with open(filepath, "w", encoding="utf-8") as f:
        f.write(content)

modify_file('C:\\Users\\user\\.gemini\\antigravity\\scratch\\AlarmApp\\app\\src\\main\\java\\com\\example\\alarmapp\\MemoScreen.kt')
