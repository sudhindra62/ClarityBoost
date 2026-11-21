import re

with open("app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt", "r") as f:
    content = f.read()

# Since ortUpscaler and ortFaceRestorer need initialize(), let's add that to enhance()
if "ortUpscaler.initialize()" not in content:
    init_logic = """        return withContext(Dispatchers.Default) {
            ortUpscaler.initialize()
            ortFaceRestorer.initialize()"""
    content = content.replace("        return withContext(Dispatchers.Default) {", init_logic)

with open("app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt", "w") as f:
    f.write(content)

