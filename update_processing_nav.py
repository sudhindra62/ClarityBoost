import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'r') as f:
    content = f.read()

old_nav = '''    LaunchedEffect(workInfo?.state) {
        if (workInfo?.state == WorkInfo.State.SUCCEEDED) {
            navController.popBackStack()
            navController.navigate("result/$jobId")
        }
    }'''

new_nav = '''    LaunchedEffect(workInfo?.state) {
        if (workInfo?.state == WorkInfo.State.SUCCEEDED) {
            navController.navigate("result/$jobId") {
                popUpTo("home_screen")
            }
        }
    }'''

content = content.replace(old_nav, new_nav)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'w') as f:
    f.write(content)
