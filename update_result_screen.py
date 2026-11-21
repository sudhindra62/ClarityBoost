import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ResultScreen.kt', 'r') as f:
    content = f.read()

# Fix Enhance Another Image
old_nav = '''                    TextButton(onClick = { 
                        navController.navigate("home_screen") {
                            popUpTo(navController.graph.id)
                        }
                    }) {
                        Text("Enhance Another Image")
                    }'''

new_nav = '''                    TextButton(onClick = { 
                        navController.navigate("enhance_selection") {
                            popUpTo("home_screen")
                        }
                    }) {
                        Text("Enhance Another Image")
                    }'''

content = content.replace(old_nav, new_nav)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ResultScreen.kt', 'w') as f:
    f.write(content)
