package com.drdisagree.teledrive.presentation.preview

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SubtitlesOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalLayoutDirection
import com.drdisagree.teledrive.presentation.components.FocusRingHost
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.player_audio_track
import com.drdisagree.teledrive.resources.player_fewer_controls
import com.drdisagree.teledrive.resources.player_hide_subtitles
import com.drdisagree.teledrive.resources.player_lock_controls
import com.drdisagree.teledrive.resources.player_more_controls
import com.drdisagree.teledrive.resources.player_mute
import com.drdisagree.teledrive.resources.player_pause
import com.drdisagree.teledrive.resources.player_picture_in_picture
import com.drdisagree.teledrive.resources.player_play
import com.drdisagree.teledrive.resources.player_repeat_off
import com.drdisagree.teledrive.resources.player_repeat_one
import com.drdisagree.teledrive.resources.player_replay
import com.drdisagree.teledrive.resources.player_show_subtitles
import com.drdisagree.teledrive.resources.player_subtitles
import com.drdisagree.teledrive.resources.player_subtitles_off
import com.drdisagree.teledrive.resources.player_track
import com.drdisagree.teledrive.resources.player_unmute
import com.drdisagree.teledrive.resources.preview_back_10_seconds
import com.drdisagree.teledrive.resources.preview_forward_10_seconds
import com.drdisagree.teledrive.resources.preview_playback_speed
import com.drdisagree.teledrive.presentation.common.Formatters
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

