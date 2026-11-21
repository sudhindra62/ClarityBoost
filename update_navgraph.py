import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/navigation/NavGraph.kt', 'r') as f:
    content = f.read()

old_nav = '''                    onJobSubmitted = { jobId ->
                        navController.navigate("processing/$jobId") {
                            popUpTo(navController.graph.findStartDestination().id)
                        }
                    }'''

new_nav = '''                    onJobSubmitted = { jobId ->
                        navController.navigate("processing/$jobId")
                    }'''

content = content.replace(old_nav, new_nav)

with open('/app/applet/app/src/main/java/com/clarityboost/app/navigation/NavGraph.kt', 'w') as f:
    f.write(content)
