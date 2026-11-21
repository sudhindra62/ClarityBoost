import re

upscaler_path = r"app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt"
with open(upscaler_path, "r", encoding="utf-8") as f:
    text = f.read()

old_upscale = """    fun upscale(
        inputBitmap: Bitmap,
        onTileProgress: ((currentTile: Int, totalTiles: Int, elapsedTileMs: Long) -> Unit)? = null
    ): Bitmap? {"""

new_upscale = """    @Synchronized
    fun upscale(
        inputBitmap: Bitmap,
        onTileProgress: ((currentTile: Int, totalTiles: Int, elapsedTileMs: Long) -> Unit)? = null
    ): Bitmap? {"""

text = text.replace(old_upscale, new_upscale, 1)

with open(upscaler_path, "w", encoding="utf-8") as f:
    f.write(text)

print("OrtUpscaler updated with @Synchronized upscale method")
