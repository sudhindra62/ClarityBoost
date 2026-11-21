import re

with open("app/src/main/java/com/clarityboost/app/presentation/screens/OnboardingScreen.kt", "r") as f:
    code = f.read()

code = code.replace("popUpTo(navController.graph.id)", "popUpTo(\"onboarding_screen\")")

with open("app/src/main/java/com/clarityboost/app/presentation/screens/OnboardingScreen.kt", "w") as f:
    f.write(code)

print("Fixed OnboardingScreen.kt navigation")
