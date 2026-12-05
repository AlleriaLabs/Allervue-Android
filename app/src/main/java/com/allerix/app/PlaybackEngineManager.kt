package com.allerix.app

/**
 * Stable ExoPlayer-only playback facade. PlayerActivity owns the Media3 player,
 * surface, controls, and session lifecycle; this facade keeps transport calls
 * centralized without retaining experimental decoder fallback engines.
 */
class PlaybackEngineManager(
    initialEngine: ExoPlayerEngine,
    private val onReady: (PlaybackEngineId) -> Unit = {},
    private val onBuffering: (Boolean) -> Unit = {},
    private val onEnded: (PlaybackEngineId) -> Unit = {},
    private val onFailure: (PlaybackEngineId, Throwable) -> Unit
) {
    private val exoEngine = initialEngine
    val activeEngine: PlayerEngine get() = exoEngine

    init {
        exoEngine.setListener(object : PlayerEngine.Listener {
            override fun onReady() = this@PlaybackEngineManager.onReady(PlaybackEngineId.EXOPLAYER)
            override fun onBuffering(buffering: Boolean) = this@PlaybackEngineManager.onBuffering(buffering)
            override fun onEnded() = this@PlaybackEngineManager.onEnded(PlaybackEngineId.EXOPLAYER)
            override fun onFailure(error: Throwable) = this@PlaybackEngineManager.onFailure(PlaybackEngineId.EXOPLAYER, error)
            override fun onTracksChanged() = Unit
        })
    }

    fun switchTo(engineId: PlaybackEngineId, request: PlaybackRequest): Boolean {
        if (engineId != PlaybackEngineId.EXOPLAYER) return false
        return runCatching { exoEngine.play(request) }.isSuccess
    }

    fun retryCurrent(request: PlaybackRequest) = exoEngine.play(request)
    fun snapshot(): PlaybackSnapshot = exoEngine.snapshot()
    fun pause() = exoEngine.pause()
    fun resume() = exoEngine.resume()
    fun isPlaying(): Boolean = exoEngine.snapshot().isPlaying
    fun positionMs(): Long = exoEngine.snapshot().positionMs
    fun durationMs(): Long = exoEngine.snapshot().durationMs
    fun bufferedPositionMs(): Long = exoEngine.snapshot().bufferedPositionMs
    fun seekTo(positionMs: Long) = exoEngine.seekTo(positionMs)
    fun setPlaybackSpeed(speed: Float) = exoEngine.setPlaybackSpeed(speed)
    fun selectAudioTrack(track: PlaybackTrackSelection?) = exoEngine.selectAudioTrack(track)
    fun selectSubtitleTrack(track: PlaybackTrackSelection?) = exoEngine.selectSubtitleTrack(track)
    fun release() = exoEngine.release()
}
