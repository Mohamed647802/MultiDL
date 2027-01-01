package com.multidl.app.ui.screens

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.multidl.app.MainActivity
import com.multidl.app.core.DownloadTask
import com.multidl.app.core.PlayerSettings
import com.multidl.app.data.PlayerPositionStore
import com.multidl.app.ui.components.UiStrings
import com.multidl.app.ui.components.formatBytes
import com.multidl.app.ui.theme.AppBorder
import com.multidl.app.ui.theme.AppDanger
import com.multidl.app.ui.theme.AppPrimary
import com.multidl.app.ui.theme.AppSecondary
import com.multidl.app.ui.theme.AppSurface
import com.multidl.app.ui.theme.AppSurfaceElevated
import com.multidl.app.ui.theme.AppTextPrimary
import com.multidl.app.ui.theme.AppTextSecondary
import com.multidl.app.ui.theme.AppWarning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs

private enum class GestureDragMode {
    NONE,
    UNDECIDED,
    BRIGHTNESS,
    VOLUME,
    HORIZONTAL_SEEK
}

private data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    initialTask: DownloadTask,
    playlist: List<DownloadTask>,
    playerSettings: PlayerSettings,
    strings: UiStrings,
    onClose: () -> Unit,
    onOpenExternal: (DownloadTask) -> Unit,
    onShare: (DownloadTask) -> Unit
) {
    val playerLayoutDirection = if (playerSettings.forceLtrPlayerLayout) {
        LayoutDirection.Ltr
    } else {
        LocalLayoutDirection.current
    }
    val useEnglishPlayerUi = playerSettings.forceLtrPlayerLayout || !strings.isArabic

    CompositionLocalProvider(LocalLayoutDirection provides playerLayoutDirection) {
        VideoPlayerContent(
            initialTask = initialTask,
            playlist = playlist,
            playerSettings = playerSettings,
            useEnglishUi = useEnglishPlayerUi,
            onClose = onClose,
            onOpenExternal = onOpenExternal,
            onShare = onShare
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayerContent(
    initialTask: DownloadTask,
    playlist: List<DownloadTask>,
    playerSettings: PlayerSettings,
    useEnglishUi: Boolean,
    onClose: () -> Unit,
    onOpenExternal: (DownloadTask) -> Unit,
    onShare: (DownloadTask) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val mainActivity = context as? MainActivity
    val lifecycleOwner = context as? LifecycleOwner
    val coroutineScope = rememberCoroutineScope()
    val isInPipMode = mainActivity?.isInPipModeState?.value == true

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    val safePlaylist = remember(playlist, initialTask) {
        if (playlist.any { it.id == initialTask.id }) playlist else listOf(initialTask) + playlist
    }
    var currentIndex by remember(initialTask.id) {
        mutableIntStateOf(safePlaylist.indexOfFirst { it.id == initialTask.id }.coerceAtLeast(0))
    }
    val currentTask = safePlaylist.getOrElse(currentIndex) { initialTask }
    val isAudioOnly = currentTask.outputFormat.isAudioOnly

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekSliderMs by remember { mutableFloatStateOf(0f) }

    // Container & real rendered video dimensions for strict video-frame gesture bounds
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var videoPixelRatio by remember { mutableFloatStateOf(1f) }
    var autoRotatedForTaskId by remember { mutableStateOf<String?>(null) }

    // Pinch-to-Zoom state
    var pinchScale by remember(currentTask.id) { mutableFloatStateOf(1.0f) }

    // Subtitles (CC / SRT / VTT) state
    var subtitleCues by remember(currentTask.id) { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var subtitlesEnabled by remember(currentTask.id) { mutableStateOf(true) }
    var subtitleFontSizeSp by remember(playerSettings.subtitleFontSizeSp) {
        mutableIntStateOf(playerSettings.subtitleFontSizeSp.coerceIn(12, 32))
    }
    var subtitleFileName by remember(currentTask.id) { mutableStateOf<String?>(null) }
    var showSubtitleDialog by remember { mutableStateOf(false) }

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }
    var repeatOne by remember { mutableStateOf(false) }
    var playbackSpeed by remember(playerSettings.defaultPlaybackSpeed) {
        mutableFloatStateOf(playerSettings.defaultPlaybackSpeed.coerceIn(0.25f, 3.0f))
    }
    var isLongPressBoosting by remember { mutableStateOf(false) }
    var resizeModeIndex by remember(playerSettings.defaultResizeMode) {
        mutableIntStateOf(playerSettings.defaultResizeMode.coerceIn(0, 2))
    }
    var audioBoostPercent by remember(playerSettings.defaultAudioBoostPercent) {
        mutableIntStateOf(playerSettings.defaultAudioBoostPercent.coerceIn(100, 200))
    }
    var loopStartMs by remember(currentTask.id) { mutableStateOf<Long?>(null) }
    var loopEndMs by remember(currentTask.id) { mutableStateOf<Long?>(null) }
    var playerError by remember { mutableStateOf<String?>(null) }

    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showBoostDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var sleepRemainingSec by remember { mutableLongStateOf(0L) }

    var hudLabel by remember { mutableStateOf<String?>(null) }
    var hudIconType by remember { mutableStateOf("info") }
    var hudTrigger by remember { mutableLongStateOf(0L) }

    var loudnessEnhancer by remember { mutableStateOf<LoudnessEnhancer?>(null) }

    fun showHud(label: String, type: String = "info") {
        hudLabel = label
        hudIconType = type
        hudTrigger = System.currentTimeMillis()
    }

    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val parsed = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        parseSrtOrVtt(it.readText())
                    }.orEmpty()
                }.getOrDefault(emptyList())
                withContext(Dispatchers.Main) {
                    if (parsed.isNotEmpty()) {
                        subtitleCues = parsed
                        subtitlesEnabled = true
                        subtitleFileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Subtitle"
                        showHud("CC: ${parsed.size} lines")
                    } else {
                        showHud(if (useEnglishUi) "Invalid subtitle file" else "ملف ترجمة غير صالح")
                    }
                }
            }
        }
    }

    val seekStepSec = playerSettings.seekStepSeconds.coerceIn(3, 60)
    val seekStepMs = seekStepSec * 1000L

    val videoRect = remember(containerSize, videoWidth, videoHeight, videoPixelRatio, resizeModeIndex, isAudioOnly) {
        computeVideoRect(
            containerWidth = containerSize.width.toFloat(),
            containerHeight = containerSize.height.toFloat(),
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            pixelRatio = videoPixelRatio,
            resizeModeIndex = resizeModeIndex,
            isAudioOnly = isAudioOnly
        )
    }

    fun isInsideGestureZone(offset: Offset): Boolean {
        if (!playerSettings.gesturesOnlyInVideoArea || isAudioOnly) return true
        if (videoRect.isEmpty) return true
        return videoRect.contains(offset)
    }

    val resizeMode = when (resizeModeIndex) {
        1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
    val resizeLabel = when (resizeModeIndex) {
        1 -> if (useEnglishUi) "Zoom" else "ملء الشاشة (Zoom)"
        2 -> if (useEnglishUi) "Stretch" else "تمديد (Stretch)"
        else -> if (useEnglishUi) "Fit" else "ملائمة (Fit)"
    }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }

    fun applyAudioBoost(sessionId: Int, percent: Int) {
        runCatching {
            if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId <= 0) return
            if (percent <= 100) {
                loudnessEnhancer?.enabled = false
                return
            }
            val enhancer = loudnessEnhancer ?: LoudnessEnhancer(sessionId).also { loudnessEnhancer = it }
            val gainMb = ((percent - 100) * 12).coerceIn(0, 1500)
            enhancer.setTargetGain(gainMb)
            enhancer.enabled = true
        }
    }

    fun resolveTaskUri(task: DownloadTask): Uri? {
        if (!task.outputFileUri.isNullOrBlank()) return Uri.parse(task.outputFileUri)
        if (!task.outputFilePath.isNullOrBlank()) {
            val f = File(task.outputFilePath)
            if (f.exists()) return Uri.fromFile(f)
        }
        return null
    }

    fun captureCleanFrameSnapshot() {
        val uri = resolveTaskUri(currentTask)
        if (uri == null || isAudioOnly) return
        val posUs = (exoPlayer.currentPosition.coerceAtLeast(0L)) * 1000L
        val titleSafe = currentTask.title.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").take(50).ifBlank { "Frame" }
        showHud(if (useEnglishUi) "Capturing..." else "جاري التقاط اللقطة...")
        coroutineScope.launch(Dispatchers.IO) {
            val ok = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    val bmp = retriever.getFrameAtTime(posUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: retriever.getFrameAtTime(posUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: return@runCatching false
                    saveSnapshotToGallery(context, bmp, "${titleSafe}_${System.currentTimeMillis()}.jpg")
                    bmp.recycle()
                    true
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrDefault(false)
            withContext(Dispatchers.Main) {
                showHud(
                    if (ok) {
                        if (useEnglishUi) "Snapshot saved to Gallery 📸" else "تم حفظ اللقطة في المعرض 📸"
                    } else {
                        if (useEnglishUi) "Snapshot failed" else "تعذر التقاط الصورة"
                    }
                )
            }
        }
    }

    fun switchTrack(newIndex: Int) {
        if (newIndex !in safePlaylist.indices || newIndex == currentIndex) return
        if (playerSettings.rememberPlaybackPosition) {
            PlayerPositionStore.savePosition(context, currentTask.id, exoPlayer.currentPosition, exoPlayer.duration)
        }
        currentIndex = newIndex
    }

    fun loadTaskIntoPlayer(task: DownloadTask) {
        playerError = null
        loopStartMs = null
        loopEndMs = null
        pinchScale = 1.0f
        subtitleCues = emptyList()
        subtitleFileName = null

        val uri = resolveTaskUri(task)
        if (uri == null) {
            playerError = if (useEnglishUi) "File not found on device" else "الملف غير موجود على الجهاز"
            return
        }
        val savedPos = if (playerSettings.rememberPlaybackPosition) {
            PlayerPositionStore.getPosition(context, task.id)
        } else 0L

        exoPlayer.stop()
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.repeatMode = if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        exoPlayer.prepare()
        if (savedPos > 0L) exoPlayer.seekTo(savedPos)
        exoPlayer.playWhenReady = true

        // Auto-discover companion .srt file in Downloads/MultiDL/Subtitles or next to video
        coroutineScope.launch(Dispatchers.IO) {
            val found = findCompanionSubtitleFile(task)
            if (found != null) {
                val parsed = runCatching { parseSrtOrVtt(found.readText(Charsets.UTF_8)) }.getOrDefault(emptyList())
                if (parsed.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        subtitleCues = parsed
                        subtitleFileName = found.name
                        subtitlesEnabled = true
                    }
                }
            }
        }
    }

    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            mainActivity?.isPlayerActivelyPlaying = false
            if (playerSettings.rememberPlaybackPosition) {
                runCatching {
                    PlayerPositionStore.savePosition(
                        context,
                        currentTask.id,
                        exoPlayer.currentPosition,
                        exoPlayer.duration
                    )
                }
            }
            runCatching { loudnessEnhancer?.release() }
            exoPlayer.release()
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(lifecycleOwner, playerSettings.backgroundAudioPlayback) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val currentlyInPip = mainActivity?.isInPipModeState?.value == true
                if (!currentlyInPip && !playerSettings.backgroundAudioPlayback) {
                    exoPlayer.pause()
                }
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    DisposableEffect(exoPlayer, currentIndex, safePlaylist.size, playerSettings.autoPlayNext, repeatOne) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                mainActivity?.isPlayerActivelyPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = (playbackState == Player.STATE_BUFFERING)
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    applyAudioBoost(exoPlayer.audioSessionId, audioBoostPercent)
                }
                if (playbackState == Player.STATE_ENDED && !repeatOne && playerSettings.autoPlayNext) {
                    if (currentIndex < safePlaylist.lastIndex) {
                        switchTrack(currentIndex + 1)
                    }
                }
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    videoWidth = size.width
                    videoHeight = size.height
                    videoPixelRatio = size.pixelWidthHeightRatio
                    mainActivity?.lastVideoAspectWidth = size.width
                    mainActivity?.lastVideoAspectHeight = size.height

                    if (playerSettings.autoLandscapeWideVideos &&
                        autoRotatedForTaskId != currentTask.id &&
                        size.width > size.height &&
                        !isInPipMode
                    ) {
                        autoRotatedForTaskId = currentTask.id
                        isLandscape = true
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                playerError = error.localizedMessage
                    ?: if (useEnglishUi) "Failed to play media" else "تعذر تشغيل هذا الملف"
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    LaunchedEffect(currentTask.id) {
        loadTaskIntoPlayer(currentTask)
    }

    LaunchedEffect(repeatOne) {
        exoPlayer.repeatMode = if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    LaunchedEffect(playbackSpeed, isLongPressBoosting, playerSettings.longPressSpeed) {
        val activeSpeed = if (isLongPressBoosting) playerSettings.longPressSpeed else playbackSpeed
        exoPlayer.playbackParameters = PlaybackParameters(activeSpeed.coerceIn(0.25f, 4.0f))
    }

    LaunchedEffect(audioBoostPercent) {
        applyAudioBoost(exoPlayer.audioSessionId, audioBoostPercent)
    }

    LaunchedEffect(exoPlayer, currentTask.id, loopStartMs, loopEndMs) {
        var ticks = 0
        while (true) {
            if (!isSeeking) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                currentPosMs = pos
                durationMs = exoPlayer.duration.coerceAtLeast(0L)
                seekSliderMs = pos.toFloat()

                val a = loopStartMs
                val b = loopEndMs
                if (a != null && b != null && b > a + 400L && pos >= b) {
                    exoPlayer.seekTo(a)
                }
            }
            ticks++
            if (ticks % 12 == 0 && durationMs > 0L && playerSettings.rememberPlaybackPosition) {
                PlayerPositionStore.savePosition(context, currentTask.id, currentPosMs, durationMs)
            }
            delay(200L)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, isLocked, isAudioOnly, isInPipMode, playerSettings.controlsTimeoutSeconds) {
        if (controlsVisible && isPlaying && !isLocked && !isAudioOnly && !isInPipMode) {
            delay(playerSettings.controlsTimeoutSeconds.coerceIn(2, 12) * 1000L)
            if (isPlaying && !isSeeking) controlsVisible = false
        }
    }

    LaunchedEffect(hudTrigger) {
        if (hudTrigger > 0L) {
            delay(1000L)
            hudLabel = null
        }
    }

    LaunchedEffect(sleepRemainingSec) {
        if (sleepRemainingSec > 0L) {
            delay(1000L)
            val next = sleepRemainingSec - 1L
            sleepRemainingSec = next
            if (next == 0L) {
                exoPlayer.pause()
                showHud(if (useEnglishUi) "Sleep Timer Ended" else "انتهى مؤقت النوم", "info")
            }
        }
    }

    fun seekRelative(deltaMs: Long) {
        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, exoPlayer.duration.coerceAtLeast(0L))
        exoPlayer.seekTo(target)
        currentPosMs = target
        seekSliderMs = target.toFloat()
        val sec = deltaMs / 1000L
        showHud(if (sec > 0) "+${sec}s" else "${sec}s", "seek")
    }

    fun toggleOrientation() {
        isLandscape = !isLandscape
        activity?.requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }
    }

    fun cycleAbLoop() {
        when {
            loopStartMs == null -> {
                loopStartMs = currentPosMs
                loopEndMs = null
                showHud("A: ${formatTimeMs(currentPosMs)}")
            }
            loopEndMs == null -> {
                val a = loopStartMs ?: 0L
                if (currentPosMs > a + 500L) {
                    loopEndMs = currentPosMs
                    showHud("A-B: ${formatTimeMs(a)} → ${formatTimeMs(currentPosMs)}")
                } else {
                    loopStartMs = null
                    showHud(if (useEnglishUi) "A-B Loop Cleared" else "تم إلغاء التكرار A-B")
                }
            }
            else -> {
                loopStartMs = null
                loopEndMs = null
                showHud(if (useEnglishUi) "A-B Loop Off" else "تكرار A-B: متوقف")
            }
        }
    }

    val activeSubtitleText = remember(subtitleCues, subtitlesEnabled, currentPosMs) {
        if (!subtitlesEnabled || subtitleCues.isEmpty()) null
        else subtitleCues.firstOrNull { currentPosMs in it.startMs..it.endMs }?.text
    }

    BackHandler(enabled = !isInPipMode) {
        if (isLocked) {
            showHud(if (useEnglishUi) "Unlock screen first" else "افتح قفل الشاشة أولاً")
        } else {
            onClose()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
            // Dedicated 2-finger Pinch-to-Zoom (ONLY consumes when >= 2 pointers pressed, zero conflict with 1-finger gestures!)
            .pointerInput(isLocked, isInPipMode, isAudioOnly, playerSettings.pinchToZoomEnabled) {
                if (!playerSettings.pinchToZoomEnabled || isAudioOnly) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2 && !isLocked && !isInPipMode) {
                            val zoomChange = event.calculateZoom()
                            if (abs(zoomChange - 1f) > 0.005f) {
                                pinchScale = (pinchScale * zoomChange).coerceIn(1.0f, 3.0f)
                                showHud("Zoom: ${(pinchScale * 100).toInt()}%")
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            // Tap, Double-Tap Seek (inside video frame), Long-Press Speed Boost (ANYWHERE on screen by default!)
            .pointerInput(isLocked, isInPipMode, videoRect, playerSettings, seekStepMs) {
                detectTapGestures(
                    onPress = {
                        tryAwaitRelease()
                        if (isLongPressBoosting) {
                            isLongPressBoosting = false
                        }
                    },
                    onTap = {
                        if (!isInPipMode) {
                            controlsVisible = !controlsVisible
                        }
                    },
                    onDoubleTap = { offset ->
                        if (isLocked || isInPipMode || !playerSettings.doubleTapSeekEnabled) return@detectTapGestures
                        if (!isInsideGestureZone(offset)) return@detectTapGestures
                        val centerX = if (!videoRect.isEmpty) videoRect.center.x else (size.width / 2f)
                        if (offset.x < centerX) {
                            seekRelative(-seekStepMs)
                        } else {
                            seekRelative(seekStepMs)
                        }
                    },
                    onLongPress = { offset ->
                        if (isLocked || isInPipMode || !playerSettings.longPressSpeedEnabled) return@detectTapGestures
                        if (!playerSettings.longPressAnywhereOnScreen && !isInsideGestureZone(offset)) {
                            return@detectTapGestures
                        }
                        isLongPressBoosting = true
                    }
                )
            }
            // Unified 1-finger Drag: Brightness (Left in video frame), Volume (Right in video frame), Horizontal Seek
            .pointerInput(isLocked, isInPipMode, videoRect, playerSettings, activity) {
                var mode = GestureDragMode.NONE
                var totalDx = 0f
                var totalDy = 0f
                var startX = 0f
                var accumBrightness = 0.5f
                var accumVolume = 0.5f
                var seekStartPos = 0L
                var seekTargetPos = 0L

                detectDragGestures(
                    onDragStart = { startOffset ->
                        if (isLocked || isInPipMode || !isInsideGestureZone(startOffset)) {
                            mode = GestureDragMode.NONE
                            return@detectDragGestures
                        }
                        mode = GestureDragMode.UNDECIDED
                        totalDx = 0f
                        totalDy = 0f
                        startX = startOffset.x
                        accumBrightness = activity?.window?.attributes?.screenBrightness
                            ?.takeIf { it in 0.01f..1f } ?: 0.5f
                        accumVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
                        seekStartPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                        seekTargetPos = seekStartPos
                    },
                    onDrag = { change, dragAmount ->
                        if (mode == GestureDragMode.NONE) return@detectDragGestures
                        change.consume()
                        totalDx += dragAmount.x
                        totalDy += dragAmount.y

                        if (mode == GestureDragMode.UNDECIDED) {
                            if (abs(totalDx) > 16f || abs(totalDy) > 16f) {
                                mode = if (abs(totalDx) > abs(totalDy)) {
                                    if (playerSettings.enableHorizontalSeekGesture) GestureDragMode.HORIZONTAL_SEEK
                                    else GestureDragMode.NONE
                                } else {
                                    if (playerSettings.enableBrightnessVolumeGestures) {
                                        val centerX = if (!videoRect.isEmpty) videoRect.center.x else (size.width / 2f)
                                        if (startX < centerX) GestureDragMode.BRIGHTNESS else GestureDragMode.VOLUME
                                    } else GestureDragMode.NONE
                                }
                            } else {
                                return@detectDragGestures
                            }
                        }

                        val refHeight = (if (!videoRect.isEmpty) videoRect.height else size.height.toFloat()).coerceAtLeast(240f)
                        val refWidth = (if (!videoRect.isEmpty) videoRect.width else size.width.toFloat()).coerceAtLeast(240f)

                        when (mode) {
                            GestureDragMode.BRIGHTNESS -> {
                                val delta = -dragAmount.y / (refHeight * 0.85f)
                                accumBrightness = (accumBrightness + delta).coerceIn(0.05f, 1.0f)
                                activity?.window?.let { win ->
                                    val lp = win.attributes
                                    lp.screenBrightness = accumBrightness
                                    win.attributes = lp
                                }
                                showHud("${(accumBrightness * 100).toInt()}%", "brightness")
                            }
                            GestureDragMode.VOLUME -> {
                                val delta = -dragAmount.y / (refHeight * 0.85f)
                                accumVolume = (accumVolume + delta).coerceIn(0f, 1.0f)
                                val targetVol = (accumVolume * maxVolume).toInt().coerceIn(0, maxVolume)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                showHud("${(accumVolume * 100).toInt()}%", "volume")
                            }
                            GestureDragMode.HORIZONTAL_SEEK -> {
                                val maxDur = exoPlayer.duration.coerceAtLeast(0L)
                                if (maxDur > 0L) {
                                    val deltaSec = ((totalDx / refWidth) * 90f).toLong()
                                    seekTargetPos = (seekStartPos + deltaSec * 1000L).coerceIn(0L, maxDur)
                                    isSeeking = true
                                    seekSliderMs = seekTargetPos.toFloat()
                                    val sign = if (deltaSec >= 0) "+" else ""
                                    showHud("${formatTimeMs(seekTargetPos)} ($sign${deltaSec}s)", "seek")
                                }
                            }
                            else -> Unit
                        }
                    },
                    onDragEnd = {
                        if (mode == GestureDragMode.HORIZONTAL_SEEK) {
                            exoPlayer.seekTo(seekTargetPos)
                            currentPosMs = seekTargetPos
                            isSeeking = false
                        }
                        mode = GestureDragMode.NONE
                    },
                    onDragCancel = {
                        if (mode == GestureDragMode.HORIZONTAL_SEEK) isSeeking = false
                        mode = GestureDragMode.NONE
                    }
                )
            }
    ) {
        // 1. Video Surface (with Pinch-to-Zoom graphicsLayer) OR Audio Artwork View
        if (!isAudioOnly) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        keepScreenOn = true
                        player = exoPlayer
                        this.resizeMode = resizeMode
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { pv ->
                    pv.player = exoPlayer
                    pv.resizeMode = resizeMode
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = pinchScale,
                        scaleY = pinchScale
                    )
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF0D1526), Color(0xFF060910))))
                    .padding(32.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = AppSurfaceElevated,
                    border = BorderStroke(1.dp, AppPrimary.copy(alpha = 0.4f)),
                    modifier = Modifier.size(180.dp)
                ) {
                    if (!currentTask.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = currentTask.thumbnailUrl,
                            contentDescription = currentTask.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = AppPrimary, modifier = Modifier.size(72.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = currentTask.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${currentTask.qualityLabel} • ${currentTask.outputFormat.extension.uppercase()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppSecondary
                )
            }
        }

        // 2. Active Subtitle Overlay (CC)
        if (!activeSubtitleText.isNullOrBlank() && !isInPipMode) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        bottom = if (controlsVisible && !isLocked) 118.dp else 28.dp
                    )
            ) {
                Text(
                    text = activeSubtitleText,
                    color = Color.White,
                    fontSize = subtitleFontSizeSp.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // 3. Quick Reset Zoom Pill when pinched
        if (pinchScale > 1.03f && !isInPipMode && !isLocked) {
            Surface(
                onClick = {
                    pinchScale = 1.0f
                    showHud("Zoom: 100%")
                },
                color = AppSurface.copy(alpha = 0.85f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, AppPrimary),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 58.dp, end = 14.dp)
            ) {
                Text(
                    text = "${(pinchScale * 100).toInt()}% ↺",
                    color = AppPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // 4. Buffering indicator
        if (isBuffering && playerError == null && !isInPipMode) {
            CircularProgressIndicator(color = AppPrimary, modifier = Modifier.align(Alignment.Center))
        }

        // 5. Error Overlay
        if (!isInPipMode) {
            playerError?.let { err ->
                Surface(
                    color = AppSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, AppDanger.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Text(text = err, color = Color(0xFFFCA5A5), style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { loadTaskIntoPlayer(currentTask) },
                                colors = ButtonDefaults.buttonColors(containerColor = AppPrimary)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (useEnglishUi) "Retry" else "إعادة المحاولة")
                            }
                            OutlinedButton(onClick = { onOpenExternal(currentTask) }) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (useEnglishUi) "External" else "مشغّل خارجي")
                            }
                        }
                    }
                }
            }
        }

        // 6. Long-Press Speed Boost Active Pill
        AnimatedVisibility(
            visible = isLongPressBoosting && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 20.dp)
        ) {
            Surface(
                color = AppPrimary.copy(alpha = 0.94f),
                shape = RoundedCornerShape(24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                ) {
                    Icon(Icons.Rounded.FastForward, contentDescription = null, tint = Color(0xFF052E1C), modifier = Modifier.size(18.dp))
                    Text(
                        text = "${playerSettings.longPressSpeed}x",
                        color = Color(0xFF052E1C),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp
                    )
                }
            }
        }

        // 7. Gesture / Status HUD Pill
        AnimatedVisibility(
            visible = hudLabel != null && !isLongPressBoosting && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 62.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.80f),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, AppBorder)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    when (hudIconType) {
                        "brightness" -> Icon(Icons.Rounded.Brightness6, contentDescription = null, tint = AppPrimary, modifier = Modifier.size(18.dp))
                        "volume" -> Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = AppSecondary, modifier = Modifier.size(18.dp))
                        else -> Unit
                    }
                    Text(text = hudLabel.orEmpty(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }

        // 8. Screen Lock Button (when locked)
        if (isLocked && controlsVisible && !isInPipMode) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = CircleShape,
                border = BorderStroke(1.dp, AppPrimary),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(20.dp)
            ) {
                IconButton(onClick = {
                    isLocked = false
                    showHud(if (useEnglishUi) "Unlocked" else "تم فتح الشاشة")
                }) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Unlock", tint = AppPrimary)
                }
            }
        }

        // 9. Full Controls Overlay
        AnimatedVisibility(
            visible = !isLocked && !isInPipMode && (controlsVisible || isAudioOnly),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.78f),
                            0.24f to Color.Transparent,
                            0.72f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.88f)
                        )
                    )
            ) {
                // Top Bar: Back | Title | Snapshot | CC | PiP | Info | Sleep | Share
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentTask.title,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildList {
                            add(currentTask.qualityLabel)
                            if (safePlaylist.size > 1) add("${currentIndex + 1}/${safePlaylist.size}")
                            if (audioBoostPercent > 100) add("Boost $audioBoostPercent%")
                            if (sleepRemainingSec > 0L) add("⏱ ${formatTimeMs(sleepRemainingSec * 1000L)}")
                        }.joinToString(" • ")
                        Text(text = meta, color = AppTextSecondary, fontSize = 11.sp, maxLines = 1)
                    }

                    if (!isAudioOnly && playerSettings.showSnapshotButton) {
                        IconButton(onClick = { captureCleanFrameSnapshot() }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = "Snapshot", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }

                    if (!isAudioOnly) {
                        IconButton(onClick = { showSubtitleDialog = true }, modifier = Modifier.size(38.dp)) {
                            Icon(
                                Icons.Rounded.ClosedCaption,
                                contentDescription = "Subtitles",
                                tint = if (subtitlesEnabled && subtitleCues.isNotEmpty()) AppPrimary else Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    if (!isAudioOnly && playerSettings.pipEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        IconButton(
                            onClick = {
                                mainActivity?.enterVideoPipMode(
                                    videoWidth.takeIf { it > 0 } ?: 16,
                                    videoHeight.takeIf { it > 0 } ?: 9
                                )
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }

                    IconButton(onClick = { showInfoDialog = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Info, contentDescription = "Info", tint = Color.White, modifier = Modifier.size(19.dp))
                    }

                    IconButton(onClick = { showSleepDialog = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Rounded.Timer,
                            contentDescription = "Sleep Timer",
                            tint = if (sleepRemainingSec > 0L) AppPrimary else Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(onClick = { onShare(currentTask) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                }

                // Center Transport: Prev | -Ns | Play/Pause | +Ns | Next
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    if (safePlaylist.size > 1) {
                        IconButton(onClick = { switchTrack(currentIndex - 1) }, enabled = currentIndex > 0) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                contentDescription = "Prev",
                                tint = if (currentIndex > 0) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = { seekRelative(-seekStepMs) },
                        color = Color.Black.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.FastRewind, contentDescription = "-${seekStepSec}s", tint = Color.White, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("${seekStepSec}s", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    Surface(
                        color = AppPrimary.copy(alpha = 0.94f),
                        shape = CircleShape,
                        modifier = Modifier.size(62.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) {
                                    exoPlayer.pause()
                                } else {
                                    if (exoPlayer.playbackState == Player.STATE_ENDED) exoPlayer.seekTo(0L)
                                    exoPlayer.play()
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color(0xFF052E1C),
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = { seekRelative(seekStepMs) },
                        color = Color.Black.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text("${seekStepSec}s", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(Icons.Rounded.FastForward, contentDescription = "+${seekStepSec}s", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }

                    if (safePlaylist.size > 1) {
                        IconButton(onClick = { switchTrack(currentIndex + 1) }, enabled = currentIndex < safePlaylist.lastIndex) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = "Next",
                                tint = if (currentIndex < safePlaylist.lastIndex) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }

                // Bottom Bar: Seekbar + Tool Strip
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = formatTimeMs(if (isSeeking) seekSliderMs.toLong() else currentPosMs),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Slider(
                            value = seekSliderMs.coerceIn(0f, durationMs.coerceAtLeast(1L).toFloat()),
                            onValueChange = {
                                isSeeking = true
                                seekSliderMs = it
                            },
                            onValueChangeFinished = {
                                exoPlayer.seekTo(seekSliderMs.toLong())
                                currentPosMs = seekSliderMs.toLong()
                                isSeeking = false
                            },
                            valueRange = 0f..durationMs.coerceAtLeast(1L).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = AppPrimary,
                                activeTrackColor = AppPrimary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatTimeMs(durationMs),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(onClick = {
                            isLocked = true
                            controlsVisible = true
                            showHud(if (useEnglishUi) "Locked" else "تم قفل الشاشة")
                        }) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = "Lock", tint = Color.White, modifier = Modifier.size(21.dp))
                        }

                        TextButton(onClick = { showSpeedDialog = true }) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = AppSecondary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("${playbackSpeed}x", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        TextButton(onClick = { showBoostDialog = true }) {
                            Icon(
                                Icons.Rounded.GraphicEq,
                                contentDescription = "Boost",
                                tint = if (audioBoostPercent > 100) AppWarning else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                "${audioBoostPercent}%",
                                color = if (audioBoostPercent > 100) AppWarning else Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }

                        TextButton(onClick = { cycleAbLoop() }) {
                            val abText = when {
                                loopStartMs != null && loopEndMs != null -> "A↔B"
                                loopStartMs != null -> "A…"
                                else -> "A-B"
                            }
                            Text(
                                text = abText,
                                color = if (loopStartMs != null) AppPrimary else Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                        }

                        IconButton(onClick = {
                            repeatOne = !repeatOne
                            showHud(if (repeatOne) "Repeat: ON" else "Repeat: OFF")
                        }) {
                            Icon(
                                imageVector = if (repeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repeat",
                                tint = if (repeatOne) AppPrimary else Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        if (!isAudioOnly) {
                            IconButton(onClick = {
                                resizeModeIndex = (resizeModeIndex + 1) % 3
                                pinchScale = 1.0f
                                showHud(resizeLabel)
                            }) {
                                Icon(Icons.Rounded.AspectRatio, contentDescription = "Resize", tint = Color.White, modifier = Modifier.size(21.dp))
                            }

                            IconButton(onClick = { toggleOrientation() }) {
                                Icon(Icons.Rounded.ScreenRotation, contentDescription = "Rotate", tint = Color.White, modifier = Modifier.size(21.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Subtitles (CC) Dialog
    if (showSubtitleDialog) {
        AlertDialog(
            onDismissRequest = { showSubtitleDialog = false },
            containerColor = AppSurface,
            title = { Text(if (useEnglishUi) "Subtitles (CC)" else "الترجمة (CC)", color = AppTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = subtitleFileName ?: (if (useEnglishUi) "No subtitle loaded" else "لا توجد ترجمة محمّلة"),
                            color = AppTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = subtitlesEnabled,
                            onCheckedChange = { subtitlesEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = AppPrimary)
                        )
                    }
                    Button(
                        onClick = { subtitlePicker.launch(arrayOf("*/*")) },
                        colors = ButtonDefaults.buttonColors(containerColor = AppPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (useEnglishUi) "Load .SRT / .VTT File" else "اختيار ملف ترجمة (.srt / .vtt)", fontWeight = FontWeight.Bold)
                    }
                    Text(if (useEnglishUi) "Font Size" else "حجم خط الترجمة", color = AppTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(14, 18, 22, 26).forEach { sp ->
                            FilterChip(
                                selected = subtitleFontSizeSp == sp,
                                onClick = { subtitleFontSizeSp = sp },
                                label = { Text("${sp}sp", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AppPrimary.copy(alpha = 0.22f),
                                    selectedLabelColor = AppPrimary
                                )
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSubtitleDialog = false }) {
                    Text(if (useEnglishUi) "Done" else "تم", color = AppPrimary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Speed Selection Dialog
    if (showSpeedDialog) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            containerColor = AppSurface,
            title = { Text(if (useEnglishUi) "Playback Speed" else "سرعة التشغيل", color = AppTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    speeds.forEach { spd ->
                        val selected = playbackSpeed == spd
                        Surface(
                            onClick = {
                                playbackSpeed = spd
                                showSpeedDialog = false
                                showHud("${spd}x")
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) AppPrimary.copy(alpha = 0.22f) else AppSurfaceElevated,
                            border = BorderStroke(1.dp, if (selected) AppPrimary else AppBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (spd == 1.0f) "1.0x (Normal)" else "${spd}x",
                                color = if (selected) AppPrimary else AppTextPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) {
                    Text(if (useEnglishUi) "Close" else "إغلاق", color = AppTextSecondary)
                }
            }
        )
    }

    // Audio Boost Dialog
    if (showBoostDialog) {
        val levels = listOf(100, 125, 150, 175, 200)
        AlertDialog(
            onDismissRequest = { showBoostDialog = false },
            containerColor = AppSurface,
            title = { Text(if (useEnglishUi) "Audio Volume Boost" else "تضخيم الصوت", color = AppTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    levels.forEach { pct ->
                        val selected = audioBoostPercent == pct
                        Surface(
                            onClick = {
                                audioBoostPercent = pct
                                showBoostDialog = false
                                showHud("Boost: $pct%")
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) AppWarning.copy(alpha = 0.22f) else AppSurfaceElevated,
                            border = BorderStroke(1.dp, if (selected) AppWarning else AppBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (pct == 100) "100% (Normal)" else "$pct% (+${pct - 100}%)",
                                color = if (selected) AppWarning else AppTextPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBoostDialog = false }) {
                    Text(if (useEnglishUi) "Close" else "إغلاق", color = AppTextSecondary)
                }
            }
        )
    }

    // Sleep Timer Dialog
    if (showSleepDialog) {
        val options = listOf(0L to "Off", 15L * 60L to "15 min", 30L * 60L to "30 min", 45L * 60L to "45 min", 60L * 60L to "60 min")
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            containerColor = AppSurface,
            title = { Text(if (useEnglishUi) "Sleep Timer" else "مؤقت النوم", color = AppTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { (sec, label) ->
                        Surface(
                            onClick = {
                                sleepRemainingSec = sec
                                showSleepDialog = false
                                showHud("Timer: $label")
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = AppSurfaceElevated,
                            border = BorderStroke(1.dp, AppBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = label,
                                color = AppTextPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) {
                    Text(if (useEnglishUi) "Close" else "إغلاق", color = AppTextSecondary)
                }
            }
        )
    }

    // Media Info Dialog
    if (showInfoDialog) {
        val vf = exoPlayer.videoFormat
        val af = exoPlayer.audioFormat
        val infoLines = buildList {
            add("Title: ${currentTask.title}")
            add("Format: ${currentTask.outputFormat.extension.uppercase()} • ${currentTask.qualityLabel}")
            if (vf != null) {
                val fps = if (vf.frameRate > 0f) " @ ${vf.frameRate.toInt()}fps" else ""
                add("Video: ${vf.width}x${vf.height}$fps (${vf.codecs ?: vf.sampleMimeType ?: "—"})")
            }
            if (af != null) {
                add("Audio: ${af.sampleRate} Hz • ${af.channelCount}ch (${af.codecs ?: af.sampleMimeType ?: "—"})")
            }
            if (currentTask.outputFileSizeBytes > 0L) add("Size: ${formatBytes(currentTask.outputFileSizeBytes)}")
            add("Folder: ${currentTask.targetFolderLabel}")
        }
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            containerColor = AppSurface,
            title = { Text("Media Info", color = AppTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    infoLines.forEach { line ->
                        Text(text = line, color = AppTextSecondary, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        showInfoDialog = false
                        exoPlayer.pause()
                        onOpenExternal(currentTask)
                    }) {
                        Text("External", color = AppSecondary, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { showInfoDialog = false }) {
                        Text("OK", color = AppPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        )
    }
}

private fun saveSnapshotToGallery(context: Context, bitmap: Bitmap, fileName: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MultiDL")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    } else {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "MultiDL")
        if (!dir.exists()) dir.mkdirs()
        val dest = File(dir, fileName)
        FileOutputStream(dest).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
        MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf("image/jpeg"), null)
    }
}

private fun findCompanionSubtitleFile(task: DownloadTask): File? {
    val safeName = task.title.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").trim().take(110)
    val candidates = mutableListOf<File>()
    if (!task.outputFilePath.isNullOrBlank()) {
        val vFile = File(task.outputFilePath)
        candidates += File(vFile.parentFile, "${vFile.nameWithoutExtension}.srt")
    }
    val subDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MultiDL/Subtitles")
    candidates += File(subDir, "$safeName.srt")
    return candidates.firstOrNull { it.exists() && it.isFile }
}

private fun parseSrtOrVtt(raw: String): List<SubtitleCue> {
    val cues = mutableListOf<SubtitleCue>()
    val blocks = raw.replace("\r\n", "\n").replace('\r', '\n').split(Regex("\n\\s*\n"))
    val timeRegex = Regex("(\\d{1,2}:)?(\\d{2}):(\\d{2})[,.](\\d{3})\\s*-->\\s*(\\d{1,2}:)?(\\d{2}):(\\d{2})[,.](\\d{3})")

    fun toMs(hStr: String?, m: String, s: String, ms: String): Long {
        val h = hStr?.trimEnd(':')?.toLongOrNull() ?: 0L
        return h * 3600_000L + (m.toLongOrNull() ?: 0L) * 60_000L + (s.toLongOrNull() ?: 0L) * 1000L + (ms.toLongOrNull() ?: 0L)
    }

    for (block in blocks) {
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val timeIdx = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
        if (timeIdx == -1) continue
        val m = timeRegex.find(lines[timeIdx]) ?: continue
        val start = toMs(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
        val end = toMs(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
        val text = lines.drop(timeIdx + 1)
            .joinToString("\n")
            .replace(Regex("<[^>]+>"), "")
            .trim()
        if (text.isNotBlank() && end > start) {
            cues += SubtitleCue(start, end, text)
        }
    }
    return cues
}

private fun computeVideoRect(
    containerWidth: Float,
    containerHeight: Float,
    videoWidth: Int,
    videoHeight: Int,
    pixelRatio: Float,
    resizeModeIndex: Int,
    isAudioOnly: Boolean
): Rect {
    if (containerWidth <= 0f || containerHeight <= 0f) return Rect.Zero
    if (isAudioOnly || videoWidth <= 0 || videoHeight <= 0) {
        return Rect(0f, 0f, containerWidth, containerHeight)
    }
    if (resizeModeIndex == 1 || resizeModeIndex == 2) {
        return Rect(0f, 0f, containerWidth, containerHeight)
    }
    val videoAspect = ((videoWidth * pixelRatio) / videoHeight.toFloat()).coerceIn(0.1f, 10f)
    val containerAspect = containerWidth / containerHeight
    return if (videoAspect > containerAspect) {
        val renderedW = containerWidth
        val renderedH = containerWidth / videoAspect
        val top = (containerHeight - renderedH) / 2f
        Rect(0f, top, renderedW, top + renderedH)
    } else {
        val renderedH = containerHeight
        val renderedW = containerHeight * videoAspect
        val left = (containerWidth - renderedW) / 2f
        Rect(left, 0f, left + renderedW, renderedH)
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}
