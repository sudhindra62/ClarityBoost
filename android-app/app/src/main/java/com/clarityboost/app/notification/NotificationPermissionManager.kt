package com.clarityboost.app.notification

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.clarityboost.app.data.local.AppPreferencesManager
import kotlinx.coroutines.flow.firstOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationPermissionManager @Inject constructor(
    private val dataStoreManager: AppPreferencesManager
) {

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    suspend fun shouldAskForPermission(activity: Activity): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (hasNotificationPermission(activity)) return false
            
            val prompts = dataStoreManager.getNotificationPromptsCount().firstOrNull() ?: 0
            if (prompts >= 2) return false

            return true
        }
        return false
    }

    fun shouldShowRationale(activity: Activity): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.POST_NOTIFICATIONS
            )
        }
        return false
    }

    suspend fun requestNotificationPermission(
        launcher: ManagedActivityResultLauncher<String, Boolean>
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val currentPrompts = dataStoreManager.getNotificationPromptsCount().firstOrNull() ?: 0
            dataStoreManager.setNotificationPromptsCount(currentPrompts + 1)
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
