package com.baratovfk.pixeltune

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight cached loader for album artwork from MediaStore thumbnails
 * with a fallback to embedded cover bytes for local audio files.
 */
object ArtworkLoader {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val missing = mutableSetOf<String>()

    private fun cacheKey(songId: Long, sizePx: Int): String = "$songId@$sizePx"

    suspend fun load(context: Context, song: Song, sizePx: Int = 512): Bitmap? {
        val key = cacheKey(song.id, sizePx)
        cache.get(key)?.let { return it }
        synchronized(missing) {
            if (key in missing) return null
        }

        val bitmap = withContext(Dispatchers.IO) {
            loadFromAlbumArt(context, song.albumId, sizePx)
                ?: loadEmbedded(context, song.uri, sizePx)
        }

        if (bitmap != null) {
            cache.put(key, bitmap)
        } else {
            synchronized(missing) { missing.add(key) }
        }
        return bitmap
    }

    private fun loadFromAlbumArt(context: Context, albumId: Long?, sizePx: Int): Bitmap? {
        if (albumId == null || albumId <= 0L) return null
        val albumArtUri = ContentUris.withAppendedId(
            Uri.parse("content://media/external/audio/albumart"),
            albumId
        )
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(albumArtUri, Size(sizePx, sizePx), null)
            } else {
                context.contentResolver.openInputStream(albumArtUri)?.use { stream ->
                    decodeSampledBitmap(stream.readBytes(), sizePx)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun loadEmbedded(context: Context, uri: Uri, sizePx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val bytes = retriever.embeddedPicture ?: return null
            decodeSampledBitmap(bytes, sizePx)
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun decodeSampledBitmap(bytes: ByteArray, reqSize: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / sample > reqSize * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    fun clearMissing() {
        synchronized(missing) { missing.clear() }
    }
}

@Composable
fun rememberSongArtwork(context: Context, song: Song?, sizePx: Int = 512): Bitmap? {
    var bitmap by remember(song?.id, sizePx) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(song?.id, sizePx) {
        bitmap = if (song != null) ArtworkLoader.load(context, song, sizePx) else null
    }
    return bitmap
}
