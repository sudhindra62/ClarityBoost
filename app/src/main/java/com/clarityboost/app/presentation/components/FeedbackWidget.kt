package com.clarityboost.app.presentation.components

import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import kotlin.math.sqrt

@Composable
fun FeedbackWidget() {
    val context = LocalContext.current
    var showDialog by remember { mutableStateOf(false) }
    var screenshotBitmap by remember { mutableStateOf<Bitmap?>(null) }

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
                            showDialog = true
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
        // Zero-Image-Egress Policy: User screenshots and media fields are never sent to remote storage or Firestore
        val auth = FirebaseAuth.getInstance()
        val db = FirebaseFirestore.getInstance()
        val appVersion = context.packageManager.getPackageInfo(context.packageName, 0).versionName

        val feedbackData = mapOf(
            "text" to text,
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
