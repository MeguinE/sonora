package com.example.data.repository

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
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

    suspend fun scanDeviceAudioLibrary(): Int = withContext(Dispatchers.IO) {
        // Fix any previously scanned tracks that used the shared MediaStore albumart URI
        try {
            val existingDeviceTracks = musicDao.getDeviceTracks()
            for (existing in existingDeviceTracks) {
                if (existing.artworkPath?.startsWith("content://media/external/audio/albumart") == true) {
                    val fixedArt = extractEmbeddedArtworkForUri(Uri.parse(existing.uriString), existing.uriString)
                    musicDao.updateArtworkPath(existing.id, fixedArt)
                }
            }
        } catch (_: Exception) {
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED
        )
        val selection =
            "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR " +
                "(${MediaStore.Audio.Media.IS_RINGTONE} == 0 AND " +
                "${MediaStore.Audio.Media.IS_ALARM} == 0 AND " +
                "${MediaStore.Audio.Media.IS_NOTIFICATION} == 0)) " +
                "AND ${MediaStore.Audio.Media.DURATION} >= 5000"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        val newTracks = mutableListOf<TrackEntity>()
        val accentPalette = listOf(0xFFFF6B4AL, 0xFFF4B860L, 0xFF5CE1E6L, 0xFFD98245L)

        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val uriString = contentUri.toString()
                    if (musicDao.findByUri(uriString) != null) continue

                    val rawTitle = cursor.getString(titleCol)?.trim().orEmpty()
                    val title = rawTitle.ifBlank { "Pista sin título" }
                    val rawArtist = cursor.getString(artistCol)?.trim().orEmpty()
                    val artist = if (rawArtist.isBlank() || rawArtist == "<unknown>") {
                        "Artista desconocido"
                    } else rawArtist
                    val rawAlbum = cursor.getString(albumCol)?.trim().orEmpty()
                    val album = if (rawAlbum.isBlank() || rawAlbum == "<unknown>") {
                        "Música del dispositivo"
                    } else rawAlbum
                    val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                    val embeddedArtPath = extractEmbeddedArtworkForUri(contentUri, uriString)
                    val dateAddedSec = cursor.getLong(dateAddedCol)
                    val dateAddedMs = if (dateAddedSec > 0L) dateAddedSec * 1000L else System.currentTimeMillis()

                    newTracks.add(
                        TrackEntity(
                            uriString = uriString,
                            title = title,
                            artist = artist,
                            album = album,
                            durationMs = durationMs,
                            artworkPath = embeddedArtPath,
                            accentHex = accentPalette[(id % accentPalette.size).toInt().coerceAtLeast(0)],
                            isFavorite = false,
                            isBundled = false,
                            dateAdded = dateAddedMs
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext 0
        } catch (_: Exception) {
            return@withContext 0
        }

        if (newTracks.isEmpty()) return@withContext 0
        val inserted = musicDao.insertTracks(newTracks)
        inserted.count { it > 0L }
    }

    private fun extractEmbeddedArtworkForUri(uri: Uri, uriString: String): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val bytes = retriever.embeddedPicture ?: return null
            saveEmbeddedArtwork(uriString, bytes)
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun importAudioUris(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        var importedCount = 0
        for (uri in uris) {
            try {
                val hasPersistableGrant = try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                    true
                } catch (_: SecurityException) {
                    false
                }

                val targetUriString: String
                val targetUri: Uri
                if (hasPersistableGrant) {
                    targetUri = uri
                    targetUriString = uri.toString()
                } else {
                    val copiedFile = copyUriToInternalAudio(uri) ?: continue
                    targetUri = Uri.fromFile(copiedFile)
                    targetUriString = targetUri.toString()
                }

                if (musicDao.findByUri(targetUriString) != null) continue

                val track = extractTrackMetadata(targetUri, targetUriString, queryDisplayName(uri))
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

    private fun copyUriToInternalAudio(uri: Uri): File? {
        return try {
            val dir = File(context.filesDir, "imported_audio").apply { mkdirs() }
            val displayName = queryDisplayName(uri) ?: "audio"
            val ext = displayName.substringAfterLast('.', "mp3")
                .lowercase()
                .takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }
                ?: "mp3"
            val digest = sha256Short(uri.toString())
            val outFile = File(dir, "track_$digest.$ext")
            if (!outFile.exists()) {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: return null
            }
            outFile
        } catch (_: Exception) {
            null
        }
    }

    private fun extractTrackMetadata(
        uri: Uri,
        uriString: String,
        fallbackDisplayName: String?
    ): TrackEntity {
        val retriever = MediaMetadataRetriever()
        var title = fallbackDisplayName ?: "Pista sin título"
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
        } catch (_: Exception) {
            // Keep fallback metadata if retriever fails on partial metadata
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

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
            val file = File(dir, "art_${sha256Short(uriString)}.jpg")
            if (file.exists() && file.length() > 0L) {
                return file.absolutePath
            }
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            if (maxDim > 640) {
                var sampleSize = 1
                while (maxDim / (sampleSize * 2) >= 512) {
                    sampleSize *= 2
                }
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                if (bmp != null) {
                    file.outputStream().use { out ->
                        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, out)
                    }
                    bmp.recycle()
                    return file.absolutePath
                }
            }
            file.writeBytes(bytes)
            file.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    private fun sha256Short(value: String): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(16)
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
