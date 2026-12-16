package com.marcow.bible.feature.devotion

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil3.compose.SubcomposeAsyncImage
import com.marcow.bible.core.designsystem.R
import com.marcow.bible.core.designsystem.theme.appColors
import com.marcow.bible.core.designsystem.theme.appRadii
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs
import android.graphics.Color as AndroidColor

/**
 * The inline YouTube player, replacing `DevotionYoutubePlayer` in
 * `legacy/flutter/lib/devotion_youtube_player.dart`.
 *
 * The Dart build put the iframe in a `WebView` through `youtube_player_flutter` and layered two
 * things over it: the player's own controls, and YouTube-app-style double-tap seek. Both survive
 * here. Fullscreen does not, and the reason is worth stating, because Flutter's handling of it was a
 * bug workaround rather than a feature.
 *
 * **Seek.** There is no `youtube_player_flutter` here, so the position and the duration come out of
 * the player over the JavaScript bridge rather than off a controller object, and
 * [clampSeekTarget] — the function the Dart build extracted into `youtube_seek_test.dart` and which
 * had no caller until this composable — is what turns the two into a target.
 *
 * **Asking is asynchronous, and that is parity rather than a compromise.** Flutter's own seek awaited
 * `Future.wait([controller.currentTime, controller.duration])` before it could clamp, so the answer
 * arrived a tick after the tap there too. What must not be lost is *when* the position is read: each
 * tap reads it again, at the moment of that tap, which is what makes three taps read 10 → 20 → 30
 * instead of each measuring from the position before the first.
 *
 * **Touches.** [detectTapGestures] owns the surface: one tap reveals or hides the Compose chrome,
 * transport and progress taps are routed from measured control geometry, and a double tap near either
 * edge keeps Flutter's ten-second seek. YouTube's own control surface remains the rendering engine,
 * not a second touch interface competing with those gestures.
 *
 * **Fullscreen.** The Compose chrome owns the fullscreen affordance and moves the same `WebView`
 * instance between the inline card and a fullscreen overlay. The rendered surface is still YouTube's
 * iframe, but playback position, buffering and the player object survive the move instead of the
 * video reloading. Back exits through Compose, and the same state transition restores orientation and
 * system bars. The player is still destroyed when its block leaves the composition, so a reader
 * switching days cannot leave a detached `WebView` holding its audio. That is `dispose()` in the Dart
 * state.
 *
 * **The card is a fallback, not the rendering.** [DevotionVideoCard] stands in only when the frame
 * has failed, which is the same branch Flutter drew on the web and on any device whose `WebView`
 * refused the embed.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun DevotionVideoPlayer(
    videoId: String,
    watchUrl: String,
    thumbnailUrl: String,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val playerHtml = remember(videoId) { youtubePlayerHtml(sanitizedVideoId(videoId)) }
    var frame by remember(videoId) { mutableStateOf<WebView?>(null) }
    var failed by remember(videoId) { mutableStateOf(false) }
    var shownDelta by remember(videoId) { mutableDoubleStateOf(0.0) }
    var controlsVisible by remember(videoId) { mutableStateOf(true) }
    var playbackStarted by remember(videoId) { mutableStateOf(false) }
    var gestureBounds by remember(videoId) { mutableStateOf<Rect?>(null) }
    var seekBounds by remember(videoId) { mutableStateOf<Rect?>(null) }
    var fullscreen by remember(videoId) { mutableStateOf(false) }

    // The frame is owned by the composable rather than by one `AndroidView` placement. Fullscreen
    // moves the same instance between the inline card and the overlay, so playback position, buffering
    // and the player object all survive the transition instead of the video reloading under the reader.
    val playerView = remember(videoId) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // The page is ours, but the player inside it is YouTube's — so the WebView is its sandbox,
            // and any error its subframes raise arrives here too. Letting them through is what lets the
            // guard below read them as the player's own.
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            // `LOAD_NO_CACHE` on the outer document, which is ours and is rebuilt per video anyway; the
            // iframe's own cache is YouTube's to manage and this does not reach it.
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            // The seek gesture is a reader's second tap on a moving video, which the player must act on
            // rather than demand a fresh gesture for.
            settings.mediaPlaybackRequiresUserGesture = false
            // `setBackgroundColor(Colors.transparent)` on the Dart controller: the frame sits on the
            // card's own fill, so a white flash must not show between them.
            setBackgroundColor(AndroidColor.TRANSPARENT)
            if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                WebView.setWebContentsDebuggingEnabled(true)
            }
            // No `onPageFinished`: the document being up is not the player being up — the API script
            // still has to arrive and run before `onYouTubeIframeAPIReady` exists — so readiness is
            // polled by `rememberFrameReady`. Flutter hid its spinner on `_ytPlayer`'s `onReady` for
            // the same reason.
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    // YouTube's logo and "Watch on YouTube" affordance are main-frame navigations out
                    // of the tiny embed document. Letting one proceed replaces the player with a
                    // refused watch page and trips the fallback; hand it to the browser instead, which
                    // is what the row under the player already offers explicitly.
                    val url = request?.url?.toString() ?: return false
                    if (request.isForMainFrame &&
                        (url.startsWith("https://") || url.startsWith("http://"))
                    ) {
                        onOpenUrl(url)
                        return true
                    }
                    return false
                }

                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    // `error.isForMainFrame`: an ad or a caption track failing is not the player
                    // failing, and Flutter guarded the same way.
                    if (request?.isForMainFrame == true) failed = true
                }
            }
            loadDataWithBaseURL(
                YouTubeBaseUrl,
                playerHtml,
                "text/html",
                "utf-8",
                // `historyUrl` is null: the frame loads a page of our own and has no history to seed.
                null,
            )
        }
    }
    DisposableEffect(playerView) {
        frame = playerView
        onDispose {
            if (frame === playerView) frame = null
            playerView.destroy()
        }
    }

    DisposableEffect(fullscreen) {
        val host = context.findActivity()
        if (!fullscreen || host == null) return@DisposableEffect onDispose {}
        val previousOrientation = host.requestedOrientation
        val decorView = host.window.decorView
        val insets = WindowCompat.getInsetsController(host.window, decorView)
        host.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            host.requestedOrientation = previousOrientation
            WindowCompat.getInsetsController(host.window, decorView).show(WindowInsetsCompat.Type.systemBars())
        }
    }

    BackHandler(enabled = fullscreen) {
        fullscreen = false
    }

    val ready = rememberFrameReady(webView = frame, isStillMounted = { mounted -> mounted === frame })
    val playback = rememberPlaybackStatus(
        webView = frame,
        ready = ready,
        isStillMounted = { mounted -> mounted === frame },
    )

    // Native controls behave like a video player's rather than a webpage's: they are always there
    // while paused, and fade out only after playback has been running for a short while.
    LaunchedEffect(playback.state) {
        if (playback.state == PlayerStatePlaying) playbackStarted = true
        if (playback.state != PlayerStatePlaying) controlsVisible = true
    }
    LaunchedEffect(playback.state, controlsVisible) {
        if (playback.state != PlayerStatePlaying || !controlsVisible) return@LaunchedEffect
        delay(ControlsHideMillis)
        controlsVisible = false
    }

    // `Timer(const Duration(milliseconds: 900))` in `_seekBy`, restarted by every tap: the flash holds
    // 900 ms after the *last* one, which is what makes a stack read 10 → 20 → 30 instead of resetting
    // to 10 whenever the next tap lands. Keyed on `shownDelta` for the same reason — the effect is
    // cancelled and re-launched on each change, which is the restart.
    LaunchedEffect(shownDelta) {
        if (shownDelta == 0.0) return@LaunchedEffect
        delay(SeekFlashHoldMillis)
        shownDelta = 0.0
    }

    // Both zones ask the player where it is *now*, which is what makes the taps stack: the second
    // tap's clock already includes the first tap's seek.
    fun tap(delta: Double) = seekPlayer(
        // Read at callback time, not at tap time: this is what tells a late answer apart from a frame
        // that is still the one on screen.
        webView = frame,
        isStillMounted = { mounted -> mounted === frame },
        delta = delta,
    ) { applied -> shownDelta += applied }
    fun toggle() = togglePlayback(frame) { mounted -> mounted === frame }
    fun seekFraction(fraction: Float) = seekPlayerToFraction(
        webView = frame,
        isStillMounted = { mounted -> mounted === frame },
        fraction = fraction,
    )

    @Composable
    fun PlayerSurface(surfaceModifier: Modifier, immersive: Boolean) {
        Box(modifier = surfaceModifier) {
            key(playerView) {
                AndroidView(
                    factory = {
                        // Moving into or out of fullscreen reuses this exact view. Android requires a
                        // child to have only one parent, so detach the previous placement before the
                        // new `AndroidView` attaches it; this is a move, not a recreation.
                        (playerView.parent as? ViewGroup)?.removeView(playerView)
                        playerView
                    },
                    modifier = if (immersive) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(DevotionChrome.VIDEO_ASPECT_RATIO)
                    },
                )
            }
            // Until the reader starts playback, keep YouTube's own red webpage play chrome covered
            // by the post's thumbnail. The visible control is therefore the Compose transport below;
            // once playback has started, pausing reveals the actual frame instead of the poster.
            if (!playbackStarted) {
                SubcomposeAsyncImage(
                    model = thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
            // The spinner Flutter drew over the frame until its player was ready.
            if (!ready) {
                Box(
                    modifier = Modifier.matchParentSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    DevotionSpinner(color = appColors.muted)
                }
            }
            PlayerGestureLayer(
                controlsVisible = controlsVisible,
                gestureBounds = gestureBounds,
                seekBounds = seekBounds,
                onGestureBounds = { gestureBounds = it },
                onTap = { controlsVisible = !controlsVisible },
                onTogglePlayback = { toggle() },
                onSeekFraction = { fraction -> seekFraction(fraction) },
                onSeek = { delta -> tap(delta) },
            )
            if (ready && controlsVisible) {
                PlayerNativeControls(
                    playback = playback,
                    onTogglePlayback = { toggle() },
                    onSeekFraction = { fraction -> seekFraction(fraction) },
                    onSeekBounds = { seekBounds = it },
                    fullscreen = fullscreen,
                    onFullscreen = { fullscreen = !fullscreen },
                )
            }
            if (shownDelta != 0.0) {
                SeekFlash(rewind = shownDelta < 0, seconds = abs(shownDelta).toInt())
            }
        }
    }

    val inlineSurfaceModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(appRadii.surface))
        .background(appColors.surfaceRaised.copy(alpha = DevotionChrome.RAISED_FILL_ALPHA))

    Column(modifier = modifier) {
        // `failed` replaces the frame rather than covering it, the way Flutter returned
        // `_ThumbnailFallback` in place of the player. Composing both would leave a live player
        // running — and possibly playing audio — underneath a card the reader has to tap through.
        if (failed) {
            Box(modifier = inlineSurfaceModifier) {
                DevotionVideoCard(
                    watchUrl = watchUrl,
                    thumbnailUrl = thumbnailUrl,
                    onOpenUrl = onOpenUrl,
                )
            }
        } else if (!fullscreen) {
            PlayerSurface(surfaceModifier = inlineSurfaceModifier, immersive = false)
        }
        DevotionOpenInBrowserRow(url = watchUrl, onOpenUrl = onOpenUrl)
    }

    if (fullscreen && !failed) {
        Dialog(
            onDismissRequest = { fullscreen = false },
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            BackHandler { fullscreen = false }
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            DisposableEffect(dialogWindow) {
                if (dialogWindow == null) return@DisposableEffect onDispose {}
                val insets = WindowCompat.getInsetsController(dialogWindow, dialogWindow.decorView)
                insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insets.hide(WindowInsetsCompat.Type.systemBars())
                onDispose {
                    insets.show(WindowInsetsCompat.Type.systemBars())
                }
            }
            PlayerSurface(
                surfaceModifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                immersive = true,
            )
        }
    }
}

/**
 * The player's one gesture surface: a single tap reveals or hides the Compose controls, while a
 * double tap near either edge keeps Flutter's ten-second seek gesture. Keeping both recognizers on
 * one layer is what stops the single-tap recognizer and the two old transparent zones competing for
 * the same press.
 */
