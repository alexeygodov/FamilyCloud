package app.familycloud.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaScannerBucketsTest {

    @Test
    fun `merges photos and videos and keeps newest photo cover`() {
        val acc = AlbumBucketAccumulator()
        acc.add(bucketId = "cam", displayName = "Camera", mediaId = 10L, video = false)
        acc.add(bucketId = "cam", displayName = "Camera", mediaId = 25L, video = false)
        acc.add(bucketId = "cam", displayName = "Camera", mediaId = 99L, video = true)

        val buckets = acc.build()
        assertEquals(1, buckets.size)
        assertEquals("Camera", buckets[0].name)
        assertEquals(3, buckets[0].count)
        assertEquals(25L, buckets[0].coverImageId)
    }

    @Test
    fun `video only album has null coverImageId`() {
        val acc = AlbumBucketAccumulator()
        acc.add(bucketId = "movies", displayName = "Movies", mediaId = 42L, video = true)

        val buckets = acc.build()
        assertEquals(1, buckets.size)
        assertEquals("Movies", buckets[0].name)
        assertEquals(1, buckets[0].count)
        assertNull(buckets[0].coverImageId)
    }

    @Test
    fun `ignores blank bucketId and handles missing displayName safely`() {
        val acc = AlbumBucketAccumulator()
        acc.add(bucketId = null, displayName = "Ignored", mediaId = 1L, video = false)
        acc.add(bucketId = "   ", displayName = "Ignored", mediaId = 2L, video = false)
        acc.add(bucketId = "b1", displayName = "Screenshots", mediaId = 5L, video = false)
        acc.add(bucketId = "b1", displayName = null, mediaId = 9L, video = false)
        acc.add(bucketId = "b2", displayName = "  ", mediaId = 3L, video = false)

        val buckets = acc.build()
        assertEquals(2, buckets.size)
        assertEquals("b2", buckets[0].bucketId)
        assertEquals("b2", buckets[0].name)
        assertEquals("b1", buckets[1].bucketId)
        assertEquals("Screenshots", buckets[1].name)
        assertEquals(2, buckets[1].count)
    }

    @Test
    fun `sorts buckets case insensitively by name`() {
        val acc = AlbumBucketAccumulator()
        acc.add(bucketId = "1", displayName = "whatsapp", mediaId = 1L, video = false)
        acc.add(bucketId = "2", displayName = "Camera", mediaId = 2L, video = false)
        acc.add(bucketId = "3", displayName = "albums", mediaId = 3L, video = false)

        val names = acc.build().map { it.name }
        assertEquals(listOf("albums", "Camera", "whatsapp"), names)
    }
}
