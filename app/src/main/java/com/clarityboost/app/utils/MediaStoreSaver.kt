package com.clarityboost.app.utils

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaStoreSaver @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private fun checkLegacyStoragePermission() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            if (permission != PackageManager.PERMISSION_GRANTED) {
                throw SecurityException("WRITE_EXTERNAL_STORAGE permission required for Android 9 and below")
            }
        }
    }

    fun findExistingMedia(displayName: String, isVideo: Boolean): Uri? {
        return try {
            val resolver = context.contentResolver
            val collection = if (isVideo) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
            }

            val projection = arrayOf(MediaStore.MediaColumns._ID)
            val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
            val selectionArgs = arrayOf(displayName)

            resolver.query(collection, projection, selection, selectionArgs, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val id = cursor.getLong(idColumn)
                    val uri = android.content.ContentUris.withAppendedId(collection, id)
                    val isValid = try {
                        resolver.openInputStream(uri)?.use { it.available() > 0 || it.read() != -1 } ?: false
                    } catch (_: Throwable) {
                        false
                    }
                    if (isValid) uri else null
                } else null
            }
        } catch (e: Exception) {
            android.util.Log.w("ClarityBoostAI", "findExistingMedia failed for displayName=$displayName", e)
            null
        }
    }

    fun saveImageToGallery(file: File, displayName: String): Result<Uri> {
        val existing = findExistingMedia(displayName, isVideo = false)
        if (existing != null) {
            android.util.Log.i("ClarityBoostAI", "Reusing existing MediaStore image entry uri=$existing for displayName=$displayName")
            return Result.success(existing)
        }
        return try {
            checkLegacyStoragePermission()
            
            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                val isPng = displayName.endsWith(".png", true) || file.extension.equals("png", true)
                val mimeType = if (isPng) "image/png" else "image/jpeg"
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ClarityBoost")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                } else {
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "ClarityBoost")
                    if (!dir.exists()) dir.mkdirs()
                    put(MediaStore.MediaColumns.DATA, File(dir, displayName).absolutePath)
                }
            }

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }

            var insertedUri: Uri? = null
            try {
                val uri = resolver.insert(collection, contentValues) ?: throw Exception("Failed to create MediaStore entry")
                insertedUri = uri

                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(file).use { input ->
                        input.copyTo(out)
                    }
                } ?: throw Exception("Failed to open output stream for MediaStore uri=$uri")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                }

                android.util.Log.i("ClarityBoostAI", "MediaStore save completed uri=$uri displayName=$displayName")
                Result.success(uri)
            } catch (writeErr: Exception) {
                if (insertedUri != null) {
                    try {
                        resolver.delete(insertedUri, null, null)
                        android.util.Log.w("ClarityBoostAI", "Cleaned up partial MediaStore entry $insertedUri after failure")
                    } catch (_: Throwable) {}
                }
                throw writeErr
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun saveVideoToGallery(file: File, displayName: String): Result<Uri> {
        val existing = findExistingMedia(displayName, isVideo = true)
        if (existing != null) {
            android.util.Log.i("ClarityBoostAI", "Reusing existing MediaStore video entry uri=$existing for displayName=$displayName")
            return Result.success(existing)
        }
        return try {
            checkLegacyStoragePermission()

            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/ClarityBoost")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                } else {
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "ClarityBoost")
                    if (!dir.exists()) dir.mkdirs()
                    put(MediaStore.MediaColumns.DATA, File(dir, displayName).absolutePath)
                }
            }

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }

            var insertedUri: Uri? = null
            try {
                val uri = resolver.insert(collection, contentValues) ?: throw Exception("Failed to create MediaStore entry")
                insertedUri = uri

                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(file).use { input ->
                        input.copyTo(out)
                    }
                } ?: throw Exception("Failed to open output stream for MediaStore uri=$uri")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                }

                Result.success(uri)
            } catch (writeErr: Exception) {
                if (insertedUri != null) {
                    try {
                        resolver.delete(insertedUri, null, null)
                        android.util.Log.w("ClarityBoostAI", "Cleaned up partial MediaStore video entry $insertedUri after failure")
                    } catch (_: Throwable) {}
                }
                throw writeErr
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
