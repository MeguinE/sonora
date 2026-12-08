package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.R
import com.example.data.local.MusicDao
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.PlaylistWithTracks
import com.example.data.local.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

class MusicRepository(
    private val context: Context,
    private val musicDao: MusicDao
) {
    val allTracks: Flow<List<TrackEntity>> = musicDao.getAllTracks()
    val allPlaylistsWithTracks: Flow<List<PlaylistWithTracks>> = musicDao.getAllPlaylistsWithTracks()

    fun getPlaylistById(playlistId: Long): Flow<PlaylistEntity?> =
        musicDao.getPlaylistById(playlistId)

    fun getOrderedTracksForPlaylist(playlistId: Long): Flow<List<TrackEntity>> =
        musicDao.getOrderedTracksForPlaylist(playlistId)

    suspend fun seedDefaultLibraryIfNeeded() = withContext(Dispatchers.IO) {
        if (musicDao.getTrackCount() > 0) return@withContext

        val pkg = context.packageName
        val now = System.currentTimeMillis()
        val seededTracks = listOf(
            TrackEntity(
                uriString = "android.resource://$pkg/${R.raw.track_midnight_vinyl}",
                title = "Terciopelo Nocturno",
                artist = "Estudio Bruma",
                album = "Sesiones de Vinilo",
                durationMs = 28_000L,
                artworkResName = "img_cover_midnight_vinyl",
                accentHex = 0xFFFF6B4AL,
                isFavorite = true,
                isBundled = true,
                dateAdded = now
            ),
            TrackEntity(
                uriString = "android.resource://$pkg/${R.raw.track_solar_synth}",
                title = "Horizonte Ámbar",
                artist = "Sintetizador Solar",
                album = "Dunas Analógicas",
                durationMs = 28_000L,
                artworkResName = "img_cover_solar_synth",
                accentHex = 0xFFF4B860L,
                isFavorite = false,
                isBundled = true,
                dateAdded = now - 1000L
            ),
            TrackEntity(
                uriString = "android.resource://$pkg/${R.raw.track_acoustic_wood}",
                title = "Madera y Sol",
                artist = "Trío Acústico",
                album = "Cuerdas al Atardecer",
                durationMs = 28_000L,
                artworkResName = "img_cover_acoustic_wood",
                accentHex = 0xFFD98245L,
                isFavorite = true,
                isBundled = true,
                dateAdded = now - 2000L
            ),
            TrackEntity(
                uriString = "android.resource://$pkg/${R.raw.track_deep_ambient}",
                title = "Brisa Bioluminiscente",
                artist = "Oceánica",
                album = "Marea Profunda",
                durationMs = 28_000L,
                artworkResName = "img_cover_deep_ambient",
                accentHex = 0xFF5CE1E6L,
                isFavorite = false,
                isBundled = true,
                dateAdded = now - 3000L
            )
        )

        val insertedIds = musicDao.insertTracks(seededTracks)
        val playlistId = musicDao.insertPlaylist(
            PlaylistEntity(
                name = "Sesión Nocturna",
                description = "Selección cálida para desconectar"
            )
        )
        insertedIds.forEachIndexed { index, trackId ->
            if (trackId > 0L) {
                musicDao.addTrackToPlaylist(
                    PlaylistTrackCrossRef(
                        playlistId = playlistId,
                        trackId = trackId,
                        position = index
                    )
                )
            }
        }
    }

    suspend fun importAudioUris(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        var importedCount = 0
        for (uri in uris) {
            try {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    // Some providers do not support persistable permissions; still readable during session.
                }

                val uriString = uri.toString()
                if (musicDao.findByUri(uriString) != null) continue

                val track = extractTrackMetadata(uri, uriString)
                val insertedId = musicDao.insertTrack(track)
                if (insertedId > 0L) {
                    importedCount++
                }
            } catch (_: Exception) {
                // Skip unreadable URIs gracefully
            }
        }
        importedCount
    }

    private fun extractTrackMetadata(uri: Uri, uriString: String): TrackEntity {
        val retriever = MediaMetadataRetriever()
        var title = queryDisplayName(uri) ?: "Pista sin título"
        var artist = "Artista desconocido"
        var album = "Biblioteca local"
        var durationMs = 0L
        var artworkPath: String? = null

        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }?.let { title = it.trim() }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }?.let { artist = it.trim() }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() }?.let { album = it.trim() }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L

            retriever.embeddedPicture?.let { bytes ->
                artworkPath = saveEmbeddedArtwork(uriString, bytes)
            }
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        // Strip file extension if fallback display name was used
        title = title.substringBeforeLast('.').ifBlank { title }

        return TrackEntity(
            uriString = uriString,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs.coerceAtLeast(0L),
            artworkPath = artworkPath,
            accentHex = 0xFFFF6B4AL,
            isFavorite = false,
            isBundled = false,
            dateAdded = System.currentTimeMillis()
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            null
        }
    }

    private fun saveEmbeddedArtwork(uriString: String, bytes: ByteArray): String? {
        return try {
            val dir = File(context.filesDir, "artworks").apply { mkdirs() }
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(uriString.toByteArray())
                .joinToString("") { "%02x".format(it) }
                .take(16)
            val file = File(dir, "art_$digest.jpg")
            file.writeBytes(bytes)
            file.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    suspend fun toggleFavorite(trackId: Long, currentFavorite: Boolean) = withContext(Dispatchers.IO) {
        musicDao.updateFavorite(trackId, !currentFavorite)
    }

    suspend fun recordPlay(trackId: Long) = withContext(Dispatchers.IO) {
        musicDao.recordPlay(trackId)
    }

    suspend fun deleteTrack(trackId: Long) = withContext(Dispatchers.IO) {
        musicDao.deleteTrackById(trackId)
    }

    suspend fun createPlaylist(name: String, description: String): Long = withContext(Dispatchers.IO) {
        musicDao.insertPlaylist(
            PlaylistEntity(
                name = name.trim(),
                description = description.trim()
            )
        )
    }

    suspend fun renamePlaylist(playlistId: Long, name: String, description: String) =
        withContext(Dispatchers.IO) {
            musicDao.updatePlaylist(playlistId, name.trim(), description.trim())
        }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        musicDao.deletePlaylistById(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) = withContext(Dispatchers.IO) {
        val nextPos = musicDao.getNextPlaylistPosition(playlistId)
        musicDao.addTrackToPlaylist(
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackId = trackId,
                position = nextPos
            )
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) =
        withContext(Dispatchers.IO) {
            musicDao.removeTrackFromPlaylist(playlistId, trackId)
        }
}
