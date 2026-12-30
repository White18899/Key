package com.localkey.ime.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentScreenshotRepositoryTest {

    @Test
    fun `detects screenshots by bucket path or filename`() {
        assertTrue(
            RecentScreenshotRepository.isScreenshotMetadata(
                bucketDisplayName = "Screenshots",
                relativePath = "Pictures/Screenshots/",
                displayName = "Screenshot_20261230.jpg"
            )
        )
        assertTrue(
            RecentScreenshotRepository.isScreenshotMetadata(
                bucketDisplayName = "Camera",
                relativePath = "DCIM/Screenshots/",
                displayName = "IMG_001.png"
            )
        )
        assertTrue(
            RecentScreenshotRepository.isScreenshotMetadata(
                bucketDisplayName = "Download",
                relativePath = "Download/",
                displayName = "Screenshot_123.png"
            )
        )
        assertFalse(
            RecentScreenshotRepository.isScreenshotMetadata(
                bucketDisplayName = "Camera",
                relativePath = "DCIM/Camera/",
                displayName = "IMG_20261230_182645.jpg"
            )
        )
    }

    @Test
    fun `matches accepted editor image mime types including wildcards`() {
        assertTrue(
            RecentScreenshotRepository.matchesAnyAcceptedMime(
                arrayOf("image/png", "image/jpeg"),
                "image/jpeg"
            )
        )
        assertTrue(
            RecentScreenshotRepository.matchesAnyAcceptedMime(
                arrayOf("image/*"),
                "image/png"
            )
        )
        assertFalse(
            RecentScreenshotRepository.matchesAnyAcceptedMime(
                arrayOf("text/plain"),
                "image/jpeg"
            )
        )
        assertFalse(
            RecentScreenshotRepository.matchesAnyAcceptedMime(null, "image/jpeg")
        )
    }

    @Test
    fun `maps image mime types and filenames to file extensions`() {
        assertEquals("png", RecentScreenshotRepository.extensionForMime("image/png", "shot"))
        assertEquals("webp", RecentScreenshotRepository.extensionForMime("image/webp", "shot"))
        assertEquals("jpg", RecentScreenshotRepository.extensionForMime("image/jpeg", "shot.jpg"))
        assertEquals("png", RecentScreenshotRepository.extensionForMime("application/octet-stream", "shot.PNG"))
    }
}
