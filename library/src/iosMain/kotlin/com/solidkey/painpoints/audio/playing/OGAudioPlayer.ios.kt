package com.solidkey.painpoints.audio.playing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.solidkey.painpoints.source.OGSource
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.AVPlayerItemStatusReadyToPlay
import platform.AVFoundation.addPeriodicTimeObserverForInterval
import platform.AVFoundation.currentItem
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.rate
import platform.AVFoundation.removeTimeObserver
import platform.AVFoundation.seekToTime
import platform.AVFoundation.setVolume
import platform.CoreMedia.CMTimeMake
import platform.Foundation.NSBundle
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSEC_PER_MSEC
import platform.darwin.NSObjectProtocol
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

actual class OGAudioPlayer {
    private var player: AVPlayer? = null
    private var timeObserver: Any? = null
    private var endObserver: NSObjectProtocol? = null
    private var isPrepared: Boolean = false
    private var pendingPlayRequest: Boolean = false  // 🚩 Handle early Play requests
    private var playToken = 0                        // invalidates a delayed autoStart on pause/stop/reset

    actual companion object {
        @Composable
        actual fun create(): OGAudioPlayer {
            val player = remember { OGAudioPlayer() }
            DisposableEffect(player) { onDispose { player.reset() } }
            return player
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    actual fun load(source: OGSource, config: OGAudioPlaybackConfig, onError: ((String) -> Unit)?) {
        reset()  // ✅ Fully release the previous player before loading new audio
        var didReportError = false  // ✅ Guard against duplicate error callbacks

        val url: NSURL? = when (source) {
            is OGSource.FilePath -> NSURL.fileURLWithPath(source.path)
            is OGSource.Url -> NSURL.URLWithString(source.url)
            is OGSource.Resource -> NSBundle.mainBundle.URLForResource(source.resource, source.extension ?: "mp3")
        }

        if (url == null) {
            onError?.invoke("Invalid or missing audio source")
            return
        }

        val av = AVPlayer(url)
        av.setVolume(config.volume.coerceIn(0f, 1f))
        player = av
        timeObserver = av.addPeriodicTimeObserverForInterval(
            interval = CMTimeMake(1, 10),
            queue = null
        ) { _ ->
            val status = av.currentItem?.status
            if (status == AVPlayerItemStatusFailed && !didReportError) {
                didReportError = true
                onError?.invoke(av.currentItem?.error?.localizedDescription ?: "Audio playback failed")
            } else if (!isPrepared && status == AVPlayerItemStatusReadyToPlay) {
                isPrepared = true
                if (pendingPlayRequest || config.autoStart) {
                    pendingPlayRequest = true
                    if (config.startDelay > 0) {
                        val token = playToken
                        dispatch_after(
                            dispatch_time(DISPATCH_TIME_NOW, config.startDelay * NSEC_PER_MSEC.toLong()),
                            dispatch_get_main_queue()
                        ) { if (token == playToken) play() }
                    } else {
                        play()
                    }
                }
            }
        }
        if (config.autoRepeat) {
            // AVPlayer has no loop flag: rewind and continue when the item reaches its end.
            endObserver = NSNotificationCenter.defaultCenter.addObserverForName(
                name = AVPlayerItemDidPlayToEndTimeNotification,
                `object` = av.currentItem,
                queue = NSOperationQueue.mainQueue,
            ) { _ ->
                av.seekToTime(CMTimeMake(value = 0, timescale = 1))
                av.play()
            }
        }
    }

    actual fun play() {
        val av = player ?: return
        if (!isPrepared) {
            pendingPlayRequest = true
            return
        }
        pendingPlayRequest = false
        if (!isPlaying()) av.play()
    }

    actual fun pause() {
        cancelPendingPlay()
        player?.pause()
    }

    @OptIn(ExperimentalForeignApi::class)
    actual fun stop() {
        cancelPendingPlay()
        player?.pause()
        player?.seekToTime(CMTimeMake(value = 0, timescale = 1)) // ✅ Rewind to the beginning
    }

    actual fun setVolume(volume: Float) {
        player?.setVolume(volume.coerceIn(0f, 1f))
    }

    actual fun reset() {
        cancelPendingPlay()
        player?.let { av ->
            av.pause()
            timeObserver?.let { av.removeTimeObserver(it) }
        }
        endObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        timeObserver = null
        endObserver = null
        player = null
        isPrepared = false
    }

    actual fun isPlaying(): Boolean {
        return (player?.rate ?: 0.0f) > 0.0f // ✅ Check if audio is currently playing
    }

    private fun cancelPendingPlay() {
        pendingPlayRequest = false
        playToken++
    }
}
