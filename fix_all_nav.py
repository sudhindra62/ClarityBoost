import os
import re

def fix_file(filepath, replacement_str):
    with open(filepath, "r") as f:
        code = f.read()
    
    if "popUpTo(navController.graph.id)" in code:
        code = code.replace("popUpTo(navController.graph.id)", f'popUpTo("{replacement_str}")')
        with open(filepath, "w") as f:
            f.write(code)
        print(f"Fixed {filepath}")

fix_file("app/src/main/java/com/clarityboost/app/presentation/screens/settings/DeleteAccountScreen.kt", "delete_account_screen")
fix_file("app/src/main/java/com/clarityboost/app/presentation/screens/UserProfileScreen.kt", "profile_screen")
fix_file("app/src/main/java/com/clarityboost/app/presentation/settings/PrivacySettingsScreen.kt", "privacy_settings_screen")