/**
 * Not the Media3 controller: it ignores window insets, leaves no side padding and anchors its popup
 * to the top.
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)
@Composable
fun PlayerControls(
    player: Player,
    session: PlayerSession,
    visible: Boolean,
    audioOnly: Boolean,
    resizeMode: PlayerResizeMode,
    onCycleResizeMode: () -> Unit,
    onInteraction: () -> Unit,
    onLock: () -> Unit = {},
    onEnterPip: (() -> Unit)? = null,
    liveTranslateOn: Boolean = false,
    onToggleLiveTranslate: () -> Unit = {},
    onOpenLiveTranslatePanel: () -> Unit = {},
    sbsOn: Boolean = false,
    onToggleSbs: () -> Unit = {},
    sbsParallaxPercent: Int = 0,
    onAdjustSbsParallax: (Int) -> Unit = {},
    decoderModeLabel: String = "",
    onCycleDecoderMode: () -> Unit = {},
    onPreferredAudioLanguage: (String) -> Unit = {},
    onPreferredSubtitleLanguage: (String) -> Unit = {},
    playFocusRequester: FocusRequester? = null,
    title: String = "",
    onBack: () -> Unit = {},
    onPreviousItem: () -> Unit = {},
    onNextItem: () -> Unit = {},
    onOpenPlaylist: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var playing by remember(player) { mutableStateOf(player.isPlaying) }
    var ended by remember(player) { mutableStateOf(player.playbackState == Player.STATE_ENDED) }
    var playbackState by remember(player) { mutableIntStateOf(player.playbackState) }
    var playWhenReady by remember(player) { mutableStateOf(player.playWhenReady) }
    var duration by remember(player) { mutableLongStateOf(player.duration.coerceAtLeast(0)) }
    var position by remember(player) { mutableLongStateOf(player.currentPosition.coerceAtLeast(0)) }
    var scrubTarget by remember(player) { mutableStateOf<Float?>(null) }
    var pendingSeek by remember(player) { mutableStateOf<Long?>(null) }
    var speed by session::speed
    var muted by remember(player) { mutableStateOf(player.volume == 0f) }
    var repeatOne by remember(player) {
        mutableStateOf(player.repeatMode == Player.REPEAT_MODE_ONE)
    }
    var tracks by remember(player) { mutableStateOf(player.currentTracks) }
    var subtitlesOn by remember(player) { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var showSpeeds by remember { mutableStateOf(false) }
    var showAudioTracks by remember { mutableStateOf(false) }
    var showTextTracks by remember { mutableStateOf(false) }
    var shuffle by remember(player) { mutableStateOf(player.shuffleModeEnabled) }
    var abStart by remember(player) { mutableStateOf<Long?>(null) }
    var abEnd by remember(player) { mutableStateOf<Long?>(null) }

    val activity = LocalActivity.current
    var rotation by remember(activity) {
        mutableStateOf(PlayerRotation.of(activity?.requestedOrientation))
    }
    LaunchedEffect(visible) {
        if (visible) rotation = PlayerRotation.of(activity?.requestedOrientation)
    }

    /**
     * A seek on a stream can take a moment, so the button reports waiting for data instead of
     * showing play.
     */
    val waitingForData = playbackState == Player.STATE_BUFFERING ||
            (playWhenReady && !playing && !ended && playbackState != Player.STATE_IDLE)

    val trackWord = stringResource(Res.string.player_track)
    val textTracks = tracks.playerTracks(C.TRACK_TYPE_TEXT, trackWord)
    val audioTracks = tracks.playerTracks(C.TRACK_TYPE_AUDIO, trackWord)

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
                ended = state == Player.STATE_ENDED
                duration = player.duration.coerceAtLeast(0)
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    position = newPosition.positionMs.coerceAtLeast(0)
                    pendingSeek = null
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReadyNow: Boolean, reason: Int) {
                playWhenReady = playWhenReadyNow
            }

            override fun onTracksChanged(current: Tracks) {
                tracks = current
                subtitlesOn = current.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(player, visible, playing) {
        while (visible) {
            val current = player.currentPosition.coerceAtLeast(0)
            val target = pendingSeek
            if (target == null || abs(current - target) <= SEEK_TOLERANCE_MS) {
                pendingSeek = null
                position = current
            }
            duration = player.duration.coerceAtLeast(0)
            val a = abStart
            val b = abEnd
            if (a != null && b != null && current >= b) {
                player.seekTo(a)
                position = a
            }
            delay(PROGRESS_INTERVAL_MS.milliseconds)
        }
    }


    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
      CompositionLocalProvider(LocalOverVideo provides !audioOnly) {
        Box(modifier = Modifier.fillMaxSize()) {
            // nPlayer-style top bar: close, elapsed, title, remaining, menu.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(Color(0xFF0D47A1).copy(alpha = 0.85f))
            ) {
                val fraction = if (duration > 0) {
                    ((scrubTarget?.toLong() ?: position).toFloat() / duration.toFloat())
                        .coerceIn(0f, 1f)
                } else {
                    0f
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(56.dp)
                        .background(Color(0xFF42A5F5).copy(alpha = 0.55f))
                )
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onInteraction(); onBack() }) {
                        Icon(Icons.Filled.Close, contentDescription = "關閉播放", tint = Color.White)
                    }
                    Text(
                        text = Formatters.duration(scrubTarget?.toLong() ?: position),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                    )
                    Text(
                        text = "-" + Formatters.duration(
                            (duration - (scrubTarget?.toLong() ?: position)).coerceAtLeast(0)
                        ),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium
                    )
                    IconButton(onClick = { onInteraction(); expanded = !expanded }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "播放選單", tint = Color.White)
                    }
                }
            }
            // Left circular buttons: rotation, A/B repeat, settings.
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ControlButton(
                    icon = rotation.icon,
                    description = rotation.description,
                    active = rotation != PlayerRotation.AUTO,
                    onClick = {
                        onInteraction()
                        rotation = rotation.next()
                        activity?.requestedOrientation = rotation.orientation
                    }
                )
                ControlButton(
                    icon = Icons.Filled.Repeat,
                    description = when {
                        abStart == null -> "A/B 重複：設定 A 點"
                        abEnd == null -> "A/B 重複：設定 B 點"
                        else -> "A/B 重複：取消"
                    },
                    active = abStart != null,
                    onClick = {
                        onInteraction()
                        when {
                            abStart == null -> abStart = player.currentPosition
                            abEnd == null -> abEnd = player.currentPosition
                            else -> { abStart = null; abEnd = null }
                        }
                    }
                )
                ControlButton(
                    icon = Icons.Filled.Settings,
                    description = "播放設定",
                    active = expanded,
                    onClick = { onInteraction(); expanded = !expanded }
                )
            }
            if (expanded) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 64.dp, end = 12.dp)
                        .width(260.dp)
                        .background(Color.Black.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                        .padding(vertical = 8.dp)
                ) {
                    MenuRow("解碼器", decoderModeLabel.ifEmpty { "自動" }) {
                        onInteraction(); onCycleDecoderMode()
                    }
                    MenuRow("重複", if (repeatOne) "單曲重複" else "關閉") {
                        onInteraction()
                        repeatOne = !repeatOne
                        player.repeatMode = if (repeatOne) {
                            Player.REPEAT_MODE_ONE
                        } else {
                            Player.REPEAT_MODE_OFF
                        }
                    }
                    MenuRow("隨機播放", if (shuffle) "開啟" else "關閉") {
                        onInteraction()
                        shuffle = !shuffle
                        player.shuffleModeEnabled = shuffle
                    }
                    MenuRow("播放清單", "") {
                        onInteraction(); expanded = false; onOpenPlaylist()
                    }
                    if (onEnterPip != null) {
                        MenuRow("視窗式播放", "") {
                            onInteraction(); expanded = false; onEnterPip()
                        }
                    }
                    MenuRow("關閉", "") { onInteraction(); expanded = false }
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = TOP_BAR_HEIGHT, start = 12.dp, end = 12.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.Top
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompositionLocalProvider(
                            LocalLayoutDirection provides LayoutDirection.Ltr
                        ) {
                            ExtraControl(expanded || audioOnly) {
                                ControlButton(
                                    icon = if (muted) {
                                        Icons.AutoMirrored.Filled.VolumeOff
                                    } else {
                                        Icons.AutoMirrored.Filled.VolumeUp
                                    },
                                    description = if (muted) {
                                        stringResource(Res.string.player_unmute)
                                    } else {
                                        stringResource(Res.string.player_mute)
                                    },
                                    active = muted,
                                    onClick = {
                                        onInteraction()
                                        muted = !muted
                                        player.volume = if (muted) 0f else 1f
                                    }
                                )
                            }
                            if (onEnterPip != null) {
                                ControlButton(
                                    icon = Icons.Filled.PictureInPictureAlt,
                                    description = stringResource(
                                        Res.string.player_picture_in_picture
                                    ),
                                    onClick = {
                                        onInteraction()
                                        onEnterPip()
                                    }
                                )
                            }
                            if (!audioOnly) {
                                ControlButton(
                                    icon = Icons.Filled.Lock,
                                    description = stringResource(Res.string.player_lock_controls),
                                    onClick = {
                                        onInteraction()
                                        onLock()
                                    }
                                )
                            }
                            ExtraControl(expanded) {
                                ControlButton(
                                    icon = rotation.icon,
                                    description = rotation.description,
                                    active = rotation != PlayerRotation.AUTO,
                                    onClick = {
                                        onInteraction()
                                        rotation = rotation.next()
                                        activity?.requestedOrientation = rotation.orientation
                                    }
                                )
                            }
                            if (!audioOnly) {
                                ExtraControl(expanded) {
                                    ControlButton(
                                        icon = resizeMode.icon,
                                        description = resizeMode.description,
                                        onClick = {
                                            onInteraction()
                                            onCycleResizeMode()
                                        }
                                    )
                                }
                            }
                            ExtraControl(expanded) {
                                ControlButton(
                                    icon = Icons.Filled.SlowMotionVideo,
                                    description = stringResource(Res.string.preview_playback_speed),
                                    active = speed != 1f,
                                    onClick = {
                                        onInteraction()
                                        showSpeeds = true
                                    }
                                )
                            }
                            ExtraControl(expanded) {
                                ControlButton(
                                    icon = if (repeatOne) {
                                        Icons.Filled.RepeatOne
                                    } else {
                                        Icons.Filled.Repeat
                                    },
                                    description = if (repeatOne) stringResource(Res.string.player_repeat_off) else stringResource(
                                        Res.string.player_repeat_one
                                    ),
                                    active = repeatOne,
                                    onClick = {
                                        onInteraction()
                                        repeatOne = !repeatOne
                                        player.repeatMode = if (repeatOne) {
                                            Player.REPEAT_MODE_ONE
                                        } else {
                                            Player.REPEAT_MODE_OFF
                                        }
                                    }
                                )
                            }
                            ExtraControl(expanded || liveTranslateOn) {
                                ControlButton(
                                    icon = Icons.Filled.Translate,
                                    description = if (liveTranslateOn) {
                                        "關閉 MIMI 即時翻譯字幕"
                                    } else {
                                        "開啟 MIMI 即時翻譯字幕"
                                    },
                                    active = liveTranslateOn,
                                    onClick = {
                                        onInteraction()
                                        onToggleLiveTranslate()
                                    }
                                )
                            }
                            ExtraControl(expanded || liveTranslateOn) {
                                ControlButton(
                                    icon = Icons.Filled.History,
                                    description = "MIMI 設定與字幕歷史",
                                    onClick = {
                                        onInteraction()
                                        onOpenLiveTranslatePanel()
                                    }
                                )
                            }
                            if (!audioOnly) {
                                ExtraControl(expanded || sbsOn) {
                                    ControlButton(
                                        icon = Icons.Filled.ViewColumn,
                                        description = if (sbsOn) {
                                            "關閉 2D 轉 3D（SBS）"
                                        } else {
                                            "開啟 2D 轉 3D（SBS 左右分屏）"
                                        },
                                        active = sbsOn,
                                        onClick = {
                                            onInteraction()
                                            onToggleSbs()
                                        }
                                    )
                                }
                            }
                            if (!audioOnly && sbsOn) {
                                ControlButton(
                                    icon = Icons.Filled.Remove,
                                    description = "減少 3D 深度",
                                    onClick = {
                                        onInteraction()
                                        onAdjustSbsParallax(-1)
                                    }
                                )
                                Text(
                                    text = "3D 深度 $sbsParallaxPercent%",
                                    color = playerContentColor(),
                                    modifier = Modifier.padding(top = 14.dp)
                                )
                                ControlButton(
                                    icon = Icons.Filled.Add,
                                    description = "增加 3D 深度",
                                    onClick = {
                                        onInteraction()
                                        onAdjustSbsParallax(1)
                                    }
                                )
                            }
                            if (!audioOnly) {
                                ExtraControl(expanded) {
                                    ControlButton(
                                        icon = Icons.Filled.Memory,
                                        description = "解碼方式：$decoderModeLabel（點按切換）",
                                        onClick = {
                                            onInteraction()
                                            onCycleDecoderMode()
                                        }
                                    )
                                }
                            }
                            if (!audioOnly) {
                                ExtraControl(expanded || textTracks.isNotEmpty()) {
                                    ControlButton(
                                        icon = if (subtitlesOn) {
                                            Icons.Filled.Subtitles
                                        } else {
                                            Icons.Filled.SubtitlesOff
                                        },
                                        description = if (subtitlesOn) {
                                            stringResource(Res.string.player_hide_subtitles)
                                        } else {
                                            stringResource(Res.string.player_show_subtitles)
                                        },
                                        active = subtitlesOn,
                                        enabled = textTracks.isNotEmpty(),
                                        onClick = {
                                            onInteraction()
                                            showTextTracks = true
                                        }
                                    )
                                }
                            }
                            ExtraControl(expanded || audioTracks.size > 1) {
                                ControlButton(
                                    icon = Icons.Filled.Audiotrack,
                                    description = stringResource(Res.string.player_audio_track),
                                    enabled = audioTracks.isNotEmpty(),
                                    onClick = {
                                        onInteraction()
                                        showAudioTracks = true
                                    }
                                )
                            }
                        }
                    }
                }
                ControlButton(
                    icon = if (expanded) Icons.Filled.ChevronRight else Icons.Filled.ChevronLeft,
                    description = if (expanded) stringResource(Res.string.player_fewer_controls) else stringResource(
                        Res.string.player_more_controls
                    ),
                    onClick = {
                        onInteraction()
                        expanded = !expanded
                    }
                )
            }


            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.scrim.copy(alpha = 0f),
                                MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA)
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                if (audioOnly) {
                    TransportRow(
                        player = player,
                        playing = playing,
                        ended = ended,
                        waiting = waitingForData,
                        onInteraction = onInteraction,
                        playFocusRequester = playFocusRequester,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(bottom = 8.dp)
                    )
                }
                Slider(
                    value = scrubTarget ?: position.toFloat(),
                    onValueChange = { value ->
                        onInteraction()
                        scrubTarget = value
                    },
                    onValueChangeFinished = {
                        scrubTarget?.let { target ->
                            val millis = target.toLong()
                            position = millis
                            pendingSeek = millis
                            player.seekTo(millis)
                        }
                        scrubTarget = null
                    },
                    valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                    thumb = {
                        Box(
                            modifier = Modifier
                                .size(width = THUMB_WIDTH, height = THUMB_HEIGHT)
                                .background(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = CircleShape
                                )
                        )
                    }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = Formatters.duration(scrubTarget?.toLong() ?: position),
                        style = MaterialTheme.typography.labelLarge,
                        color = playerContentColor()
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (speed != 1f) {
                        Text(
                            text = speedLabel(speed),
                            style = MaterialTheme.typography.labelLarge,
                            color = playerSecondaryColor()
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    Text(
                        text = Formatters.duration(duration),
                        style = MaterialTheme.typography.labelLarge,
                        color = playerSecondaryColor()
                    )
                }
                if (!audioOnly) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ControlButton(
                            icon = Icons.Filled.Lock,
                            description = stringResource(Res.string.player_lock_controls),
                            onClick = { onInteraction(); onLock() }
                        )
                        ControlButton(
                            icon = Icons.Filled.SkipPrevious,
                            description = "上一首",
                            onClick = { onInteraction(); onPreviousItem() }
                        )
                        ControlButton(
                            icon = Icons.Filled.Replay10,
                            description = stringResource(Res.string.preview_back_10_seconds),
                            onClick = {
                                onInteraction()
                                player.seekTo(
                                    (player.currentPosition - SEEK_STEP_MS).coerceAtLeast(0)
                                )
                            }
                        )
                        FilledIconButton(
                            onClick = {
                                onInteraction()
                                when {
                                    ended -> { player.seekTo(0); player.play() }
                                    player.isPlaying -> player.pause()
                                    else -> player.play()
                                }
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = playerSurfaceColor().copy(alpha = TRANSPORT_ALPHA),
                                contentColor = playerContentColor()
                            ),
                            modifier = Modifier.size(64.dp).then(
                                if (playFocusRequester != null) {
                                    Modifier.focusRequester(playFocusRequester)
                                } else {
                                    Modifier
                                }
                            )
                        ) {
                            if (waitingForData) {
                                LoadingIndicator(color = LocalContentColor.current)
                            } else {
                                Icon(
                                    imageVector = when {
                                        ended -> Icons.Filled.Replay
                                        playing -> Icons.Filled.Pause
                                        else -> Icons.Filled.PlayArrow
                                    },
                                    contentDescription = when {
                                        ended -> stringResource(Res.string.player_replay)
                                        playing -> stringResource(Res.string.player_pause)
                                        else -> stringResource(Res.string.player_play)
                                    },
                                    modifier = Modifier.size(PLAY_ICON_SIZE)
                                )
                            }
                        }
                        ControlButton(
                            icon = Icons.Filled.Forward10,
                            description = stringResource(Res.string.preview_forward_10_seconds),
                            onClick = {
                                onInteraction()
                                val limit = player.duration.coerceAtLeast(0)
                                player.seekTo(
                                    (player.currentPosition + SEEK_STEP_MS).coerceAtMost(limit)
                                )
                            }
                        )
                        ControlButton(
                            icon = Icons.Filled.SkipNext,
                            description = "下一首",
                            onClick = { onInteraction(); onNextItem() }
                        )
                        ControlButton(
                            icon = Icons.Filled.Fullscreen,
                            description = resizeMode.description,
                            onClick = { onInteraction(); onCycleResizeMode() }
                        )
                    }
                }
            }
        }
      }
    }

    if (showSpeeds) {
        ModalBottomSheet(onDismissRequest = { showSpeeds = false }) {
            FocusRingHost {
                Text(
                    text = stringResource(Res.string.preview_playback_speed),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp)
                )
                SPEEDS.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = speed == option,
                                role = Role.RadioButton,
                                onClick = {
                                    speed = option
                                    player.setPlaybackSpeed(option)
                                    onInteraction()
                                }
                            )
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = speed == option, onClick = null)
                        Text(
                            text = speedLabel(option),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 16.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .height(8.dp)
                )
            }
        }
    }

    if (showAudioTracks) {
        TrackPickerSheet(
            title = stringResource(Res.string.player_audio_track),
            tracks = audioTracks,
            offLabel = null,
            offSelected = false,
            onSelectOff = {},
            onSelect = { track ->
                onInteraction()
                showAudioTracks = false
                player.trackSelectionParameters = player.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                    .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                    .setOverrideForType(
                        TrackSelectionOverride(track.group.mediaTrackGroup, track.index)
                    )
                    .setPreferredAudioLanguage(track.language.ifEmpty { null })
                    .build()
                onPreferredAudioLanguage(track.language)
            },
            onDismiss = { showAudioTracks = false }
        )
    }

    if (showTextTracks) {
        TrackPickerSheet(
            title = stringResource(Res.string.player_subtitles),
            tracks = textTracks,
            offLabel = stringResource(Res.string.player_subtitles_off),
            offSelected = !subtitlesOn,
            onSelectOff = {
                onInteraction()
                showTextTracks = false
                player.trackSelectionParameters = player.trackSelectionParameters
                    .buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .setPreferredTextLanguage(null)
                    .build()
                subtitlesOn = false
                onPreferredSubtitleLanguage("")
            },
            onSelect = { track ->
                onInteraction()
                showTextTracks = false
                player.trackSelectionParameters = player.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setOverrideForType(
                        TrackSelectionOverride(track.group.mediaTrackGroup, track.index)
                    )
                    .setPreferredTextLanguage(track.language.ifEmpty { null })
                    .build()
                subtitlesOn = true
                onPreferredSubtitleLanguage(track.language)
            },
            onDismiss = { showTextTracks = false }
        )
    }
}

