import re

with open('app/src/main/AndroidManifest.xml', 'r') as f:
    content = f.read()

initializers = """
            <meta-data android:name="com.clarityboost.app.initializer.FirebaseAppInitializer" android:value="androidx.startup" />
            <meta-data android:name="com.clarityboost.app.initializer.TimberInitializer" android:value="androidx.startup" />
            <meta-data android:name="com.clarityboost.app.initializer.CrashlyticsInitializer" android:value="androidx.startup" />
            <meta-data android:name="com.clarityboost.app.initializer.AnalyticsInitializer" android:value="androidx.startup" />
            <meta-data android:name="com.clarityboost.app.initializer.AdMobInitializer" android:value="androidx.startup" />
            <meta-data android:name="com.clarityboost.app.initializer.RemoteConfigInitializer" android:value="androidx.startup" />
"""

content = content.replace('<meta-data\n                android:name="com.clarityboost.app.data.enhancement.OpenCvInitializer"\n                android:value="androidx.startup" />', 
'''<meta-data
                android:name="com.clarityboost.app.data.enhancement.OpenCvInitializer"
                android:value="androidx.startup" />''' + initializers)

with open('app/src/main/AndroidManifest.xml', 'w') as f:
    f.write(content)
