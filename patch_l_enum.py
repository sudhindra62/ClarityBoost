with open('/app/applet/app/src/main/java/com/clarityboost/app/domain/model/VideoEnhancementType.kt', 'r') as f:
    content = f.read()

if 'STABILIZE' not in content:
    content = content.replace('SMOOTH("Smooth", "Improve frame rate/skin smoothing", "~30–90 sec", "#00BCD4")', 'SMOOTH("Smooth", "Improve frame rate/skin smoothing", "~30–90 sec", "#00BCD4"),\n    STABILIZE("Stabilize", "Fix shaky video", "~45–120 sec", "#607D8B")')

with open('/app/applet/app/src/main/java/com/clarityboost/app/domain/model/VideoEnhancementType.kt', 'w') as f:
    f.write(content)
