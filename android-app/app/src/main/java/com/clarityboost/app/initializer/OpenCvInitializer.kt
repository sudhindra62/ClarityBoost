package com.clarityboost.app.initializer

import android.content.Context
import androidx.startup.Initializer
import org.opencv.android.OpenCVLoader
import timber.log.Timber
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.launch

@Suppress("unused")
class OpenCvInitializer : Initializer<Unit> {
    @Suppress("OPT_IN_USAGE")
    override fun create(context: Context) {
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val loaded = OpenCVLoader.initDebug()
                if (!loaded) {
                    Timber.tag("OpenCvInitializer").e("OpenCV init failed")
                    try {
                        FirebaseCrashlytics.getInstance().log("OpenCV init failed")
                    } catch (e: Throwable) {
                        e.printStackTrace()
                    }
                } else {
                    Timber.tag("OpenCvInitializer").i("OpenCV ready")
                }
            } catch (t: Throwable) {
                Timber.tag("OpenCvInitializer").e(t, "OpenCV threw Throwable")
                t.printStackTrace()
            }
        }
    }

    override fun dependencies(): List<Class<out Initializer<*>>> {
        return emptyList()
    }
}
