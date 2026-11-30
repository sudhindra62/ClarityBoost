package com.clarityboost.app.data.storage

import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Legacy remote storage facade permanently decommissioned under Zero-Image-Egress architecture.
 */
@Singleton
class FileStorageManager @Inject constructor(
    private val auth: FirebaseAuth
) {
    private fun getUserId(): String {
        return auth.currentUser?.uid ?: throw IllegalStateException("User not logged in")
    }

    suspend fun uploadOriginalFile(jobId: String, uri: Uri, extension: String = "jpg"): String {
        throw UnsupportedOperationException("Media upload is permanently decommissioned under Zero-Image-Egress architecture")
    }

    suspend fun getEnhancedFileUrl(jobId: String, extension: String = "jpg"): String {
        throw UnsupportedOperationException("Remote media storage is permanently decommissioned under Zero-Image-Egress architecture")
    }

    suspend fun getThumbnailUrl(jobId: String): String {
        throw UnsupportedOperationException("Remote media storage is permanently decommissioned under Zero-Image-Egress architecture")
    }

    suspend fun uploadAvatar(uri: Uri): String {
        throw UnsupportedOperationException("Remote media storage is permanently decommissioned under Zero-Image-Egress architecture")
    }

    suspend fun uploadChunk(sessionId: String, chunkIndex: Int, chunk: ByteArray) {
        throw UnsupportedOperationException("Remote media storage is permanently decommissioned under Zero-Image-Egress architecture")
    }
}
