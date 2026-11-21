import re

with open("app/src/main/java/com/clarityboost/app/presentation/screens/AuthScreen.kt", "r") as f:
    code = f.read()

code = code.replace("popUpTo(navController.graph.id)", "popUpTo(\"auth_screen\")")

with open("app/src/main/java/com/clarityboost/app/presentation/screens/AuthScreen.kt", "w") as f:
    f.write(code)

print("Fixed AuthScreen.kt navigation")
