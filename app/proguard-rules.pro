# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

# Keep Firebase classes
-keep class com.google.firebase.** { *; }

# Keep Firestore model classes (all data classes with @DocumentId)
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId <fields>;
}

# Keep Hilt generated classes
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ActivityComponentManager
-keep class hilt_aggregated_deps.** { *; }

# Keep Retrofit API interfaces
-keep interface * extends retrofit2.Retrofit
-keep class retrofit2.** { *; }

# Keep Gson/serialization classes
-keep class com.google.gson.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Keep ExoPlayer classes
-keep class androidx.media3.** { *; }

# Keep Google Play Billing classes
-keep class com.android.billingclient.** { *; }

# Keep AdMob classes
-keep class com.google.android.gms.ads.** { *; }

# Keep Crashlytics classes
-keep class com.google.firebase.crashlytics.** { *; }

# Keep FCM classes
-keep class com.google.firebase.messaging.** { *; }

# Keep ONNX Runtime JNI classes
-keep class ai.onnxruntime.** { *; }

# Keep OpenCV classes
-keep class org.opencv.** { *; }

# Keep ML Kit Vision classes
-keep class com.google.mlkit.vision.** { *; }

# Keep Room database, entities, and DAOs
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep class com.clarityboost.app.data.local.entity.** { *; }
-keep interface com.clarityboost.app.data.local.dao.** { *; }

# Keep WorkManager workers and initialization
-keep class androidx.work.** { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.clarityboost.app.worker.** { *; }

# Keep ClarityBoost on-device AI engines
-keep class com.clarityboost.app.ai.** { *; }
-keep class com.clarityboost.app.data.enhancement.** { *; }

# AutoValue annotation-processor references (compile-time only, shaded by upstream dependencies)
-dontwarn javax.lang.model.SourceVersion
-dontwarn javax.lang.model.element.Element
-dontwarn javax.lang.model.element.ElementKind
-dontwarn javax.lang.model.type.TypeMirror
-dontwarn javax.lang.model.type.TypeVisitor
-dontwarn javax.lang.model.util.SimpleTypeVisitor8


