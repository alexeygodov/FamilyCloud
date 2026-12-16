package app.familycloud.sync

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LocalAlbum(
    val bucketId: String,
    val name: String,
    val count: Int = 0,
    val coverUri: Uri? = null,
)

data class LocalMedia(
    val id: Long,
    val bucketId: String,
    val albumName: String,
    val displayName: String,
    val size: Long,
    val dateModifiedMillis: Long,
    val uri: Uri,
    val video: Boolean,
)

internal data class ScannedBucket(
    val bucketId: String,
    val name: String,
    val count: Int,
    val coverImageId: Long?,
)

internal class AlbumBucketAccumulator {
    private val buckets = linkedMapOf<String, Entry>()

    fun add(bucketId: String?, displayName: String?, mediaId: Long, video: Boolean) {
        if (bucketId.isNullOrBlank()) return
        val cleanName = displayName?.takeIf { it.isNotBlank() }
        val current = buckets[bucketId]
        if (current == null) {
            buckets[bucketId] = Entry(
                name = cleanName.orEmpty(),
                count = 1,
                lastMediaId = mediaId,
                coverImageId = if (video) null else mediaId,
            )
            return
        }
        current.count += 1
        if (mediaId >= current.lastMediaId) {
            current.lastMediaId = mediaId
            if (cleanName != null) {
                current.name = cleanName
            }
        } else if (current.name.isBlank() && cleanName != null) {
            current.name = cleanName
        }
        if (!video) {
            val prevImage = current.coverImageId
            if (prevImage == null || mediaId >= prevImage) {
                current.coverImageId = mediaId
            }
        }
    }

    fun build(): List<ScannedBucket> {
        return buckets.map { (id, entry) ->
            ScannedBucket(
                bucketId = id,
                name = entry.name.ifBlank { id },
                count = entry.count,
                coverImageId = entry.coverImageId,
            )
        }.sortedBy { it.name.lowercase() }
    }

    private data class Entry(
        var name: String,
        var count: Int,
        var lastMediaId: Long,
        var coverImageId: Long?,
    )
}

class MediaScanner(private val context: Context) {
    suspend fun albums(): List<LocalAlbum> = withContext(Dispatchers.IO) {
        val accumulator = AlbumBucketAccumulator()
        try {
            buckets(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, video = false, accumulator)
        } catch (_: SecurityException) {
            // Video collection may still be readable when images access is denied.
        }
        try {
            buckets(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, video = true, accumulator)
        } catch (_: SecurityException) {
            // Image collection may still be readable when video access is denied.
        }
        accumulator.build().map { bucket ->
            LocalAlbum(
                bucketId = bucket.bucketId,
                name = bucket.name,
                count = bucket.count,
                coverUri = bucket.coverImageId?.let {
                    ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it)
                },
            )
        }
    }

    suspend fun files(bucketId: String, photos: Boolean, videos: Boolean, modifiedSinceMillis: Long?): List<LocalMedia> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<LocalMedia>()
            if (photos) {
                scan(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, video = false, bucketId, modifiedSinceMillis, result::add)
            }
            if (videos) {
                scan(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, video = true, bucketId, modifiedSinceMillis, result::add)
            }
            result
        }

    private fun buckets(collection: Uri, video: Boolean, into: AlbumBucketAccumulator) {
        val projection = arrayOf(BUCKET_ID, BUCKET_NAME, MediaStore.MediaColumns._ID)
        context.contentResolver.query(collection, projection, null, null, null)?.use { cursor ->
            val bucketCol = cursor.getColumnIndexOrThrow(BUCKET_ID)
            val albumCol = cursor.getColumnIndexOrThrow(BUCKET_NAME)
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            while (cursor.moveToNext()) {
                into.add(
                    bucketId = cursor.getString(bucketCol),
                    displayName = cursor.getString(albumCol),
                    mediaId = cursor.getLong(idCol),
                    video = video,
                )
            }
        }
    }

    private fun scan(
        collection: Uri,
        video: Boolean,
        bucketId: String? = null,
        modifiedSinceMillis: Long? = null,
        onItem: (LocalMedia) -> Unit,
    ) {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            BUCKET_ID,
            BUCKET_NAME,
        )
        val selection = buildString {
            if (bucketId != null) append("$BUCKET_ID = ?")
            if (modifiedSinceMillis != null) {
                if (isNotEmpty()) append(" AND ")
                append("${MediaStore.MediaColumns.DATE_MODIFIED} >= ?")
            }
        }.ifEmpty { null }
        val args = buildList {
            if (bucketId != null) add(bucketId)
            if (modifiedSinceMillis != null) add((modifiedSinceMillis / 1000L).toString())
        }.toTypedArray()
        context.contentResolver.query(collection, projection, selection, args, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val bucketCol = cursor.getColumnIndexOrThrow(BUCKET_ID)
            val albumCol = cursor.getColumnIndexOrThrow(BUCKET_NAME)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                onItem(
                    LocalMedia(
                        id = id,
                        bucketId = cursor.getString(bucketCol) ?: "",
                        albumName = cursor.getString(albumCol) ?: "",
                        displayName = cursor.getString(nameCol) ?: id.toString(),
                        size = cursor.getLong(sizeCol),
                        dateModifiedMillis = cursor.getLong(dateCol) * 1000L,
                        uri = ContentUris.withAppendedId(collection, id),
                        video = video,
                    ),
                )
            }
        }
    }

    private companion object {
        const val BUCKET_ID = "bucket_id"
        const val BUCKET_NAME = "bucket_display_name"
    }
}
