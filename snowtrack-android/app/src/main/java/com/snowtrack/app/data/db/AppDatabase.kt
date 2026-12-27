package com.snowtrack.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SessionEntity::class,
        TrackPointEntity::class,
        SegmentEntity::class,
        HighlightEntity::class,
        FriendEntity::class,
        ResortCacheEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun trackPointDao(): TrackPointDao
    abstract fun segmentDao(): SegmentDao
    abstract fun highlightDao(): HighlightDao
    abstract fun friendDao(): FriendDao
    abstract fun resortCacheDao(): ResortCacheDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "snowtrack.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