@Composable
private fun MenuRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        if (value.isNotEmpty()) {
            Text(
                text = value,
                color = Color(0xFF64B5F6),
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TransportRow(
    player: Player,
    playing: Boolean,
    ended: Boolean,
    waiting: Boolean,
    onInteraction: () -> Unit,
    playFocusRequester: FocusRequester?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                onInteraction()
                player.seekTo((player.currentPosition - SEEK_STEP_MS).coerceAtLeast(0))
            },
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = playerSurfaceColor().copy(alpha = TRANSPORT_ALPHA),
                contentColor = playerContentColor()
            )
        ) {
            Icon(
                Icons.Filled.Replay10,
                contentDescription = stringResource(Res.string.preview_back_10_seconds)
            )
        }
        FilledIconButton(
            onClick = {
                onInteraction()
                when {
                    ended -> {
                        player.seekTo(0)
                        player.play()
                    }

                    player.isPlaying -> player.pause()
                    else -> player.play()
                }
            },
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = playerSurfaceColor().copy(alpha = TRANSPORT_ALPHA),
                contentColor = playerContentColor()
            ),
            modifier = Modifier
                .size(PLAY_BUTTON_SIZE)
                .then(
                    if (playFocusRequester != null) {
                        Modifier.focusRequester(playFocusRequester)
                    } else {
                        Modifier
                    }
                )
        ) {
            if (waiting) {
                LoadingIndicator(
                    color = LocalContentColor.current,
                    modifier = Modifier.size(PLAY_ICON_SIZE)
                )
            } else {
                Icon(
                    imageVector = when {
                        ended -> Icons.Filled.Replay
                        playing -> Icons.Filled.Pause
                        else -> Icons.Filled.PlayArrow
                    },
                    contentDescription = when {
                        ended -> stringResource(Res.string.player_replay)
                        playing -> stringResource(Res.string.player_pause)
                        else -> stringResource(Res.string.player_play)
                    },
                    modifier = Modifier.size(PLAY_ICON_SIZE)
                )
            }
        }
        IconButton(
            onClick = {
                onInteraction()
                val limit = player.duration.coerceAtLeast(0)
                player.seekTo((player.currentPosition + SEEK_STEP_MS).coerceAtMost(limit))
            },
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = playerSurfaceColor().copy(alpha = TRANSPORT_ALPHA),
                contentColor = playerContentColor()
            )
        ) {
            Icon(
                Icons.Filled.Forward10,
                contentDescription = stringResource(Res.string.preview_forward_10_seconds)
            )
        }
    }
}

