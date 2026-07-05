package com.clarityboost.app.presentation.components

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.PixelCopy
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.math.sqrt

@Composable
fun FeedbackWidget() {
    val context = LocalContext.current
    var showDialog by remember { mutableStateOf(false) }
    var screenshotBitmap by remember { mutableStateOf<Bitmap?>(null) }
    
    val view = LocalView.current
    
    // Shake detection
    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var lastUpdate: Long = 0
        var lastX = 0f
        var lastY = 0f
        var lastZ = 0f
        val shakeThreshold = 800

        val sensorEventListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val curTime = System.currentTimeMillis()
                if ((curTime - lastUpdate) > 100) {
                    val diffTime = curTime - lastUpdate
                    lastUpdate = curTime
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]

                    val speed = sqrt((x - lastX) * (x - lastX) + (y - lastY) * (y - lastY) + (z - lastZ) * (z - lastZ)) / diffTime * 10000

                    if (speed > shakeThreshold) {
                        if (!showDialog) {
                            // Capture screenshot
                            val activity = context as? Activity
                            if (activity != null) {
                                val window = activity.window
                                val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    PixelCopy.request(window, bitmap, { result ->
                                        if (result == PixelCopy.SUCCESS) {
                                            screenshotBitmap = bitmap
                                            showDialog = true
                                        }
                                    }, android.os.Handler(android.os.Looper.getMainLooper()))
                                }
                            }
                        }
                    }
                    lastX = x
                    lastY = y
                    lastZ = z
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        
        sensorManager.registerListener(sensorEventListener, accelerometer, SensorManager.SENSOR_DELAY_NORMAL)
        
        onDispose {
            sensorManager.unregisterListener(sensorEventListener)
        }
    }

    if (showDialog) {
        FeedbackDialog(
            screenshot = screenshotBitmap,
            onDismiss = { showDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedbackDialog(screenshot: Bitmap?, onDismiss: () -> Unit) {
    var feedbackText by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Beta Feedback") },
        text = {
            Column {
                Text("Shake detected! Found a bug or have a suggestion? Let us know.")
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = feedbackText,
                    onValueChange = { feedbackText = it },
                    label = { Text("Describe the issue") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (screenshot != null) {
                    Text("Screenshot attached automatically.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    isSubmitting = true
                    coroutineScope.launch {
                        submitFeedback(feedbackText, screenshot, context)
                        isSubmitting = false
                        onDismiss()
                    }
                },
                enabled = !isSubmitting && feedbackText.isNotBlank()
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text("Submit")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel")
            }
        }
    )
}

private suspend fun submitFeedback(text: String, screenshot: Bitmap?, context: Context) {
    try {
        var screenshotUrl: String? = null
        if (screenshot != null) {
            val baos = ByteArrayOutputStream()
            screenshot.compress(Bitmap.CompressFormat.JPEG, 80, baos)
            val data = baos.toByteArray()
            
            val filename = "feedback_${UUID.randomUUID()}.jpg"
            val storageRef = FirebaseStorage.getInstance().reference.child("beta_feedback/$filename")
            storageRef.putBytes(data).await()
            screenshotUrl = storageRef.downloadUrl.await().toString()
        }

        val auth = FirebaseAuth.getInstance()
        val db = FirebaseFirestore.getInstance()
        val appVersion = context.packageManager.getPackageInfo(context.packageName, 0).versionName

        val feedbackData = mapOf(
            "text" to text,
            "screenshotUrl" to screenshotUrl,
            "deviceInfo" to "${Build.MANUFACTURER} ${Build.MODEL} (API ${Build.VERSION.SDK_INT})",
            "appVersion" to appVersion,
            "userId" to (auth.currentUser?.uid ?: "anonymous"),
            "timestamp" to com.google.firebase.firestore.FieldValue.serverTimestamp()
        )

        db.collection("beta_feedback").add(feedbackData).await()
    } catch (e: Exception) {
        Timber.e(e, "Failed to submit feedback")
    }
}