@Suppress("LongParameterList")
@Composable
private fun BoxScope.PlayerGestureLayer(
    controlsVisible: Boolean,
    gestureBounds: Rect?,
    seekBounds: Rect?,
    onGestureBounds: (Rect) -> Unit,
    onTap: () -> Unit,
    onTogglePlayback: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onSeek: (Double) -> Unit,
) {
    Box(
        modifier = Modifier
            .matchParentSize()
            .onGloballyPositioned { coordinates -> onGestureBounds(coordinates.boundsInWindow()) }
            .pointerInput(controlsVisible, gestureBounds, seekBounds) {
                detectTapGestures(
                    onTap = { offset ->
                        val centerRadius = CenterTransportSize.toPx() / 2
                        val centerX = size.width / 2f
                        val centerY = size.height / 2f
                        val inCenterTransport =
                            (offset.x - centerX) * (offset.x - centerX) +
                                (offset.y - centerY) * (offset.y - centerY) <= centerRadius * centerRadius
                        val bottomControlsTop = size.height - (ControlsVerticalPadding * 2 + BarTransportSize).toPx()
                        val inBottomControls = offset.y >= bottomControlsTop
                        val bottomTransportRight =
                            (ControlsHorizontalPadding + BarTransportSize + ControlsGap).toPx()
                        val localSeekBounds = if (gestureBounds != null && seekBounds != null) {
                            Rect(
                                left = seekBounds.left - gestureBounds.left,
                                top = seekBounds.top - gestureBounds.top,
                                right = seekBounds.right - gestureBounds.left,
                                bottom = seekBounds.bottom - gestureBounds.top,
                            )
                        } else {
                            null
                        }
                        val inSeekBar = localSeekBounds?.let { bounds ->
                            offset.x >= bounds.left &&
                                offset.x <= bounds.right &&
                                offset.y >= bounds.top &&
                                offset.y <= bounds.bottom
                        } == true
                        val inBottomTransport = inBottomControls && offset.x <= bottomTransportRight
                        val seekFraction = localSeekBounds
                            ?.takeIf { it.width > 0f }
                            ?.let { ((offset.x - it.left) / it.width).coerceIn(0f, 1f) }

                        when {
                            controlsVisible && inCenterTransport -> onTogglePlayback()
                            controlsVisible && inBottomTransport -> onTogglePlayback()
                            controlsVisible && inSeekBar && seekFraction != null -> onSeekFraction(seekFraction)
                            else -> onTap()
                        }
                    },
                    onDoubleTap = { offset ->
                        val bottomControlsTop = size.height - (ControlsVerticalPadding * 2 + BarTransportSize).toPx()
                        if (controlsVisible && offset.y >= bottomControlsTop) return@detectTapGestures
                        val third = size.width / SeekGestureDivisor
                        when {
                            offset.x < third -> onSeek(SeekBackward)
                            offset.x > third * (SeekGestureDivisor - 1) -> onSeek(SeekForward)
                        }
                    },
                )
            },
    )
}

