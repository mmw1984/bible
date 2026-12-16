package com.marcow.bible.feature.devotion

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.marcow.bible.core.designsystem.R
import com.marcow.bible.core.designsystem.components.AppTap
import com.marcow.bible.core.designsystem.theme.appColors
import com.marcow.bible.core.designsystem.theme.appRadii
import java.net.URI
import kotlin.math.roundToInt
import android.graphics.Color as AndroidColor

/**
 * SoundCloud still has to render through its iframe widget; there is no supported native SDK for
 * arbitrary embedded tracks. The native part here is the Compose shell around that renderer: transport,
 * progress, seeking, loading and failure are owned by Compose through the official widget `postMessage`
 * API, while the widget supplies artwork and the audio decoder.
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
internal fun DevotionEmbedPlayer(url: String, onOpenUrl: (String) -> Unit, modifier: Modifier = Modifier) {
    var failed by remember(url) { mutableStateOf(false) }
    var loading by remember(url) { mutableStateOf(true) }
    var frame by remember(url) { mutableStateOf<WebView?>(null) }
    var playback by remember(url) { mutableStateOf(EmbedPlayback()) }
    val uriHandler = LocalUriHandler.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val bridge = remember(url) {
        SoundCloudBridge(
            stateCallback = { ready, playing, position, duration ->
                mainHandler.post {
                    playback = EmbedPlayback(
                        ready = ready,
                        playing = playing,
                        position = position,
                        duration = duration,
                    )
                }
            },
            readyCallback = {
                mainHandler.post { loading = false }
            },
        )
    }

    if (failed) {
        DevotionEmbedCard(url = url, onOpenUrl = onOpenUrl, modifier = modifier)
        return
    }

    fun evaluate(command: String) {
        frame?.evaluateJavascript(command, null)
    }

    val shape = RoundedCornerShape(appRadii.surface)
    Box(
        modifier = modifier
            .clip(shape)
            .background(appColors.surfaceRaised.copy(alpha = DevotionChrome.RAISED_FILL_ALPHA)),
    ) {
        key(url) {
            AndroidView(
                factory = { context ->
                    WebView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        setBackgroundColor(AndroidColor.TRANSPARENT)
                        addJavascriptInterface(bridge, "SoundCloudCompose")
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                                loading = false
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                if (request?.isForMainFrame == true) failed = true
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val target = request?.url?.toString() ?: return false
                                if (embedMayNavigateInPlace(target)) return false
                                if (embedLinkIsExternal(target)) {
                                    uriHandler.openUri(target)
                                    return true
                                }
                                return false
                            }
                        }
                        loadDataWithBaseURL(
                            SoundCloudBaseUrl,
                            soundCloudPlayerHtml(url),
                            "text/html",
                            "utf-8",
                            null,
                        )
                        frame = this
                    }
                },
                onRelease = { webView ->
                    if (frame === webView) frame = null
                    webView.destroy()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(DevotionChrome.MEDIA_HEIGHT),
            )
        }
        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(DevotionChrome.MEDIA_HEIGHT),
                contentAlignment = Alignment.Center,
            ) {
                DevotionSpinner(color = appColors.muted)
            }
        }
        if (!loading && !failed) {
            EmbedNativeControls(
                playback = playback,
                onTogglePlayback = { evaluate("window.scShellToggle&&window.scShellToggle()") },
                onSeekFraction = { fraction ->
                    evaluate("window.scShellSeekFraction&&window.scShellSeekFraction($fraction)")
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        AppTap(
            onClick = { onOpenUrl(url) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(EMBED_CHIP_INSET),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(EMBED_CHIP_RADIUS))
                    .background(Color.Black.copy(alpha = EMBED_CHIP_ALPHA))
                    .padding(
                        horizontal = DevotionChrome.EMBED_CHIP_HORIZONTAL,
                        vertical = DevotionChrome.EMBED_CHIP_VERTICAL,
                    ),
            ) {
                Text(
                    text = stringResource(R.string.devotion_open_in_browser),
                    color = Color.White,
                    fontSize = DevotionChrome.EMBED_CHIP_SIZE,
                )
            }
        }
    }
}

private class SoundCloudBridge(
    private val stateCallback: (Boolean, Boolean, Double, Double) -> Unit,
    private val readyCallback: () -> Unit,
) {
    @JavascriptInterface
    fun onState(ready: Boolean, playing: Boolean, position: Double, duration: Double) {
        stateCallback(ready, playing, position, duration)
    }

    @JavascriptInterface
    fun onReady() {
        readyCallback()
    }
}

private data class EmbedPlayback(
    val ready: Boolean = false,
    val playing: Boolean = false,
    val position: Double = 0.0,
    val duration: Double = 0.0,
)

@Composable
private fun EmbedNativeControls(
    playback: EmbedPlayback,
    onTogglePlayback: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = EMBED_CONTROL_ALPHA))
            .padding(horizontal = EMBED_CONTROL_HORIZONTAL, vertical = EMBED_CONTROL_VERTICAL),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EmbedTransportButton(playing = playback.playing, onClick = onTogglePlayback)
        Spacer(Modifier.width(EMBED_CONTROL_GAP))
        Text(
            text = "${formatEmbedClock(playback.position)} / ${formatEmbedClock(playback.duration)}",
            color = Color.White,
            fontSize = EMBED_TIME_SIZE,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        Spacer(Modifier.width(EMBED_CONTROL_GAP))
        EmbedSeekBar(
            progress = if (playback.duration > 0) (playback.position / playback.duration).toFloat() else 0f,
            enabled = playback.ready && playback.duration > 0,
            onSeekFraction = onSeekFraction,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun EmbedTransportButton(playing: Boolean, onClick: () -> Unit) {
    val label = stringResource(if (playing) R.string.devotion_pause_audio else R.string.devotion_play_audio)
    Box(
        modifier = Modifier
            .size(EMBED_TRANSPORT_SIZE)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = EMBED_TRANSPORT_ALPHA))
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        DevotionGlyphView(
            glyph = if (playing) DevotionGlyph.PAUSE else DevotionGlyph.PLAY,
            size = EMBED_TRANSPORT_GLYPH,
            color = Color.White,
        )
    }
}

@Composable
private fun EmbedSeekBar(
    progress: Float,
    enabled: Boolean,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableStateOf(1) }
    var dragProgress by remember { mutableStateOf<Float?>(null) }
    val shownProgress = (dragProgress ?: progress).coerceIn(0f, 1f)
    val seekLabel = stringResource(R.string.devotion_seek_audio)

    fun fractionFor(x: Float) = (x / widthPx).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .height(EMBED_SEEK_TOUCH_HEIGHT)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .semantics { contentDescription = seekLabel }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset -> onSeekFraction(fractionFor(offset.x)) }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset -> dragProgress = fractionFor(offset.x) },
                    onDragEnd = {
                        dragProgress?.let(onSeekFraction)
                        dragProgress = null
                    },
                    onDragCancel = { dragProgress = null },
                    onHorizontalDrag = { change, _ -> dragProgress = fractionFor(change.position.x) },
                )
            },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth()
                .height(EMBED_SEEK_TRACK_HEIGHT)
                .clip(RoundedCornerShape(EMBED_SEEK_TRACK_HEIGHT / 2))
                .background(Color.White.copy(alpha = EMBED_SEEK_TRACK_ALPHA)),
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(maxWidth * shownProgress)
                .height(EMBED_SEEK_TRACK_HEIGHT)
                .clip(RoundedCornerShape(EMBED_SEEK_TRACK_HEIGHT / 2))
                .background(Color.White),
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = (maxWidth - EMBED_SEEK_THUMB_SIZE) * shownProgress)
                .size(EMBED_SEEK_THUMB_SIZE)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

private fun formatEmbedClock(seconds: Double): String {
    val total = seconds.coerceAtLeast(0.0).roundToInt()
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}

internal fun soundCloudPlayerHtml(url: String): String {
    val escapedUrl = url.replace("&", "&amp;").replace("\"", "&quot;")
    return """
        <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>html,body,iframe{width:100%;height:100%;margin:0;border:0;overflow:hidden;background:transparent}</style>
        </head><body>
        <script>
        var scWidget=null;var scReady=false;var scPlaying=false;var scPosition=0;var scDuration=0;
        function postSoundCloudState(){if(window.SoundCloudCompose){SoundCloudCompose.onState(scReady,scPlaying,scPosition,scDuration)}}
        function initSoundCloudShell(){
          var frame=document.createElement('iframe');
          frame.id='soundcloud-frame';frame.scrolling='no';frame.frameBorder='no';frame.allow='autoplay';
          frame.src='$escapedUrl';document.body.appendChild(frame);
          scWidget=SC.Widget(frame);
          scWidget.bind(SC.Widget.Events.READY,function(){
            scReady=true;if(window.SoundCloudCompose){SoundCloudCompose.onReady()}
            scWidget.getDuration(function(duration){scDuration=duration/1000;postSoundCloudState()});
            scWidget.isPaused(function(paused){scPlaying=!paused;postSoundCloudState()});
          });
          scWidget.bind(SC.Widget.Events.PLAY,function(){scPlaying=true;postSoundCloudState()});
          scWidget.bind(SC.Widget.Events.PAUSE,function(){scPlaying=false;postSoundCloudState()});
          scWidget.bind(SC.Widget.Events.FINISH,function(){scPlaying=false;scPosition=scDuration;postSoundCloudState()});
          scWidget.bind(SC.Widget.Events.PLAY_PROGRESS,function(event){scPosition=event.currentPosition/1000;postSoundCloudState()});
        }
        window.scShellToggle=function(){if(scWidget){scWidget.toggle()}};
        window.scShellSeekFraction=function(fraction){if(scWidget&&scDuration>0){scWidget.seekTo(Math.max(0,Math.min(1,fraction))*scDuration*1000)}};
        </script><script src="https://w.soundcloud.com/player/api.js" onload="initSoundCloudShell()"></script></body></html>
    """.trimIndent()
}

/** Whether a SoundCloud or CDN navigation belongs inside the widget rather than the browser. */
internal fun embedMayNavigateInPlace(url: String): Boolean {
    val host = runCatching { URI(url).host }.getOrNull() ?: return true
    return host.contains("soundcloud.com") || host.contains("sndcdn.com")
}

