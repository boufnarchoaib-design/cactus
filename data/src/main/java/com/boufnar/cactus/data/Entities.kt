package com.boufnar.cactus.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** One row per address. Visiting it again moves it to the top. */
@Entity(tableName = "history", indices = [Index("lastVisited")])
data class HistoryEntry(
    @PrimaryKey val url: String,
    val title: String,
    val lastVisited: Long,
    val visits: Int
)

@Entity(tableName = "bookmarks")
data class Bookmark(
    @PrimaryKey val url: String,
    val title: String,
    val added: Long
)

/** An open tab, kept so tabs come back after the app was closed. */
@Entity(tableName = "tabs")
data class TabRow(
    @PrimaryKey val id: Long,
    val url: String,
    val title: String,
    val parentId: Long?,
    val position: Int,
    val selected: Boolean,
    val groupId: Long? = null
)

/** A group of open tabs. */
@Entity(tableName = "tab_groups")
data class GroupRow(
    @PrimaryKey val id: Long,
    val name: String,
    val color: Int
)

/** An address suggested while typing. */
data class Suggestion(
    val url: String,
    val title: String,
    val bookmarked: Boolean
)
