import sys

filepath = 'C:\\Users\\user\\.gemini\\antigravity\\scratch\\AlarmApp\\app\\src\\main\\java\\com\\example\\alarmapp\\MemoScreen.kt'
with open(filepath, "r", encoding="utf-8") as f:
    content = f.read()

# We want to replace the itemsIndexed(blocks... block
search_start = "itemsIndexed(blocks, key = { _, block -> block.id }) { index, block ->"
search_end = "                    } else if (block.type == \"image\") {"

if search_start in content:
    print("Found search start!")
else:
    print("Not found search start")
