package com.solidkey.painpoints.video.playing

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.solidkey.painpoints.source.OGSourceType

actual enum class OGAVPlayerState { STOPPED, PLAYING, PAUSED, RESET }

actual enum class OGAVPlayerAction { STOP, PLAY, PAUSE, REWIND }

@Composable
actual fun OGAVPlayer(
    action: OGAVPlayerAction,
    source: OGSourceType,
    config: OGPlayerConfig,
    flipHorizontally: Boolean,
    modifier: Modifier,
    onResetConfirm: (() -> Boolean)?,
    onCustomizeControls: (@Composable (OGAVPlayerState, (OGAVPlayerAction) -> Unit) -> Unit)?,
    controller: OGAVPlayerController?,
    onError: (DAVPlayerError) -> Unit,
    onProgress: ((OGPlaybackStatus) -> Unit)?,
    cues: List<OGCue>
): OGAVPlayerResult {
    onError(DAVPlayerError.PlaybackError(NotImplementedError("OGAVPlayer not yet implemented on web")))
    return OGAVPlayerResult.Error(DAVPlayerError.PlaybackError(null))
}