/** Compose's player chrome: one large transport control and a compact progress bar. */
@Composable
private fun BoxScope.PlayerNativeControls(
    playback: PlayerSnapshot,
    onTogglePlayback: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onSeekBounds: (Rect) -> Unit,
    fullscreen: Boolean,
    onFullscreen: () -> Unit,
) {
    val playing = playback.state == PlayerStatePlaying
    val playLabel = stringResource(if (playing) R.string.devotion_pause_video else R.string.devotion_watch_video)

    Box(modifier = Modifier.matchParentSize()) {
        PlayerTransportButton(
            playing = playing,
            label = playLabel,
            onClick = onTogglePlayback,
            large = true,
            modifier = Modifier.align(Alignment.Center),
        )
        PlayerFullscreenButton(
            fullscreen = fullscreen,
            onClick = onFullscreen,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(ControlsHorizontalPadding),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = ControlScrimAlpha))
                .padding(
                    start = ControlsHorizontalPadding,
                    end = ControlsHorizontalPadding,
                    top = ControlsVerticalPadding,
                    bottom = ControlsVerticalPadding,
                ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlayerTransportButton(
                    playing = playing,
                    label = playLabel,
                    onClick = onTogglePlayback,
                    large = false,
                )
                Spacer(Modifier.width(ControlsGap))
                Text(
                    text = "${formatPlaybackClock(playback.position)} / ${formatPlaybackClock(playback.duration)}",
                    color = Color.White,
                    fontSize = ControlsTimeSize,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                Spacer(Modifier.width(ControlsGap))
                PlayerSeekBar(
                    playback = playback,
                    onSeekFraction = onSeekFraction,
                    onBoundsChanged = onSeekBounds,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** One circular play/pause control, drawn large in the middle or small in the bottom bar. */
@Composable
private fun PlayerTransportButton(
    playing: Boolean,
    label: String,
    onClick: () -> Unit,
    large: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(if (large) CenterTransportSize else BarTransportSize)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = if (large) CenterTransportAlpha else BarTransportAlpha))
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        DevotionGlyphView(
            glyph = if (playing) DevotionGlyph.PAUSE else DevotionGlyph.PLAY,
            size = if (large) CenterTransportGlyph else BarTransportGlyph,
            color = Color.White,
        )
    }
}

/** The small circular fullscreen control in the bottom bar. */
@Composable
private fun PlayerFullscreenButton(fullscreen: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val fullscreenLabel = stringResource(R.string.devotion_fullscreen_video)
    Box(
        modifier = modifier
            .size(BarTransportSize)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = BarTransportAlpha))
            .clickable(onClick = onClick)
            .semantics { contentDescription = fullscreenLabel },
        contentAlignment = Alignment.Center,
    ) {
        DevotionGlyphView(
            glyph = if (fullscreen) DevotionGlyph.FULLSCREEN_EXIT else DevotionGlyph.FULLSCREEN,
            size = BarTransportGlyph,
            color = Color.White,
        )
    }
}

