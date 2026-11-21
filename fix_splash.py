with open("app/src/main/java/com/clarityboost/app/presentation/MainActivity.kt", "r") as f:
    code = f.read()

bad = """        try {
            installSplashScreen()
            super.onCreate(savedInstanceState)
        } catch (e: Exception) {
            throw e
        }"""
good = """        super.onCreate(savedInstanceState)"""

if bad in code:
    code = code.replace(bad, good)
    with open("app/src/main/java/com/clarityboost/app/presentation/MainActivity.kt", "w") as f:
        f.write(code)
    print("Fixed MainActivity.kt splash screen crash")
else:
    print("Splash code not found exactly as written.")
