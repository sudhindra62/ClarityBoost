import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'r') as f:
    content = f.read()

import_statement = "import androidx.lifecycle.compose.collectAsStateWithLifecycle\nimport androidx.hilt.navigation.compose.hiltViewModel\nimport com.clarityboost.app.presentation.viewmodel.EnhancementSelectionViewModel\n"
if "collectAsStateWithLifecycle" not in content:
    content = content.replace("import androidx.compose.runtime.*", "import androidx.compose.runtime.*\n" + import_statement)

old_sig = """fun ProcessingProgressScreen(
    navController: NavController,
    jobId: String
) {"""

new_sig = """fun ProcessingProgressScreen(
    navController: NavController,
    jobId: String,
    viewModel: EnhancementSelectionViewModel = hiltViewModel()
) {"""
content = content.replace(old_sig, new_sig)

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
                                containerColor = Color.White.copy(alpha = 0.1f),
                                labelColor = Color.White
                            ),
                            border = SuggestionChipDefaults.suggestionChipBorder(
                                true,
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                            )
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
                                containerColor = Color.White.copy(alpha = 0.1f),
                                labelColor = Color.White
                            ),
                            border = SuggestionChipDefaults.suggestionChipBorder(
                                true,
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                            )
                        )
                        val tierLabel by viewModel.tierLabel.collectAsStateWithLifecycle()
                        com.clarityboost.app.presentation.components.DeviceTierChip(
                            tierLabel = tierLabel,
                            modifier = Modifier.padding(top = 4.dp)
                        )"""
content = content.replace(old_chip, new_chip)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'w') as f:
    f.write(content)

