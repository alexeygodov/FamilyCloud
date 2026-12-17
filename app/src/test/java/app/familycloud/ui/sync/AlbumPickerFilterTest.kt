package app.familycloud.ui.sync

import app.familycloud.sync.LocalAlbum
import org.junit.Assert.assertEquals
import org.junit.Test

class AlbumPickerFilterTest {

    private val sample = listOf(
        LocalAlbum("1", "WhatsApp", count = 42),
        LocalAlbum("2", "Camera", count = 310),
        LocalAlbum("3", "albums", count = 42),
        LocalAlbum("4", "Screenshots", count = 15),
    )

    @Test
    fun `sorts by count descending with alphabetical tie break`() {
        val result = filterAndSortAlbums(sample, query = "", byCount = true)
        assertEquals(listOf("Camera", "albums", "WhatsApp", "Screenshots"), result.map { it.name })
    }

    @Test
    fun `sorts alphabetically case insensitively when byCount is false`() {
        val result = filterAndSortAlbums(sample, query = "", byCount = false)
        assertEquals(listOf("albums", "Camera", "Screenshots", "WhatsApp"), result.map { it.name })
    }

    @Test
    fun `filters by trimmed query case insensitively`() {
        val result = filterAndSortAlbums(sample, query = "  cam ", byCount = true)
        assertEquals(listOf("Camera"), result.map { it.name })

        val empty = filterAndSortAlbums(sample, query = "missing", byCount = false)
        assertEquals(emptyList<LocalAlbum>(), empty)
    }
}
