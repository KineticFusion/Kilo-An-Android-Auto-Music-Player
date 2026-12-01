package com.example.kilo.qol

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Tracks

/**
 * Wires Kilo Phase-4 QoL + niche features into a Media3 [Player] **without**
 * disconnecting anything. Attach once; it observes state and issues `seekTo`.
 *
 * - **SponsorBlock** non-music skip ([SponsorBlock])
 * - **A-B loop** ([ABLoop])
 * - **Stats for Nerds** ([StatsForNerds]) from active audio `Format`
 *
 * Unlimited playback length — nothing caps total duration.
 */
class KiloQolPlayer(private val player: Player) : Player.Listener {

    fun attach() { player.addListener(this) }
    fun detach() { player.removeListener(this) }

    override fun onEvents(player: Player, events: Player.Events) {
        val positionMs = player.currentPosition
        val mediaId = player.currentMediaItem?.mediaId.orEmpty()

        // SponsorBlock / non-music segment skip
        SponsorBlock.skipTargetMs(mediaId, positionMs)?.let { target ->
            if (target > positionMs) player.seekTo(target)
            return
        }

        // A-B loop repeater
        ABLoop.wrapTargetMs(positionMs)?.let { target ->
            player.seekTo(target)
            return
        }

        if (events.contains(Player.EVENT_TRACKS_CHANGED) || events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED)) {
            publishStatsForNerds(player)
        }
    }

    override fun onTracksChanged(tracks: Tracks) { publishStatsForNerds(player) }

    private fun publishStatsForNerds(player: Player) {
        if (!StatsForNerds.enabled) return
        val tracks = player.currentTracks
        val audio = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }
            ?.getTrackFormat(0)
        val format = audio
        StatsForNerds.update(
            StatsForNerds.Snapshot(
                codec = StatsForNerds.codecLabel(format?.sampleMimeType ?: format?.codecs),
                mimeType = format?.sampleMimeType,
                sampleRateHz = format?.sampleRate ?: 0,
                bitrateKbps = ((format?.bitrate ?: 0) / 1000).coerceAtLeast(0),
                channels = format?.channelCount ?: 0,
                bitDepth = format?.let { runCatching { it::class.java.getDeclaredField("bitDepth").apply { isAccessible = true }.getInt(it) }.getOrNull() },
                bufferedMs = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L),
                httpHost = null,
                urlTtlCountdownMs = null,
                activeDspChain = emptyList(),
                audioSessionId = runCatching { player.audioSessionId }.getOrDefault(0)
            )
        )
    }

    companion object {
        fun install(player: Player): KiloQolPlayer = KiloQolPlayer(player).apply { attach() }
    }
}
