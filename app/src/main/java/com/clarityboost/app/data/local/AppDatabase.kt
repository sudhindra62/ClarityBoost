package com.clarityboost.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.clarityboost.app.data.local.dao.EnhancementJobDao
import com.clarityboost.app.data.local.entity.EnhancementJobEntity

@Database(
    entities = [EnhancementJobEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun enhancementJobDao(): EnhancementJobDao

    companion object {
        const val DATABASE_NAME = "clarityboost_app.db"
    }
}
