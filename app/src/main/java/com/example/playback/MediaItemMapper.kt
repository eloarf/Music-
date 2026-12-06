package com.example.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import com.example.data.model.Song
import java.io.File

object MediaItemMapper {

    @OptIn(UnstableApi::class)
    fun toMediaItem(
        song: Song,
        artworkBytes: ByteArray? = NotificationArtworkHelper.getCached(song.artworkPath)
    ): MediaItem {
        val artUri = song.artworkPath?.takeIf { it.isNotBlank() }?.let { path ->
            if (path.startsWith("content://")) Uri.parse(path) else Uri.fromFile(File(path))
        }
        val subtitleText = buildString {
            append(song.artist)
            if (song.album.isNotBlank() && song.album != "Unknown Album") {
                append(" · ")
                append(song.album)
            }
        }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(song.title)
            .setDisplayTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .setAlbumArtist(song.albumArtist.ifBlank { song.artist })
            .setSubtitle(subtitleText)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setIsBrowsable(false)
            .setIsPlayable(true)

        if (song.trackNumber > 0) {
            metadataBuilder.setTrackNumber(song.trackNumber)
        }
        if (song.year > 0) {
            metadataBuilder.setReleaseYear(song.year)
        }
        if (song.durationMs > 0L) {
            metadataBuilder.setDurationMs(song.durationMs)
        }
        if (artUri != null) {
            metadataBuilder.setArtworkUri(artUri)
        }
        if (artworkBytes != null && artworkBytes.isNotEmpty()) {
            metadataBuilder.setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }

        return MediaItem.Builder()
            .setMediaId(song.id.toString())
            .setUri(Uri.parse(song.audioUri))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }
}