/** The draggable Compose progress bar that asks the iframe player to seek. */
@Composable
private fun PlayerSeekBar(
    playback: PlayerSnapshot,
    onSeekFraction: (Float) -> Unit,
    onBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableStateOf(1) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val progress = dragFraction ?: playback.progress
    val seekLabel = stringResource(R.string.devotion_seek_video)

    BoxWithConstraints(
        modifier = modifier
            .height(SeekBarTouchHeight)
            .onGloballyPositioned { coordinates -> onBoundsChanged(coordinates.boundsInWindow()) }
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .semantics { contentDescription = seekLabel }
            .pointerInput(playback.duration) {
                detectTapGestures { offset ->
                    dragFraction = null
                    onSeekFraction(seekFractionFor(offset.x, widthPx))
                }
            }
            .pointerInput(playback.duration) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> dragFraction = seekFractionFor(offset.x, widthPx) },
                    onDragEnd = {
                        dragFraction?.let(onSeekFraction)
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null },
                    onHorizontalDrag = { change, _ ->
                        dragFraction = seekFractionFor(change.position.x, widthPx)
                    },
                )
            },
    ) {
        val clampedProgress = progress.coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth()
                .height(SeekBarTrackHeight)
                .clip(RoundedCornerShape(SeekBarTrackHeight / 2))
                .background(Color.White.copy(alpha = SeekBarTrackAlpha)),
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(maxWidth * clampedProgress)
                .height(SeekBarTrackHeight)
                .clip(RoundedCornerShape(SeekBarTrackHeight / 2))
                .background(Color.White),
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = (maxWidth - SeekBarThumbSize) * clampedProgress)
                .size(SeekBarThumbSize)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

