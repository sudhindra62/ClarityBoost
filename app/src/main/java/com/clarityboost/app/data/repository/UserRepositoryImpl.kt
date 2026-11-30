package com.clarityboost.app.data.repository

import com.clarityboost.app.data.model.UserModel
import com.clarityboost.app.domain.repository.UserRepository
import com.clarityboost.app.remoteconfig.RemoteConfigManager
import com.clarityboost.app.utils.Constants
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import com.google.firebase.Timestamp
import javax.inject.Inject
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import android.os.Handler
import android.os.Looper

class UserRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val remoteConfigManager: RemoteConfigManager
) : UserRepository {

    private val usersCollection by lazy { firestore.collection(Constants.FIREBASE_USERS_COLLECTION) }
    
    // Batching states
    private var pendingTotalEnhancements = 0L
    private var pendingDailyCreditsDeducted = 0L
    private var pendingPreferredType: String? = null
    private var pendingLastAppOpen: Timestamp? = null
    private var lastProfileFetchTime = 0L

    init {
        try {
            Handler(Looper.getMainLooper()).post {
                ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
                    override fun onStop(owner: LifecycleOwner) {
                        flushBatchedWrites()
                        super.onStop(owner)
                    }
                })
            }
        } catch (e: Exception) {
            // Ignore during unit tests
        }
    }

    private fun flushBatchedWrites() {
        val currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser ?: return
        val updates = mutableMapOf<String, Any>()

        if (pendingTotalEnhancements > 0) {
            updates["totalEnhancements"] = FieldValue.increment(pendingTotalEnhancements)
            pendingTotalEnhancements = 0
        }
        if (pendingDailyCreditsDeducted > 0) {
            updates["dailyCredits"] = FieldValue.increment(-pendingDailyCreditsDeducted)
            pendingDailyCreditsDeducted = 0
        }
        if (pendingPreferredType != null) {
            updates["preferredEnhancementType"] = pendingPreferredType!!
            pendingPreferredType = null
        }
        if (pendingLastAppOpen != null) {
            updates["lastAppOpen"] = pendingLastAppOpen!!
            pendingLastAppOpen = null
        }

        if (updates.isNotEmpty()) {
            val batch = firestore.batch()
            batch.update(usersCollection.document(currentUser.uid), updates)
            batch.commit()
        }
    }

    override suspend fun createUserProfile(firebaseUser: FirebaseUser): Result<Unit> {
        return try {
            val docRef = usersCollection.document(firebaseUser.uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val defaultCredits = remoteConfigManager.currentConfig.freeUserDailyCredits
                val userModel = UserModel(
                    userId = firebaseUser.uid,
                    email = firebaseUser.email ?: "",
                    displayName = firebaseUser.displayName ?: "User",
                    photoUrl = firebaseUser.photoUrl?.toString(),
                    createdAt = Timestamp.now(),
                    subscriptionType = "free",
                    dailyCredits = defaultCredits,
                    totalEnhancements = 0,
                    lastCreditReset = Timestamp.now(),
                    fcmToken = null,
                    isActive = true
                )
                docRef.set(userModel).await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getUserProfile(userId: String): Flow<UserModel?> = kotlinx.coroutines.flow.flow {
        if (userId.isEmpty() || userId == "guest_user" || userId == "guest") {
            emit(UserModel(
                userId = "guest_user",
                email = "guest@clarityboost.app",
                displayName = "Guest User",
                dailyCredits = 5
            ))
            return@flow
        }
        val currentTime = System.currentTimeMillis()
        val docRef = usersCollection.document(userId)

        try {
            if (currentTime - lastProfileFetchTime > 5 * 60 * 1000) {
                // Fetch fresh on login or every 5 mins
                val snapshot = docRef.get(Source.SERVER).await()
                if (snapshot.exists()) {
                    lastProfileFetchTime = currentTime
                    emit(snapshot.toObject(UserModel::class.java))
                } else {
                    emit(null)
                }
            } else {
                // Return cached version
                val snapshot = docRef.get(Source.CACHE).await()
                if (snapshot.exists()) {
                    emit(snapshot.toObject(UserModel::class.java))
                } else {
                    emit(null)
                }
            }
        } catch (e: Exception) {
            try {
                val snapshot = docRef.get(Source.CACHE).await()
                if (snapshot.exists()) {
                    emit(snapshot.toObject(UserModel::class.java))
                } else {
                    emit(null)
                }
            } catch (e2: Exception) {
                emit(null)
            }
        }
    }

    override suspend fun updateFcmToken(userId: String, token: String): Result<Unit> {
        return try {
            usersCollection.document(userId).update("fcmToken", token).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deductCredit(userId: String): Result<Unit> {
        pendingDailyCreditsDeducted += 1
        return Result.success(Unit)
    }

    override suspend fun resetDailyCredits(userId: String): Result<Unit> {
        return try {
            val docRef = usersCollection.document(userId)
            firestore.runTransaction { transaction ->
                val snapshot = transaction.get(docRef)
                val subType = snapshot.getString("subscriptionType") ?: "free"
                val defaultCredits = if (subType == "free") 5 else 100 // Example
                transaction.update(docRef, "dailyCredits", defaultCredits)
                transaction.update(docRef, "lastCreditReset", Timestamp.now())
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateDisplayName(userId: String, name: String): Result<Unit> {
        return try {
            usersCollection.document(userId).update("displayName", name).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun incrementTotalEnhancements(userId: String): Result<Unit> {
        pendingTotalEnhancements += 1
        return Result.success(Unit)
    }

    override suspend fun updateStorageUsed(userId: String, bytes: Long): Result<Unit> {
        return try {
            usersCollection.document(userId).update("storageUsedBytes", bytes).await()
            Result.success(Unit)
        } catch (e: Exception) {
             Result.failure(e)
        }
    }

    override suspend fun updatePreferredEnhancementType(userId: String, type: String): Result<Unit> {
        pendingPreferredType = type
        return Result.success(Unit)
    }
    
    override suspend fun updateLastAppOpen(userId: String): Result<Unit> {
        pendingLastAppOpen = Timestamp.now()
        return Result.success(Unit)
    }

    override fun getBonusCredits(userId: String): Flow<Int> = kotlinx.coroutines.flow.flow {
        if (userId.isEmpty()) {
            emit(0)
            return@flow
        }
        try {
            val snapshot = usersCollection.document(userId).get(Source.CACHE).await()
            emit(snapshot.getLong("bonusCredits")?.toInt() ?: 0)
        } catch (e: Exception) {
            emit(0)
        }
    }

    override suspend fun addBonusCredits(userId: String, amount: Int): Result<Unit> {
        return try {
             val docRef = usersCollection.document(userId)
             firestore.runTransaction { transaction ->
                 val snapshot = transaction.get(docRef)
                 val currentBonus = snapshot.getLong("bonusCredits") ?: 0L
                 transaction.update(docRef, "bonusCredits", currentBonus + amount)
             }.await()
             Result.success(Unit)
        } catch (e: Exception) {
             Result.failure(e)
        }
    }
}
