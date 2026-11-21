pipeline_path = r"app/src/main/java/com/clarityboost/app/pipeline/LocalProcessingPipeline.kt"
with open(pipeline_path, "r", encoding="utf-8") as f:
    text = f.read()

# Make getCurrentUserId resilient to uninitialized Firebase
old_fn = """    private fun getCurrentUserId(): String? {
        return FirebaseAuth.getInstance().currentUser?.uid
    }"""

new_fn = """    private fun getCurrentUserId(): String? {
        return try {
            FirebaseAuth.getInstance().currentUser?.uid
        } catch (_: Throwable) {
            null
        }
    }"""

text = text.replace(old_fn, new_fn)

with open(pipeline_path, "w", encoding="utf-8") as f:
    f.write(text)

print("LocalProcessingPipeline.kt updated with safe getCurrentUserId")
