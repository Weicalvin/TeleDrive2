package com.drdisagree.teledrive.presentation.preview

import android.content.Context.AUDIO_SERVICE
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.graphics.Color
import android.net.Uri
import android.util.Rational
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecDecoderException
import androidx.media3.exoplayer.mediacodec.MediaCodecRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.amr.AmrExtractor
import androidx.media3.extractor.avi.AviExtractor
import androidx.media3.extractor.flac.FlacExtractor
import androidx.media3.extractor.flv.FlvExtractor
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.ogg.OggExtractor
import androidx.media3.extractor.ts.AdtsExtractor
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.extractor.wav.WavExtractor
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.drdisagree.teledrive.core.common.SafeLog
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import com.drdisagree.teledrive.core.media.PipController
import com.drdisagree.teledrive.core.media.TelegramDataSourceFactory
import com.drdisagree.teledrive.core.translate.SegmentedTranslateClient
import com.drdisagree.teledrive.core.translate.LiveTranslateSettings
import com.drdisagree.teledrive.core.translate.LiveTranslateSettingsStore
import com.drdisagree.teledrive.core.translate.PcmTapAudioProcessor
import com.drdisagree.teledrive.core.translate.CachedCue
import com.drdisagree.teledrive.core.translate.LiveSubtitle
import com.drdisagree.teledrive.core.translate.SubtitleCacheKey
import com.drdisagree.teledrive.core.translate.SubtitleCacheStore
import com.drdisagree.teledrive.core.translate.SubtitleExport
import com.drdisagree.teledrive.core.translate.SubtitleExportFormat
import com.drdisagree.teledrive.core.translate.coversSegment
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.drdisagree.teledrive.core.media.ThumbnailModel
import com.drdisagree.teledrive.presentation.platform.rememberIsTv
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_retry
import com.drdisagree.teledrive.resources.player_unlock_controls
import android.content.Context
import android.view.LayoutInflater
import androidx.compose.runtime.key
import com.drdisagree.teledrive.R
import com.drdisagree.teledrive.presentation.components.glass.LocalLiquidGlass
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * PlayerView renders only the video; controls are Compose so they follow the theme and window
 * insets.
 */
