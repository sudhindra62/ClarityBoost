import re

with open("app/src/main/java/com/clarityboost/app/presentation/screens/SplashScreen.kt", "r") as f:
    code = f.read()

code = code.replace("popUpTo(navController.graph.id)", "popUpTo(\"splash_screen\")")

with open("app/src/main/java/com/clarityboost/app/presentation/screens/SplashScreen.kt", "w") as f:
    f.write(code)

print("Fixed SplashScreen.kt navigation")
