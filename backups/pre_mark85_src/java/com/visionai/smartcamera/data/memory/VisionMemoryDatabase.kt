package com.visionai.smartcamera.data.memory

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [VisualMemoryRecord::class],
    version = 1,
    exportSchema = false
)
abstract class VisionMemoryDatabase : RoomDatabase() {
    abstract fun visualMemoryDao(): VisualMemoryDao

    companion object {
        const val DATABASE_NAME = "vision_ai_visual_memory.db"

        @Volatile
        private var INSTANCE: VisionMemoryDatabase? = null

        fun getInstance(context: Context): VisionMemoryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VisionMemoryDatabase::class.java,
                    DATABASE_NAME
                )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