@OptIn(UnstableApi::class)
@Composable
fun MediaPlayer(
    content: PreviewContent,
    title: String,
    fileId: String,
    dataSourceFactory: TelegramDataSourceFactory,
    isActivePage: Boolean,
    controlsVisible: Boolean = true,
    controlsHeld: Boolean = false,
    allowBackgroundPlayback: Boolean = false,
    preferredAudioLanguage: String = "",
    preferredSubtitleLanguage: String = "",
    onPreferredAudioLanguage: (String) -> Unit = {},
    onPreferredSubtitleLanguage: (String) -> Unit = {},
    onControlsVisibilityChanged: (Boolean) -> Unit = {},
    session: PlayerSession = remember { PlayerSession() },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activePage by rememberUpdatedState(isActivePage)
    val notifyControls by rememberUpdatedState(onControlsVisibilityChanged)
    val audioLanguage by rememberUpdatedState(preferredAudioLanguage)
    val subtitleLanguage by rememberUpdatedState(preferredSubtitleLanguage)

    val holder = remember(content) { mutableStateOf<ExoPlayer?>(null) }
    // Live translation (Mimi-style): tap decoded PCM in-player, no
    // MediaProjection/overlay permission, works on API 25 / Oculus Go.
    val translateStore = remember { LiveTranslateSettingsStore(context) }
    val translateSettings by translateStore.settings.collectAsStateWithLifecycle()
    val translateClient = remember { SegmentedTranslateClient() }
    val translateStatus by translateClient.status.collectAsStateWithLifecycle()
    val liveSubtitle by translateClient.subtitle.collectAsStateWithLifecycle()
    var showTranslateSettings by remember { mutableStateOf(false) }
    val tap16k = remember { PcmTapAudioProcessor(16_000) { translateClient.sendAudio(it) } }
    fun applyTranslateTaps(enabled: Boolean) {
        tap16k.tapping = enabled
    }
    DisposableEffect(Unit) { onDispose { translateClient.stop() } }

    // Subtitle cache: replaying a translated video loads cues from disk and
    // only missing time ranges are sent to the API again.
    val subtitleCache = remember { SubtitleCacheStore(context) }
    val cacheKey = SubtitleCacheKey.build(
        fileIdentity = fileId.ifBlank { title },
        targetLanguage = translateSettings.targetLanguage,
        provider = translateSettings.provider
    )
    var cachedCues by remember(cacheKey) { mutableStateOf<List<CachedCue>>(emptyList()) }
    var cacheStats by remember { mutableStateOf(0 to 0L) }
    val positionMsRef = remember { AtomicLong(0L) }
    var positionMs by remember { mutableStateOf(0L) }
    LaunchedEffect(cacheKey) {
        cachedCues = withContext(Dispatchers.IO) { subtitleCache.load(cacheKey) }
        cacheStats = withContext(Dispatchers.IO) { subtitleCache.stats() }
    }
    fun startTranslate(settings: LiveTranslateSettings) {
        // Cached cues display without an API key; only new segments need one.
        if (settings.apiKey.isBlank()) return
        applyTranslateTaps(true)
        translateClient.start(
            settings = settings.copy(enabled = true),
            positionMsProvider = { positionMsRef.get() },
            isSegmentCached = { startMs, endMs -> cachedCues.coversSegment(startMs, endMs) },
            onCue = { cue ->
                cachedCues = subtitleCache.mergeCue(cacheKey, title, cue)
            }
        )
    }
    // Settings load synchronously from SharedPreferences, so an enabled
    // state persisted from a previous session can start tapping right away.
    LaunchedEffect(Unit) {
        if (translateSettings.enabled) startTranslate(translateSettings)
    }
    var pendingExport by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val text = pendingExport
        pendingExport = null
        if (uri != null && text != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(text.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(context, "字幕檔已匯出", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "字幕檔匯出失敗", Toast.LENGTH_SHORT).show()
            }
        }
    }
    fun exportSubtitles(format: SubtitleExportFormat, bilingual: Boolean) {
        if (cachedCues.isEmpty()) return
        pendingExport = SubtitleExport.format(cachedCues, format, bilingual)
        exportLauncher.launch(
            SubtitleExport.fileName(title, translateSettings.targetLanguage, format)
        )
    }
    val player = holder.value
    LaunchedEffect(player) {
        while (player != null) {
            val current = player.currentPosition.coerceAtLeast(0)
            positionMsRef.set(current)
            positionMs = current
            delay(250)
        }
    }
    val failedDecoders = remember(content) { mutableSetOf<String>() }

    LaunchedEffect(holder, isActivePage) {
        if (!isActivePage || holder.value != null) return@LaunchedEffect
        val renderers = object : NextRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                .setAudioProcessors(arrayOf(tap16k))
                .build()
        }
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                MediaCodecSelector.DEFAULT
                    .getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
                    .filterNot { it.name in failedDecoders }
            }
        val loadControl = DefaultLoadControl.Builder()
            .setTargetBufferBytes(MAX_BUFFER_BYTES)
            .build()
        val builder = ExoPlayer.Builder(context, renderers).setLoadControl(loadControl)
        holder.value = builder.build().apply {
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setPreferredAudioLanguage(audioLanguage.ifEmpty { null })
                .setPreferredTextLanguage(subtitleLanguage.ifEmpty { null })
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subtitleLanguage.isEmpty())
                .build()
            when (content) {
                is PreviewContent.LocalMedia -> {
                    setMediaItem(
                        mediaItem(
                            uri = Uri.fromFile(File(content.path)),
                            title = title,
                            mimeType = content.mimeType
                        )
                    )
                }

                is PreviewContent.StreamedMedia -> {
                    val factory = if (content.parts.isNotEmpty()) {
                        dataSourceFactory.createParted(
                            parts = content.parts,
                            encrypted = content.encrypted
                        )
                    } else {
                        dataSourceFactory.create(content.remoteFileId)
                    }
                    // The stream URI carries the real extension and the item
                    // carries the mime type, and the matching extractor is
                    // tried first. A bare "telegram://stream" with no hint
                    // left container detection to sniffing alone, which
                    // reported PARSING_CONTAINER_UNSUPPORTED for every video
                    // whenever the first bytes were not yet readable.
                    val extension = containerExtension(title, content.mimeType)
                    val source = ProgressiveMediaSource.Factory(
                        factory,
                        extractorsFactory(extension, content.mimeType)
                    ).createMediaSource(
                        mediaItem(
                            uri = Uri.parse(
                                "telegram://stream" +
                                        (extension?.let { ".$it" } ?: "")
                            ),
                            title = title,
                            mimeType = content.mimeType
                        )
                    )
                    setMediaSource(source)
                }

                else -> Unit
            }
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(holder) {
        onDispose { holder.value?.release() }
    }

    DisposableEffect(player, isActivePage) {
        if (!isActivePage) player?.pause()
        onDispose { }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val backgroundAllowed by rememberUpdatedState(allowBackgroundPlayback)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !backgroundAllowed) {
                player?.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val audioOnly = when (content) {
        is PreviewContent.LocalMedia -> content.isAudio
        is PreviewContent.StreamedMedia -> content.isAudio
        else -> false
    }

    var interactionTick by remember { mutableIntStateOf(0) }
    var locked by remember(content) { mutableStateOf(false) }
    var lockHintVisible by remember(content) { mutableStateOf(false) }
    val visibleControls by rememberUpdatedState(controlsVisible)
    var resizeMode by session::resizeMode
    LaunchedEffect(player) { player?.setPlaybackSpeed(session.speed) }
    var playing by remember(player) { mutableStateOf(player?.isPlaying == true) }
    var sized by remember(player) { mutableStateOf((player?.videoSize?.width ?: 0) > 0) }
    var videoRatio by remember(player) {
        mutableStateOf(player?.videoSize?.toRational())
    }
    var decoderFailed by remember(player) { mutableStateOf(false) }
    var playbackFailed by remember(player) { mutableStateOf(false) }
    // Human-readable codec summary for the error overlay and log, so an
    // unplayable file says what it contains instead of showing black.
    var codecDetail by remember(player) { mutableStateOf<String?>(null) }
    var audioUnsupported by remember(player) { mutableStateOf(false) }

    DisposableEffect(player) {
        if (player == null) return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                sized = videoSize.width > 0 && videoSize.height > 0
                videoRatio = videoSize.toRational()
            }

            override fun onTracksChanged(tracks: Tracks) {
                codecDetail = tracks.codecSummary()
                SafeLog.d(TAG, "Tracks: $codecDetail")
                audioUnsupported = tracks.containsType(C.TRACK_TYPE_AUDIO) &&
                        !tracks.isTypeSupported(C.TRACK_TYPE_AUDIO, true)
                if (tracks.containsType(C.TRACK_TYPE_VIDEO) &&
                    !tracks.isTypeSupported(C.TRACK_TYPE_VIDEO, true)
                ) {
                    player.pause()
                    decoderFailed = true
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                SafeLog.w(
                    TAG,
                    "Playback error ${error.errorCodeName} tracks=$codecDetail",
                    error
                )
                if (codecDetail == null) {
                    codecDetail = error.errorCodeName
                }
                when (error.errorCode) {
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> {
                        decoderFailed = true
                    }

                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED -> {
                        val decoder = error.failedDecoderName()
                        if (decoder != null && failedDecoders.add(decoder)) {
                            player.prepare()
                        } else {
                            decoderFailed = true
                        }
                    }

                    else -> playbackFailed = true
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(controlsVisible, controlsHeld, playing, interactionTick, activePage, audioOnly) {
        if (!controlsVisible || controlsHeld || !playing || !activePage || audioOnly) {
            return@LaunchedEffect
        }
        delay(CONTROLLER_TIMEOUT_MS.milliseconds)
        notifyControls(false)
    }

    LaunchedEffect(locked, lockHintVisible) {
        if (!locked) {
            lockHintVisible = false
            return@LaunchedEffect
        }
        if (!lockHintVisible) return@LaunchedEffect
        delay(CONTROLLER_TIMEOUT_MS.milliseconds)
        lockHintVisible = false
    }

    val pipController = koinInject<PipController>()
    val inPipMode by pipController.inPipMode.collectAsStateWithLifecycle()
    val pipAvailable by pipController.available.collectAsStateWithLifecycle()

    val pipOwner = remember { Any() }
    DisposableEffect(pipController, pipOwner, videoRatio, activePage, audioOnly) {
        pipController.offerVideo(pipOwner, videoRatio.takeIf { activePage && !audioOnly })
        onDispose { pipController.offerVideo(pipOwner, null) }
    }

    val activity = LocalActivity.current
    val glass = LocalLiquidGlass.current
    DisposableEffect(activity, playing, activePage, audioOnly) {
        val window = activity?.window
        val holding = playing && activePage && !audioOnly
        if (holding) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            if (holding) window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val darkTheme = MaterialTheme.colorScheme.surface.luminance() < LIGHT_LUMINANCE
    val stageColor = when {
        audioOnly -> ComposeColor.Transparent
        darkTheme -> ComposeColor.Black
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }

    val tv = rememberIsTv()
    val stageFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    var focusPlayOnShow by remember { mutableStateOf(false) }
    LaunchedEffect(tv, isActivePage, controlsVisible, player) {
        if (!tv || !isActivePage || player == null) return@LaunchedEffect
        if (!controlsVisible) {
            runCatching { stageFocus.requestFocus() }
        } else if (focusPlayOnShow) {
            focusPlayOnShow = false
            withFrameNanos { }
            runCatching { playFocus.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(stageColor)
            .focusRequester(stageFocus)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                interactionTick++
                val current = player ?: return@onPreviewKeyEvent false
                val action = RemoteKeys.playerAction(
                    event.nativeKeyEvent.keyCode,
                    controlsVisible = visibleControls || locked
                ) ?: return@onPreviewKeyEvent false
                when (action) {
                    RemoteAction.TOGGLE_PLAY -> {
                        if (current.isPlaying) current.pause() else current.play()
                        if (!visibleControls && !locked) {
                            focusPlayOnShow = true
                            notifyControls(true)
                        }
                    }

                    RemoteAction.PLAY -> current.play()
                    RemoteAction.PAUSE -> current.pause()
                    RemoteAction.SEEK_BACK -> current.seekTo(
                        (current.currentPosition - SEEK_STEP_MS).coerceAtLeast(0)
                    )

                    RemoteAction.SEEK_FORWARD -> current.seekTo(
                        (current.currentPosition + SEEK_STEP_MS)
                            .coerceAtMost(current.duration.coerceAtLeast(0))
                    )

                    RemoteAction.SHOW_CONTROLS -> {
                        focusPlayOnShow = true
                        notifyControls(true)
                    }

                    RemoteAction.VOLUME_UP -> adjustVolume(context, AudioManager.ADJUST_RAISE)
                    RemoteAction.VOLUME_DOWN -> adjustVolume(context, AudioManager.ADJUST_LOWER)
                }
                true
            }
            .focusable()
    ) {
        if (audioOnly && player != null) {
            AudioStage(
                player = player,
                fallbackTitle = title,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        if (!audioOnly && player != null) {
            key(glass) {
                AndroidView(
                    factory = { viewContext ->
                        createPlayerView(viewContext, glass).apply {
                            useController = false
                            this.player = player
                            setBackgroundColor(Color.TRANSPARENT)
                            setShutterBackgroundColor(Color.TRANSPARENT)
                        }
                    },
                    update = { view ->
                        view.player = player
                        view.resizeMode = when (resizeMode) {
                            PlayerResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            PlayerResizeMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            PlayerResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        if (!audioOnly && !sized) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(stageColor)
            ) {
                AsyncImage(
                    model = ThumbnailModel(fileId),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        if (decoderFailed || playbackFailed) {
            Column(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f))
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    // Traditional Chinese directly, like the audio banner
                    // below: there is no zh-rTW string table, so the
                    // resource fell back to Simplified Chinese.
                    text = if (decoderFailed) {
                        "此裝置無法解碼此影片，請下載後用其他應用程式播放。"
                    } else {
                        "播放失敗，請稍後再試。"
                    },
                    modifier = Modifier.padding(top = 16.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = formatDetail(content, title, codecDetail),
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (playbackFailed && player != null) {
                    Button(
                        onClick = {
                            playbackFailed = false
                            player.prepare()
                            player.play()
                        },
                        modifier = Modifier.padding(top = 20.dp),
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Text(stringResource(Res.string.common_retry))
                    }
                }
            }
        }
        if (audioUnsupported && !decoderFailed && !playbackFailed) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp, start = 24.dp, end = 24.dp)
            ) {
                Text(
                    text = "此影片的音訊編碼不受支援，將無聲播放" +
                            (codecDetail?.let { "\n$it" } ?: ""),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
        // BACK first hides the controls; a second BACK leaves the player.
        BackHandler(enabled = controlsVisible && !locked && !inPipMode) {
            notifyControls(false)
        }
        val cachedCueNow = cachedCues.firstOrNull {
            positionMs >= it.startMs && positionMs <= it.endMs + 1_500
        }
        val displaySubtitle = cachedCueNow?.let {
            LiveSubtitle(it.sourceText, it.translatedText, isFinal = true)
        } ?: liveSubtitle
        if (translateSettings.enabled && !inPipMode) {
            LiveTranslateOverlay(
                subtitle = displaySubtitle,
                status = translateStatus,
                showSourceText = translateSettings.showSourceText,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    // Sit above the seek bar while controls are shown.
                    .padding(bottom = if (controlsVisible) 108.dp else 36.dp)
            )
        }
        if (showTranslateSettings) {
            LiveTranslateSettingsDialog(
                settings = translateSettings,
                cachedCueCount = cachedCues.size,
                cacheVideoCount = cacheStats.first,
                cacheSizeBytes = cacheStats.second,
                onExportSubtitles = { format, bilingual ->
                    exportSubtitles(format, bilingual)
                },
                onClearCurrentCache = {
                    subtitleCache.clear(cacheKey)
                    cachedCues = emptyList()
                    cacheStats = subtitleCache.stats()
                },
                onClearAllCache = {
                    subtitleCache.clearAll()
                    cachedCues = emptyList()
                    cacheStats = subtitleCache.stats()
                },
                onDismiss = { showTranslateSettings = false },
                onSave = { saved ->
                    translateStore.update { saved.copy(enabled = saved.apiKey.isNotBlank()) }
                    showTranslateSettings = false
                    if (saved.apiKey.isNotBlank()) {
                        startTranslate(saved)
                    }
                }
            )
        }
        if (!inPipMode) {
            PlayerGestureArea(
                onTap = {
                    if (locked) {
                        lockHintVisible = !lockHintVisible
                    } else {
                        notifyControls(!visibleControls)
                    }
                },
                onAdjustStart = { if (visibleControls) notifyControls(false) },
                dragEnabled = !locked && !audioOnly,
                chromeVisible = controlsVisible,
                modifier = Modifier.matchParentSize()
            )
        }
        if (player != null) {
            PlayerControls(
                player = player,
                session = session,
                visible = controlsVisible &&
                        !locked &&
                        !inPipMode &&
                        !decoderFailed &&
                        !playbackFailed,
                audioOnly = audioOnly,
                resizeMode = resizeMode,
                onCycleResizeMode = { resizeMode = resizeMode.next() },
                onInteraction = { interactionTick++ },
                onEnterPip = activity
                    ?.takeIf { pipAvailable }
                    ?.let { host -> { pipController.enter(host) } },
                onLock = {
                    locked = true
                    lockHintVisible = true
                    notifyControls(false)
                },
                liveTranslateOn = translateSettings.enabled,
                onToggleLiveTranslate = {
                    if (translateSettings.enabled) {
                        translateStore.update { it.copy(enabled = false) }
                        applyTranslateTaps(false)
                        translateClient.stop()
                    } else if (translateSettings.apiKey.isBlank() && cachedCues.isEmpty()) {
                        showTranslateSettings = true
                    } else {
                        translateStore.update { it.copy(enabled = true) }
                        startTranslate(translateSettings)
                    }
                },
                onPreferredAudioLanguage = onPreferredAudioLanguage,
                onPreferredSubtitleLanguage = onPreferredSubtitleLanguage,
                playFocusRequester = playFocus
            )
        }
        if (locked) {
            AnimatedVisibility(
                visible = lockHintVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .navigationBarsPadding()
                    .padding(start = 24.dp)
            ) {
                FilledIconButton(
                    onClick = {
                        locked = false
                        lockHintVisible = false
                        notifyControls(true)
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = ComposeColor.Black.copy(alpha = LOCK_ALPHA),
                        contentColor = ComposeColor.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.LockOpen,
                        contentDescription = stringResource(Res.string.player_unlock_controls)
                    )
                }
            }
        }
    }
}

/** Embedded cover art is used when present, with the track tags falling back to the file name. */
@Composable
private fun AudioStage(player: Player, fallbackTitle: String, modifier: Modifier = Modifier) {
    var metadata by remember(player) { mutableStateOf(player.mediaMetadata) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                metadata = mediaMetadata
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    val artwork = remember(metadata) {
        metadata.artworkData?.let { bytes ->
            runCatching {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            modifier = Modifier.size(ARTWORK_SIZE)
        ) {
            if (artwork != null) {
                Image(
                    bitmap = artwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(AUDIO_ICON_SIZE)
                    )
                }
            }
        }
        Text(
            text = metadata.title?.toString() ?: fallbackTitle,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 24.dp)
        )
        metadata.artist?.toString()?.let { artist ->
            Text(
                text = artist,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        metadata.albumTitle?.toString()?.let { album ->
            Text(
                text = album,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

private fun VideoSize.toRational(): Rational? =
    if (width > 0 && height > 0) Rational(width, height) else null

private const val TAG = "MediaPlayer"
private const val CONTROLLER_TIMEOUT_MS = 3_000L
private const val SEEK_STEP_MS = 10_000L
private const val MAX_BUFFER_BYTES = 32 * 1024 * 1024
private const val LOCK_ALPHA = 0.7f
private const val LIGHT_LUMINANCE = 0.5f

private val AUDIO_ICON_SIZE = 96.dp

private val ARTWORK_SIZE = 260.dp

@OptIn(UnstableApi::class)
private fun PlaybackException.failedDecoderName(): String? =
    generateSequence<Throwable>(this) { it.cause }
        .firstNotNullOfOrNull { cause ->
            when (cause) {
                is MediaCodecRenderer.DecoderInitializationException -> cause.codecInfo?.name
                is MediaCodecDecoderException -> cause.codecInfo?.name
                else -> null
            }
        }

private fun adjustVolume(context: Context, direction: Int) {
    val audio = context.getSystemService(AUDIO_SERVICE) as? AudioManager ?: return
    audio.adjustStreamVolume(
        AudioManager.STREAM_MUSIC,
        direction,
        AudioManager.FLAG_SHOW_UI
    )
}

/** e.g. "video/hevc 1920x1080 · audio/vnd.dts 6ch" for diagnostics. */
@OptIn(UnstableApi::class)
private fun Tracks.codecSummary(): String? {
    val parts = groups.mapNotNull { group ->
        val format = (0 until group.length)
            .firstOrNull { group.isTrackSupported(it) }
            ?.let { group.getTrackFormat(it) }
            ?: if (group.length > 0) group.getTrackFormat(0) else null
            ?: return@mapNotNull null
        buildString {
            append(format.sampleMimeType ?: format.codecs ?: "unknown")
            format.codecs?.takeIf { it != format.sampleMimeType }?.let { append(" ($it)") }
            if (format.width > 0 && format.height > 0) {
                append(" ${format.width}x${format.height}")
            }
            if (format.channelCount > 0) append(" ${format.channelCount}ch")
            if (format.sampleRate > 0) append(" ${format.sampleRate}Hz")
        }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}


/** Container extension from the file name, falling back to the mime type. */
private fun containerExtension(title: String, mimeType: String): String? {
    val fromName = title.substringAfterLast('.', "")
        .lowercase()
        .takeIf { it.length in 2..5 && it.all { c -> c.isLetterOrDigit() } }
    if (fromName != null) return fromName
    return when (mimeType.substringBefore(';').trim().lowercase()) {
        "video/mp4", "video/x-m4v" -> "mp4"
        "video/quicktime" -> "mov"
        "video/x-matroska" -> "mkv"
        "video/webm", "audio/webm" -> "webm"
        "video/x-msvideo", "video/avi" -> "avi"
        "video/mp2t" -> "ts"
        "video/x-flv" -> "flv"
        "video/3gpp" -> "3gp"
        "audio/mpeg" -> "mp3"
        "audio/flac", "audio/x-flac" -> "flac"
        "audio/ogg", "video/ogg" -> "ogg"
        "audio/wav", "audio/x-wav" -> "wav"
        "audio/aac", "audio/x-aac" -> "aac"
        "audio/mp4", "audio/x-m4a" -> "m4a"
        "audio/amr" -> "amr"
        else -> null
    }
}

private fun mediaItem(uri: Uri, title: String, mimeType: String): MediaItem =
    MediaItem.Builder()
        .setUri(uri)
        .setMimeType(mimeType.substringBefore(';').trim().ifBlank { null })
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
        .build()

/**
 * The extractor matching the known container goes first; the default set
 * stays behind it so a mislabelled file can still be sniffed correctly.
 */
@OptIn(UnstableApi::class)
private fun extractorsFactory(extension: String?, mimeType: String): ExtractorsFactory {
    val preferred: (() -> Extractor)? = when (extension) {
        "mp4", "m4v", "mov", "3gp", "3gpp", "m4a", "m4b" -> ({ Mp4Extractor() })
        "mkv", "webm", "mka" -> ({ MatroskaExtractor() })
        "avi" -> ({ AviExtractor() })
        "ts", "mts", "m2ts" -> ({ TsExtractor() })
        "flv" -> ({ FlvExtractor() })
        "mp3" -> ({ Mp3Extractor() })
        "flac" -> ({ FlacExtractor() })
        "ogg", "oga", "opus" -> ({ OggExtractor() })
        "wav" -> ({ WavExtractor() })
        "aac" -> ({ AdtsExtractor() })
        "amr" -> ({ AmrExtractor() })
        else -> when (mimeType.substringBefore(';').trim().lowercase()) {
            "video/mp4", "video/quicktime", "video/3gpp", "audio/mp4" -> ({ Mp4Extractor() })
            "video/x-matroska", "video/webm", "audio/webm" -> ({ MatroskaExtractor() })
            else -> null
        }
    }
    val defaults = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)
    return ExtractorsFactory { uri, headers ->
        val all = defaults.createExtractors(uri, headers)
        val first = preferred?.invoke() ?: return@ExtractorsFactory all
        arrayOf(first) + all.filterNot { it.javaClass == first.javaClass }
    }
}

/** e.g. "格式：.mkv · video/x-matroska · video/hevc 1920x1080". */
private fun formatDetail(
    content: PreviewContent,
    title: String,
    codecDetail: String?
): String {
    val mimeType = when (content) {
        is PreviewContent.LocalMedia -> content.mimeType
        is PreviewContent.StreamedMedia -> content.mimeType
        else -> ""
    }
    val parts = listOfNotNull(
        containerExtension(title, mimeType)?.let { ".$it" },
        mimeType.ifBlank { null },
        codecDetail
    )
    return if (parts.isEmpty()) "格式：未知" else "格式：" + parts.joinToString(" · ")
}

private fun createPlayerView(context: Context, textureSurface: Boolean): PlayerView =
    if (textureSurface) {
        LayoutInflater.from(context).inflate(R.layout.texture_player_view, null) as PlayerView
    } else {
        PlayerView(context)
    }
