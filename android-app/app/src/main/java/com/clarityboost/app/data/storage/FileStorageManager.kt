package com.clarityboost.app.data.storage

import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles Firebase Storage folder architecture according to Phase 4 setup.
 */
@Singleton
class FileStorageManager @Inject constructor(
    private val firebaseStorage: FirebaseStorage,
    private val auth: FirebaseAuth
) {
    
    private fun getUserId(): String {
        return auth.currentUser?.uid ?: throw IllegalStateException("User not logged in")
    }

    /**
     * Uploads the raw file to `originals/{userId}/{jobId}/original.{ext}`
     */
    suspend fun uploadOriginalFile(jobId: String, uri: Uri, extension: String = "jpg"): String {
        val userId = getUserId()
        val path = "originals/$userId/$jobId/original.$extension"
        val storageRef = firebaseStorage.reference.child(path)
        
        val metadata = StorageMetadata.Builder()
            .setContentType(if (extension == "mp4") "video/mp4" else "image/jpeg")
            .build()
            
        storageRef.putFile(uri, metadata).await()
        return storageRef.downloadUrl.await().toString()
    }

    /**
     * Gets the download URL for the enhanced file which is written by Cloud Functions.
     * Path: `enhanced/{userId}/{jobId}/enhanced.{ext}`
     */
    suspend fun getEnhancedFileUrl(jobId: String, extension: String = "jpg"): String {
        val userId = getUserId()
        val path = "enhanced/$userId/$jobId/enhanced.$extension"
        val storageRef = firebaseStorage.reference.child(path)
        
        return storageRef.downloadUrl.await().toString()
    }

    /**
     * Gets the download URL for the generated thumbnail.
     * Path: `thumbnails/{userId}/{jobId}/thumb.jpg`
     */
    suspend fun getThumbnailUrl(jobId: String): String {
        val userId = getUserId()
        val path = "thumbnails/$userId/$jobId/thumb.jpg"
        val storageRef = firebaseStorage.reference.child(path)
        
        return storageRef.downloadUrl.await().toString()
    }

    /**
     * Uploads user profile photo to `avatars/{userId}/avatar.jpg`
     */
    suspend fun uploadAvatar(uri: Uri): String {
        val userId = getUserId()
        val path = "avatars/$userId/avatar.jpg"
        val storageRef = firebaseStorage.reference.child(path)
        
        val metadata = StorageMetadata.Builder()
            .setContentType("image/jpeg")
            .build()
            
        storageRef.putFile(uri, metadata).await()
        return storageRef.downloadUrl.await().toString()
    }

    /**
     * Simulates a chunked upload using temp paths.
     * Path: `temp/{userId}/{sessionId}/chunk_{index}`
     */
    suspend fun uploadChunk(sessionId: String, chunkIndex: Int, chunk: ByteArray) {
        val userId = getUserId()
        val path = "temp/$userId/$sessionId/chunk_$chunkIndex"
        val storageRef = firebaseStorage.reference.child(path)
        
        storageRef.putBytes(chunk).await()
    }
}
