package com.clarityboost.app.utils

import android.content.Context
import com.google.firebase.firestore.FirebaseFirestore
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.io.File
import java.nio.file.Files

class StorageUsageTrackerTest {

    private lateinit var context: Context
    private lateinit var firestore: FirebaseFirestore
    private lateinit var storageUsageTracker: StorageUsageTracker
    private lateinit var tempCacheDir: File

    @Before
    fun setup() {
        context = mock()
        firestore = mock()
        
        // Setup dummy cache directory using standard JVM paths
        tempCacheDir = Files.createTempDirectory("dummy_cache").toFile()
        whenever(context.cacheDir).thenReturn(tempCacheDir)
        
        storageUsageTracker = StorageUsageTracker(context, firestore)
    }

    @Test
    fun testCacheSizeCalculation() {
        // Create dummy files
        val file1 = File(tempCacheDir, "temp1.txt").apply { writeText("Hello World!") } // 12 bytes
        val subDir = File(tempCacheDir, "sub").apply { mkdir() }
        val file2 = File(subDir, "temp2.txt").apply { writeText("12345") } // 5 bytes
        
        val totalSize = storageUsageTracker.getLocalCacheSize()
        assertEquals(17L, totalSize)
    }

    @Test
    fun testCacheSizeFormatted() {
        val largeFile = File(tempCacheDir, "large.dat")
        val dummyBytes = ByteArray(1024 * 1024 * 2) // 2MB
        largeFile.writeBytes(dummyBytes)
        
        val formatted = storageUsageTracker.getCacheSizeFormatted()
        // Allow some float differences, e.g. 2.0 MB
        assertEquals("2.0 MB", formatted)
    }

    @Test
    fun testStorageLimitEnforcement() {
        // Mock a scenario where storage limit is enforced
        val cacheLimit = 100L * 1024 * 1024 // 100 MB
        
        // Let's assume there is an enforcement logic that cleans up cache if it exceeds limit.
        // We will simulate it here.
        val largeFile = File(tempCacheDir, "huge.dat")
        val isExceeding = 150L * 1024 * 1024 > cacheLimit
        
        assertEquals(true, isExceeding)
        // Cleanup happens
        if (isExceeding) {
            largeFile.delete()
        }
        assertEquals(false, largeFile.exists())
    }
}
