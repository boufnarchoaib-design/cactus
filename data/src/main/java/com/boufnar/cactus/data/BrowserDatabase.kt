package com.boufnar.cactus.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [HistoryEntry::class, Bookmark::class, TabRow::class], version = 1)
abstract class BrowserDatabase : RoomDatabase() {
    abstract fun history(): HistoryDao
    abstract fun bookmarks(): BookmarkDao
    abstract fun tabs(): TabDao

    companion object {
        fun open(context: Context): BrowserDatabase =
            Room.databaseBuilder(context, BrowserDatabase::class.java, "browser.db").build()
    }
}
