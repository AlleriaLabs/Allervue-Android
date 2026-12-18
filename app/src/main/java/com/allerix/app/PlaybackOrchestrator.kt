package com.allerix.app

/**
 * ExoPlayer-only recovery policy. A transient I/O failure gets one same-engine
 * retry; a decoder/container failure may request a Jellyfin HLS transcode.
 * There is deliberately no automatic switch to another playback engine.
 */
enum class PlaybackEngineId { EXOPLAYER }

data class PlaybackTrackSelection(
    val streamIndex: Int,
    val language: String? = null,
    val title: String? = null,
    val codec: String? = null,
    val imageBased: Boolean = false,
    /** Position among the server-reported tracks of this type; fallback when container metadata omits language/IDs. */
    val streamOrdinal: Int = -1
)

data class PlaybackRequest(
    val uri: String,
    val mimeType: String? = null,
    val startPositionMs: Long = 0L,
    val playWhenReady: Boolean = true,
    val audioTrack: PlaybackTrackSelection? = null,
    val subtitleTrack: PlaybackTrackSelection? = null,
    val headers: Map<String, String> = emptyMap(),
    val playbackSpeed: Float = 1f
)

data class PlaybackSnapshot(
    val positionMs: Long,
    val durationMs: Long,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val bufferedPositionMs: Long = 0L,
    val playWhenReady: Boolean = isPlaying,
    val playbackSpeed: Float = 1f
)

interface PlayerEngine {
    val id: PlaybackEngineId
    val view: android.view.View
    fun setListener(listener: Listener)
    fun play(request: PlaybackRequest)
    fun pause()
    fun resume()
    fun seekTo(positionMs: Long)
    fun setPlaybackSpeed(speed: Float)
    fun selectAudioTrack(track: PlaybackTrackSelection?)
    fun selectSubtitleTrack(track: PlaybackTrackSelection?)
    fun snapshot(): PlaybackSnapshot
    fun release()

    interface Listener {
        fun onReady()
        fun onBuffering(buffering: Boolean)
        fun onEnded()
        fun onFailure(error: Throwable)
        fun onTracksChanged()
    }
}

enum class PlaybackFailureKind { CODEC_OR_CONTAINER, NETWORK, AMBIGUOUS }
enum class PlaybackAction { RETRY_SAME_ENGINE, TRY_FORMAT_VARIATION, STOP }

class PlaybackOrchestrator {
    private var sameEngineRetries = 0
    private var formatVariationTried = false

    fun resetForNewItem() {
        sameEngineRetries = 0
        formatVariationTried = false
    }

    fun selectEngine(engine: PlaybackEngineId) {
        resetForNewItem()
    }

    fun decide(kind: PlaybackFailureKind): PlaybackAction = when (kind) {
        PlaybackFailureKind.NETWORK, PlaybackFailureKind.AMBIGUOUS ->
            if (sameEngineRetries < 1) {
                sameEngineRetries++
                PlaybackAction.RETRY_SAME_ENGINE
            } else PlaybackAction.STOP
        PlaybackFailureKind.CODEC_OR_CONTAINER ->
            if (!formatVariationTried) {
                formatVariationTried = true
                PlaybackAction.TRY_FORMAT_VARIATION
            } else PlaybackAction.STOP
    }
}