/** Whether a blocked navigation is web enough for the external browser. */
internal fun embedLinkIsExternal(url: String): Boolean {
    val scheme = runCatching { URI(url).scheme }.getOrNull()
    return scheme == "http" || scheme == "https"
}

private const val SoundCloudBaseUrl = "https://w.soundcloud.com/"
private val EMBED_CHIP_INSET = 6.dp
private val EMBED_CHIP_RADIUS = 16.dp
private const val EMBED_CHIP_ALPHA = 0.54f
private val EMBED_CONTROL_HORIZONTAL = 10.dp
private val EMBED_CONTROL_VERTICAL = 7.dp
private val EMBED_CONTROL_GAP = 8.dp
private val EMBED_TRANSPORT_SIZE = 30.dp
private val EMBED_TRANSPORT_GLYPH = 15.dp
private val EMBED_SEEK_TOUCH_HEIGHT = 28.dp
private val EMBED_SEEK_TRACK_HEIGHT = 3.dp
private val EMBED_SEEK_THUMB_SIZE = 10.dp
private val EMBED_TIME_SIZE = 11.sp
private const val EMBED_CONTROL_ALPHA = 0.42f
private const val EMBED_TRANSPORT_ALPHA = 0.68f
private const val EMBED_SEEK_TRACK_ALPHA = 0.34f
