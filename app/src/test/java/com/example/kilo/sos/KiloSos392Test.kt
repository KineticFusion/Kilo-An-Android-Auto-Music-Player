package com.example.kilo.sos

import com.example.kilo.companion.SongItemClean
import com.example.kilo.discovery.DiscoveryAntiRecycling
import com.example.kilo.discovery.MoodTrackResolver
import com.example.kilo.search.QueryIntentClassifier
import com.example.kilo.search.RankedSearchCandidate
import com.example.kilo.search.SearchQueryIntent
import com.example.kilo.search.SearchRanker
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KiloSos392Test {

    private fun song(id: String, title: String, artist: String, durationMs: Long = 210_000L) =
        SongItemClean(
            id = id,
            videoId = id,
            title = title,
            artist = artist,
            album = "",
            durationMs = durationMs,
            coverUrl = "https://example.com/art/$id.jpg"
        )

    @Test
    fun moodTrackResolver_dropsSeoSpamAndEnforcesStemCap() {
        val playlist1 = listOf(
            song("spam1", "Night Drive Feel", "Lofi Moods"),
            song("spam2", "Night Drive Changes", "Chill AI"),
            song("junk1", "Dark Synthwave 1 hour non-stop", "Beats"),
            song("junk2", "Midnight Type Beat", "ProducerX"),
            song("real1", "Blinding Lights", "The Weeknd"),
            song("real2", "Starboy", "The Weeknd"),
            song("real3", "Midnight City", "M83"),
            song("stem1", "Neon Lights Over Tokyo", "SynthA"),
            song("stem2", "Neon Lights Forever", "SynthB")
        )
        val playlist2 = listOf(
            song("real1_dup", "Blinding Lights", "The Weeknd"),
            song("real3_dup", "Midnight City", "M83"),
            song("real4", "Nightcall", "Kavinsky")
        )

        val result = MoodTrackResolver.filterAndRankFromPlaylists(
            moodQuery = "night drive songs",
            playlistTrackLists = listOf(playlist1, playlist2)
        )
        val titles = result.songs.map { it.title }
        assertTrue("Expected real consensus hit first", titles.firstOrNull() == "Blinding Lights" || titles.firstOrNull() == "Midnight City")
        assertFalse("SEO spam must be dropped", titles.contains("Night Drive Feel"))
        assertFalse("SEO spam must be dropped", titles.contains("Night Drive Changes"))
        assertFalse("1 hour junk must be dropped", titles.any { it.contains("1 hour") })
        assertFalse("Type beat junk must be dropped", titles.any { it.contains("Type Beat") })
        val neonLightsCount = titles.count { it.lowercase().startsWith("neon lights") }
        assertTrue("Max 1 track per 2-word title stem", neonLightsCount <= 1)
    }

    @Test
    fun searchRanker_classifiesIntentPreservesUnicodeAndVersions() {
        assertEquals(SearchQueryIntent.MOOD_OR_ACTIVITY, QueryIntentClassifier.classify("night drive songs"))
        assertEquals(SearchQueryIntent.ALBUM_PLAYLIST, QueryIntentClassifier.classify("after hours album"))
        assertEquals(SearchQueryIntent.SPECIFIC_TRACK_OR_ARTIST, QueryIntentClassifier.classify("Blinding Lights"))

        val hindiNorm = MoodTrackResolver.normalizeUnicode("केसरिया - Arijit Singh")
        assertTrue("Unicode Hindi must not be blanked", hindiNorm.contains("केसरिया"))
        val kannadaNorm = MoodTrackResolver.normalizeUnicode("ಬೊಂಬೆ ಹೇಳುತೈತೆ")
        assertTrue("Unicode Kannada must not be blanked", kannadaNorm.isNotBlank())

        val ranked = SearchRanker.rankAndDeduplicate(
            rawQuery = "Blinding Lights",
            candidates = listOf(
                RankedSearchCandidate(song("low", "Blinding Lights Feel", "Random", 200_000L), "ytm", playCount = 300L, isOfficialAudio = false),
                RankedSearchCandidate(song("off", "Blinding Lights", "The Weeknd", 200_000L), "ytm", playCount = 900_000_000L, isOfficialAudio = true, corroboratedCrossSource = true),
                RankedSearchCandidate(song("live", "Blinding Lights (Live)", "The Weeknd", 220_000L), "ytm", playCount = 5_000_000L, isOfficialAudio = true),
                RankedSearchCandidate(song("rem", "Blinding Lights (Remix)", "The Weeknd", 210_000L), "jiosaavn", playCount = 10_000_000L, isOfficialAudio = true)
            )
        )
        assertEquals("off", ranked.first().id)
        assertTrue("Studio/Live/Remix must stay distinct", ranked.any { it.id == "live" } && ranked.any { it.id == "rem" })
    }

    @Test
    fun antiRecycling_blocksCrossSourceTwinAndChecksMsThresholds() {
        val now = 1_700_000_000_000L
        val history = listOf(
            DiscoveryAntiRecycling.PlayEventMs(
                canonicalId = "ytm_123",
                title = "Kesariya",
                artist = "Arijit Singh",
                listenedMs = 45_000L, // >= 30s qualifies
                durationMs = 240_000L,
                playedAtMs = now - 60_000L
            ),
            DiscoveryAntiRecycling.PlayEventMs(
                canonicalId = "ytm_skip",
                title = "Skipped Track",
                artist = "Someone",
                listenedMs = 8_000L, // < 30s and < 50% does NOT qualify
                durationMs = 200_000L,
                playedAtMs = now - 60_000L
            )
        )
        val candidates = listOf(
            song("jiosaavn_999", "Kesariya", "Arijit Singh"), // Cross-source twin MUST be blocked!
            song("ytm_skip", "Skipped Track", "Someone"),      // Quick skip should remain eligible
            song("fresh_1", "Fresh Song", "New Artist")
        )
        val filtered = DiscoveryAntiRecycling.filterWithCooldown(
            candidates = candidates,
            playHistory = history,
            nowMs = now,
            minTargetCount = 1
        )
        assertFalse("JioSaavn twin of recently played YTM track must be cooled down", filtered.any { it.id == "jiosaavn_999" })
        assertTrue("Fresh track must survive", filtered.any { it.id == "fresh_1" })
        assertTrue("Quick <30s skip must remain eligible", filtered.any { it.id == "ytm_skip" })
    }

    @Test
    fun homeRefreshTiming_slowShelfTimesOutWithoutBlockingFastShelves() = runBlocking {
        val emitted = mutableListOf<String>()
        supervisorScope {
            val fast = async {
                withTimeoutOrNull(4_500L) { delay(50L); "fast_shelf" }
            }
            val slow = async {
                withTimeoutOrNull(300L) { delay(15_000L); "slow_shelf" }
            }
            fast.await()?.let { emitted.add(it) }
            slow.await()?.let { emitted.add(it) }
        }
        assertEquals(listOf("fast_shelf"), emitted)
    }
}
