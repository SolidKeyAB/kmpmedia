package com.solidkey.painpoints.audio.playing

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.solidkey.painpoints.source.OGSource

actual class OGAudioPlayer(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private var isPrepared: Boolean = false  // ✅ Track if audio is ready
    private var pendingPlayRequest: Boolean = false  // 🚩 If user clicks Play before prepared
    private val mainHandler = Handler(Looper.getMainLooper())
    private val delayedPlay = Runnable { play() }
    private val audioManager get() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    // Per-player listener: Android keys focus by listener, so a shared null would let one player
    // abandon another's focus.
    private val focusListener = AudioManager.OnAudioFocusChangeListener { }

    actual companion object {
        @Composable
        actual fun create(): OGAudioPlayer {
            val ctx = LocalContext.current
            // Keep one player across recompositions — a fresh instance each frame would never be
            // the one load() ran on, so play()/stop() would act on an unloaded player.
            val player = remember { OGAudioPlayer(ctx) }
            DisposableEffect(player) { onDispose { player.reset() } }
            return player
        }
    }

    actual fun load(source: OGSource, config: OGAudioPlaybackConfig, onError: ((String) -> Unit)?) {
        reset()  // ✅ Fully release the previous player before loading a new source

        mediaPlayer = MediaPlayer().apply {
            val volume = config.volume.coerceIn(0f, 1f)
            setVolume(volume, volume)
            isLooping = config.autoRepeat  // 🔁 Loop if needed

            setOnPreparedListener {
                isPrepared = true

                // 🚀 Handle queued Play request
                if (pendingPlayRequest || config.autoStart) {
                    pendingPlayRequest = true
                    if (config.startDelay > 0) mainHandler.postDelayed(delayedPlay, config.startDelay)
                    else play()
                }
            }

            setOnErrorListener { _, what, extra ->
                reset()  // ✅ Reset the player on error
                onError?.invoke("MediaPlayer error: what=$what, extra=$extra")
                true
            }

            try {
                when (source) {
                    is OGSource.FilePath -> setDataSource(source.path)
                    is OGSource.Url -> {
                        // Android assets aren't real files on disk — MediaPlayer.setDataSource(String)
                        // can't open a file:///android_asset/… URL (e.g. a Compose-resources Res.getUri).
                        // Open an AssetFileDescriptor for those; pass everything else through unchanged.
                        val assetPath = source.url.substringAfter("/android_asset/", missingDelimiterValue = "")
                        if (assetPath.isNotEmpty()) {
                            context.assets.openFd(assetPath).use { setDataSource(it) }
                        } else {
                            setDataSource(source.url)
                        }
                    }
                    is OGSource.Resource -> {
                        val resId = context.resources.getIdentifier(source.resource, "raw", context.packageName)
                        setDataSource(context, Uri.parse("android.resource://${context.packageName}/$resId"))
                    }
                }
                prepareAsync()  // ✅ Async preparation
            } catch (e: Exception) {
                onError?.invoke("Failed to load audio: ${e.message}")
            }
        }
    }

    actual fun play() {
        val player = mediaPlayer ?: return
        if (!isPrepared) {
            pendingPlayRequest = true  // 🚩 Queue the Play request
            return
        }
        pendingPlayRequest = false
        if (!player.isPlaying) {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            player.start()
        }
    }

    actual fun pause() {
        cancelPendingPlay()
        mediaPlayer?.takeIf { isPrepared && it.isPlaying }?.pause()
        abandonFocus()
    }

    actual fun stop() {
        // Pause + rewind rather than MediaPlayer.stop(): a stopped MediaPlayer needs a fresh prepare
        // before it can start again, which would leave a later play() silent.
        cancelPendingPlay()
        mediaPlayer?.takeIf { isPrepared }?.let {
            if (it.isPlaying) it.pause()
            it.seekTo(0)
        }
        abandonFocus()
    }

    actual fun setVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        mediaPlayer?.setVolume(v, v)
    }

    actual fun reset() {
        cancelPendingPlay()
        mediaPlayer?.release()  // ♻️ Release resources
        mediaPlayer = null
        isPrepared = false
        abandonFocus()
    }

    actual fun isPlaying(): Boolean = isPrepared && mediaPlayer?.isPlaying == true

    private fun cancelPendingPlay() {
        pendingPlayRequest = false
        mainHandler.removeCallbacks(delayedPlay)
    }

    @Suppress("DEPRECATION")
    private fun abandonFocus() {
        audioManager.abandonAudioFocus(focusListener)
    }
}
