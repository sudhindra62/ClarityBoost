import re

with open("app/src/main/java/com/clarityboost/app/presentation/viewmodel/EnhancementSelectionViewModel.kt", "r") as f:
    content = f.read()

content = content.replace("private val tfLiteUpscaler: com.clarityboost.app.ai.TfLiteUpscaler,", "")

with open("app/src/main/java/com/clarityboost/app/presentation/viewmodel/EnhancementSelectionViewModel.kt", "w") as f:
    f.write(content)

