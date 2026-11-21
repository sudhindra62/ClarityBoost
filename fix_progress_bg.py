with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'r') as f:
    content = f.read()

content = content.replace('Scaffold { padding ->', '''Scaffold { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        colors = listOf(Color(0xFF2C3E50), Color(0xFF000000))
                    )
                )
        ) {''')
content = content.replace('    }\n}', '    }\n}\n}')

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'w') as f:
    f.write(content)
