import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/enhancement/EnhancementSelectionScreen.kt', 'r') as f:
    content = f.read()

import_statement = "import androidx.lifecycle.compose.collectAsStateWithLifecycle\nimport androidx.compose.ui.Alignment\n"
if "collectAsStateWithLifecycle" not in content:
    content = content.replace("import androidx.compose.runtime.*", "import androidx.compose.runtime.*\n" + import_statement)

old_row = """            if (fileInfo != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = fileInfo!!.fileName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.weight(1f))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "${fileInfo!!.fileSizeBytes / 1024 / 1024} MB", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }"""

new_row = """            if (fileInfo != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = fileInfo!!.fileName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.weight(1f))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "${fileInfo!!.fileSizeBytes / 1024 / 1024} MB", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    
                    val tierLabel by viewModel.tierLabel.collectAsStateWithLifecycle()
                    Spacer(Modifier.weight(1f))
                    com.clarityboost.app.presentation.components.DeviceTierChip(tierLabel = tierLabel)
                }"""

content = content.replace(old_row, new_row)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/enhancement/EnhancementSelectionScreen.kt', 'w') as f:
    f.write(content)

