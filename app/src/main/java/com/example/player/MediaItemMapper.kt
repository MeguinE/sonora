package com.example.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.R
import com.example.data.local.TrackEntity
import java.io.ByteArrayOutputStream
import java.io.File

object MediaItemMapper {

    @DrawableRes
    fun resolveArtworkDrawableRes(artworkResName: String?): Int? {
        return when (artworkResName) {
            "img_cover_midnight_vinyl" -> R.drawable.img_cover_midnight_vinyl
            "img_cover_solar_synth" -> R.drawable.img_cover_solar_synth
            "img_cover_acoustic_wood" -> R.drawable.img_cover_acoustic_wood
            "img_cover_deep_ambient" -> R.drawable.img_cover_deep_ambient
            else -> null
        }
    }

    fun toMediaItem(context: Context, track: TrackEntity): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)

        // Attach artwork bytes or URI so system media notification displays cover art cleanly
        val artworkPath = track.artworkPath
        if (!artworkPath.isNullOrBlank()) {
            val file = File(artworkPath)
            if (file.exists()) {
                metadataBuilder.setArtworkUri(Uri.fromFile(file))
            }
        } else {
            val resId = resolveArtworkDrawableRes(track.artworkResName)
            if (resId != null) {
                loadThumbnailBytes(context, resId)?.let { bytes ->
                    metadataBuilder.setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                }
            }
        }

        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(Uri.parse(track.uriString))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private fun loadThumbnailBytes(context: Context, @DrawableRes resId: Int): ByteArray? {
        return try {
            val options = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bitmap = BitmapFactory.decodeResource(context.resources, resId, options) ?: return null
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            bitmap.recycle()
            stream.toByteArray()
        } catch (_: Exception) {
            null
        }
    }
}