/** The feedback circle from `_SeekFlash`: a translucent disc, the transport glyph, and the seconds. */
@Composable
private fun BoxScope.SeekFlash(rewind: Boolean, seconds: Int) {
    Box(
        modifier = Modifier
            .align(if (rewind) Alignment.CenterStart else Alignment.CenterEnd)
            .padding(horizontal = SeekFlashInset)
            .size(DevotionChrome.SEEK_FLASH_SIZE)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = DevotionChrome.VIDEO_PLAY_ALPHA)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DevotionGlyphView(
                glyph = if (rewind) DevotionGlyph.REWIND else DevotionGlyph.FORWARD,
                size = DevotionChrome.SEEK_FLASH_GLYPH,
                color = Color.White,
            )
            Spacer(Modifier.height(DevotionChrome.SEEK_FLASH_GAP))
            Text(
                text = seconds.toString(),
                color = Color.White,
                fontSize = DevotionChrome.SEEK_FLASH_TEXT_SIZE,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** The activity behind a composable context, which is normally a context theme wrapper. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * The seek a double-tap by [delta] performs, and the flash it draws.
 *
 * The clock is read at the moment of this tap, which is what makes the taps stack: the second tap
 * asks the player where the video is *now*, having already moved once.
 *
 * The flash is drawn *after* the seek is issued and its clock has come back, not on the tap, and that
 * order is the Dart build's: `setState` there sat below `await controller.seekTo`, so a tap that threw
 * showed nothing at all. A reader who taps a player that is still loading sees their 10 appear a beat
 * late rather than watching it flash and then not move.
 */
private fun seekPlayer(
    webView: WebView?,
    isStillMounted: (WebView?) -> Boolean,
    delta: Double,
    onDelta: (Double) -> Unit,
) {
    val view = webView ?: return
    view.evaluateJavascript(PlayerClockJs) { answer ->
        // The clock arrives a tick after the tap, by which time the reader may have scrolled the video
        // away — and `onRelease` destroys the frame the instant they do, and `evaluateJavascript` on a
        // destroyed `WebView` throws. `isStillMounted` is read inside the callback rather than captured,
        // so a late answer from a gone frame is dropped instead of seeking its successor.
        if (!isStillMounted(view)) return@evaluateJavascript
        val clock = answer.toPlayerClock()
        val target = clampSeekTarget(clock?.first ?: 0.0, clock?.second ?: 0.0, delta)
        view.evaluateJavascript(SeekToJs(target), null)
        onDelta(delta)
    }
}

/** Runs [script] only while [webView] is still the frame on screen. */
private fun evaluatePlayerScript(webView: WebView?, isStillMounted: (WebView?) -> Boolean, script: String) {
    val view = webView ?: return
    if (!isStillMounted(view)) return
    view.evaluateJavascript(script, null)
}

/** The Compose transport button's bridge into the iframe player. */
private fun togglePlayback(webView: WebView?, isStillMounted: (WebView?) -> Boolean) {
    evaluatePlayerScript(webView, isStillMounted, TogglePlaybackJs)
}

/** Seeks to [fraction] of the duration the player reports at callback time. */
private fun seekPlayerToFraction(webView: WebView?, isStillMounted: (WebView?) -> Boolean, fraction: Float) {
    val view = webView ?: return
    view.evaluateJavascript(PlayerClockJs) { answer ->
        if (!isStillMounted(view)) return@evaluateJavascript
        val duration = answer.toPlayerClock()?.second ?: 0.0
        val target = (duration * fraction.coerceIn(0f, 1f)).coerceIn(0.0, duration)
        view.evaluateJavascript(SeekToJs(target), null)
    }
}

/**
 * The two numbers a seek needs, out of the iframe's API, as the JSON array the bridge returns.
 *
 * `null` is the honest answer before the player has loaded: `getDuration()` reports `0` until it
 * knows a length, and [clampSeekTarget] already treats a zero total as "seek to the start" rather than
 * seeking past the end of a video whose duration was never reported.
 */
private fun String?.toPlayerClock(): Pair<Double, Double>? {
    val numbers = Regex(NUMBER).findAll(this.orEmpty()).map { it.value.toDouble() }.toList()
    return if (numbers.size >= 2) numbers[0] to numbers[1] else null
}

/** The playback position, total length and iframe state read by the Compose controls. */
internal data class PlayerSnapshot(
    val position: Double = 0.0,
    val duration: Double = 0.0,
    val state: Int = PlayerStateUnstarted,
) {
    val progress: Float
        get() = if (duration > 0.0) (position / duration).toFloat().coerceIn(0f, 1f) else 0f
}

/** Parses `[currentTime,duration,playerState]` as returned by [PlayerStatusJs]. */
internal fun String?.toPlayerSnapshot(): PlayerSnapshot {
    val numbers = Regex(NUMBER).findAll(this.orEmpty()).map { it.value.toDouble() }.toList()
    if (numbers.size < 3) return PlayerSnapshot()
    return PlayerSnapshot(
        position = numbers[0],
        duration = numbers[1],
        state = numbers[2].toInt(),
    )
}

/** The x position on the seek bar as a fraction of the video. */
internal fun seekFractionFor(x: Float, widthPx: Int): Float = if (widthPx <= 0) 0f else (x / widthPx).coerceIn(0f, 1f)

/** `m:ss` for ordinary videos, `h:mm:ss` once one is long enough to need it. */
internal fun formatPlaybackClock(seconds: Double): String {
    val total = seconds.coerceAtLeast(0.0).toInt()
    val hours = total / SecondsPerHour
    val minutes = (total % SecondsPerHour) / SecondsPerMinute
    val remainder = total % SecondsPerMinute
    return if (hours > 0) {
        "$hours:${minutes.toString().padStart(2, '0')}:${remainder.toString().padStart(2, '0')}"
    } else {
        "$minutes:${remainder.toString().padStart(2, '0')}"
    }
}

/**
 * The document the frame actually loads.
 *
 * Loading the bare embed URL puts YouTube's own page at the top of the frame, and that page exposes no
 * handle on itself: `enablejsapi=1` permits API *calls* into it but does not publish the player
 * object, and there is no element to reach it through. So the frame gets a page of our own that loads
 * `iframe_api` and constructs a `YT.Player`, which does publish one — on `window.player`, where
 * [PlayerClockJs] and [SeekToJs] can reach it. That is the one structural difference from Flutter, and
 * it is what makes the seek gesture work at all rather than silently do nothing.
 *
 * `loadDataWithBaseURL` needs a base even though both URLs are absolute, or the API's own origin
 * checks refuse the script.
 *
 * **The `playerVars` carry three decisions that are not ours.** `enableCaption: true`,
 * `showVideoAnnotations: false` and `strictRelatedVideos: true` were what the Dart build passed to
 * `YoutubePlayerParams` (`legacy/flutter/lib/devotion_youtube_player.dart:67-72`), and that file
 * carries the reason for the second of them in a comment: annotations and endscreens would render an
 * uncontrollable second UI layer on top of the video, so they were switched off "to leave exactly one
 * controllable UI layer". YouTube's iframe API takes the same three decisions under other names, and
 * without them this frame is exactly the thing the Dart build refused to ship — an annotation the
 * reader can tap through the seek zones, an endscreen that takes over the block the video sits in, and
 * captions nothing in the frame can reach. `iv_load_policy: 3` hides the first two; `strict: 1` keeps
 * the related list to the video's own channel, which `rel: 0` had already made moot by removing it
 * outright and which is named here so the Dart params have a line they map to. The third is the
 * caption policy, and the paragraph below is why it is the one a default cannot stand in for.
 *
 * Captions are the third decision that came from those params, and it is the one a default cannot be
 * left to. `cc_load_policy` is 0 when it is absent, and 0 is not "no preference" — it is "do not load
 * the captions" — while this frame loads no native controls either, `controls` deliberately not being
 * among the parameters below because the seek overlay is the whole UI. So nothing inside the frame
 * could switch them on afterwards: without the parameter the captions are unreachable, not merely off
 * by default. The Dart build could leave it out because `controls: 1` rode along in the same map and
 * put a CC button under the wrapper's overlay; `cc_load_policy: 1` states that decision where the
 * button would have been.
 *
 * The caption *language* is the one parameter still left out. `cc_lang_pref: 'en'` went with it, but
 * that was the Dart package's own default and never a line the app wrote, and these posts' captions
 * are not English. Leaving it off lets the track list fall to the viewer's own preference, which is
 * the reading of the same decision that survives an English-only track not existing.
 */
internal fun youtubePlayerHtml(videoId: String): String = """
    <!doctype html>
    <html>
    <head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
    <style>
    html,body{margin:0;padding:0;height:100%;background:transparent;overflow:hidden}
    #player{position:absolute;top:0;left:0;width:100%;height:100%}
    </style>
    </head>
    <body>
    <div id="player"></div>
    <script src="https://www.youtube.com/iframe_api"></script>
    <script>
    function onYouTubeIframeAPIReady() {
      window.player = new YT.Player('player', {
        host: 'https://www.youtube-nocookie.com',
        videoId: '$videoId',
        playerVars: {playsinline: 1, controls: 0, disablekb: 1, rel: 0, modestbranding: 1,
                     enablejsapi: 1, cc_load_policy: 1, iv_load_policy: 3, strict: 1}
      });
    }
    </script>
    </body>
    </html>
""".trimIndent()

/**
 * The id as it goes into the `videoId` line above.
 *
 * The value is interpolated into a JavaScript string literal, so anything that could close that
 * literal has to go — an id carrying a quote or a newline would otherwise be able to run script in the
 * frame. YouTube ids are `[A-Za-z0-9_-]`, so stopping at the first character outside that set changes
 * no real id, and a hand-edited fixture that does not match that shape gets no player rather than an
 * injected one.
 *
 * It stops rather than deleting the offending characters, because a video id is one contiguous token:
 * the part after a quote is not the rest of the id, it is a second, different string that deleting
 * would splice onto the first. `abc';alert(1);'` shortens to `abc`, where removing only the
 * punctuation would leave `abcalert1` — a token that is well formed, and belongs to some other video.
 */
internal fun sanitizedVideoId(videoId: String): String = VIDEO_ID_PREFIX.find(videoId)?.value ?: ""

/**
 * Reads the player's own clock, as the JSON array [toPlayerClock] parses.
 *
 * `window.player` is the object [youtubePlayerHtml] constructs. Every call is guarded rather than
 * assumed, so a tap that lands before the API has loaded reads a zero clock instead of throwing — and
 * [clampSeekTarget] turns a zero clock into a seek to the start, which is the same thing Flutter did
 * when its controller had no player yet.
 */
private const val PlayerClockJs =
    "(function(){var p=window.player;" +
        "return JSON.stringify([p&&p.getCurrentTime?p.getCurrentTime():0," +
        "p&&p.getDuration?p.getDuration():0]);})()"

/** Whether [youtubePlayerHtml] has built its player yet, which is what the spinner waits for. */
private const val PlayerReadyJs =
    "(function(){return !!(window.player&&window.player.seekTo);})()"

/** Reads position, duration and state together, as [toPlayerSnapshot] parses. */
private const val PlayerStatusJs =
    "(function(){var p=window.player;" +
        "return JSON.stringify([p&&p.getCurrentTime?p.getCurrentTime():0," +
        "p&&p.getDuration?p.getDuration():0," +
        "p&&p.getPlayerState?p.getPlayerState():-1]);})()"

/** Toggles the iframe player without depending on a possibly stale Compose snapshot. */
private const val TogglePlaybackJs =
    "(function(){var p=window.player;if(!p||!p.getPlayerState)return;" +
        "if(p.getPlayerState()==1){p.pauseVideo()}else{p.playVideo()}})()"

/**
 * The seek itself, in the page's own words.
 *
 * `allowSeekAhead` is the `true` Flutter passed to `seekTo`, so a forward seek past a buffered boundary
 * proceeds instead of waiting for the data — which on a slow connection is the difference between the
 * gesture appearing to work and appearing to be ignored.
 *
 * [seconds] is spliced in as a `Double.toString` rather than through a format string, because a locale
 * that writes decimals with a comma would otherwise produce a literal JavaScript syntax error — and the
 * seek would fail only for readers in that locale, which is the worst way for it to fail.
 */
private fun SeekToJs(seconds: Double): String = "window.player&&window.player.seekTo($seconds,true)"

/**
 * Whether the frame's player exists yet, which is what the spinner waits on.
 *
 * Flutter learned this from the player's own `onReady`. There is no callback to attach to from here —
 * the page is ours, but the event is raised inside YouTube's API and `WebView` has no listener for it
 * — so the question is put to the page on a lightweight poll. It must keep asking rather than give up
 * after a fixed number of attempts: the controls depend on this answer too, and a slow network must not
 * leave a playable video permanently without its native chrome.
 */
@Composable
private fun rememberFrameReady(webView: WebView?, isStillMounted: (WebView?) -> Boolean): Boolean {
    var ready by remember(webView) { mutableStateOf(false) }
    LaunchedEffect(webView) {
        val view = webView ?: return@LaunchedEffect
        while (true) {
            if (!isStillMounted(view)) return@LaunchedEffect
            if (awaitJs(view, PlayerReadyJs).toJsFlag()) {
                ready = true
                return@LaunchedEffect
            }
            delay(ReadyPollIntervalMillis)
        }
    }
    return ready
}

/** Polls the iframe clock while the player exists, feeding the Compose progress bar and play state. */
@Composable
private fun rememberPlaybackStatus(
    webView: WebView?,
    ready: Boolean,
    isStillMounted: (WebView?) -> Boolean,
): PlayerSnapshot {
    var playback by remember(webView) { mutableStateOf(PlayerSnapshot()) }
    LaunchedEffect(webView, ready) {
        val view = webView ?: return@LaunchedEffect
        if (!ready) {
            playback = PlayerSnapshot()
            return@LaunchedEffect
        }
        while (true) {
            if (!isStillMounted(view)) return@LaunchedEffect
            val next = awaitJs(view, PlayerStatusJs).toPlayerSnapshot()
            if (!isStillMounted(view)) return@LaunchedEffect
            playback = next
            delay(PlaybackPollMillis)
        }
    }
    return playback
}

/** [WebView.evaluateJavascript] as a suspension point; its callback is not one. */
private suspend fun awaitJs(webView: WebView, script: String): String? = suspendCancellableCoroutine { continuation ->
    webView.evaluateJavascript(script) { answer -> continuation.resume(answer) }
}

/**
 * Whether an `evaluateJavascript` answer was the boolean `true`.
 *
 * The answer comes back JSON-encoded, so the page's `true` is the four characters `"true"` and a page
 * that threw comes back as `null`. Neither is `true` unless it is.
 */
private fun String?.toJsFlag(): Boolean = this?.trim() == "true"

/** The numbers in the JSON the bridge answers with, including the iframe's `-1` unstarted state. */
private const val NUMBER = """-?\d+(?:\.\d+)?"""

/**
 * The run of characters at the head of an id that YouTube would have put there.
 *
 * A real id is eleven characters of `[A-Za-z0-9_-]`, so this matches all of one and stops at the first
 * character it would not have written. Used to keep [sanitizedVideoId] honest in one place rather than
 * repeating the character class at each use.
 */
private val VIDEO_ID_PREFIX = Regex("[A-Za-z0-9_-]*")

/** `Timer(const Duration(milliseconds: 900))` in `_DevotionYoutubePlayerState._seekBy`. */
private const val SeekFlashHoldMillis = 900L

/**
 * The origin [youtubePlayerHtml] is presented under.
 *
 * `loadDataWithBaseURL` hands the page an origin, and the IFrame API checks itself against it, so it
 * cannot be the `about:blank` that an omitted base would produce. The host is Flutter's default
 * privacy-enhanced `youtube-nocookie` host rather than the plain embed host: some devotion videos
 * answer the plain host with YouTube error 152 inside Android WebView while loading normally through
 * the no-cookie player.
 */
internal const val YouTubeBaseUrl = "https://www.youtube-nocookie.com"

/** How long the readiness poll waits between attempts. */
private const val ReadyPollIntervalMillis = 100L

/** The iframe states the controls care about, from the YouTube player API. */
internal const val PlayerStateUnstarted = -1
internal const val PlayerStatePlaying = 1

/** How often the Compose chrome reads the clock, and how long it stays up while playing. */
private const val PlaybackPollMillis = 450L
private const val ControlsHideMillis = 2400L

/** Clock arithmetic. */
private const val SecondsPerMinute = 60
private const val SecondsPerHour = 3600

/** A double tap in the outer third of either side seeks; the middle third is only a controls tap. */
private const val SeekGestureDivisor = 3

/** The Compose player chrome's dimensions and translucency. */
private const val ControlScrimAlpha = 0.48f
private const val CenterTransportAlpha = 0.56f
private const val BarTransportAlpha = 0.24f
private const val SeekBarTrackAlpha = 0.30f
private val ControlsHorizontalPadding = 10.dp
private val ControlsVerticalPadding = 7.dp
private val ControlsGap = 9.dp
private val CenterTransportSize = 64.dp
private val CenterTransportGlyph = 29.dp
private val BarTransportSize = 32.dp
private val BarTransportGlyph = 17.dp
private val ControlsTimeSize = 11.sp
private val SeekBarTouchHeight = 28.dp
private val SeekBarTrackHeight = 3.dp
private val SeekBarThumbSize = 10.dp

/** `Positioned(left: 24)` / `(right: 24)`. */
private val SeekFlashInset = 24.dp

/** `_seekBy(-10)` and `_seekBy(10)`, seconds per double-tap. */
internal const val SeekBackward = -10.0
internal const val SeekForward = 10.0
