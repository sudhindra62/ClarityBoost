import re

screen_path = r"app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt"
with open(screen_path, "r", encoding="utf-8") as f:
    text = f.read()

# 1. Replace AssistChip with conditional honest label
old_chip = """                    AssistChip(
                        onClick = { },
                        label = { Text("Credit Refunded", color = Color(0xFF4ADE80)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = Color(0xFF4ADE80),
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = Color(0xFF166534).copy(alpha = 0.3f)
                        ),
                        border = null
                    )"""

new_chip = """                    val creditRefunded = currentWorkInfo.outputData.getBoolean("creditRefunded", false)
                    if (creditRefunded) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF166534).copy(alpha = 0.3f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = null,
                                    tint = Color(0xFF4ADE80),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Credit Refunded", color = Color(0xFF4ADE80), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }"""
text = text.replace(old_chip, new_chip)

# 2. Replace SuggestionChip with non-interactive Surface badge
old_suggestion = """                        SuggestionChip(
                            onClick = { },
                            label = { Text("On-device AI", color = Color.White) },
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.PhoneAndroid,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = Color.White.copy(alpha = 0.1f)
                            ),
                            border = null
                        )"""

new_suggestion = """                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhoneAndroid,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("On-device AI", color = Color.White, style = MaterialTheme.typography.labelMedium)
                            }
                        }"""
text = text.replace(old_suggestion, new_suggestion)

# 3. Enhance Cancel button to cancel by both unique work and work ID
old_cancel = """                        onClick = {
                            workManager.cancelUniqueWork("enhancement_$jobId")
                            navController.popBackStack()
                        },"""

new_cancel = """                        onClick = {
                            workManager.cancelUniqueWork("enhancement_$jobId")
                            workId?.let { workManager.cancelWorkById(it) }
                            navController.popBackStack()
                        },"""
text = text.replace(old_cancel, new_cancel)

with open(screen_path, "w", encoding="utf-8") as f:
    f.write(text)

print("ProcessingProgressScreen updated successfully")
