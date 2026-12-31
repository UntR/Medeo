package com.untr.medeo.player

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.os.SystemClock
import com.untr.medeo.data.local.LineSample
import com.untr.medeo.data.local.SkipTimes
import com.untr.medeo.data.local.PlayerPreferences
import com.untr.medeo.data.model.episodeNumber
import com.untr.medeo.data.model.normalize
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAndroidRect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.untr.medeo.data.model.VodDetail
import com.untr.medeo.data.model.adjacentEpisodeIndex
import com.untr.medeo.data.net.NETWORK_CONNECT_TIMEOUT_MS
import com.untr.medeo.data.net.NETWORK_READ_TIMEOUT_MS
import com.untr.medeo.data.net.NETWORK_WRITE_TIMEOUT_MS
import com.untr.medeo.data.net.NetworkSnapshot
import com.untr.medeo.ui.adaptive.MedeoWindowClass
import com.untr.medeo.ui.adaptive.WideLayoutMinWidthDp
import com.untr.medeo.ui.adaptive.rememberMedeoWindowClass
import com.untr.medeo.ui.adaptive.requestInteractiveRefreshRate
import com.untr.medeo.ui.components.EpisodePicker
import com.untr.medeo.ui.components.InstantTabItem
import com.untr.medeo.ui.components.InstantTabRow
import com.untr.medeo.ui.components.LoadingState
import com.untr.medeo.ui.components.MedeoButton as Button
import com.untr.medeo.ui.components.MedeoDialog
import com.untr.medeo.ui.components.MedeoTextButton as TextButton
import com.untr.medeo.ui.components.MessageState
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Surface

