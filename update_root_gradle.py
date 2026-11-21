with open('/app/applet/build.gradle.kts', 'r') as f:
    content = f.read()

target = 'id("com.google.dagger.hilt.android") version "2.51.1" apply false'
replace = 'id("com.google.dagger.hilt.android") version "2.51.1" apply false\n    id("com.google.gms.google-services") version "4.4.2" apply false'

if target in content:
    content = content.replace(target, replace)
    with open('/app/applet/build.gradle.kts', 'w') as f:
        f.write(content)
    print("Updated root build.gradle.kts")
else:
    print("Target not found in root build.gradle.kts")
