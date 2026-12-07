package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [ProjectEntity::class], version = 3, exportSchema = false)
abstract class SubLishDatabase : RoomDatabase() {
  abstract fun projectDao(): ProjectDao

  companion object {
    @Volatile private var INSTANCE: SubLishDatabase? = null

    val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE projects ADD COLUMN microDvdFps REAL DEFAULT NULL")
        }
      }

    val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE projects ADD COLUMN syncHistoryJson TEXT NOT NULL DEFAULT '[]'")
          db.execSQL("ALTER TABLE projects ADD COLUMN repairHistoryJson TEXT NOT NULL DEFAULT '[]'")
          db.execSQL("ALTER TABLE projects ADD COLUMN lastWorkStatus TEXT NOT NULL DEFAULT 'Baru dibuat'")
        }
      }

    fun getInstance(context: Context): SubLishDatabase {
      return INSTANCE
        ?: synchronized(this) {
          val instance =
            Room.databaseBuilder(
                context.applicationContext,
                SubLishDatabase::class.java,
                "sublish_database",
              )
              .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
              .build()
          INSTANCE = instance
          instance
        }
    }
  }
}
