package com.clarityboost.app.data.enhancement

import android.content.Context
import androidx.startup.Initializer
import com.google.firebase.crashlytics.FirebaseCrashlytics
import org.opencv.android.OpenCVLoader

@Suppress("EnsureInitializerMetadata")
class OpenCvInitializer : Initializer<Boolean> {
    override fun create(context: Context): Boolean {
        val loaded = try {
            System.loadLibrary("opencv_java4")
            true
        } catch (e: Throwable) {
            try {
                OpenCVLoader.initDebug()
            } catch (t: Throwable) {
                false
            }
        }
        if (!loaded) {
            try {
                FirebaseCrashlytics.getInstance().log("OpenCV init failed")
            } catch (e: Throwable) {
                // Ignore if Crashlytics not initialized
            }
        }
        return loaded
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}
