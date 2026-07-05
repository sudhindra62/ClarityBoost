package com.clarityboost.app.ads

import android.content.Context
import com.google.android.gms.ads.MobileAds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object AdMobInitializerHelper {
    private var isInitializing = false
    var isInitialized = false
        private set

    private val listeners = mutableListOf<() -> Unit>()

    fun initialize(context: Context, onComplete: () -> Unit) {
        if (isInitialized) {
            onComplete()
            return
        }
        synchronized(this) {
            if (isInitialized) {
                onComplete()
                return
            }
            listeners.add(onComplete)
            if (!isInitializing) {
                isInitializing = true
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        MobileAds.initialize(context) {
                            val toInvoke = mutableListOf<() -> Unit>()
                            synchronized(this@AdMobInitializerHelper) {
                                isInitialized = true
                                isInitializing = false
                                toInvoke.addAll(listeners)
                                listeners.clear()
                            }
                            CoroutineScope(Dispatchers.Main).launch {
                                toInvoke.forEach { it() }
                            }
                        }
                    } catch (e: Exception) {
                        synchronized(this@AdMobInitializerHelper) {
                            isInitializing = false
                            listeners.clear()
                        }
                        e.printStackTrace()
                    }
                }
            }
        }
    }
}
