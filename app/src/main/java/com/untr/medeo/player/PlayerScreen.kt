package com.untr.medeo.player

import android.app.Activity
import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import com.untr.medeo.ui.components.EpisodePicker
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.untr.medeo.data.model.VodDetail
import com.untr.medeo.data.net.NETWORK_CONNECT_TIMEOUT_MS
import com.untr.medeo.data.net.NETWORK_READ_TIMEOUT_MS
import com.untr.medeo.data.net.NETWORK_WRITE_TIMEOUT_MS
import com.untr.medeo.data.net.NetworkSnapshot
import com.untr.medeo.ui.adaptive.MedeoWindowClass
import com.untr.medeo.ui.adaptive.WideLayoutMinWidthDp
import com.untr.medeo.ui.adaptive.rememberMedeoWindowClass
import com.untr.medeo.ui.adaptive.requestInteractiveRefreshRate
import com.untr.medeo.ui.components.InstantTabItem
import com.untr.medeo.ui.components.InstantTabRow
import com.untr.medeo.ui.components.LoadingState
import com.untr.medeo.ui.components.MessageState
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val LONG_PRESS_SPEED = 2f
private val PlayerAccent = Color(0xFFD4F298)

@UnstableApi
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    windowClass: MedeoWindowClass = rememberMedeoWindowClass(),
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val state = viewModel.uiState
    val episode = state.episode(viewModel.detailIndex, viewModel.playSourceIndex, viewModel.episodeIndex)

    when {
        state.loading -> LoadingState("正在加载播放信息", modifier)
        state.error != null -> MessageState(state.error, modifier)
        episode == null -> MessageState("当前集数不可播放", modifier)
        else -> PlayerContent(
            viewModel = viewModel,
            episodeUrl = episode.url,
            autoPlayBlocked = state.wifiOnlyPlay && !state.networkSnapshot.wifiLike,
            onBack = onBack,
            windowClass = windowClass,
            modifier = modifier
        )
    }
}

