package com.yplay.player.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebpThumbnailUtilsTest {

    @Test
    fun buildKeyDifferentiatesLocalAndRemoteStreams() {
        assertEquals(
            "local:content://media/external/video/media/42",
            WebpThumbnailCache.buildKey("content://media/external/video/media/42", "", isLocal = true)
        )
        assertEquals(
            "remote:https://i.ytimg.com/vi/abc/hqdefault.jpg",
            WebpThumbnailCache.buildKey("https://youtu.be/abc", "https://i.ytimg.com/vi/abc/hqdefault.jpg", isLocal = false)
        )
        assertNull(WebpThumbnailCache.buildKey("https://youtu.be/abc", "", isLocal = false))
        assertNull(WebpThumbnailCache.buildKey("", "javascript:alert(1)", isLocal = false))
    }

    @Test
    fun computeInSampleSizeBoundsLargeThumbnails() {
        assertEquals(1, WebpThumbnailCache.computeInSampleSize(320, 180, 384, 216))
        assertEquals(4, WebpThumbnailCache.computeInSampleSize(1920, 1080, 384, 216))
        assertEquals(8, WebpThumbnailCache.computeInSampleSize(3840, 2160, 384, 216))
    }
}
