with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/HistoryScreen.kt', 'r') as f:
    content = f.read()

replacement = '''                    ListItem(
                        headlineContent = { Text("Download") },
                        leadingContent = { Icon(Icons.Default.ArrowDropDown, contentDescription = "More options") },
                        modifier = Modifier.clickable {
                            scope.launch { bottomSheetState.hide() }.invokeOnCompletion { selectedJobForOptions = null }
                        }
                    )
                    selectedJobForOptions?.let { job ->
                        if (job.isLocalJob) {
                            ListItem(
                                headlineContent = { Text("Re-enhance") },
                                leadingContent = { Icon(Icons.Default.Refresh, contentDescription = "Re-enhance") },
                                modifier = Modifier.clickable {
                                    scope.launch { bottomSheetState.hide() }.invokeOnCompletion { 
                                        selectedJobForOptions = null
                                        navController.navigate("home_screen") // Can be enhanced to pass original URI
                                    }
                                }
                            )
                        }
                    }'''

content = content.replace('''                    ListItem(
                        headlineContent = { Text("Download") },
                        leadingContent = { Icon(Icons.Default.ArrowDropDown, contentDescription = "More options") },
                        modifier = Modifier.clickable {
                            scope.launch { bottomSheetState.hide() }.invokeOnCompletion { selectedJobForOptions = null }
                        }
                    )''', replacement)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/HistoryScreen.kt', 'w') as f:
    f.write(content)
