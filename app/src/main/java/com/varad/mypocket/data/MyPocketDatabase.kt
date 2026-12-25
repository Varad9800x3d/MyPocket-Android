package com.varad.mypocket.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [PocketEntry::class, InventoryItem::class, DailySnapshot::class], version = 2, exportSchema = false)
abstract class MyPocketDatabase : RoomDatabase() {
    abstract fun dao(): MyPocketDao
    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE inventory_items ADD COLUMN quantity INTEGER NOT NULL DEFAULT 1")
                db.execSQL("CREATE TABLE IF NOT EXISTS daily_snapshots (date TEXT NOT NULL, balancePaise INTEGER NOT NULL, inventoryPaise INTEGER NOT NULL, PRIMARY KEY(date))")
            }
        }
        @Volatile private var INSTANCE: MyPocketDatabase? = null
        fun get(context: Context): MyPocketDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, MyPocketDatabase::class.java, "mypocket.db")
                .addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
        }
    }
}
