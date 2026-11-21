import re

with open("app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt", "r") as f:
    content = f.read()
content = content.replace("@Inject constructor(\n    private val context: Context", "@Inject constructor(\n    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context")
with open("app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt", "w") as f:
    f.write(content)


with open("app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt", "r") as f:
    content = f.read()
content = content.replace("@Inject constructor(\n    private val context: Context", "@Inject constructor(\n    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context")
with open("app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt", "w") as f:
    f.write(content)

