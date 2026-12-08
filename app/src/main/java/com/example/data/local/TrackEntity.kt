package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tracks",
    indices = [Index(value = ["uriString"], unique = true)]
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val uriString: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkResName: String? = null,
    val artworkPath: String? = null,
    val accentHex: Long = 0xFFFF6B4AL,
    val isFavorite: Boolean = false,
    val isBundled: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val dateAdded: Long = System.currentTimeMillis()
)
