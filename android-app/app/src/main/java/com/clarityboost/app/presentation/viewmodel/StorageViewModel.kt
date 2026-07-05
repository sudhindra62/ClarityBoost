package com.clarityboost.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.domain.model.StoredFile
import com.clarityboost.app.utils.CacheCleanupManager
import com.clarityboost.app.utils.StorageUsageTracker
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class StorageViewModel @Inject constructor(
    private val storageUsageTracker: StorageUsageTracker,
    private val cacheCleanupManager: CacheCleanupManager,
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val firebaseStorage: FirebaseStorage
) : ViewModel() {

    private val _localCacheSize = MutableStateFlow(storageUsageTracker.getCacheSizeFormatted())
    val localCacheSize = _localCacheSize.asStateFlow()

    private val _cloudStorageUsed = MutableStateFlow(0L)
    val cloudStorageUsed = _cloudStorageUsed.asStateFlow()

    private val _storageLimit = MutableStateFlow(500L * 1024 * 1024) // Default 500MB
    val storageLimit = _storageLimit.asStateFlow()

    private val _isPremium = MutableStateFlow(false)
    val isPremium = _isPremium.asStateFlow()

    private val _storedFiles = MutableStateFlow<List<StoredFile>>(emptyList())
    val storedFiles = _storedFiles.asStateFlow()

    private val _autoDeleteEnabled = MutableStateFlow(false)
    val autoDeleteEnabled = _autoDeleteEnabled.asStateFlow()

    init {
        val userId = auth.currentUser?.uid
        if (userId != null) {
            viewModelScope.launch {
                storageUsageTracker.getCloudStorageUsed(userId).collectLatest { used ->
                    _cloudStorageUsed.value = used
                }
            }
            fetchUserPremiumStatus(userId)
            fetchStoredFiles(userId)
            fetchAutoDeleteSetting(userId)
        }
    }

    private fun fetchUserPremiumStatus(userId: String) {
        viewModelScope.launch {
            try {
                val doc = firestore.collection("users").document(userId).get().await()
                val premium = doc.getBoolean("isPremium") ?: false
                _isPremium.value = premium
                _storageLimit.value = if (premium) 5L * 1024 * 1024 * 1024 else 500L * 1024 * 1024
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    private fun fetchStoredFiles(userId: String) {
        viewModelScope.launch {
            try {
                val snapshot: com.google.firebase.firestore.QuerySnapshot = firestore.collection("jobs")
                    .whereEqualTo("userId", userId)
                    .whereEqualTo("softDeleted", false)
                    .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(50)
                    .get().await()
                
                val files = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    val formatter = java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.getDefault())
                    snapshot.documents.mapNotNull { doc ->
                        val url = doc.getString("originalUrl")
                        if (url == null) null
                        else {
                            val ts = doc.getTimestamp("createdAt")
                            val date = ts?.toDate()
                            val dateStr = if (date != null) formatter.format(date) else "Unknown"
                            val size = doc.getLong("originalSizeBytes") ?: 0L
                            StoredFile(
                                id = doc.id,
                                name = "File_${doc.id.take(6)}",
                                size = size,
                                date = dateStr,
                                storagePath = "originals/$userId/${doc.id}/original.jpg" // Simplified
                            )
                        }
                    }
                }
                _storedFiles.value = files
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun fetchAutoDeleteSetting(userId: String) {
        viewModelScope.launch {
            try {
                val doc = firestore.collection("users").document(userId).get().await()
                _autoDeleteEnabled.value = doc.getBoolean("autoDeleteOriginals") ?: false
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun setAutoDelete(enabled: Boolean) {
        _autoDeleteEnabled.value = enabled
        viewModelScope.launch {
            val userId = auth.currentUser?.uid ?: return@launch
            try {
                firestore.collection("users").document(userId)
                    .update("autoDeleteOriginals", enabled).await()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun clearLocalCache() {
        cacheCleanupManager.clearAllCache()
        _localCacheSize.value = storageUsageTracker.getCacheSizeFormatted()
    }

    fun deleteCloudFile(jobId: String) {
        viewModelScope.launch {
            val userId = auth.currentUser?.uid ?: return@launch
            try {
                // We'll mark as soft deleted and try to remove from storage
                val jobRef = firestore.collection("jobs").document(jobId)
                jobRef.update("softDeleted", true).await()
                
                // Try deleting from cloud storage
                // Not perfectly robust if we support videos, but adequate for demo
                try {
                    firebaseStorage.reference.child("originals/$userId/$jobId/original.jpg").delete().await()
                } catch(e: Exception) {
                    try {
                        firebaseStorage.reference.child("originals/$userId/$jobId/original.mp4").delete().await()
                    } catch (e2: Exception) {}
                }
                
                fetchStoredFiles(userId)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun deleteAllCloudFiles() {
        viewModelScope.launch {
            val userId = auth.currentUser?.uid ?: return@launch
            try {
                for (file in _storedFiles.value) {
                    val jobRef = firestore.collection("jobs").document(file.id)
                    jobRef.update("softDeleted", true)
                    try {
                        firebaseStorage.reference.child(file.storagePath).delete()
                    } catch (e: Exception) {}
                }
                
                // wait slight time to let promises resolve
                kotlinx.coroutines.delay(1000)
                fetchStoredFiles(userId)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun formatSize(bytes: Long): String {
        return storageUsageTracker.formatSize(bytes)
    }
}
