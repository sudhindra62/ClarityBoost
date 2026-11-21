saver_path = r"app/src/main/java/com/clarityboost/app/utils/MediaStoreSaver.kt"
with open(saver_path, "r", encoding="utf-8") as f:
    text = f.read()

target = """            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {"""

replacement = """            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                val isPng = displayName.endsWith(".png", true) || file.extension.equals("png", true)
                val mimeType = if (isPng) "image/png" else "image/jpeg"
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)"""

# Remove old mimeType line that followed
old_block = """            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                val mimeType = if (displayName.endsWith(".png", true) || file.extension.equals("png", true)) "image/png" else "image/jpeg"
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)"""

new_block = """            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                val isPng = displayName.endsWith(".png", true) || file.extension.equals("png", true)
                val mimeType = if (isPng) "image/png" else "image/jpeg"
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)"""

text = text.replace(old_block, new_block, 1)

with open(saver_path, "w", encoding="utf-8") as f:
    f.write(text)

print("MediaStoreSaver updated with DISPLAY_NAME")
