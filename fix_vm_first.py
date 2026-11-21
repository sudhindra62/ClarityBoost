import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/ResultViewModel.kt', 'r') as f:
    content = f.read()

# Add import
if 'import kotlinx.coroutines.flow.first' not in content:
    content = content.replace('import kotlinx.coroutines.launch', 'import kotlinx.coroutines.launch\nimport kotlinx.coroutines.flow.first')

# Replace usage
content = content.replace('val isPremium = kotlinx.coroutines.flow.first(adManager.isPremiumUser)', 'val isPremium = adManager.isPremiumUser.first()')

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/ResultViewModel.kt', 'w') as f:
    f.write(content)
