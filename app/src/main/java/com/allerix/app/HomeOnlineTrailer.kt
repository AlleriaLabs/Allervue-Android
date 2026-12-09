package com.allerix.app

import android.content.ContextWrapper
import android.graphics.Color as AndroidColor
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale

/**
 * Finds an official-trailer candidate without requiring a private API key.
 * The returned YouTube ID is played only through YouTube's official embedded player.
 */
private object OnlineTrailerFinder {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val videoPattern = Regex(
        """\"videoId\":\"([A-Za-z0-9_-]{11})\".{0,1800}?\"title\":\{\"runs\":\[\{\"text\":\"((?:\\\\.|[^\"\\\\])*)\"""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    suspend fun find(item: Item): String? = withContext(Dispatchers.IO) {
        runCatching {
            val title = item.name.trim()
            if (title.isBlank()) return@runCatching null
            val query = buildString {
                append(title)
                item.year?.let { append(" ").append(it) }
                append(" official trailer")
            }
            val url = "https://www.youtube.com/results?search_query=" +
                URLEncoder.encode(query, "UTF-8")
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            val html = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                response.body?.string().orEmpty()
            }
            val wanted = title.lowercase()
                .split(Regex("[^a-z0-9]+"))
                .filter { it.length >= 3 }
                .toSet()
            if (wanted.isEmpty()) return@runCatching null

            videoPattern.findAll(html).mapNotNull { match ->
                val id = match.groupValues[1]
                val candidate = match.groupValues[2]
                    .replace("\\u0026", "&")
                    .replace("\\u003d", "=")
                    .replace("\\u0027", "'")
                    .replace("\\n", " ")
                    .replace("\\/", "/")
                    .replace("\\\"", "\"")
                    .lowercase()
                val words = candidate.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }.toSet()
                val titleMatches = wanted.count { it in words }
                val titleRatio = titleMatches.toFloat() / wanted.size
                val hasTrailer = "trailer" in words
                val rejected = listOf("reaction", "review", "recap", "explained", "parody", "fanmade", "concept", "edit")
                    .any { it in words }
                if (titleRatio >= .60f && hasTrailer && !rejected) id to titleRatio else null
            }.maxByOrNull { it.second }?.first
        }.getOrNull()
    }
}

private fun youtubeEmbedHtml(videoId: String): String = """
<!doctype html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
<style>
html,body,#player-wrap{margin:0;padding:0;width:100%;height:100%;overflow:hidden;background:transparent}
#player{position:absolute;inset:0;width:100%;height:100%}
</style>
</head>
<body>
<div id="player-wrap"><div id="player"></div></div>
<script>
var tag=document.createElement('script');
tag.src="https://www.youtube.com/iframe_api";
document.head.appendChild(tag);
var player;
function onYouTubeIframeAPIReady(){
  player=new YT.Player('player',{
    videoId:'$videoId',
    playerVars:{autoplay:1,controls:0,disablekb:1,fs:0,iv_load_policy:3,loop:1,playlist:'$videoId',playsinline:1,rel:0,modestbranding:1},
    events:{onReady:function(e){e.target.mute();e.target.playVideo();}}
  });
}
</script>
</body>
</html>
""".trimIndent()

/** Existing local trailers remain first priority; online YouTube trailer is the fallback. */
@Composable
internal fun HomeTrailerBackground(item: Item?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = remember(context) {
        var current: android.content.Context? = context
        var owner: LifecycleOwner? = null
        while (current != null && owner == null) {
            owner = current as? LifecycleOwner
            current = (current as? ContextWrapper)?.baseContext
        }
        owner
    }

    var localTrailer by remember(item?.id) { mutableStateOf<Item?>(null) }
    var onlineVideoId by remember(item?.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(item?.id) {
        localTrailer = null
        onlineVideoId = null
        if (item?.type.equals("Movie", ignoreCase = true) && item != null) {
            val local = Api.localTrailers(item.id).firstOrNull()
            localTrailer = local
            if (local == null) onlineVideoId = OnlineTrailerFinder.find(item)
        }
    }

    val sourceId = localTrailer?.mediaSources?.firstOrNull()?.id
    val player = remember(localTrailer?.id, sourceId) {
        localTrailer?.let { trailer ->
            ExoPlayer.Builder(context).build().apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                setMediaItem(androidx.media3.common.MediaItem.fromUri(Api.streamUrl(trailer.id, sourceId)))
                prepare()
                playWhenReady = true
            }
        }
    }

    var webView by remember(item?.id, onlineVideoId) { mutableStateOf<WebView?>(null) }
    DisposableEffect(player, webView, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    player?.play()
                    webView?.onResume()
                }
                Lifecycle.Event.ON_STOP -> {
                    player?.pause()
                    webView?.onPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
            player?.release()
            webView?.apply {
                stopLoading()
                loadUrl("about:blank")
                removeAllViews()
                destroy()
            }
        }
    }

    Box(modifier.clip(RoundedCornerShape(0.dp))) {
        when {
            player != null -> AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                        setBackgroundColor(AndroidColor.TRANSPARENT)
                        this.player = player
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { it.player = player }
            )
            onlineVideoId != null -> AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    WebView(viewContext).apply {
                        setBackgroundColor(AndroidColor.TRANSPARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.loadsImagesAutomatically = true
                        isFocusable = false
                        isFocusableInTouchMode = false
                        overScrollMode = View.OVER_SCROLL_NEVER
                        webChromeClient = WebChromeClient()
                        webViewClient = WebViewClient()
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        webView = this
                        loadDataWithBaseURL(
                            "https://www.youtube.com",
                            youtubeEmbedHtml(onlineVideoId!!),
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                },
                update = { webView = it }
            )
            else -> {
                // Preserve the existing cinematic artwork fallback while discovery is pending
                // or when no suitable online trailer can be found.
                item?.let {
                    AsyncImage(
                        model = Api.backdrop(it),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }

        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color(0xAA090810), Color(0x22090810), Color(0xDD090810))
                )
            )
        )

        if (player != null || onlineVideoId != null) {
            Row(
                Modifier.align(Alignment.TopEnd).padding(top = 78.dp, end = 22.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xB8100E20))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("▶", color = Color(0xFFFF779B), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Text(
                    "TRAILER PREVIEW",
                    color = Color.White.copy(alpha = .92f),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.width(7.dp))
                Text("MUTED", color = Color(0xFFFFA6BE), fontSize = 7.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
