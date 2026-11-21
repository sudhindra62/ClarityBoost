import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'r') as f:
    content = f.read()

content = content.replace("import androidx.lifecycle.compose.collectAsStateWithLifecycle\n", "")
content = content.replace("collectAsStateWithLifecycle()", "collectAsState()")

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'w') as f:
    f.write(content)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/enhancement/EnhancementSelectionScreen.kt', 'r') as f:
    content = f.read()

content = content.replace("import androidx.lifecycle.compose.collectAsStateWithLifecycle\n", "")
content = content.replace("collectAsStateWithLifecycle()", "collectAsState()")

content = re.sub(r"import androidx.compose.ui.Alignment\n(import androidx.compose.ui.Alignment\n)+", "import androidx.compose.ui.Alignment\n", content)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/enhancement/EnhancementSelectionScreen.kt', 'w') as f:
    f.write(content)
