with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'r') as f:
    content = f.read()

content = content.replace('''        if (workInfo?.state == WorkInfo.State.SUCCEEDED) {
            navController.navigate("result/$jobId") {
                popUpTo("processing/$jobId") { inclusive = true }
            }
        }''', '''        if (workInfo?.state == WorkInfo.State.SUCCEEDED) {
            navController.popBackStack()
            navController.navigate("result/$jobId")
        }''')

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'w') as f:
    f.write(content)
