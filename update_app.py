with open('/app/applet/app/src/main/java/com/clarityboost/app/ClarityBoostApp.kt', 'r') as f:
    content = f.read()

target = """    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        try {
            if (com.google.firebase.FirebaseApp.getApps(base).isEmpty()) {
                val options = com.google.firebase.FirebaseOptions.Builder()
                    .setApplicationId("1:737448569913:android:9a8b7c6d5e4f3a2b1c0d")
                    .setApiKey("DUMMY_KEY_PLACEHOLDER_NO_SECRET")
                    .setProjectId("ai-studio-6b9d6e61-dfc2-4b89-8547-758850f9668d")
                    .setStorageBucket("ai-studio-6b9d6e61-dfc2-4b89-8547-758850f9668d.appspot.com")
                    .build()
                com.google.firebase.FirebaseApp.initializeApp(base, options)
            }
        } catch (e: Throwable) {
            try {
                com.google.firebase.FirebaseApp.initializeApp(base)
            } catch (ignored: Throwable) {}
        }
    }"""

replace = """    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        try {
            if (com.google.firebase.FirebaseApp.getApps(base).isEmpty()) {
                com.google.firebase.FirebaseApp.initializeApp(base)
            }
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }"""

if target in content:
    content = content.replace(target, replace)
    with open('/app/applet/app/src/main/java/com/clarityboost/app/ClarityBoostApp.kt', 'w') as f:
        f.write(content)
    print("Updated ClarityBoostApp.kt")
else:
    print("Target not found in ClarityBoostApp.kt")
