import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'r') as f:
    content = f.read()

old_chip = """                        SuggestionChip(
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

new_chip = """                        SuggestionChip(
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
                        )
                        
                        val tierLabel by viewModel.tierLabel.collectAsStateWithLifecycle()
                        com.clarityboost.app.presentation.components.DeviceTierChip(
                            tierLabel = tierLabel,
                            modifier = Modifier.padding(top = 4.dp)
                        )"""
content = content.replace(old_chip, new_chip)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'w') as f:
    f.write(content)

