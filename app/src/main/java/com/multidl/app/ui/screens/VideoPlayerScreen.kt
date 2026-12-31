package com.multidl.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.multidl.app.core.DownloadTask
import com.multidl.app.data.PlayerPositionStore
import com.multidl.app.ui.components.UiStrings
import com.multidl.app.ui.theme.AppBorder
import com.multidl.app.ui.theme.AppDanger
import com.multidl.app.ui.theme.AppPrimary
import com.multidl.app.ui.theme.AppSecondary
import com.multidl.app.ui.theme.AppSurface
import com.multidl.app.ui.theme.AppSurfaceElevated
import com.multidl.app.ui.theme.AppTextPrimary
import com.multidl.app.ui.theme.AppTextSecondary
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    initialTask: DownloadTask,
    playlist: List<DownloadTask>,
    strings: UiStrings,
    onClose: () -> Unit,
    onOpenExternal: (DownloadTask) -> Unit,
    onShare: (DownloadTask) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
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

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }
    var repeatOne by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var resizeModeIndex by remember { mutableIntStateOf(0) } // 0=Fit, 1=Zoom, 2=Fill
    var playerError by remember { mutableStateOf<String?>(null) }

    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var sleepRemainingSec by remember { mutableLongStateOf(0L) }

    var hudLabel by remember { mutableStateOf<String?>(null) }
    var hudIconType by remember { mutableStateOf("info") }
    var hudTrigger by remember { mutableLongStateOf(0L) }

    fun showHud(label: String, type: String = "info") {
        hudLabel = label
        hudIconType = type
        hudTrigger = System.currentTimeMillis()
    }

    val resizeMode = when (resizeModeIndex) {
        1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
    val resizeLabel = when (resizeModeIndex) {
        1 -> if (strings.isArabic) "ملء الشاشة (Zoom)" else "Zoom"
        2 -> if (strings.isArabic) "تمديد (Stretch)" else "Stretch"
        else -> if (strings.isArabic) "ملائمة (Fit)" else "Fit"
    }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }

    fun resolveTaskUri(task: DownloadTask): Uri? {
        if (!task.outputFileUri.isNullOrBlank()) {
            return Uri.parse(task.outputFileUri)
        }
        if (!task.outputFilePath.isNullOrBlank()) {
            val f = File(task.outputFilePath)
            if (f.exists()) return Uri.fromFile(f)
        }
        return null
    }

    fun loadTaskIntoPlayer(task: DownloadTask) {
        playerError = null
        val uri = resolveTaskUri(task)
        if (uri == null) {
            playerError = if (strings.isArabic) "الملف غير موجود على الجهاز" else "File not found on device"
            return
        }
        val savedPos = PlayerPositionStore.getPosition(context, task.id)
        exoPlayer.stop()
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.repeatMode = if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        exoPlayer.prepare()
        if (savedPos > 0L) {
            exoPlayer.seekTo(savedPos)
        }
        exoPlayer.playWhenReady = true
    }

    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            runCatching {
                PlayerPositionStore.savePosition(
                    context,
                    currentTask.id,
                    exoPlayer.currentPosition,
                    exoPlayer.duration
                )
            }
            exoPlayer.release()
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = (playbackState == Player.STATE_BUFFERING)
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                playerError = error.localizedMessage
                    ?: if (strings.isArabic) "تعذر تشغيل هذا الملف" else "Failed to play media"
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
    LaunchedEffect(playbackSpeed) {
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
    }

    LaunchedEffect(exoPlayer, currentTask.id) {
        var ticks = 0
        while (true) {
            if (!isSeeking) {
                currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                durationMs = exoPlayer.duration.coerceAtLeast(0L)
                seekSliderMs = currentPosMs.toFloat()
            }
            ticks++
            if (ticks % 10 == 0 && durationMs > 0L) {
                PlayerPositionStore.savePosition(context, currentTask.id, currentPosMs, durationMs)
            }
            delay(350L)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, isLocked, isAudioOnly) {
        if (controlsVisible && isPlaying && !isLocked && !isAudioOnly) {
            delay(3500L)
            if (isPlaying && !isSeeking) controlsVisible = false
        }
    }

    LaunchedEffect(hudTrigger) {
        if (hudTrigger > 0L) {
            delay(1100L)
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
                showHud(if (strings.isArabic) "انتهى مؤقت النوم — تم الإيقاف" else "Sleep timer ended", "info")
            }
        }
    }

    fun switchTrack(newIndex: Int) {
        if (newIndex !in safePlaylist.indices || newIndex == currentIndex) return
        PlayerPositionStore.savePosition(context, currentTask.id, exoPlayer.currentPosition, exoPlayer.duration)
        currentIndex = newIndex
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

    BackHandler(enabled = true) {
        if (isLocked) {
            showHud(if (strings.isArabic) "اضغط القفل لفتح الشاشة أولاً" else "Unlock screen first", "info")
        } else {
            onClose()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(isLocked) {
                detectTapGestures(
                    onTap = {
                        controlsVisible = !controlsVisible
                    },
                    onDoubleTap = { offset ->
                        if (isLocked) return@detectTapGestures
                        val half = size.width / 2f
                        if (offset.x < half) {
                            seekRelative(-10_000L)
                        } else {
                            seekRelative(10_000L)
                        }
                    }
                )
            }
            .pointerInput(isLocked, activity) {
                var accumBrightness = 0f
                var accumVolume = 0f
                var isLeftSide = true
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        if (isLocked) return@detectVerticalDragGestures
                        isLeftSide = startOffset.x < size.width / 2f
                        val currentBr = activity?.window?.attributes?.screenBrightness
                            ?.takeIf { it in 0.01f..1f } ?: 0.5f
                        accumBrightness = currentBr
                        accumVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (isLocked) return@detectVerticalDragGestures
                        change.consume()
                        val delta = -dragAmount / (size.height.coerceAtLeast(300) * 0.75f)
                        if (isLeftSide) {
                            accumBrightness = (accumBrightness + delta).coerceIn(0.05f, 1.0f)
                            activity?.window?.let { win ->
                                val lp = win.attributes
                                lp.screenBrightness = accumBrightness
                                win.attributes = lp
                            }
                            showHud("${(accumBrightness * 100).toInt()}%", "brightness")
                        } else {
                            accumVolume = (accumVolume + delta).coerceIn(0f, 1.0f)
                            val targetVol = (accumVolume * maxVolume).toInt().coerceIn(0, maxVolume)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                            showHud("${(accumVolume * 100).toInt()}%", "volume")
                        }
                    }
                )
            }
    ) {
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
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFF0D1526), Color(0xFF060910)))
                    )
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
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = AppPrimary,
                                modifier = Modifier.size(72.dp)
                            )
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

        if (isBuffering && playerError == null) {
            CircularProgressIndicator(
                color = AppPrimary,
                modifier = Modifier.align(Alignment.Center)
            )
        }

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
                    Text(
                        text = err,
                        color = Color(0xFFFCA5A5),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { loadTaskIntoPlayer(currentTask) },
                            colors = ButtonDefaults.buttonColors(containerColor = AppPrimary)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (strings.isArabic) "إعادة المحاولة" else "Retry")
                        }
                        OutlinedButton(onClick = { onOpenExternal(currentTask) }) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (strings.isArabic) "مشغّل خارجي" else "External")
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = hudLabel != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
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
                    Text(
                        text = hudLabel.orEmpty(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }

        if (isLocked && controlsVisible) {
            Surface(
                color = Color.Black.copy(alpha = 0.7f),
                shape = CircleShape,
                border = BorderStroke(1.dp, AppPrimary),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(20.dp)
            ) {
                IconButton(onClick = {
                    isLocked = false
                    showHud(if (strings.isArabic) "تم فتح الشاشة" else "Screen unlocked")
                }) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Unlock", tint = AppPrimary)
                }
            }
        }

        AnimatedVisibility(
            visible = !isLocked && (controlsVisible || isAudioOnly),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.75f),
                            0.25f to Color.Transparent,
                            0.72f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.85f)
                        )
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.close, tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentTask.title,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = buildList {
                            add(currentTask.qualityLabel)
                            if (safePlaylist.size > 1) add("${currentIndex + 1}/${safePlaylist.size}")
                            if (sleepRemainingSec > 0L) add("⏱ ${formatTimeMs(sleepRemainingSec * 1000L)}")
                        }.joinToString(" • ")
                        Text(text = sub, color = AppTextSecondary, fontSize = 11.sp, maxLines = 1)
                    }
                    IconButton(onClick = { showSleepDialog = true }) {
                        Icon(
                            Icons.Rounded.Timer,
                            contentDescription = "Sleep Timer",
                            tint = if (sleepRemainingSec > 0L) AppPrimary else Color.White
                        )
                    }
                    IconButton(onClick = { onShare(currentTask) }) {
                        Icon(Icons.Rounded.Share, contentDescription = strings.share, tint = Color.White)
                    }
                    IconButton(onClick = {
                        exoPlayer.pause()
                        onOpenExternal(currentTask)
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = strings.open, tint = Color.White)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    if (safePlaylist.size > 1) {
                        IconButton(
                            onClick = { switchTrack(currentIndex - 1) },
                            enabled = currentIndex > 0
                        ) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous",
                                tint = if (currentIndex > 0) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    IconButton(onClick = { seekRelative(-10_000L) }) {
                        Icon(Icons.Rounded.Replay10, contentDescription = "-10s", tint = Color.White, modifier = Modifier.size(34.dp))
                    }

                    Surface(
                        color = AppPrimary.copy(alpha = 0.92f),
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

                    IconButton(onClick = { seekRelative(10_000L) }) {
                        Icon(Icons.Rounded.Forward10, contentDescription = "+10s", tint = Color.White, modifier = Modifier.size(34.dp))
                    }

                    if (safePlaylist.size > 1) {
                        IconButton(
                            onClick = { switchTrack(currentIndex + 1) },
                            enabled = currentIndex < safePlaylist.lastIndex
                        ) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = "Next",
                                tint = if (currentIndex < safePlaylist.lastIndex) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 14.dp, vertical = 14.dp)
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
                            showHud(if (strings.isArabic) "تم قفل الشاشة" else "Screen locked")
                        }) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = "Lock", tint = Color.White)
                        }

                        TextButton(onClick = { showSpeedDialog = true }) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = AppSecondary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${playbackSpeed}x",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }

                        IconButton(onClick = {
                            repeatOne = !repeatOne
                            showHud(
                                if (repeatOne) {
                                    if (strings.isArabic) "تكرار الفيديو: مفعل" else "Repeat: ON"
                                } else {
                                    if (strings.isArabic) "تكرار الفيديو: متوقف" else "Repeat: OFF"
                                }
                            )
                        }) {
                            Icon(
                                imageVector = if (repeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repeat",
                                tint = if (repeatOne) AppPrimary else Color.White
                            )
                        }

                        if (!isAudioOnly) {
                            IconButton(onClick = {
                                resizeModeIndex = (resizeModeIndex + 1) % 3
                                showHud(resizeLabel)
                            }) {
                                Icon(Icons.Rounded.AspectRatio, contentDescription = "Resize", tint = Color.White)
                            }

                            IconButton(onClick = { toggleOrientation() }) {
                                Icon(Icons.Rounded.ScreenRotation, contentDescription = "Rotate", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSpeedDialog) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            containerColor = AppSurface,
            title = { Text(if (strings.isArabic) "سرعة التشغيل" else "Playback Speed", color = AppTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                text = if (spd == 1.0f) {
                                    if (strings.isArabic) "1.0x (عادي)" else "1.0x (Normal)"
                                } else "${spd}x",
                                color = if (selected) AppPrimary else AppTextPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) {
                    Text(strings.close, color = AppTextSecondary)
                }
            }
        )
    }

    if (showSleepDialog) {
        val options = listOf(
            0L to (if (strings.isArabic) "إيقاف المؤقت" else "Off"),
            15L * 60L to (if (strings.isArabic) "15 دقيقة" else "15 minutes"),
            30L * 60L to (if (strings.isArabic) "30 دقيقة" else "30 minutes"),
            60L * 60L to (if (strings.isArabic) "60 دقيقة" else "60 minutes")
        )
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            containerColor = AppSurface,
            title = { Text(if (strings.isArabic) "مؤقت النوم" else "Sleep Timer", color = AppTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { (sec, label) ->
                        Surface(
                            onClick = {
                                sleepRemainingSec = sec
                                showSleepDialog = false
                                showHud(label)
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
                    Text(strings.close, color = AppTextSecondary)
                }
            }
        )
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
