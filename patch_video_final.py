import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalVideoEnhancer.kt', 'r') as f:
    content = f.read()

# Fix the fallback filterChain reference
content = content.replace("filterChain, useSoftware=true, threads = threads", "fullFilter, useSoftware=true, threads = threadCount")
content = content.replace("threadCount = threadCount", "threads = threadCount")
content = content.replace("threadCount = threads", "threads = threads")

# We just keep `threads` in the buildFfmpegCommand signature.
# So I should revert my patch to threadCount where I used it as parameter argument for buildFfmpegCommand.

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalVideoEnhancer.kt', 'w') as f:
    f.write(content)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/FfmpegFilterChain.kt', 'r') as f:
    content = f.read()

content = content.replace("private const val TEMPORAL_ENHANCEMENT", "private val TEMPORAL_ENHANCEMENT")

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/FfmpegFilterChain.kt', 'w') as f:
    f.write(content)