@Composable
private fun ExtraControl(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandHorizontally(expandFrom = Alignment.End) + fadeIn(),
        exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut()
    ) {
        content()
    }
}

@Composable
private fun ControlButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    active: Boolean = false,
    enabled: Boolean = true
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(52.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (active) {
                MaterialTheme.colorScheme.primary.copy(alpha = SURFACE_ALPHA)
            } else {
                playerSurfaceColor().copy(alpha = SURFACE_ALPHA)
            },
            contentColor = playerContentColor()
        )
    ) {
        Icon(imageVector = icon, contentDescription = description)
    }
}

private val LocalOverVideo = compositionLocalOf { true }

@Composable
private fun playerSurfaceColor(): Color =
    if (LocalOverVideo.current) Color.Black else MaterialTheme.colorScheme.surface

@Composable
private fun playerContentColor(): Color =
    if (LocalOverVideo.current) Color.White else MaterialTheme.colorScheme.onSurface

@Composable
private fun playerSecondaryColor(): Color =
    if (LocalOverVideo.current) {
        Color.White.copy(alpha = SECONDARY_ALPHA)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

private fun speedLabel(speed: Float): String =
    if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private const val SEEK_STEP_MS = 10_000L
private const val PROGRESS_INTERVAL_MS = 250L
private const val SEEK_TOLERANCE_MS = 500L
private const val SCRIM_ALPHA = 0.5f
private const val SURFACE_ALPHA = 0.5f
private const val SECONDARY_ALPHA = 0.7f
private const val TRANSPORT_ALPHA = 0.7f
private val THUMB_WIDTH = 8.dp
private val THUMB_HEIGHT = 26.dp
private val PLAY_BUTTON_SIZE = 72.dp
private val PLAY_ICON_SIZE = 36.dp
private val TOP_BAR_HEIGHT = 64.dp