@UnstableApi
@SuppressLint("SourceLockedOrientationActivity")
@Composable
private fun PlayerContent(
    viewModel: PlayerViewModel,
    episodeUrl: String,
    autoPlayBlocked: Boolean,
    onBack: () -> Unit,
    windowClass: MedeoWindowClass,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = context.findActivity()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val supportsWideLayoutInPortrait = configuration.smallestScreenWidthDp >= WideLayoutMinWidthDp
    val details = viewModel.uiState.details
    val detail = viewModel.uiState.detail(viewModel.detailIndex)
    val playSource = viewModel.uiState.playSource(viewModel.detailIndex, viewModel.playSourceIndex)
    val episode = viewModel.uiState.episode(viewModel.detailIndex, viewModel.playSourceIndex, viewModel.episodeIndex)

    val selectionKey = Triple(detail?.item?.key, viewModel.playSourceIndex, viewModel.episodeIndex)

    var playbackError by remember(selectionKey, episodeUrl) { mutableStateOf<String?>(null) }
    var resumeApplied by remember(selectionKey, episodeUrl) { mutableStateOf(false) }
    var isPlaying by remember(selectionKey, episodeUrl) { mutableStateOf(false) }
    var playbackState by remember(selectionKey, episodeUrl) { mutableIntStateOf(Player.STATE_IDLE) }
    var monitorMode by rememberSaveable { mutableStateOf(MonitorMode.Off) }
    var playbackSpeed by remember(selectionKey, episodeUrl) { mutableFloatStateOf(viewModel.preferredSpeed) }
    var currentPosition by remember(selectionKey, episodeUrl) { mutableLongStateOf(0L) }
    var duration by remember(selectionKey, episodeUrl) { mutableLongStateOf(0L) }
    var bufferedPosition by remember(selectionKey, episodeUrl) { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsLocked by remember { mutableStateOf(false) }
    var drawerVisible by remember { mutableStateOf(false) }
    var immersiveRequested by rememberSaveable { mutableStateOf(false) }
    var speedMenuExpanded by remember { mutableStateOf(false) }
    var gestureMessage by remember { mutableStateOf<String?>(null) }
    var autoPlayNoticeVisible by remember(selectionKey, episodeUrl, autoPlayBlocked) { mutableStateOf(autoPlayBlocked) }
    var playbackEndHandled by remember(selectionKey, episodeUrl) { mutableStateOf(false) }
    var longPressBoosting by remember { mutableStateOf(false) }
    var resizeMode by rememberSaveable { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var brightnessLevel by remember(activity) {
        mutableFloatStateOf(activity?.currentScreenBrightness() ?: 0.5f)
    }
    var volumeLevel by remember(context) { mutableFloatStateOf(context.currentMusicVolumeFraction()) }
    val resizeOption = resizeOptions.first { it.mode == resizeMode }
    val title = detail?.item?.name.orEmpty()
    val sourceLabel = detail?.item?.sourceName.orEmpty()
    val subtitle = listOfNotNull(
        sourceLabel.takeIf { it.isNotBlank() },
        episode?.name?.takeIf { it.isNotBlank() }
    ).joinToString(" / ")
    val useFullscreen = immersiveRequested || (isLandscape && !supportsWideLayoutInPortrait)
    val useTheaterLayout = windowClass.usesWideLayout && !useFullscreen
    val currentDetailIndex = viewModel.detailIndex
    val diagnosticSourceId = detail?.item?.sourceId.orEmpty()
    val diagnosticLineIndex = viewModel.playSourceIndex
    val diagnosticEpisodeIndex = viewModel.episodeIndex
    val playbackStartedAt = remember(selectionKey, episodeUrl) { SystemClock.elapsedRealtime() }

    val meter = remember(selectionKey, episodeUrl, autoPlayBlocked) {
        PlaybackMeter(
            androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.getSingletonInstance(context),
            viewModel::currentNetworkSnapshot
        )
    }
    val player = remember(selectionKey, episodeUrl, autoPlayBlocked) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                30_000,
                90_000,
                1_500,
                5_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        ExoPlayer.Builder(context)
            .setBandwidthMeter(meter)
            .setMediaSourceFactory(viewModel.mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)
            .build()
            .apply {
                setPlaybackSpeed(viewModel.preferredSpeed)
                setMediaItem(MediaItem.fromUri(episodeUrl))
                prepare()
                playWhenReady = !autoPlayBlocked
            }
    }
    var trackDialogVisible by remember(player) { mutableStateOf(false) }
    var audioTrackOptions by remember(player) { mutableStateOf<List<PlayerTrackOption>>(emptyList()) }
    var subtitleTrackOptions by remember(player) { mutableStateOf<List<PlayerTrackOption>>(emptyList()) }
    var selectedAudioTrackId by remember(player) { mutableStateOf(AUTOMATIC_TRACK_ID) }
    var selectedSubtitleTrackId by remember(player) { mutableStateOf(SUBTITLES_OFF_TRACK_ID) }
    var preferredAudioLanguage by remember { mutableStateOf<String?>(null) }
    var preferredSubtitleLanguage by remember { mutableStateOf<String?>(null) }
    var subtitlesPreferred by remember { mutableStateOf(false) }
    var trackPreferencesApplied by remember(player) { mutableStateOf(false) }
    val trackMenuAvailable = audioTrackOptions.size > 1 || subtitleTrackOptions.isNotEmpty()

    fun logPlaybackDiagnostic(
        event: String,
        extraFields: Map<String, Any?> = emptyMap()
    ) {
        if (!viewModel.isDiagnosticLoggingEnabled()) return
        val network = viewModel.currentNetworkSnapshot()
        val fields = linkedMapOf<String, Any?>(
            "source_id" to diagnosticSourceId,
            "line_index" to diagnosticLineIndex,
            "episode_index" to diagnosticEpisodeIndex,
            "elapsed_ms" to (SystemClock.elapsedRealtime() - playbackStartedAt),
            "playback_state" to player.playbackState.diagnosticName(),
            "play_when_ready" to player.playWhenReady,
            "is_playing" to player.isPlaying,
            "position_ms" to player.currentPosition.coerceAtLeast(0L),
            "buffered_position_ms" to player.bufferedPosition.coerceAtLeast(0L),
            "duration_ms" to (player.duration.takeIf { it.isFiniteDuration() } ?: 0L),
            "network" to network.diagnosticName()
        )
        fields.putAll(extraFields)
        viewModel.logDiagnostic(event, fields)
    }

    fun isCurrentSelection(): Boolean =
        viewModel.detailIndex == currentDetailIndex &&
            viewModel.playSourceIndex == diagnosticLineIndex &&
            viewModel.episodeIndex == diagnosticEpisodeIndex

    fun saveProgress() {
        // A disposed player's callback must never write its position onto the new selection.
        if (isCurrentSelection()) viewModel.saveProgress(player.currentPosition, player.duration)
    }

    fun selectAudioTrack(option: PlayerTrackOption?) {
        selectedAudioTrackId = option?.id ?: AUTOMATIC_TRACK_ID
        preferredAudioLanguage = option?.language.normalizedLanguageTag()
        val builder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
        option?.let {
            builder.setOverrideForType(TrackSelectionOverride(it.mediaTrackGroup, it.trackIndex))
        }
        player.trackSelectionParameters = builder.build()
    }

    fun selectSubtitleTrack(option: PlayerTrackOption?) {
        selectedSubtitleTrackId = option?.id ?: SUBTITLES_OFF_TRACK_ID
        subtitlesPreferred = option != null
        preferredSubtitleLanguage = option?.language.normalizedLanguageTag()
        val builder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, option == null)
        option?.let {
            builder.setOverrideForType(TrackSelectionOverride(it.mediaTrackGroup, it.trackIndex))
        }
        player.trackSelectionParameters = builder.build()
    }

    fun updateTrackOptions(tracks: Tracks) {
        val catalog = tracks.toPlayerTrackCatalog()
        audioTrackOptions = catalog.audio
        subtitleTrackOptions = catalog.subtitles
        if (trackPreferencesApplied || tracks.isEmpty) return

        trackPreferencesApplied = true
        val audioMatch = findMatchingTrackLanguage(
            preferredAudioLanguage,
            catalog.audio.map { it.language }
        )?.let(catalog.audio::get)
        val subtitleMatch = if (subtitlesPreferred) {
            findMatchingTrackLanguage(
                preferredSubtitleLanguage,
                catalog.subtitles.map { it.language }
            )?.let(catalog.subtitles::get)
        } else {
            null
        }
        selectAudioTrack(audioMatch)
        selectSubtitleTrack(subtitleMatch)
    }

    fun retryPlayback() {
        logPlaybackDiagnostic("playback_retry")
        playbackError = null
        player.stop()
        player.clearMediaItems()
        player.setMediaItem(MediaItem.fromUri(episodeUrl), currentPosition.coerceAtLeast(0L))
        player.prepare()
        player.playWhenReady = true
        controlsVisible = true
    }

    fun togglePlayback() {
        if (player.isPlaying) {
            player.pause()
        } else {
            autoPlayNoticeVisible = false
            player.play()
        }
    }

    fun switchToNextLine() {
        logPlaybackDiagnostic("playback_next_line")
        saveProgress()
        viewModel.nextSourceOrLine()
        controlsVisible = true
    }

    fun exitFullscreen() {
        immersiveRequested = false
        activity?.requestedOrientation = if (supportsWideLayoutInPortrait) {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }
    }

    BackHandler(enabled = controlsLocked || drawerVisible || trackDialogVisible || useFullscreen) {
        when {
            controlsLocked -> {
                controlsLocked = false
                controlsVisible = true
            }
            drawerVisible -> drawerVisible = false
            trackDialogVisible -> trackDialogVisible = false
            else -> exitFullscreen()
        }
    }

    LaunchedEffect(activity, useFullscreen) {
        if (activity != null) {
            if (useFullscreen) {
                activity.enterImmersive()
            } else {
                activity.exitImmersive()
            }
        }
    }

    DisposableEffect(activity) {
        val originalBrightness = activity?.window?.attributes?.screenBrightness
        onDispose {
            activity?.exitImmersive()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (activity != null && originalBrightness != null) {
                val attributes = activity.window.attributes
                attributes.screenBrightness = originalBrightness
                activity.window.attributes = attributes
            }
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                logPlaybackDiagnostic("playback_backgrounded")
                saveProgress()
                player.pause()
                controlsVisible = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(player, viewModel.savedProgressByKey, viewModel.detailIndex, episodeUrl) {
        if (!resumeApplied) {
            val resumePositionMs = viewModel.resumePositionForCurrentEpisode()
            if (resumePositionMs > 1000L) {
                player.seekTo(resumePositionMs)
                resumeApplied = true
            }
        }
    }

    LaunchedEffect(player, episodeUrl) {
        while (true) {
            currentPosition = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.takeIf { it.isFiniteDuration() } ?: 0L
            bufferedPosition = player.bufferedPosition.coerceAtLeast(0L)
            delay(500)
        }
    }

    LaunchedEffect(player, episodeUrl) {
        while (true) {
            delay(5000)
            saveProgress()
        }
    }

    LaunchedEffect(
        controlsVisible,
        controlsLocked,
        drawerVisible,
        trackDialogVisible,
        speedMenuExpanded,
        isPlaying,
        playbackError
    ) {
        if (
            controlsVisible &&
            !controlsLocked &&
            !drawerVisible &&
            !trackDialogVisible &&
            !speedMenuExpanded &&
            isPlaying &&
            playbackError == null
        ) {
            delay(3500)
            controlsVisible = false
        }
    }

    LaunchedEffect(gestureMessage, longPressBoosting) {
        if (gestureMessage != null && !longPressBoosting) {
            delay(900)
            gestureMessage = null
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlayingValue: Boolean) {
                isPlaying = isPlayingValue
                logPlaybackDiagnostic(
                    event = "is_playing_changed",
                    extraFields = mapOf("value" to isPlayingValue)
                )
            }

            override fun onPlaybackStateChanged(playbackStateValue: Int) {
                playbackState = playbackStateValue
                logPlaybackDiagnostic(
                    event = "playback_state_changed",
                    extraFields = mapOf("value" to playbackStateValue.diagnosticName())
                )
                if (
                    playbackStateValue == Player.STATE_ENDED &&
                    isCurrentSelection() &&
                    !playbackEndHandled &&
                    viewModel.uiState.hasNextEpisode(
                        viewModel.detailIndex,
                        viewModel.playSourceIndex,
                        viewModel.episodeIndex
                    )
                ) {
                    playbackEndHandled = true
                    saveProgress()
                    playbackError = null
                    viewModel.nextEpisode()
                    controlsVisible = true
                }
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                playbackSpeed = playbackParameters.speed
            }

            override fun onTracksChanged(tracks: Tracks) {
                updateTrackOptions(tracks)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                logPlaybackDiagnostic(
                    event = "play_when_ready_changed",
                    extraFields = mapOf(
                        "value" to playWhenReady,
                        "reason" to reason.diagnosticPlayWhenReadyReason()
                    )
                )
                if (shouldFlushForPlayWhenReadyChange(playWhenReady, reason)) {
                    saveProgress()
                    controlsVisible = true
                }
            }

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                logPlaybackDiagnostic(
                    event = "playback_suppression_changed",
                    extraFields = mapOf("reason" to playbackSuppressionReason)
                )
                if (shouldPauseForPlaybackSuppression(playbackSuppressionReason)) {
                    saveProgress()
                    player.pause()
                    controlsVisible = true
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                logPlaybackDiagnostic(
                    event = "playback_error",
                    extraFields = mapOf(
                        "error_code" to error.errorCodeName,
                        "cause_chain" to error.diagnosticCauseChain(),
                        "http_status" to error.diagnosticHttpStatus()
                    )
                )
                playbackError = error.toUserMessage()
                controlsVisible = true
            }
        }
        player.addListener(listener)
        isPlaying = player.isPlaying
        playbackState = player.playbackState
        playbackSpeed = player.playbackParameters.speed
        updateTrackOptions(player.currentTracks)
        logPlaybackDiagnostic(
            event = "playback_session_started",
            extraFields = mapOf(
                "connect_timeout_ms" to NETWORK_CONNECT_TIMEOUT_MS,
                "read_timeout_ms" to NETWORK_READ_TIMEOUT_MS,
                "write_timeout_ms" to NETWORK_WRITE_TIMEOUT_MS
            )
        )
        onDispose {
            logPlaybackDiagnostic("playback_session_stopped")
            saveProgress()
            player.removeListener(listener)
            player.release()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (useFullscreen) Color.Black else MaterialTheme.colorScheme.background)
    ) {
        if (useFullscreen) {
            PlayerSurface(
                player = player,
                meter = meter,
                monitorMode = monitorMode,
                onMonitorChange = { monitorMode = it },
                title = title,
                subtitle = subtitle,
                playbackError = playbackError,
                playbackNotice = if (autoPlayNoticeVisible) "当前非 Wi-Fi，已暂停自动播放" else null,
                isPlaying = isPlaying,
                playbackState = playbackState,
                playbackSpeed = playbackSpeed,
                currentPosition = currentPosition,
                duration = duration,
                bufferedPosition = bufferedPosition,
                controlsVisible = controlsVisible,
                controlsLocked = controlsLocked,
                speedMenuExpanded = speedMenuExpanded,
                trackMenuAvailable = trackMenuAvailable,
                resizeMode = resizeMode,
                resizeLabel = resizeOption.label,
                gestureMessage = gestureMessage,
                isLandscape = true,
                onToggleControls = { controlsVisible = !controlsVisible },
                onTogglePlay = ::togglePlayback,
                onSeekTo = { player.seekTo(it) },
                onBack = {
                    saveProgress()
                    exitFullscreen()
                },
                onRotate = ::exitFullscreen,
                onPrevious = {
                    saveProgress()
                    playbackError = null
                    viewModel.previousEpisode()
                },
                onNext = {
                    saveProgress()
                    playbackError = null
                    viewModel.nextEpisode()
                },
                onRetry = ::retryPlayback,
                onNextLine = if (viewModel.hasAlternativeSource()) ::switchToNextLine else null,
                onShowEpisodes = { drawerVisible = true },
                onShowTracks = {
                    speedMenuExpanded = false
                    trackDialogVisible = true
                },
                onToggleLock = {
                    val nextLocked = !controlsLocked
                    controlsLocked = nextLocked
                    controlsVisible = !nextLocked
                },
                onCycleResize = { resizeMode = resizeOptions.nextAfter(resizeMode).mode },
                onSpeedMenuExpandedChange = { speedMenuExpanded = it },
                onSelectSpeed = {
                    viewModel.selectSpeed(it)
                    player.setPlaybackSpeed(it)
                    speedMenuExpanded = false
                    controlsVisible = true
                },
                onBrightnessDelta = { delta ->
                    brightnessLevel = (brightnessLevel + delta).coerceIn(0.05f, 1f)
                    activity?.setScreenBrightness(brightnessLevel)
                    gestureMessage = "亮度 ${(brightnessLevel * 100).roundToInt()}%"
                },
                onVolumeDelta = { delta ->
                    volumeLevel = (volumeLevel + delta).coerceIn(0f, 1f)
                    context.setMusicVolumeFraction(volumeLevel)
                    gestureMessage = "音量 ${(volumeLevel * 100).roundToInt()}%"
                },
                onLongPressBoost = { active, originalSpeed ->
                    longPressBoosting = active
                    if (active) {
                        player.setPlaybackSpeed(maxOf(LONG_PRESS_SPEED, originalSpeed))
                        gestureMessage = formatSpeed(maxOf(LONG_PRESS_SPEED, originalSpeed))
                    } else {
                        player.setPlaybackSpeed(originalSpeed)
                        gestureMessage = null
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else if (useTheaterLayout) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.Center
                ) {
                    PlayerSurface(
                        player = player,
                        meter = meter,
                        monitorMode = monitorMode,
                        onMonitorChange = { monitorMode = it },
                        title = title,
                        subtitle = subtitle,
                        playbackError = playbackError,
                        playbackNotice = if (autoPlayNoticeVisible) "当前非 Wi-Fi，已暂停自动播放" else null,
                        isPlaying = isPlaying,
                        playbackState = playbackState,
                        playbackSpeed = playbackSpeed,
                        currentPosition = currentPosition,
                        duration = duration,
                        bufferedPosition = bufferedPosition,
                        controlsVisible = controlsVisible,
                        controlsLocked = controlsLocked,
                        speedMenuExpanded = speedMenuExpanded,
                        trackMenuAvailable = trackMenuAvailable,
                        resizeMode = resizeMode,
                        resizeLabel = resizeOption.label,
                        gestureMessage = gestureMessage,
                        isLandscape = false,
                        onToggleControls = { controlsVisible = !controlsVisible },
                        onTogglePlay = ::togglePlayback,
                        onSeekTo = { player.seekTo(it) },
                        onBack = {
                            saveProgress()
                            onBack()
                        },
                        onRotate = {
                            immersiveRequested = true
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        },
                        onPrevious = {
                            saveProgress()
                            playbackError = null
                            viewModel.previousEpisode()
                        },
                        onNext = {
                            saveProgress()
                            playbackError = null
                            viewModel.nextEpisode()
                        },
                        onRetry = ::retryPlayback,
                        onNextLine = if (viewModel.hasAlternativeSource()) ::switchToNextLine else null,
                        onShowEpisodes = { drawerVisible = true },
                        onShowTracks = {
                            speedMenuExpanded = false
                            trackDialogVisible = true
                        },
                        onToggleLock = {
                            val nextLocked = !controlsLocked
                            controlsLocked = nextLocked
                            controlsVisible = !nextLocked
                        },
                        onCycleResize = { resizeMode = resizeOptions.nextAfter(resizeMode).mode },
                        onSpeedMenuExpandedChange = { speedMenuExpanded = it },
                        onSelectSpeed = {
                            viewModel.selectSpeed(it)
                            player.setPlaybackSpeed(it)
                            speedMenuExpanded = false
                            controlsVisible = true
                        },
                        onBrightnessDelta = { delta ->
                            brightnessLevel = (brightnessLevel + delta).coerceIn(0.05f, 1f)
                            activity?.setScreenBrightness(brightnessLevel)
                            gestureMessage = "亮度 ${(brightnessLevel * 100).roundToInt()}%"
                        },
                        onVolumeDelta = { delta ->
                            volumeLevel = (volumeLevel + delta).coerceIn(0f, 1f)
                            context.setMusicVolumeFraction(volumeLevel)
                            gestureMessage = "音量 ${(volumeLevel * 100).roundToInt()}%"
                        },
                        onLongPressBoost = { active, originalSpeed ->
                            longPressBoosting = active
                            if (active) {
                                player.setPlaybackSpeed(maxOf(LONG_PRESS_SPEED, originalSpeed))
                                gestureMessage = formatSpeed(maxOf(LONG_PRESS_SPEED, originalSpeed))
                            } else {
                                player.setPlaybackSpeed(originalSpeed)
                                gestureMessage = null
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    )
                }

                detail?.let {
                    Surface(
                        modifier = Modifier
                            .widthIn(min = 320.dp, max = 390.dp)
                            .fillMaxHeight(),
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(24.dp),
                        shadowElevation = 1.dp,
                        tonalElevation = 1.dp
                    ) {
                        PlayerQueuePanel(
                            details = details,
                            selectedDetailIndex = viewModel.detailIndex,
                            selectedPlaySourceIndex = viewModel.playSourceIndex,
                            selectedEpisodeIndex = viewModel.episodeIndex,
                            onSelectDetail = { index ->
                                saveProgress()
                                viewModel.selectDetail(index)
                            },
                            onSelectPlaySource = { index ->
                                saveProgress()
                                viewModel.selectPlaySource(index)
                            },
                            onSelectEpisode = { index ->
                                saveProgress()
                                playbackError = null
                                viewModel.selectEpisode(index)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                PlayerSurface(
                    player = player,
                    meter = meter,
                    monitorMode = monitorMode,
                    onMonitorChange = { monitorMode = it },
                    title = title,
                    subtitle = subtitle,
                    playbackError = playbackError,
                    playbackNotice = if (autoPlayNoticeVisible) "当前非 Wi-Fi，已暂停自动播放" else null,
                    isPlaying = isPlaying,
                    playbackState = playbackState,
                    playbackSpeed = playbackSpeed,
                    currentPosition = currentPosition,
                    duration = duration,
                    bufferedPosition = bufferedPosition,
                    controlsVisible = controlsVisible,
                    controlsLocked = controlsLocked,
                    speedMenuExpanded = speedMenuExpanded,
                    trackMenuAvailable = trackMenuAvailable,
                    resizeMode = resizeMode,
                    resizeLabel = resizeOption.label,
                    gestureMessage = gestureMessage,
                    isLandscape = false,
                    onToggleControls = { controlsVisible = !controlsVisible },
                    onTogglePlay = ::togglePlayback,
                    onSeekTo = { player.seekTo(it) },
                    onBack = {
                        saveProgress()
                        onBack()
                    },
                    onRotate = {
                        immersiveRequested = true
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    },
                    onPrevious = {
                        saveProgress()
                        playbackError = null
                        viewModel.previousEpisode()
                    },
                    onNext = {
                        saveProgress()
                        playbackError = null
                        viewModel.nextEpisode()
                    },
                    onRetry = ::retryPlayback,
                    onNextLine = if (viewModel.hasAlternativeSource()) ::switchToNextLine else null,
                    onShowEpisodes = { drawerVisible = true },
                    onShowTracks = {
                        speedMenuExpanded = false
                        trackDialogVisible = true
                    },
                    onToggleLock = {
                        val nextLocked = !controlsLocked
                        controlsLocked = nextLocked
                        controlsVisible = !nextLocked
                    },
                    onCycleResize = { resizeMode = resizeOptions.nextAfter(resizeMode).mode },
                    onSpeedMenuExpandedChange = { speedMenuExpanded = it },
                    onSelectSpeed = {
                        viewModel.selectSpeed(it)
                        player.setPlaybackSpeed(it)
                        speedMenuExpanded = false
                        controlsVisible = true
                    },
                    onBrightnessDelta = { delta ->
                        brightnessLevel = (brightnessLevel + delta).coerceIn(0.05f, 1f)
                        activity?.setScreenBrightness(brightnessLevel)
                        gestureMessage = "亮度 ${(brightnessLevel * 100).roundToInt()}%"
                    },
                    onVolumeDelta = { delta ->
                        volumeLevel = (volumeLevel + delta).coerceIn(0f, 1f)
                        context.setMusicVolumeFraction(volumeLevel)
                        gestureMessage = "音量 ${(volumeLevel * 100).roundToInt()}%"
                    },
                    onLongPressBoost = { active, originalSpeed ->
                        longPressBoosting = active
                        if (active) {
                            player.setPlaybackSpeed(maxOf(LONG_PRESS_SPEED, originalSpeed))
                            gestureMessage = formatSpeed(maxOf(LONG_PRESS_SPEED, originalSpeed))
                        } else {
                            player.setPlaybackSpeed(originalSpeed)
                            gestureMessage = null
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )

                detail?.let {
                    PlayerQueuePanel(
                        details = details,
                        selectedDetailIndex = viewModel.detailIndex,
                        selectedPlaySourceIndex = viewModel.playSourceIndex,
                        selectedEpisodeIndex = viewModel.episodeIndex,
                        onSelectDetail = { index ->
                            saveProgress()
                            viewModel.selectDetail(index)
                        },
                        onSelectPlaySource = { index ->
                            saveProgress()
                            viewModel.selectPlaySource(index)
                        },
                        onSelectEpisode = { index ->
                            saveProgress()
                            playbackError = null
                            viewModel.selectEpisode(index)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (drawerVisible && detail != null) {
            EpisodeDrawer(
                details = details,
                selectedDetailIndex = viewModel.detailIndex,
                selectedPlaySourceIndex = viewModel.playSourceIndex,
                selectedEpisodeIndex = viewModel.episodeIndex,
                isLandscape = isLandscape || windowClass.usesWideLayout,
                onDismiss = { drawerVisible = false },
                onSelectDetail = { index ->
                    saveProgress()
                    viewModel.selectDetail(index)
                },
                onSelectPlaySource = { index ->
                    saveProgress()
                    viewModel.selectPlaySource(index)
                },
                onSelectEpisode = { index ->
                    saveProgress()
                    playbackError = null
                    viewModel.selectEpisode(index)
                }
            )
        }

        viewModel.pendingSelection?.let { pending ->
            val target = viewModel.uiState.playSource(pending.detailIndex, pending.playSourceIndex)
            AlertDialog(
                onDismissRequest = viewModel::cancelPendingSelection,
                title = { Text("请选择对应集数") },
                text = {
                    Column {
                        Text("目标线路无法可靠匹配 ${episode?.name.orEmpty()}。取消将保留当前播放；手动选择其他集会从该集开头播放。")
                        EpisodePicker(
                            episodes = target?.episodes.orEmpty(),
                            selectedIndex = null,
                            onSelectEpisode = { index ->
                                saveProgress()
                                viewModel.confirmPendingEpisode(index)
                                drawerVisible = false
                            },
                            modifier = Modifier.fillMaxWidth().height(360.dp)
                        )
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = viewModel::cancelPendingSelection) { Text("取消") } }
            )
        }

        if (trackDialogVisible && trackMenuAvailable) {
            TrackSelectionDialog(
                audioTracks = audioTrackOptions,
                subtitleTracks = subtitleTrackOptions,
                selectedAudioTrackId = selectedAudioTrackId,
                selectedSubtitleTrackId = selectedSubtitleTrackId,
                onSelectAudio = ::selectAudioTrack,
                onSelectSubtitle = ::selectSubtitleTrack,
                onDismiss = { trackDialogVisible = false }
            )
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PlayerSurface(
    meter: PlaybackMeter,
    monitorMode: MonitorMode,
    onMonitorChange: (MonitorMode) -> Unit,
    player: ExoPlayer,
    title: String,
    subtitle: String,
    playbackError: String?,
    playbackNotice: String?,
    isPlaying: Boolean,
    playbackState: Int,
    playbackSpeed: Float,
    currentPosition: Long,
    duration: Long,
    bufferedPosition: Long,
    controlsVisible: Boolean,
    controlsLocked: Boolean,
    speedMenuExpanded: Boolean,
    trackMenuAvailable: Boolean,
    resizeMode: Int,
    resizeLabel: String,
    gestureMessage: String?,
    isLandscape: Boolean,
    onToggleControls: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onBack: () -> Unit,
    onRotate: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRetry: () -> Unit,
    onNextLine: (() -> Unit)?,
    onShowEpisodes: () -> Unit,
    onShowTracks: () -> Unit,
    onToggleLock: () -> Unit,
    onCycleResize: () -> Unit,
    onSpeedMenuExpandedChange: (Boolean) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onBrightnessDelta: (Float) -> Unit,
    onVolumeDelta: (Float) -> Unit,
    onLongPressBoost: (Boolean, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val seekPreview = remember(player) { mutableStateOf<Long?>(null) }
    val isSeeking by remember(seekPreview) { derivedStateOf { seekPreview.value != null } }
    var optionsExpanded by remember(player) { mutableStateOf(false) }
    val showControls = (controlsVisible || !isPlaying || speedMenuExpanded || optionsExpanded || isSeeking) &&
        !controlsLocked && playbackError == null
    val shouldKeepScreenOn =
        playbackError == null && player.playWhenReady && playbackState != Player.STATE_ENDED
    val safeDuration = duration.takeIf { it.isFiniteDuration() } ?: 0L
    val safePosition = currentPosition.coerceIn(0L, safeDuration.takeIf { it > 0L } ?: Long.MAX_VALUE)
    val bufferedPercent = if (safeDuration > 0L) {
        ((bufferedPosition.coerceIn(0L, safeDuration) * 100f) / safeDuration).roundToInt()
    } else {
        0
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .playerGestures(
                player = player,
                controlsLocked = controlsLocked,
                onToggleControls = onToggleControls,
                onTogglePlay = onTogglePlay,
                onSeekTo = onSeekTo,
                onPreviewSeek = { seekPreview.value = it },
                onBrightnessDelta = onBrightnessDelta,
                onVolumeDelta = onVolumeDelta,
                onLongPressBoost = onLongPressBoost
            )
    ) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    this.player = player
                    useController = false
                    this.resizeMode = resizeMode
                    keepScreenOn = shouldKeepScreenOn
                }
            },
            update = {
                it.player = player
                it.resizeMode = resizeMode
                it.keepScreenOn = shouldKeepScreenOn
            },
            modifier = Modifier.fillMaxSize()
        )

        if (playbackState == Player.STATE_BUFFERING && playbackError == null) {
            Surface(
                color = Color.Black.copy(alpha = 0.58f),
                contentColor = Color.White,
                shape = RoundedCornerShape(50),
                modifier = Modifier.align(Alignment.Center)
            ) {
                CircularProgressIndicator(
                    color = PlayerAccent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.padding(12.dp).size(24.dp).semantics { contentDescription = "缓冲中" }
                )
            }
        }

        if (monitorMode != MonitorMode.Off || (playbackState == Player.STATE_BUFFERING && playbackError == null)) {
            val placement = if (monitorMode == MonitorMode.Off) {
                Modifier.align(Alignment.Center).padding(top = 76.dp)
            } else {
                Modifier.align(Alignment.TopStart)
                    .then(if (isLandscape) Modifier.systemBarsPadding() else Modifier)
                    .padding(start = 10.dp, top = if (showControls) 54.dp else 10.dp)
            }
            PlaybackMonitor(player, meter, monitorMode, placement)
        }

        PlayerGestureFeedback(seekPreview, duration, gestureMessage, Modifier.align(Alignment.Center))

        if (controlsLocked) {
            PlayerIconButton(
                icon = PlayerIcon.LockClosed,
                contentDescription = "解锁",
                onClick = onToggleLock,
                containerColor = Color.Black.copy(alpha = 0.58f),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .systemBarsPadding()
                    .padding(start = 12.dp)
            )
        }

        if (showControls) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(if (isLandscape) 108.dp else 80.dp)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.84f), Color.Transparent)))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(if (isLandscape) 148.dp else 105.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.90f))))
            )

            PlayerTopControls(
                monitorMode = monitorMode,
                onMonitorChange = onMonitorChange,
                title = title,
                subtitle = subtitle,
                isLandscape = isLandscape,
                onBack = onBack,
                onToggleLock = onToggleLock,
                trackMenuAvailable = trackMenuAvailable,
                resizeLabel = resizeLabel,
                optionsExpanded = optionsExpanded,
                onOptionsExpandedChange = { optionsExpanded = it },
                onShowTracks = onShowTracks,
                onCycleResize = onCycleResize,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .then(if (isLandscape) Modifier.systemBarsPadding() else Modifier)
                    .padding(horizontal = if (isLandscape) 16.dp else 6.dp, vertical = 4.dp)
            )

            if (!isPlaying || playbackNotice != null) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isPlaying && playbackState != Player.STATE_BUFFERING && !isSeeking) {
                        CenterPlaybackControls(
                            isLandscape = isLandscape,
                            onTogglePlay = onTogglePlay
                        )
                    }
                    playbackNotice?.let { notice ->
                        PlaybackNoticePill(message = notice)
                    }
                }
            }

            PlayerBottomControls(
                currentPosition = safePosition,
                seekPreview = seekPreview,
                duration = safeDuration,
                bufferedPercent = bufferedPercent,
                playbackSpeed = playbackSpeed,
                isPlaying = isPlaying,
                speedMenuExpanded = speedMenuExpanded,
                onSeekTo = onSeekTo,
                onPreviewSeek = { seekPreview.value = it },
                onTogglePlay = onTogglePlay,
                onPrevious = onPrevious,
                onNext = onNext,
                onShowEpisodes = onShowEpisodes,
                onRotate = onRotate,
                onSpeedMenuExpandedChange = onSpeedMenuExpandedChange,
                onSelectSpeed = onSelectSpeed,
                isLandscape = isLandscape,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .then(if (isLandscape) Modifier.systemBarsPadding() else Modifier)
                    .padding(horizontal = if (isLandscape) 20.dp else 8.dp, vertical = if (isLandscape) 8.dp else 2.dp)
            )
        }

        playbackError?.let { error ->
            PlaybackErrorPanel(
                error = error,
                onRetry = onRetry,
                onNextLine = onNextLine,
                onBack = onBack,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@Composable
private fun PlayerTopControls(
    monitorMode: MonitorMode,
    onMonitorChange: (MonitorMode) -> Unit,
    title: String,
    subtitle: String,
    isLandscape: Boolean,
    onBack: () -> Unit,
    onToggleLock: () -> Unit,
    trackMenuAvailable: Boolean,
    resizeLabel: String,
    optionsExpanded: Boolean,
    onOptionsExpandedChange: (Boolean) -> Unit,
    onShowTracks: () -> Unit,
    onCycleResize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val buttonSize = 44
    val iconSize = if (isLandscape) 24 else 20
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 8.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlayerIconButton(
            icon = PlayerIcon.Back,
            contentDescription = "返回",
            onClick = onBack,
            sizeDp = buttonSize,
            iconSizeDp = iconSize
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title.ifBlank { "正在播放" },
                color = Color.White,
                style = if (isLandscape) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        PlayerIconButton(
            icon = PlayerIcon.Monitor,
            contentDescription = when (monitorMode) {
                MonitorMode.Off -> "开启播放监控"
                MonitorMode.Full -> "切换精简监控"
                MonitorMode.Compact -> "关闭播放监控"
            },
            onClick = { onMonitorChange(when (monitorMode) {
                MonitorMode.Off -> MonitorMode.Full
                MonitorMode.Full -> MonitorMode.Compact
                MonitorMode.Compact -> MonitorMode.Off
            }) },
            sizeDp = buttonSize,
            iconSizeDp = iconSize,
            containerColor = if (monitorMode == MonitorMode.Off) Color.Transparent else PlayerAccent.copy(alpha = 0.3f)
        )
        PlayerIconButton(
            icon = PlayerIcon.LockOpen,
            contentDescription = "锁定面板",
            onClick = onToggleLock,
            sizeDp = buttonSize,
            iconSizeDp = iconSize
        )
        Box {
            PlayerIconButton(
                icon = PlayerIcon.More,
                contentDescription = "更多播放选项",
                onClick = { onOptionsExpandedChange(true) },
                sizeDp = buttonSize,
                iconSizeDp = iconSize
            )
            DropdownMenu(expanded = optionsExpanded, onDismissRequest = { onOptionsExpandedChange(false) }) {
                DropdownMenuItem(
                    text = { Text("画面比例 · $resizeLabel") },
                    onClick = {
                        onOptionsExpandedChange(false)
                        onCycleResize()
                    }
                )
                if (trackMenuAvailable) {
                    DropdownMenuItem(text = { Text("音轨和字幕") }, onClick = {
                        onOptionsExpandedChange(false)
                        onShowTracks()
                    })
                }
            }
        }
    }
}

@Composable
private fun CenterPlaybackControls(
    isLandscape: Boolean,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlayerIconButton(
        icon = PlayerIcon.Play,
        contentDescription = "播放",
        onClick = onTogglePlay,
        containerColor = Color.Black.copy(alpha = 0.60f),
        sizeDp = if (isLandscape) 72 else 56,
        iconSizeDp = if (isLandscape) 38 else 30,
        modifier = modifier
    )
}

@Composable
private fun PlayerGestureFeedback(preview: State<Long?>, duration: Long, message: String?, modifier: Modifier) {
    val previewSeconds by remember(preview) { derivedStateOf { preview.value?.div(1_000L) } }
    val text = previewSeconds?.let { "${formatPlaybackTime(it * 1_000L)} / ${formatPlaybackTime(duration)}" } ?: message
    if (text != null) GestureMessage(text, modifier)
}

@Composable
private fun PlayerPositionLabel(currentPosition: Long, preview: State<Long?>) {
    val previewSeconds by remember(preview) { derivedStateOf { preview.value?.div(1_000L) } }
    Text(
        text = formatPlaybackTime(previewSeconds?.times(1_000L) ?: currentPosition),
        color = Color.White,
        style = MaterialTheme.typography.labelMedium,
        fontFamily = FontFamily.Monospace
    )
}

@Composable
private fun PlayerBottomControls(
    currentPosition: Long,
    seekPreview: State<Long?>,
    duration: Long,
    bufferedPercent: Int,
    playbackSpeed: Float,
    isPlaying: Boolean,
    speedMenuExpanded: Boolean,
    onSeekTo: (Long) -> Unit,
    onPreviewSeek: (Long?) -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShowEpisodes: () -> Unit,
    onRotate: () -> Unit,
    onSpeedMenuExpandedChange: (Boolean) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    isLandscape: Boolean,
    modifier: Modifier = Modifier
) {
    val buttonSize = if (isLandscape) 48 else 42
    val iconSize = if (isLandscape) 24 else 21
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (isLandscape) 2.dp else 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 10.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerPositionLabel(currentPosition, seekPreview)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = formatPlaybackTime(duration),
                color = Color.White.copy(alpha = 0.76f),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace
            )
        }

        CompactPlayerProgressBar(
            currentPosition = currentPosition,
            duration = duration,
            bufferedPercent = bufferedPercent,
            onSeekTo = onSeekTo,
            modifier = Modifier.fillMaxWidth(),
            onPreviewSeek = onPreviewSeek,
            previewPosition = seekPreview
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 4.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerIconButton(
                icon = if (isPlaying) PlayerIcon.Pause else PlayerIcon.Play,
                contentDescription = if (isPlaying) "暂停播放" else "继续播放",
                onClick = onTogglePlay,
                sizeDp = buttonSize,
                iconSizeDp = iconSize
            )
            PlayerIconButton(
                icon = PlayerIcon.SkipPrevious,
                contentDescription = "上一集",
                onClick = onPrevious,
                sizeDp = buttonSize,
                iconSizeDp = iconSize
            )
            PlayerIconButton(
                icon = PlayerIcon.SkipNext,
                contentDescription = "下一集",
                onClick = onNext,
                sizeDp = buttonSize,
                iconSizeDp = iconSize
            )
            Spacer(modifier = Modifier.weight(1f))
            PlayerIconButton(
                icon = PlayerIcon.Episodes,
                contentDescription = "选集面板",
                onClick = onShowEpisodes,
                sizeDp = buttonSize,
                iconSizeDp = iconSize
            )
            Box {
                SpeedButton(
                    text = formatSpeed(playbackSpeed),
                    onClick = { onSpeedMenuExpandedChange(true) }
                )
                DropdownMenu(
                    expanded = speedMenuExpanded,
                    onDismissRequest = { onSpeedMenuExpandedChange(false) }
                ) {
                    speedOptions.forEach { speed ->
                        DropdownMenuItem(
                            text = { Text(formatSpeed(speed)) },
                            onClick = { onSelectSpeed(speed) }
                        )
                    }
                }
            }
            PlayerIconButton(
                icon = if (isLandscape) PlayerIcon.FullscreenExit else PlayerIcon.Fullscreen,
                contentDescription = if (isLandscape) "退出全屏" else "全屏",
                onClick = onRotate,
                sizeDp = buttonSize,
                iconSizeDp = iconSize
            )
        }
    }
}

@Composable
private fun TrackSelectionDialog(
    audioTracks: List<PlayerTrackOption>,
    subtitleTracks: List<PlayerTrackOption>,
    selectedAudioTrackId: String,
    selectedSubtitleTrackId: String,
    onSelectAudio: (PlayerTrackOption?) -> Unit,
    onSelectSubtitle: (PlayerTrackOption?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("音轨与字幕") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (audioTracks.isNotEmpty()) {
                    item {
                        Text(
                            text = "音轨",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                        )
                    }
                    item {
                        TrackSelectionOptionRow(
                            label = "自动",
                            selected = selectedAudioTrackId == AUTOMATIC_TRACK_ID,
                            onClick = { onSelectAudio(null) }
                        )
                    }
                    itemsIndexed(audioTracks) { _, track ->
                        TrackSelectionOptionRow(
                            label = track.label,
                            selected = selectedAudioTrackId == track.id,
                            onClick = { onSelectAudio(track) }
                        )
                    }
                }

                if (subtitleTracks.isNotEmpty()) {
                    item {
                        Text(
                            text = "字幕",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
                        )
                    }
                    item {
                        TrackSelectionOptionRow(
                            label = "关闭",
                            selected = selectedSubtitleTrackId == SUBTITLES_OFF_TRACK_ID,
                            onClick = { onSelectSubtitle(null) }
                        )
                    }
                    itemsIndexed(subtitleTracks) { _, track ->
                        TrackSelectionOptionRow(
                            label = track.label,
                            selected = selectedSubtitleTrackId == track.id,
                            onClick = { onSelectSubtitle(track) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成")
            }
        }
    )
}

@Composable
private fun TrackSelectionOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = null
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun CompactPlayerProgressBar(
    currentPosition: Long,
    duration: Long,
    bufferedPercent: Int,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onPreviewSeek: (Long?) -> Unit = {},
    previewPosition: State<Long?>? = null
) {
    val enabled = duration > 0L
    val view = LocalView.current
    val seekTo by rememberUpdatedState(onSeekTo)
    val previewSeek by rememberUpdatedState(onPreviewSeek)
    var scrubPosition by remember(duration) { mutableStateOf<Long?>(null) }
    fun displayedPosition() = scrubPosition ?: previewPosition?.value ?: currentPosition
    fun progressFraction() = if (enabled) (displayedPosition().toFloat() / duration).coerceIn(0f, 1f) else 0f

    Canvas(
        modifier = modifier
            .height(26.dp)
            .semantics {
                contentDescription = "播放进度"
                stateDescription = "${formatPlaybackTime(displayedPosition())} / ${formatPlaybackTime(duration)}"
                progressBarRangeInfo = ProgressBarRangeInfo(progressFraction(), 0f..1f)
                if (enabled) setProgress { fraction ->
                    onSeekTo((duration * fraction.coerceIn(0f, 1f)).toLong())
                    true
                }
            }
            .pointerInput(duration, view) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    fun previewAtX(x: Float) {
                        val fraction = (x / size.width).coerceIn(0f, 1f)
                        scrubPosition = (duration * fraction).toLong()
                        previewSeek(scrubPosition)
                    }
                    val restoreRefreshRate = view.requestInteractiveRefreshRate()
                    try {
                        previewAtX(down.position.x)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed || event.changes.count { it.pressed } > 1) break
                            previewAtX(change.position.x)
                            change.consume()
                            if (!change.pressed) {
                                scrubPosition?.let(seekTo)
                                break
                            }
                        }
                    } finally {
                        scrubPosition = null
                        previewSeek(null)
                        restoreRefreshRate?.invoke()
                    }
                }
            }
    ) {
        val progressFraction = progressFraction()
        val bufferedFraction = (bufferedPercent / 100f).coerceIn(progressFraction, 1f)
        val y = size.height / 2f
        val trackWidth = (if (scrubPosition == null) 3.dp else 5.dp).toPx()
        val thumbRadius = (if (scrubPosition == null) 5.dp else 7.dp).toPx()
        val progressX = size.width * progressFraction
        val bufferedX = size.width * bufferedFraction

        drawLine(
            color = Color.White.copy(alpha = 0.26f),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = trackWidth,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.42f),
            start = Offset(0f, y),
            end = Offset(bufferedX, y),
            strokeWidth = trackWidth,
            cap = StrokeCap.Round
        )
        drawLine(
            color = PlayerAccent,
            start = Offset(0f, y),
            end = Offset(progressX, y),
            strokeWidth = trackWidth,
            cap = StrokeCap.Round
        )
        if (enabled) {
            drawCircle(
                color = PlayerAccent,
                radius = thumbRadius,
                center = Offset(progressX, y)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlaybackErrorPanel(
    error: String,
    onRetry: () -> Unit,
    onNextLine: (() -> Unit)?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .padding(18.dp)
            .widthIn(max = 420.dp)
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "播放失败",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRetry) { Text("重试") }
                if (onNextLine != null) Button(onClick = onNextLine) { Text("换源/线路") }
                TextButton(onClick = onBack) { Text("返回") }
            }
        }
    }
}

@Composable
private fun PlaybackNoticePill(
    message: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Black.copy(alpha = 0.68f),
        contentColor = Color.White,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier.widthIn(max = 360.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun PlayerQueuePanel(
    details: List<VodDetail>,
    selectedDetailIndex: Int,
    selectedPlaySourceIndex: Int,
    selectedEpisodeIndex: Int,
    onSelectDetail: (Int) -> Unit,
    onSelectPlaySource: (Int) -> Unit,
    onSelectEpisode: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null
) {
    val detail = details.getOrNull(selectedDetailIndex) ?: return
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("选集", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (onDismiss != null) {
                IconButton(onClick = onDismiss, modifier = Modifier.semantics { contentDescription = "关闭选集" }) {
                    PlayerIconCanvas(PlayerIcon.Close, Modifier.size(24.dp))
                }
            }
        }

        if (details.size > 1) {
            InstantTabRow(
                items = details.mapIndexed { index, sourceDetail ->
                    InstantTabItem(
                        id = "player-source-$index-${sourceDetail.item.key}",
                        label = sourceDetail.item.sourceName
                    )
                },
                selectedIndex = selectedDetailIndex,
                onSelected = onSelectDetail,
                contentPadding = PaddingValues(horizontal = 16.dp)
            )
        }

        if (detail.playSources.size > 1) {
            InstantTabRow(
                items = detail.playSources.mapIndexed { index, source ->
                    InstantTabItem("player-line-$index-${source.name}", detail.displayPlaySourceLabel(index))
                },
                selectedIndex = selectedPlaySourceIndex,
                onSelected = onSelectPlaySource,
                contentPadding = PaddingValues(horizontal = 16.dp)
            )
        }

        val currentSource = detail.playSources.getOrNull(selectedPlaySourceIndex)
        EpisodePicker(
            episodes = currentSource?.episodes.orEmpty(),
            selectedIndex = selectedEpisodeIndex,
            onSelectEpisode = onSelectEpisode,
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp, vertical = 8.dp),
            playerQueue = true
        )
    }
}

@Composable
private fun EpisodeDrawer(
    details: List<VodDetail>,
    selectedDetailIndex: Int,
    selectedPlaySourceIndex: Int,
    selectedEpisodeIndex: Int,
    isLandscape: Boolean,
    onDismiss: () -> Unit,
    onSelectDetail: (Int) -> Unit,
    onSelectPlaySource: (Int) -> Unit,
    onSelectEpisode: (Int) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = 0.58f))
                .clickable(onClick = onDismiss)
        )
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = if (isLandscape) RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
            else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            modifier = if (isLandscape) {
                Modifier.align(Alignment.CenterEnd).width(360.dp).fillMaxHeight()
            } else {
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.66f)
            }
        ) {
            PlayerQueuePanel(
                details = details,
                selectedDetailIndex = selectedDetailIndex,
                selectedPlaySourceIndex = selectedPlaySourceIndex,
                selectedEpisodeIndex = selectedEpisodeIndex,
                onSelectDetail = onSelectDetail,
                onSelectPlaySource = onSelectPlaySource,
                onSelectEpisode = onSelectEpisode,
                modifier = Modifier.fillMaxSize().systemBarsPadding(),
                onDismiss = onDismiss
            )
        }
    }
}

