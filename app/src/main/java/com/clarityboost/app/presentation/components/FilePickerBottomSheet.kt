package com.clarityboost.app.presentation.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.clarityboost.app.domain.model.ValidationResult
import com.clarityboost.app.utils.FilePickerManager
import com.clarityboost.app.utils.FileValidator
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilePickerBottomSheet(
    filePickerManager: FilePickerManager,
    fileValidator: FileValidator,
    isPremium: Boolean,
    onFileSelected: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var validationResult by remember { mutableStateOf<ValidationResult?>(null) }
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val pickMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
                // Ignore if not supported by the provider
            }
            selectedUri = uri
            validationResult = fileValidator.validateFile(uri, isPremium)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && tempCameraUri != null) {
            selectedUri = tempCameraUri
            validationResult = fileValidator.validateFile(tempCameraUri!!, isPremium)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = bottomSheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            if (selectedUri == null) {
                Text(
                    text = "Select Media",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                // Choose Photo
                ListItem(
                    headlineContent = { Text("Choose Photo") },
                    leadingContent = { Icon(Icons.Default.PhotoLibrary, contentDescription = "Gallery") },
                    modifier = Modifier.clickable {
                        filePickerManager.pickImage(pickMediaLauncher)
                    }
                )
                
                // Choose Video
                ListItem(
                    headlineContent = { Text("Choose Video") },
                    leadingContent = { Icon(Icons.Default.Videocam, contentDescription = "Video") },
                    modifier = Modifier.clickable {
                        filePickerManager.pickVideo(pickMediaLauncher)
                    }
                )

                // Camera
                ListItem(
                    headlineContent = { Text("Camera") },
                    leadingContent = { Icon(Icons.Default.CameraAlt, contentDescription = "Camera") },
                    modifier = Modifier.clickable {
                        val uri = filePickerManager.createTempCameraUri()
                        tempCameraUri = uri
                        filePickerManager.captureFromCamera(cameraLauncher, uri)
                    }
                )
                
                // Cancel
                ListItem(
                    headlineContent = { Text("Cancel") },
                    leadingContent = { Icon(Icons.Default.Close, contentDescription = "Close") },
                    modifier = Modifier.clickable { onDismiss() }
                )
                
                Spacer(modifier = Modifier.height(32.dp))
            } else {
                // File Preview and Validation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "File Selected",
                        style = MaterialTheme.typography.titleLarge
                    )
                    IconButton(onClick = { 
                        selectedUri = null
                        validationResult = null 
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear selection")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(model = selectedUri),
                        contentDescription = "Selected File Thumbnail",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                when (val result = validationResult) {
                    is ValidationResult.Success -> {
                        val info = result.fileInfo
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Valid", tint = Color.Green)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("File is valid", color = Color.Green)
                        }
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Name: ${info.fileName}", style = MaterialTheme.typography.bodyMedium)
                        Text("Size: ${info.fileSizeBytes / 1024} KB", style = MaterialTheme.typography.bodyMedium)
                        if (info.isVideo) {
                            Text("Duration: ${info.durationSeconds}s", style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Text("Dimensions: ${info.width}x${info.height}", style = MaterialTheme.typography.bodyMedium)
                        }
                        
                        if (result.warning != null) {
                            Text("Warning: ${result.warning}", color = Color(0xFFFFA500), modifier = Modifier.padding(top = 4.dp))
                        }

                        Spacer(modifier = Modifier.height(24.dp))
                        
                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    bottomSheetState.hide()
                                    onFileSelected(selectedUri!!)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Continue")
                        }
                    }
                    is ValidationResult.Error -> {
                        Text(
                            text = result.reason,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        
                        Spacer(modifier = Modifier.height(24.dp))
                        
                        Button(
                            onClick = { /* Disabled */ },
                            enabled = false,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Continue")
                        }
                    }
                    null -> {
                         CircularProgressIndicator()
                    }
                }
                
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}
