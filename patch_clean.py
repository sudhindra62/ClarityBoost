import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    lines = f.readlines()

out = []
skip_next = False
for i, line in enumerate(lines):
    if line.strip() == "}":
        # check if next lines are the eye clarity stuff
        if i + 1 < len(lines) and "// ADD: Eye clarity enhancement" in lines[i+1]:
            # This is the extra brace. Do NOT add it to out.
            continue
    out.append(line)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'w') as f:
    f.writelines(out)
