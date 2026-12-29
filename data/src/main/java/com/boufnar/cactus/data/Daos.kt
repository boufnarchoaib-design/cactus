package com.boufnar.cactus.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomWarnings
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class HistoryDao {
    /** [text] must come from [likePattern]. */
    @Query(
        """SELECT * FROM history WHERE url LIKE :text ESCAPE '\' OR title LIKE :text ESCAPE '\'
        ORDER BY lastVisited DESC LIMIT :limit"""
    )
    abstract fun search(text: String, limit: Int): Flow<List<HistoryEntry>>

    @Query(
        """SELECT url, title, 1 AS bookmarked, added AS time, 0 AS visits FROM bookmarks
        WHERE url LIKE :text ESCAPE '\' OR title LIKE :text ESCAPE '\'
        UNION ALL
        SELECT url, title, 0 AS bookmarked, lastVisited AS time, visits FROM history
        WHERE (url LIKE :text ESCAPE '\' OR title LIKE :text ESCAPE '\')
        AND url NOT IN (SELECT url FROM bookmarks)
        ORDER BY bookmarked DESC, visits DESC, time DESC LIMIT :limit"""
    )
    @Suppress(RoomWarnings.QUERY_MISMATCH)
    abstract suspend fun suggest(text: String, limit: Int): List<Suggestion>

    @Query("UPDATE history SET lastVisited = :time, visits = visits + 1 WHERE url = :url")
    protected abstract suspend fun touch(url: String, time: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insert(entry: HistoryEntry)

    @Transaction
    open suspend fun visit(url: String, title: String, time: Long) {
        if (touch(url, time) == 0) insert(HistoryEntry(url, title, time, 1))
    }

    @Query("UPDATE history SET title = :title WHERE url = :url")
    abstract suspend fun setTitle(url: String, title: String)

    @Query("DELETE FROM history WHERE url = :url")
    abstract suspend fun delete(url: String)

    @Query("DELETE FROM history")
    abstract suspend fun clear()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY added DESC")
    fun all(): Flow<List<Bookmark>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(bookmark: Bookmark)

    /** Keeps bookmarks that exist already. For those, the answer has -1 at their place. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMissing(bookmarks: List<Bookmark>): List<Long>

    @Delete
    suspend fun delete(bookmarks: List<Bookmark>)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun delete(url: String)
}

@Dao
abstract class TabDao {
    @Query("SELECT * FROM tabs ORDER BY position")
    abstract suspend fun all(): List<TabRow>

    @Query("SELECT * FROM tab_groups")
    abstract suspend fun groups(): List<GroupRow>

    @Query("DELETE FROM tab_groups")
    protected abstract suspend fun clearGroups()

    @Insert
    protected abstract suspend fun insertGroups(groups: List<GroupRow>)

    @Query("DELETE FROM tabs")
    protected abstract suspend fun clear()

    @Insert
    protected abstract suspend fun insert(tabs: List<TabRow>)

    @Transaction
    open suspend fun replaceAll(tabs: List<TabRow>, groups: List<GroupRow>) {
        clear()
        insert(tabs)
        clearGroups()
        insertGroups(groups)
    }
}

/** Finds [text] anywhere, with the wildcards % and _ taken literally. */
fun likePattern(text: String): String =
    "%" + text.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
