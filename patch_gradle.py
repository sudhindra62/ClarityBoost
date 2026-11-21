import re

with open("app/build.gradle.kts", "r") as f:
    content = f.read()

# Add ONNX runtime
if "com.microsoft.onnxruntime" not in content:
    content = content.replace('implementation("com.google.mlkit:face-detection:16.1.7")', 
                              'implementation("com.google.mlkit:face-detection:16.1.7")\n    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.17.1")')

# Remove TFLite if we don't need it (we'll keep it for now just in case other parts use it, but add ONNX)
with open("app/build.gradle.kts", "w") as f:
    f.write(content)
