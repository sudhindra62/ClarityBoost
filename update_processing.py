import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'r') as f:
    content = f.read()

old_nav = '''        if (workInfo?.state == WorkInfo.State.SUCCEEDED) {
            navController.popBackStack()
            navController.navigate("result/$jobId")
        }'''

new_nav = '''        if (currentWorkInfo?.state == WorkInfo.State.SUCCEEDED) {
            navController.navigate("result/$jobId") {
                popUpTo("home_screen")
            }
        }'''

# Since currentWorkInfo is used instead of workInfo in my previous fix. Wait, let's check the code:
