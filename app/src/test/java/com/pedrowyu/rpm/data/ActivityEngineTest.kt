package com.pedrowyu.rpm.data

import org.junit.Assert.*
import org.junit.Test

class ActivityEngineTest {
    @Test fun explicitEpisodeLabels() {
        assertEquals(ActivityEngine.Companion.Episode("Death Note", "S1E7 · Nublado", 1, 7), ActivityEngine.episodeTitle("Death Note - S01E07 - Nublado"))
        assertEquals(ActivityEngine.Companion.Episode("Naruto", "EP 12", number = 12), ActivityEngine.episodeTitle("Naruto - Episódio 12"))
        assertNull(ActivityEngine.episodeTitle("2001: A Space Odyssey"))
        assertNull(ActivityEngine.episodeTitle("Movie 2"))
    }

    @Test fun onlyPublicArtwork() {
        assertEquals("https://i.scdn.co/image/abc", ActivityEngine.publicArtwork("https://i.scdn.co/image/abc"))
        assertNull(ActivityEngine.publicArtwork("https://i.scdn.co.evil.example/image"))
        assertNull(ActivityEngine.publicArtwork("https://i.scdn.co/image?token=private"))
        assertNull(ActivityEngine.publicArtwork("https://localhost/cover"))
        assertNull(ActivityEngine.publicArtwork("content://private/cover"))
    }

    @Test fun directVideoIdsAndExactCatalogMatch() {
        assertEquals("dQw4w9WgXcQ", ActivityEngine.videoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", ActivityEngine.videoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(ActivityEngine.videoId("https://youtube.com.evil.example/watch?v=dQw4w9WgXcQ"))
        assertTrue(ActivityEngine.sameTitle("Beyoncé", "Beyonce"))
        assertFalse(ActivityEngine.sameTitle("Death Note", "Death Note 2"))
    }

    @Test fun progressUsesPlaybackSpeedAndPause() {
        val d = ActivityEngine.Detail("track", "Player", 2, "Song", "Artist", null, "Album", "MediaSession", positionMs = 20_000, durationMs = 100_000, speed = 2f)
        assertEquals(90_000L, d.start(100_000L))
        assertEquals(140_000L, d.end(100_000L))
        assertNull(d.copy(playing = false).start(100_000L))
        assertNull(d.copy(playing = false).end(100_000L))
    }
}