@Composable
private fun PlayerIconButton(
    icon: PlayerIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Int = 44,
    iconSizeDp: Int = 24,
    containerColor: Color = Color.Transparent
) {
    Surface(
        color = containerColor,
        contentColor = Color.White,
        shape = RoundedCornerShape((sizeDp / 2).dp),
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape((sizeDp / 2).dp))
            .clickable(onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
    ) {
        Box(contentAlignment = Alignment.Center) {
            PlayerIconCanvas(
                icon = icon,
                modifier = Modifier.size(iconSizeDp.dp)
            )
        }
    }
}

@Composable
private fun SpeedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Transparent,
        contentColor = Color.White,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "倍速 $text" }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Text(
                text = text,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PlayerIconCanvas(
    icon: PlayerIcon,
    modifier: Modifier = Modifier
) {
    val color = LocalContentColor.current
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round)

        fun playTriangle(left: Float, top: Float, right: Float, bottom: Float) {
            val path = Path().apply {
                moveTo(left, top)
                lineTo(right, (top + bottom) / 2f)
                lineTo(left, bottom)
                close()
            }
            drawPath(path, color)
        }

        when (icon) {
            PlayerIcon.Back -> {
                drawLine(color, Offset(w * 0.62f, h * 0.18f), Offset(w * 0.28f, h * 0.5f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.28f, h * 0.5f), Offset(w * 0.62f, h * 0.82f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
            PlayerIcon.Play -> playTriangle(w * 0.33f, h * 0.22f, w * 0.78f, h * 0.78f)
            PlayerIcon.Pause -> {
                drawRoundRect(color, Offset(w * 0.28f, h * 0.2f), Size(w * 0.14f, h * 0.6f))
                drawRoundRect(color, Offset(w * 0.58f, h * 0.2f), Size(w * 0.14f, h * 0.6f))
            }
            PlayerIcon.SkipPrevious -> {
                drawLine(color, Offset(w * 0.24f, h * 0.22f), Offset(w * 0.24f, h * 0.78f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                val path = Path().apply {
                    moveTo(w * 0.76f, h * 0.22f)
                    lineTo(w * 0.34f, h * 0.5f)
                    lineTo(w * 0.76f, h * 0.78f)
                    close()
                }
                drawPath(path, color)
            }
            PlayerIcon.SkipNext -> {
                drawLine(color, Offset(w * 0.76f, h * 0.22f), Offset(w * 0.76f, h * 0.78f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                playTriangle(w * 0.24f, h * 0.22f, w * 0.66f, h * 0.78f)
            }
            PlayerIcon.Episodes -> {
                repeat(3) { index ->
                    val y = h * (0.28f + index * 0.22f)
                    drawLine(color, Offset(w * 0.22f, y), Offset(w * 0.3f, y), strokeWidth = stroke.width, cap = StrokeCap.Round)
                    drawLine(color, Offset(w * 0.42f, y), Offset(w * 0.8f, y), strokeWidth = stroke.width, cap = StrokeCap.Round)
                }
            }
            PlayerIcon.Monitor -> {
                val points = listOf(0.08f to 0.52f, 0.28f to 0.52f, 0.41f to 0.18f,
                    0.59f to 0.82f, 0.72f to 0.52f, 0.92f to 0.52f)
                points.zipWithNext { a, b ->
                    drawLine(color, Offset(w * a.first, h * a.second), Offset(w * b.first, h * b.second),
                        strokeWidth = stroke.width, cap = StrokeCap.Round)
                }
            }
            PlayerIcon.More -> {
                repeat(3) { index ->
                    drawCircle(color, w * 0.065f, Offset(w * 0.5f, h * (0.25f + index * 0.25f)))
                }
            }
            PlayerIcon.Close -> {
                drawLine(color, Offset(w * 0.25f, h * 0.25f), Offset(w * 0.75f, h * 0.75f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.75f, h * 0.25f), Offset(w * 0.25f, h * 0.75f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
            PlayerIcon.Fullscreen -> {
                drawLine(color, Offset(w * 0.22f, h * 0.42f), Offset(w * 0.22f, h * 0.22f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.22f, h * 0.22f), Offset(w * 0.42f, h * 0.22f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.58f, h * 0.22f), Offset(w * 0.78f, h * 0.22f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.78f, h * 0.22f), Offset(w * 0.78f, h * 0.42f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.78f, h * 0.58f), Offset(w * 0.78f, h * 0.78f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.78f, h * 0.78f), Offset(w * 0.58f, h * 0.78f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.42f, h * 0.78f), Offset(w * 0.22f, h * 0.78f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.22f, h * 0.78f), Offset(w * 0.22f, h * 0.58f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
            PlayerIcon.FullscreenExit -> {
                drawLine(color, Offset(w * 0.42f, h * 0.22f), Offset(w * 0.42f, h * 0.42f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.42f, h * 0.42f), Offset(w * 0.22f, h * 0.42f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.58f, h * 0.42f), Offset(w * 0.78f, h * 0.42f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.58f, h * 0.22f), Offset(w * 0.58f, h * 0.42f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.58f, h * 0.58f), Offset(w * 0.58f, h * 0.78f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.58f, h * 0.58f), Offset(w * 0.78f, h * 0.58f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.42f, h * 0.58f), Offset(w * 0.22f, h * 0.58f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.42f, h * 0.58f), Offset(w * 0.42f, h * 0.78f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
            PlayerIcon.LockClosed,
            PlayerIcon.LockOpen -> {
                drawRoundRect(color, Offset(w * 0.25f, h * 0.46f), Size(w * 0.5f, h * 0.36f))
                val shackleLeft = if (icon == PlayerIcon.LockOpen) w * 0.34f else w * 0.32f
                val shackleRight = if (icon == PlayerIcon.LockOpen) w * 0.66f else w * 0.68f
                val shackleTop = h * 0.18f
                val shackleBottom = h * 0.48f
                drawLine(color, Offset(shackleLeft, shackleBottom), Offset(shackleLeft, shackleTop), strokeWidth = stroke.width, cap = StrokeCap.Round)
                val rightBottom = if (icon == PlayerIcon.LockOpen) h * 0.34f else shackleBottom
                drawLine(color, Offset(shackleRight, shackleTop), Offset(shackleRight, rightBottom), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(shackleLeft, shackleTop), Offset(shackleRight, shackleTop), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun GestureMessage(
    message: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Black.copy(alpha = 0.68f),
        contentColor = Color.White,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
        )
    }
}

private enum class PlayerIcon {
    Back,
    Play,
    Pause,
    SkipPrevious,
    SkipNext,
    Episodes,
    Monitor,
    More,
    Close,
    Fullscreen,
    FullscreenExit,
    LockClosed,
    LockOpen
}

private data class PlayerTrackOption(
    val id: String,
    val label: String,
    val language: String?,
    val mediaTrackGroup: TrackGroup,
    val trackIndex: Int
)

private data class PlayerTrackCatalog(
    val audio: List<PlayerTrackOption>,
    val subtitles: List<PlayerTrackOption>
)

private fun Tracks.toPlayerTrackCatalog(): PlayerTrackCatalog {
    val audio = mutableListOf<PlayerTrackOption>()
    val subtitles = mutableListOf<PlayerTrackOption>()
    groups.forEachIndexed { groupIndex, group ->
        if (group.type != C.TRACK_TYPE_AUDIO && group.type != C.TRACK_TYPE_TEXT) return@forEachIndexed
        repeat(group.length) { trackIndex ->
            if (!group.isTrackSupported(trackIndex)) return@repeat
            val target = if (group.type == C.TRACK_TYPE_AUDIO) audio else subtitles
            val format = group.getTrackFormat(trackIndex)
            target += PlayerTrackOption(
                id = "${group.type}:$groupIndex:$trackIndex",
                label = format.playerTrackLabel(
                    fallback = if (group.type == C.TRACK_TYPE_AUDIO) "音轨" else "字幕",
                    ordinal = target.size + 1
                ),
                language = format.language.normalizedLanguageTag(),
                mediaTrackGroup = group.mediaTrackGroup,
                trackIndex = trackIndex
            )
        }
    }
    return PlayerTrackCatalog(audio = audio, subtitles = subtitles)
}

private fun Format.playerTrackLabel(fallback: String, ordinal: Int): String {
    label?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    language.normalizedLanguageTag()?.let { tag ->
        val displayLanguage = Locale.forLanguageTag(tag).getDisplayLanguage(Locale.getDefault())
        if (displayLanguage.isNotBlank()) return displayLanguage
    }
    return "$fallback $ordinal"
}

private const val AUTOMATIC_TRACK_ID = "automatic"
private const val SUBTITLES_OFF_TRACK_ID = "subtitles_off"

private data class ResizeOption(
    val mode: Int,
    val label: String
)

@androidx.annotation.OptIn(UnstableApi::class)
private val resizeOptions = listOf(
    ResizeOption(AspectRatioFrameLayout.RESIZE_MODE_FIT, "适应"),
    ResizeOption(AspectRatioFrameLayout.RESIZE_MODE_FILL, "填充"),
    ResizeOption(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, "裁剪")
)

private val speedOptions = listOf(0.75f, 1f, 1.25f, 1.5f, 2f, 2.5f, 3f)

private fun List<ResizeOption>.nextAfter(currentMode: Int): ResizeOption {
    val index = indexOfFirst { it.mode == currentMode }.takeIf { it >= 0 } ?: 0
    return this[(index + 1) % size]
}

private fun Long.isFiniteDuration(): Boolean = this > 0L && this != C.TIME_UNSET

private fun Int.diagnosticName(): String = when (this) {
    Player.STATE_IDLE -> "idle"
    Player.STATE_BUFFERING -> "buffering"
    Player.STATE_READY -> "ready"
    Player.STATE_ENDED -> "ended"
    else -> "unknown_$this"
}

private fun NetworkSnapshot.diagnosticName(): String = when {
    !online -> "offline"
    wifiLike -> "wifi_or_ethernet"
    else -> "other"
}

internal fun shouldPauseForPlaybackSuppression(reason: Int): Boolean =
    reason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS

internal fun shouldFlushForPlayWhenReadyChange(
    playWhenReady: Boolean,
    reason: Int
): Boolean =
    !playWhenReady && (
        reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ||
            reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
        )

private fun Int.diagnosticPlayWhenReadyReason(): String = when (this) {
    Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "user_request"
    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "audio_focus_loss"
    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "audio_becoming_noisy"
    Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "remote"
    Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "end_of_media_item"
    Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG -> "suppressed_too_long"
    else -> "unknown_$this"
}

private fun Throwable.diagnosticCauseChain(): String {
    val names = mutableListOf<String>()
    var current: Throwable? = this
    while (current != null && names.size < 8) {
        val error = current ?: break
        names += error::class.java.simpleName.ifBlank { error::class.java.name.substringAfterLast('.') }
        val next = error.cause
        current = next.takeUnless { it === error }
    }
    return names.joinToString(">")
}

private fun Throwable.diagnosticHttpStatus(): Int? {
    var current: Throwable? = this
    repeat(8) {
        val error = current ?: return null
        if (error is HttpDataSource.InvalidResponseCodeException) return error.responseCode
        val next = error.cause
        current = next.takeUnless { it === error }
    }
    return null
}

private fun VodDetail.displayPlaySourceLabel(index: Int): String {
    val sourceName = item.sourceName.ifBlank { item.sourceId }
    val lineName = playSources.getOrNull(index)?.name.orEmpty()
    return when {
        lineName.isBlank() -> sourceName
        lineName.isTechnicalLineName() -> sourceName
        playSources.size <= 1 -> sourceName
        else -> lineName
    }
}

private fun String.isTechnicalLineName(): Boolean {
    val normalized = trim().lowercase()
    return normalized.contains("m3u8") ||
        normalized == "play" ||
        normalized == "default" ||
        normalized == "在线播放" ||
        normalized.matches(Regex("line\\d*"))
}

private fun formatSpeed(speed: Float): String =
    if (speed % 1f == 0f) {
        "${speed.roundToInt()}x"
    } else {
        "${"%.2f".format(speed).trimEnd('0').trimEnd('.')}x"
    }

private fun formatPlaybackTime(timeMs: Long): String {
    if (timeMs <= 0L || timeMs == C.TIME_UNSET) return "00:00"
    val totalSeconds = timeMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

private fun PlaybackException.toUserMessage(): String =
    when (errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "网络连接失败，请检查网络后重试"
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "播放源返回错误，建议切换线路或数据源"
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> "播放地址格式异常，建议切换线路"
        PlaybackException.ERROR_CODE_DECODING_FAILED -> "设备解码失败，可尝试切换线路或画面比例"
        else -> message ?: errorCodeName
    }

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Activity.enterImmersive() {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowInsetsControllerCompat(window, window.decorView).apply {
        hide(WindowInsetsCompat.Type.systemBars())
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}

private fun Activity.exitImmersive() {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowInsetsControllerCompat(window, window.decorView)
        .show(WindowInsetsCompat.Type.systemBars())
}

private fun Activity.currentScreenBrightness(): Float {
    val current = window.attributes.screenBrightness
    return current.takeIf { it >= 0f } ?: 0.5f
}

private fun Activity.setScreenBrightness(value: Float) {
    val attributes = window.attributes
    attributes.screenBrightness = value.coerceIn(0.05f, 1f)
    window.attributes = attributes
}

private fun Context.currentMusicVolumeFraction(): Float {
    val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
    return currentVolume / maxVolume.toFloat()
}

private fun Context.setMusicVolumeFraction(value: Float) {
    val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val targetVolume = (value.coerceIn(0f, 1f) * maxVolume).roundToInt().coerceIn(0, maxVolume)
    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, 0)
}