private val PlayerAccent = Color(0xFF78B2FF)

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

    val prefs = viewModel.preferences
    val tools = remember { PlaybackControls() }
    val showKey = detail?.item?.contentKey.orEmpty()
    val episodeIdentity = episode?.name?.let(::episodeNumber)?.toString() ?: normalize(episode?.name.orEmpty())
    val episodeKey = "$showKey|$episodeIdentity"
    val skip = prefs.skip[showKey] ?: SkipTimes()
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
    var speedMenuExpanded by remember(selectionKey, episodeUrl, playbackError) { mutableStateOf(false) }
    var gestureMessage by remember { mutableStateOf<String?>(null) }
    var autoPlayNoticeVisible by remember(selectionKey, episodeUrl, autoPlayBlocked) { mutableStateOf(autoPlayBlocked) }
    var playbackEndHandled by remember(selectionKey, episodeUrl) { mutableStateOf(false) }
    var longPressBoosting by remember { mutableStateOf(false) }
    var boostLocked by remember(selectionKey, episodeUrl) { mutableStateOf(false) }
    val resizeMode = prefs.resize
    var brightnessLevel by remember(activity) {
        mutableFloatStateOf(activity?.currentScreenBrightness() ?: 0.5f)
    }
    var volumeLevel by remember(context) { mutableFloatStateOf(context.currentMusicVolumeFraction()) }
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

    val session = remember(context, viewModel) {
        PlaybackSession(context, viewModel.mediaDataSourceFactory, network = viewModel::currentNetworkSnapshot)
    }
    DisposableEffect(session) { onDispose { session.release() } }
    androidx.compose.runtime.SideEffect { session.audioDelayMs = tools.audioDelayMs }
    val player = session.player
    val meter = session.meter
    val enhancement = session.enhancement
    LaunchedEffect(enhancement.notice) {
        enhancement.notice?.let { tools.notice = it }
        enhancement.notice = null
    }
    val nextUrl = remember(playSource, diagnosticEpisodeIndex) {
        playSource?.episodes?.let { episodes ->
            adjacentEpisodeIndex(episodes, diagnosticEpisodeIndex, 1)?.let { episodes[it].url }
        }
    }
    var trackDialogVisible by remember(player, selectionKey, episodeUrl) { mutableStateOf(false) }
    var audioTrackOptions by remember(player, selectionKey, episodeUrl) { mutableStateOf<List<PlayerTrackOption>>(emptyList()) }
    var subtitleTrackOptions by remember(player, selectionKey, episodeUrl) { mutableStateOf<List<PlayerTrackOption>>(emptyList()) }
    var selectedAudioTrackId by remember(player, selectionKey, episodeUrl) { mutableStateOf(AUTOMATIC_TRACK_ID) }
    var selectedSubtitleTrackId by remember(player, selectionKey, episodeUrl) { mutableStateOf(SUBTITLES_OFF_TRACK_ID) }
    var preferredAudioLanguage by remember { mutableStateOf<String?>(null) }
    var preferredSubtitleLanguage by remember { mutableStateOf<String?>(null) }
    var subtitlesPreferred by remember { mutableStateOf(false) }
    var trackPreferencesApplied by remember(player, selectionKey, episodeUrl) { mutableStateOf(false) }
    var videoTracks by remember(selectionKey) { mutableStateOf(Tracks.EMPTY) }
    val heights = remember(videoTracks) {
        videoTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.flatMap { group ->
            (0 until group.length).filter { group.isTrackSupported(it) }.map { group.getTrackFormat(it).height }
        }.filter { it > 0 }.distinct().sortedDescending()
    }
    LaunchedEffect(player, videoTracks, tools.quality) {
        if (videoTracks.isEmpty) return@LaunchedEffect
        val builder = player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        val height = tools.quality
        if (height != null) {
            val selected = videoTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.firstNotNullOfOrNull { group ->
                (0 until group.length).firstOrNull { group.isTrackSupported(it) && group.getTrackFormat(it).height == height }
                    ?.let { TrackSelectionOverride(group.mediaTrackGroup, it) }
            }
            if (selected == null) tools.quality = null else builder.setOverrideForType(selected)
        }
        player.trackSelectionParameters = builder.build()
    }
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
        // Ignore callbacks from the previous selection during a media change.
        if (playbackError != null && player.currentPosition <= 0) return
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
        videoTracks = tracks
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

    fun selectSpeed(speed: Float) {
        boostLocked = false
        viewModel.selectSpeed(speed)
        player.setPlaybackSpeed(speed)
        controlsVisible = true
    }

    fun retryPlayback() {
        boostLocked = false
        logPlaybackDiagnostic("playback_retry")
        playbackError = null
        tools.tried.clear()
        session.open(episodeUrl, player.currentPosition.coerceAtLeast(0L), viewModel.preferredSpeed, true)
        controlsVisible = true
    }

    fun seekTo(position: Long) {
        tools.countdown = null
        playbackEndHandled = false
        resumeApplied = true
        session.seekTo(position)
        currentPosition = position
    }

    fun togglePlayback() {
        if (player.isPlaying) {
            player.pause()
        } else {
            autoPlayNoticeVisible = false
            if (player.playbackState == Player.STATE_ENDED) seekTo(0)
            player.play()
        }
    }

    val pip = rememberPlayerPip(activity as? androidx.activity.ComponentActivity, prefs.autoPip, isPlaying,
        nextUrl != null, ::togglePlayback, {
            saveProgress()
            viewModel.nextEpisode()
        }, { tools.notice = "无法进入画中画，请检查系统授权" })
    LaunchedEffect(pip.active) {
        if (pip.active) {
            tools.tools = false
            drawerVisible = false
            speedMenuExpanded = false
            trackDialogVisible = false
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

    BackHandler(enabled = speedMenuExpanded || controlsLocked || drawerVisible || trackDialogVisible || useFullscreen) {
        when {
            speedMenuExpanded -> speedMenuExpanded = false
            controlsLocked -> {
                controlsLocked = false
                controlsVisible = true
            }
            drawerVisible -> drawerVisible = false
            trackDialogVisible -> trackDialogVisible = false
            else -> exitFullscreen()
        }
    }

    LaunchedEffect(activity, useTheaterLayout, pip.active, isLandscape) {
        if (activity != null) {
            if (!useTheaterLayout && !pip.active) {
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

    DisposableEffect(lifecycleOwner, player, selectionKey, episodeUrl) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                logPlaybackDiagnostic("playback_backgrounded")
                saveProgress()
                tools.countdown = null
                session.preload(null)
                player.pause()
                controlsVisible = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(player, viewModel.savedProgressByKey, selectionKey, episodeUrl) {
        if (!resumeApplied) {
            val resumePositionMs = viewModel.resumePositionForCurrentEpisode()
            if (player.currentPosition >= 1000L) resumeApplied = true
            else if (resumePositionMs > 1000L) seekTo(resumePositionMs)
        }
    }

    LaunchedEffect(player, selectionKey, episodeUrl, controlsVisible, isPlaying, playbackState) {
        while (true) {
            val position = player.currentPosition.coerceAtLeast(0L)
            val length = player.duration.takeIf { it.isFiniteDuration() } ?: 0L
            if (controlsVisible || !isPlaying) {
                currentPosition = position
                duration = length
                bufferedPosition = player.bufferedPosition.coerceAtLeast(0L)
            }
            if (nextUrl != null && playbackState != Player.STATE_ENDED) {
                val remaining = length - position
                val eligible = viewModel.preferences.autoplay && tools.timer.episodes != 1 && player.isPlaying && !player.isCurrentMediaItemLive &&
                    remaining in 1..30_000 && canPreloadNext(remaining, player.totalBufferedDuration,
                        player.playbackParameters.speed, viewModel.currentNetworkSnapshot().wifiLike)
                session.preload(if (eligible) nextUrl else null)
            }
            delay(if (controlsVisible && isPlaying) 500 else 1000)
        }
    }

    LaunchedEffect(player, selectionKey, episodeUrl, isPlaying) {
        while (isPlaying) {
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

    DisposableEffect(player, selectionKey, episodeUrl) {
        val resumeMs = viewModel.resumePositionForCurrentEpisode().takeIf { it > 1000 } ?: 0L
        resumeApplied = resumeMs > 0
        session.open(episodeUrl, resumeMs, viewModel.preferredSpeed, !autoPlayBlocked)
        val lineKey = diagnosticSourceId + "|" + playSource?.name.orEmpty()
        var failed = false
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
                if (enhancement.recover(error)) return
                logPlaybackDiagnostic(
                    event = "playback_error",
                    extraFields = mapOf(
                        "error_code" to error.errorCodeName,
                        "cause_chain" to error.diagnosticCauseChain(),
                        "http_status" to error.diagnosticHttpStatus()
                    )
                )
                failed = true
                if (viewModel.currentNetworkSnapshot().online) {
                    viewModel.recordLine(lineKey, LineSample(false, meter.stats.firstFrameMs, meter.stats.stalls))
                }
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
            if (!failed && meter.stats.firstFrameMs != null) {
                viewModel.recordLine(lineKey, LineSample(true, meter.stats.firstFrameMs, meter.stats.stalls))
            }
            player.removeListener(listener)
        }
    }

    val lineId = currentDetailIndex to diagnosticLineIndex
    fun switchRoute(route: PlayerRoute) {
        saveProgress()
        tools.tried.add(lineId)
        tools.prompt = false
        tools.notice = "正在切换至 ${route.label}"
        viewModel.selectRoute(route)
    }

    LaunchedEffect(episodeIdentity) { tools.tried.clear() }
    LaunchedEffect(lineId) { tools.quality = null }
    LaunchedEffect(selectionKey) {
        tools.countdown = null
        tools.prompt = false
    }
    LaunchedEffect(tools.notice) {
        delay(3000)
        tools.notice = null
    }
    LaunchedEffect(playbackError, details.size, prefs.smartSwitch, selectionKey) {
        if (playbackError != null && prefs.smartSwitch && viewModel.currentNetworkSnapshot().online) {
            val target = bestRoute(viewModel.routes(), viewModel.uiState, episode?.name.orEmpty(), tools.tried + lineId)
            if (target != null && isCurrentSelection()) switchRoute(target)
        }
    }
    LaunchedEffect(playbackState, selectionKey, prefs.smartSwitch) {
        tools.prompt = false
        if (playbackState == Player.STATE_BUFFERING && prefs.smartSwitch) {
            delay(12_000)
            tools.prompt = player.playWhenReady && viewModel.hasAlternativeSource()
        }
    }

    LaunchedEffect(tools.timer.deadline, selectionKey) {
        val deadline = tools.timer.deadline
        if (deadline > 0) {
            delay((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0))
            tools.timer = SleepTimer()
            tools.countdown = null
            player.pause()
            saveProgress()
            controlsVisible = true
            tools.notice = "定时结束，已暂停"
        }
    }
    LaunchedEffect(selectionKey, playbackState, isPlaying, skip, prefs.autoplay, tools.timer) {
        if (!isPlaying && playbackState != Player.STATE_ENDED) return@LaunchedEffect
        while (isCurrentSelection() && !playbackEndHandled) {
            val durationMs = player.duration
            val atEnd = player.playbackState == Player.STATE_ENDED
            if (!atEnd && !player.isPlaying) break
            if (durationMs > 0 && !player.isCurrentMediaItemLive || atEnd) {
                val end = endPosition(durationMs, skip)
                if (!atEnd && !resumeApplied && skip.intro > 0 && player.currentPosition < 1000 &&
                    skip.intro * 1000L < end) {
                    seekTo(skip.intro * 1000L)
                    tools.notice = "已跳过片头"
                }
                val remaining = end - player.currentPosition
                val stop = tools.timer.episodes == 1 || tools.timer.expired(SystemClock.elapsedRealtime())
                val advance = prefs.autoplay && nextUrl != null && !stop
                if (atEnd || remaining <= 0) {
                    playbackEndHandled = true
                    tools.countdown = null
                    saveProgress()
                    tools.timer = if (stop) SleepTimer() else tools.timer.afterEpisode()
                    if (advance) viewModel.nextEpisode() else {
                        player.pause()
                        if (stop) tools.notice = "定时结束，已暂停"
                    }
                    controlsVisible = true
                    break
                }
                val seconds = kotlin.math.ceil(remaining / (1000.0 * player.playbackParameters.speed)).toInt()
                tools.countdown = if (advance && seconds in 1..5) seconds else null
                delay(if (seconds <= 6) 150 else 750)
            } else delay(500)
        }
    }

    val video: @Composable () -> Unit = {
        PlayerSurface(
            frames = session.frames,
            enhancement = enhancement,
            preferences = prefs,
            pip = pip.active,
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
            resizeMode = resizeMode,
            gestureMessage = gestureMessage,
            isLandscape = useFullscreen,
            boostLocked = boostLocked,
            onToggleControls = {
                if (speedMenuExpanded) speedMenuExpanded = false else controlsVisible = !controlsVisible
            },
            onTogglePlay = ::togglePlayback,
            onSeekTo = ::seekTo,
            onBack = {
                saveProgress()
                if (useFullscreen) exitFullscreen() else onBack()
            },
            onRotate = {
                if (useFullscreen) exitFullscreen() else {
                    immersiveRequested = true
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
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
            onToggleLock = {
                val nextLocked = !controlsLocked
                controlsLocked = nextLocked
                controlsVisible = !nextLocked
            },
            onTools = { tools.tools = true },
            onShowSpeed = { speedMenuExpanded = true },
            onSelectSpeed = ::selectSpeed,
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
            onLongPressBoost = { action, speed ->
                longPressBoosting = action == BoostAction.Hold || action == BoostAction.LockReady ||
                    action == BoostAction.ResetReady
                if (action == BoostAction.Lock) boostLocked = true
                if (action == BoostAction.Reset) boostLocked = false
                if (player.playbackParameters.speed != speed) player.setPlaybackSpeed(speed)
                gestureMessage = when (action) {
                    BoostAction.Hold -> when {
                        isLandscape -> formatSpeed(speed)
                        boostLocked -> "上滑至顶部恢复 1x"
                        else -> "${formatSpeed(speed)} · 下滑锁定"
                    }
                    BoostAction.LockReady -> "松手锁定 ${formatSpeed(speed)}"
                    BoostAction.ResetReady -> "松手恢复 1x"
                    BoostAction.Lock -> "${formatSpeed(speed)} 已锁定"
                    BoostAction.Reset -> "已恢复 1x"
                    BoostAction.Restore -> null
                }
            },
            onGestureMessage = { gestureMessage = it },
            modifier = (if (useFullscreen || pip.active) Modifier.fillMaxSize()
                else Modifier.fillMaxWidth().aspectRatio(16f / 9f)).onGloballyPositioned {
                if (!pip.active) {
                    val bounds = it.boundsInWindow().toAndroidRect()
                    if (!bounds.isEmpty) pip.sourceRect = bounds
                }
            }
        )
        if (!pip.active && !useFullscreen && monitorMode != MonitorMode.Off) {
            PlaybackMonitor(player, meter, enhancement, monitorMode, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                panel = true)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (useFullscreen) Color.Black else MaterialTheme.colorScheme.background)
            .then(if (useTheaterLayout && !pip.active) Modifier.safeDrawingPadding() else Modifier)
    ) {
        if (pip.active) {
            video()
            return@Box
        }
        if (useFullscreen) {
            video()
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
                    video()
                }

                detail?.let {
                    Surface(
                        modifier = Modifier
                            .widthIn(min = 320.dp, max = 390.dp)
                            .fillMaxHeight(),
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(24.dp),
                        shadowElevation = 1.dp,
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
                video()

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

        tools.notice?.let { PlaybackNoticePill(it, Modifier.align(Alignment.TopCenter).padding(top = 58.dp)) }
        if (tools.prompt || tools.countdown != null && isPlaying) {
            Surface(Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(12.dp), shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (tools.prompt) "持续缓冲" else "${tools.countdown} 秒后播放下一集",
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        if (tools.prompt) tools.prompt = false else {
                            tools.countdown = null
                            playbackEndHandled = true
                        }
                    }) { Text("取消") }
                    TextButton(onClick = {
                        if (tools.prompt) {
                            tools.prompt = false
                            tools.tools = true
                        } else {
                            saveProgress()
                            tools.timer = tools.timer.afterEpisode()
                            viewModel.nextEpisode()
                        }
                    }) { Text(if (tools.prompt) "换源" else "立即播放") }
                }
            }
        }
        if (tools.tools) PlayerTools(
            isLandscape, viewModel, tools, player, enhancement, showKey, episodeKey, heights, playbackSpeed, ::selectSpeed,
            monitorMode, { monitorMode = it }, ::switchRoute, ::seekTo,
            { viewModel.updatePreferences(prefs.copy(resize = it)) },
            if (trackMenuAvailable) ({ trackDialogVisible = true }) else null, pip.enter
        )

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
            MedeoDialog(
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
    enhancement: VideoEnhancer,
    frames: CachedFrames?,
    preferences: PlayerPreferences,
    pip: Boolean,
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
    resizeMode: Int,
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
    onToggleLock: () -> Unit,
    onTools: () -> Unit,
    onShowSpeed: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onBrightnessDelta: (Float) -> Unit,
    onVolumeDelta: (Float) -> Unit,
    boostLocked: Boolean,
    onLongPressBoost: (BoostAction, Float) -> Unit,
    onGestureMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var zoom by rememberSaveable(resizeMode) { mutableFloatStateOf(1f) }
    // Do not rebuild a video output on every pinch gesture event.
    var outputZoom by remember { mutableFloatStateOf(zoom) }
    LaunchedEffect(zoom) {
        if (zoom != 1f) delay(250)
        outputZoom = zoom
    }
    val seekPreview = remember(player, meter.generation) { mutableStateOf<Long?>(null) }
    val isSeeking by remember(seekPreview) { derivedStateOf { seekPreview.value != null } }

    val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    val showControls = (controlsVisible || !isPlaying || isSeeking) &&
        !controlsLocked && !speedMenuExpanded && playbackError == null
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
            .clipToBounds()
            .playerGestures(
                player = player,
                itemKey = meter.generation,
                preferences = preferences,
                controlsLocked = controlsLocked || speedMenuExpanded,
                onToggleControls = onToggleControls,
                onTogglePlay = onTogglePlay,
                onSeekTo = onSeekTo,
                onPreviewSeek = { seekPreview.value = it },
                onBrightnessDelta = onBrightnessDelta,
                onVolumeDelta = onVolumeDelta,
                onLongPressBoost = onLongPressBoost,
                portrait = portrait,
                boostLocked = boostLocked,
                onZoom = { factor ->
                    zoom = (zoom * factor).coerceIn(1f, 3f)
                    onGestureMessage("画面 ${(zoom * 100).roundToInt()}%")
                },
                onSkip = { onGestureMessage(if (it > 0) "快进 $it 秒" else "快退 ${-it} 秒") }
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
            onRelease = {
                enhancement.detach(it)
                it.player = null
            },
            update = {
                it.player = player
                enhancement.bind(it, pip, outputZoom)
                it.resizeMode = resizeMode
                it.keepScreenOn = shouldKeepScreenOn
                it.subtitleView?.apply {
                    setFractionalTextSize(androidx.media3.ui.SubtitleView.DEFAULT_TEXT_SIZE_FRACTION *
                        preferences.subtitleSize / 100f)
                    setBottomPaddingFraction(preferences.subtitleBottom / 100f)
                    setApplyEmbeddedStyles(preferences.subtitleSize == 100 && preferences.subtitleColor == 0 &&
                        preferences.subtitleBottom == 8)
                    val color = when (preferences.subtitleColor) {
                        1 -> android.graphics.Color.YELLOW
                        2 -> android.graphics.Color.CYAN
                        else -> android.graphics.Color.WHITE
                    }
                    setStyle(androidx.media3.ui.CaptionStyleCompat(color, 0, 0,
                        androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE, android.graphics.Color.BLACK, null))
                }
            },
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom }
        )

        if (pip) return@Box
        val safeSides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
        val safeTop = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
        if (playbackState == Player.STATE_BUFFERING && playbackError == null) {
            Surface(
                color = Color.Black.copy(alpha = 0.58f),
                contentColor = Color.White,
                shape = RoundedCornerShape(50),
                modifier = Modifier.align(Alignment.Center)
            ) {
                InfiniteProgressIndicator(
                    color = PlayerAccent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.padding(12.dp).size(24.dp).semantics { contentDescription = "缓冲中" }
                )
            }
        }

        if ((isLandscape && monitorMode != MonitorMode.Off) || (monitorMode == MonitorMode.Off && playbackState == Player.STATE_BUFFERING && playbackError == null)) {
            val placement = if (monitorMode == MonitorMode.Off) {
                Modifier.align(Alignment.Center).padding(top = 76.dp)
            } else {
                Modifier.align(Alignment.TopStart)
                    .windowInsetsPadding(safeTop)
                    .padding(start = 10.dp, top = if (showControls) 54.dp else 10.dp)
            }
            PlaybackMonitor(player, meter, enhancement, monitorMode, placement)
        }

        SeekFeedback(frames, seekPreview, duration, gestureMessage, Modifier.align(Alignment.Center))

        if (controlsLocked) {
            PlayerIconButton(
                icon = PlayerIcon.LockClosed,
                contentDescription = "解锁",
                onClick = onToggleLock,
                containerColor = Color.Black.copy(alpha = 0.58f),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .windowInsetsPadding(safeSides)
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
                onTools = onTools,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .windowInsetsPadding(safeTop)
                    .padding(horizontal = if (isLandscape) 16.dp else 6.dp, vertical = 4.dp)
            )

            if (!isSeeking && gestureMessage == null && playbackState != Player.STATE_BUFFERING) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 32.dp else 16.dp)) {
                        PlayerIconButton(PlayerIcon.SkipPrevious, "上一集", onPrevious, sizeDp = 48,
                            containerColor = Color.Black.copy(alpha = 0.32f))
                        CenterPlaybackControls(isLandscape, isPlaying, onTogglePlay)
                        PlayerIconButton(PlayerIcon.SkipNext, "下一集", onNext, sizeDp = 48,
                            containerColor = Color.Black.copy(alpha = 0.32f))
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
                onSeekTo = onSeekTo,
                onPreviewSeek = { seekPreview.value = it },
                onShowEpisodes = onShowEpisodes,
                onRotate = onRotate,
                onShowSpeed = onShowSpeed,
                isLandscape = isLandscape,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                    .padding(horizontal = if (isLandscape) 20.dp else 8.dp, vertical = if (isLandscape) 8.dp else 2.dp)
            )
        }

        if (speedMenuExpanded) {
            Box(Modifier.matchParentSize().clickable(
                interactionSource = null, indication = null,
                onClickLabel = "关闭倍速", onClick = onToggleControls
            ))
            SpeedSlider(
                playbackSpeed, onSelectSpeed,
                Modifier.align(Alignment.CenterEnd)
                    .safeDrawingPadding()
                    .padding(end = if (isLandscape) 20.dp else 10.dp, top = 8.dp, bottom = 8.dp)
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
    onTools: () -> Unit,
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
        PlayerIconButton(PlayerIcon.More, "更多播放选项", onTools, sizeDp = buttonSize, iconSizeDp = iconSize)
    }
}

@Composable
internal fun PlaybackChoice(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    top.yukonga.miuix.kmp.basic.Button(
        onClick = onClick,
        modifier = modifier.semantics { this.selected = selected },
        minWidth = 0.dp,
        minHeight = 46.dp,
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(horizontal = 3.dp, vertical = 8.dp),
        colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors(
            color = if (selected) colors.primary else colors.surfaceVariant
        )
    ) {
        top.yukonga.miuix.kmp.basic.Text(label, color = if (selected) colors.onPrimary else colors.onSurface,
            style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun CenterPlaybackControls(
    isLandscape: Boolean,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlayerIconButton(
        icon = if (isPlaying) PlayerIcon.Pause else PlayerIcon.Play,
        contentDescription = if (isPlaying) "暂停播放" else "播放",
        onClick = onTogglePlay,
        containerColor = if (isPlaying) Color.Black.copy(alpha = 0.48f) else Color(0xDD256BE8),
        sizeDp = if (isLandscape) 72 else 56,
        iconSizeDp = if (isLandscape) 38 else 30,
        modifier = modifier
    )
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
    onSeekTo: (Long) -> Unit,
    onPreviewSeek: (Long?) -> Unit,
    onShowEpisodes: () -> Unit,
    onRotate: () -> Unit,
    onShowSpeed: () -> Unit,
    isLandscape: Boolean,
    modifier: Modifier = Modifier
) {
    val buttonSize = if (isLandscape) 48 else 42
    val iconSize = if (isLandscape) 24 else 21
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (isLandscape) 2.dp else 0.dp)
    ) {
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
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                PlayerPositionLabel(currentPosition, seekPreview)
                Text(" / ${formatPlaybackTime(duration)}", color = Color.White.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, maxLines = 1)
            }
            PlayerIconButton(
                icon = PlayerIcon.Episodes,
                contentDescription = "选集面板",
                onClick = onShowEpisodes,
                sizeDp = buttonSize,
                iconSizeDp = iconSize
            )
            SpeedButton(text = formatSpeed(playbackSpeed), onClick = onShowSpeed)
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
    MedeoDialog(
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
        Checkbox(
            checked = selected,
            onCheckedChange = null,
            modifier = Modifier.padding(10.dp)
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
            .height(30.dp)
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
        shape = RoundedCornerShape(20.dp),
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
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = error,
                color = MaterialTheme.colorScheme.onErrorContainer,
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
            color = Color.White,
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
    val currentSource = detail.playSources.getOrNull(selectedPlaySourceIndex)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("选集", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Text("共 ${currentSource?.episodes.orEmpty().size} 集", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                modifier = Modifier.fillMaxSize().safeDrawingPadding(),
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
    IconButton(
        onClick = onClick,
        modifier = modifier.size(sizeDp.dp).semantics { this.contentDescription = contentDescription },
        backgroundColor = containerColor,
        cornerRadius = (sizeDp / 2).dp
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            PlayerIconCanvas(icon, Modifier.size(iconSizeDp.dp))
        }
    }
}

@Composable
private fun SpeedButton(text: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = "倍速 $text" },
        cornerRadius = 22.dp,
        backgroundColor = Color.White.copy(alpha = 0.18f)
    ) {
        Text(text, Modifier.padding(horizontal = 13.dp), color = Color.White,
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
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
internal fun GestureMessage(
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
            color = Color.White,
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

internal data class ResizeOption(
    val mode: Int,
    val label: String
)

@androidx.annotation.OptIn(UnstableApi::class)
internal val resizeOptions = listOf(
    ResizeOption(AspectRatioFrameLayout.RESIZE_MODE_FIT, "适应"),
    ResizeOption(AspectRatioFrameLayout.RESIZE_MODE_FILL, "填充"),
    ResizeOption(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, "裁剪")
)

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

internal fun formatSpeed(speed: Float): String =
    if (speed % 1f == 0f) {
        "${speed.roundToInt()}x"
    } else {
        "${"%.2f".format(speed).trimEnd('0').trimEnd('.')}x"
    }

internal fun formatPlaybackTime(timeMs: Long): String {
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
