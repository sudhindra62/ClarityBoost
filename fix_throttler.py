with open('app/src/main/java/com/clarityboost/app/data/enhancement/ProcessingThrottler.kt', 'r') as f:
    content = f.read()

import re
# Ensure android.annotation.SuppressLint is imported
if 'import android.annotation.SuppressLint' not in content:
    content = content.replace('import android.content.Context', 'import android.annotation.SuppressLint\nimport android.content.Context')

content = content.replace('fun getThermalStatus(): ThermalStatus {', '@SuppressLint("NewApi")\n    fun getThermalStatus(): ThermalStatus {')

with open('app/src/main/java/com/clarityboost/app/data/enhancement/ProcessingThrottler.kt', 'w') as f:
    f.write(content)
