import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/utils/FilePickerManager.kt', 'r') as f:
    content = f.read()

new_take = """    fun takePersistableUriPermission(uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
               uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (e: SecurityException) {
            // Not all providers support this — ignore silently
        }
    }"""

content = re.sub(r'    fun takePersistableUriPermission\(uri: Uri\) \{.*?    \}', new_take, content, flags=re.DOTALL)

with open('/app/applet/app/src/main/java/com/clarityboost/app/utils/FilePickerManager.kt', 'w') as f:
    f.write(content)
