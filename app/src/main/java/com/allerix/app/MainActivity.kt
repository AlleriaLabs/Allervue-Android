package com.allerix.app

import android.content.Intent
import android.os.Environment
import java.io.File
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache

private val detailTypes = setOf("Series", "Season", "Movie", "Episode", "Video", "MusicVideo")

enum class NavTab(val label: String, val icon: Int) {
    HOME("Home", R.drawable.ic_nav_home),
    MOVIES("Movies", R.drawable.ic_nav_movie),
    SHOWS("TV Shows", R.drawable.ic_nav_tv),
    ANIME("Anime", R.drawable.ic_nav_star),
    LIST("Collection", R.drawable.ic_nav_download)
}

sealed class Nav {
    data class Grid(val item: Item) : Nav()
    data class Detail(val item: Item) : Nav()
    data class ContinueWatching(val entries: List<Item>) : Nav()
    object Search : Nav()
    object Settings : Nav()
    object ParentalControls : Nav()
    object Profile : Nav()
    object Appearance : Nav()
    object RequestShow : Nav()
    object ClientSettings : Nav()
    object PlaybackSettings : Nav()
    object Diagnostics : Nav()
    object About : Nav()
    data class Web(val url: String, val title: String) : Nav()
}

class MainActivity : FragmentActivity() {
    private var incomingResetPin by mutableStateOf("")

    private fun resetPinFrom(intent: Intent?): String {
        val uri = intent?.data ?: return ""
        if (uri.scheme != "https" ||
            uri.host != "flixregister.alleriafilmotheque.fyi" ||
            uri.path != "/reset"
        ) return ""
        return uri.getQueryParameter("pin")?.trim().orEmpty()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingResetPin = resetPinFrom(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incomingResetPin = resetPinFrom(intent)
        // One process-wide image loader keeps artwork cached when users switch tabs
        // or leave and return to a page. Ignore restrictive Jellyfin cache headers:
        // authenticated artwork is safe to cache in this app's private cache folder.
        Coil.setImageLoader(
            ImageLoader.Builder(applicationContext)
                .memoryCache {
                    MemoryCache.Builder(applicationContext)
                        .maxSizePercent(0.20)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(applicationContext.cacheDir.resolve("allervue_artwork"))
                        .maxSizeBytes(512L * 1024L * 1024L)
                        .build()
                }
                .respectCacheHeaders(false)
                .crossfade(false)
                .build()
        )
        // Remove speech-recognition model files left by older builds; AI subtitles are no longer part of Allervue.
        runCatching {
            val downloads = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
            File(downloads, "allervue_ai_models").deleteRecursively()
        }
        DiagnosticLog.install(this)
        DiagnosticLog.record(this, "MainActivity onCreate")
        Api.load(this)
        SeerrApi.load(this)
        setContent {
            AllervueAdaptiveRoot {
                AllervueTheme {
                    Surface(color = MaterialTheme.colorScheme.background) { App(initialResetPin = incomingResetPin) }
                }
            }
        }
    }
}

@Composable
fun App(initialResetPin: String = "") {
    val ctx = LocalContext.current
    var splash by remember { mutableStateOf(true) }
    var splashProgress by remember { mutableFloatStateOf(0f) }
    var loggedIn by remember { mutableStateOf(Api.token.isNotEmpty()) }
    var loginSettings by remember { mutableStateOf(false) }
    var forgotPassword by remember { mutableStateOf(initialResetPin.isNotBlank()) }
    var resetPin by remember { mutableStateOf(initialResetPin) }
    LaunchedEffect(initialResetPin) {
        if (initialResetPin.isNotBlank()) {
            resetPin = initialResetPin
            forgotPassword = true
        }
    }
    var pendingCrashReport by remember { mutableStateOf(DiagnosticLog.pendingFatalReport(ctx)) }
    LaunchedEffect(Unit) {
        // Keep the animated solar-system intro on screen for about 2.5 seconds,
        // while still completing the local session and recovery checks immediately.
        splashProgress = 0.16f
        val sessionReady = Api.token.isNotEmpty()
        delay(550)
        splashProgress = 0.42f
        val recoveryReport = DiagnosticLog.pendingFatalReport(ctx)
        loggedIn = sessionReady
        pendingCrashReport = recoveryReport
        delay(650)
        splashProgress = 0.72f
        delay(650)
        splashProgress = 0.94f
        delay(450)
        splashProgress = 1f
        delay(200)
        splash = false
    }

    Box(Modifier.fillMaxSize()) {
        if (splash) {
            SplashScreen(progress = splashProgress)
        } else if (pendingCrashReport != null) {
            CrashRecoveryScreen(
                report = pendingCrashReport.orEmpty(),
                onContinue = {
                    DiagnosticLog.acknowledgeCrashReport(ctx)
                    pendingCrashReport = null
                }
            )
        } else if (loggedIn) {
            RebuildMainShell(onLogout = { Api.logout(ctx); loggedIn = false })
        } else if (forgotPassword) {
            ForgotPasswordScreen(initialPin = resetPin, onBack = { forgotPassword = false; resetPin = "" })
        } else if (loginSettings) {
            BackHandler { loginSettings = false }
            ClientSettingsScreen(back = { loginSettings = false }, onServerChanged = { loginSettings = false }, loggedIn = false)
        } else {
            LoginScreen(
                onDone = { loggedIn = true }, onSettings = { loginSettings = true },
                onForgot = { forgotPassword = true }
            )
        }

    }
}

@Composable
fun SplashScreen(progress: Float) {
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val entrance by animateFloatAsState(
        if (started) 1f else 0f,
        tween(900, easing = FastOutSlowInEasing),
        label = "splashEntrance"
    )
    val motion = rememberInfiniteTransition(label = "solarSystemMotion")
    val orbitRotation by motion.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(42000, easing = LinearEasing)),
        label = "solarSystemRotation"
    )
    val sunPulse by motion.animateFloat(
        .96f, 1.045f,
        infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "solarSunPulse"
    )
    val shimmer by motion.animateFloat(
        .35f, .9f,
        infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "solarStarShimmer"
    )

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF050711))) {
        val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val minSide = size.minDimension
            val cx = size.width * .5f
            val cy = size.height * .405f
            val maxOrbit = minSide * .39f

            // Deep-space color clouds and a subtle central nebula.
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0xFF3B1C58).copy(alpha = .52f), Color.Transparent),
                    Offset(size.width * .18f, size.height * .28f), minSide * .78f
                )
            )
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0xFF123F55).copy(alpha = .36f), Color.Transparent),
                    Offset(size.width * .88f, size.height * .66f), minSide * .72f
                )
            )
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0xFF6B2945).copy(alpha = .22f), Color.Transparent),
                    Offset(cx, cy), maxOrbit * 1.7f
                )
            )

            // Fine stars at fixed positions; their brightness gently breathes.
            for (i in 0 until 86) {
                val x = ((i * 73 + 19) % 997) / 997f * size.width
                val y = ((i * 137 + 43) % 991) / 991f * size.height
                val twinkle = .22f + (((i * 17) % 11) / 18f) * shimmer
                val radius = if (i % 13 == 0) 1.55.dp.toPx() else .75.dp.toPx()
                drawCircle(Color(0xFFEAF1FF).copy(alpha = twinkle), radius, Offset(x, y))
                if (i % 17 == 0) {
                    drawLine(
                        Color(0xFFB9D8FF).copy(alpha = twinkle * .45f),
                        Offset(x - radius * 2.8f, y), Offset(x + radius * 2.8f, y),
                        strokeWidth = .65.dp.toPx()
                    )
                }
            }

            // Four clean circular orbital tracks.
            val orbitRadii = listOf(.135f, .225f, .315f, .39f).map { maxOrbit * (it / .39f) }
            orbitRadii.forEachIndexed { index, radius ->
                drawCircle(
                    color = Color(0xFFB9C8E8).copy(alpha = if (index == 3) .20f else .15f),
                    radius = radius,
                    center = Offset(cx, cy),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = if (index == 3) 1.15.dp.toPx() else .85.dp.toPx()
                    )
                )
                // A small luminous marker on each orbit makes the circular motion legible.
                val markerAngle = (orbitRotation * (if (index % 2 == 0) 1f else -.72f) + index * 83f) *
                    (Math.PI.toFloat() / 180f)
                val mx = cx + kotlin.math.cos(markerAngle) * radius
                val my = cy + kotlin.math.sin(markerAngle) * radius
                drawCircle(Color(0xFF9DDFFF).copy(alpha = .55f), 2.dp.toPx(), Offset(mx, my))
            }

            // The central sun is the visual anchor, with layered atmospheric glow.
            val sunRadius = minSide * .092f * sunPulse
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFFFFDCA0).copy(alpha = .34f), Color(0xFFFF8C67).copy(alpha = .12f), Color.Transparent),
                    Offset(cx, cy), sunRadius * 2.8f
                ),
                sunRadius * 2.8f, Offset(cx, cy)
            )
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFFFFF6D8), Color(0xFFFFC16E), Color(0xFFF06B57), Color(0xFF9C3C70)),
                    Offset(cx - sunRadius * .28f, cy - sunRadius * .34f), sunRadius * 1.55f
                ),
                sunRadius, Offset(cx, cy)
            )
            drawCircle(
                Color(0xFFFFE9B8).copy(alpha = .7f),
                sunRadius * .72f,
                Offset(cx - sunRadius * .16f, cy - sunRadius * .22f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
            )

            // Planets revolve continuously at different rates and phases.
            data class Planet(
                val orbit: Float, val phase: Float, val speed: Float, val radius: Float,
                val colors: List<Color>, val ring: Boolean = false
            )
            val planets = listOf(
                Planet(.135f, 208f, 1.65f, .020f,
                    listOf(Color(0xFFFFD28A), Color(0xFFB85A43), Color(0xFF522B48))),
                Planet(.225f, 18f, -.92f, .030f,
                    listOf(Color(0xFF8CE7DE), Color(0xFF328F9A), Color(0xFF173B5C))),
                Planet(.315f, 148f, .58f, .038f,
                    listOf(Color(0xFFE8A078), Color(0xFFB65D52), Color(0xFF633B58)), true),
                Planet(.39f, 278f, -.38f, .026f,
                    listOf(Color(0xFFA9C8FF), Color(0xFF526FC0), Color(0xFF202E68))),
                Planet(.225f, 226f, .72f, .014f,
                    listOf(Color(0xFFE9A5E8), Color(0xFF914DAD), Color(0xFF462B72)))
            )
            planets.forEachIndexed { index, planet ->
                val angle = (planet.phase + orbitRotation * planet.speed) * (Math.PI.toFloat() / 180f)
                val orbit = maxOrbit * planet.orbit / .39f
                val px = cx + kotlin.math.cos(angle) * orbit
                val py = cy + kotlin.math.sin(angle) * orbit
                val pr = minSide * planet.radius

                if (planet.ring) {
                    drawOval(
                        color = Color(0xFFFFD6B0).copy(alpha = .78f),
                        topLeft = Offset(px - pr * 1.75f, py - pr * .48f),
                        size = androidx.compose.ui.geometry.Size(pr * 3.5f, pr * .96f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = pr * .23f)
                    )
                }
                drawCircle(planet.colors.first().copy(alpha = .22f), pr * 1.55f, Offset(px, py))
                drawCircle(
                    Brush.linearGradient(
                        planet.colors,
                        Offset(px - pr, py - pr),
                        Offset(px + pr, py + pr)
                    ),
                    pr, Offset(px, py)
                )
                drawCircle(
                    Color.White.copy(alpha = if (index == 1) .42f else .24f),
                    pr, Offset(px, py),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = .7.dp.toPx())
                )
                drawCircle(
                    Color.White.copy(alpha = .38f),
                    pr * .20f,
                    Offset(px - pr * .34f, py - pr * .38f)
                )
            }

            // A tiny moon follows the blue outer planet.
            val outerAngle = (278f - orbitRotation * .38f) * (Math.PI.toFloat() / 180f)
            val outerOrbit = maxOrbit
            val outerX = cx + kotlin.math.cos(outerAngle) * outerOrbit
            val outerY = cy + kotlin.math.sin(outerAngle) * outerOrbit
            val moonAngle = orbitRotation * 2.1f * (Math.PI.toFloat() / 180f)
            drawCircle(
                Color(0xFFE7ECFF),
                minSide * .006f,
                Offset(outerX + kotlin.math.cos(moonAngle) * minSide * .043f,
                    outerY + kotlin.math.sin(moonAngle) * minSide * .043f)
            )
        }

        Column(
            Modifier.fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = h * .155f)
                .alpha(entrance)
                .scale(.94f + .06f * entrance),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Center) {
                Text(
                    "Allervue", color = Color(0xFFF8F5FF), fontSize = 42.sp,
                    fontWeight = FontWeight.Black, letterSpacing = (-1.8).sp, lineHeight = 50.sp
                )
                Text(
                    ".", color = Color(0xFFFF5D83), fontSize = 47.sp,
                    fontWeight = FontWeight.Black, lineHeight = 50.sp
                )
            }
            Spacer(Modifier.height(9.dp))
            Text(
                "Your universe of entertainment",
                color = Color(0xFFB9C2D8), fontSize = 14.sp,
                fontWeight = FontWeight.Normal, textAlign = TextAlign.Center,
                letterSpacing = .35.sp
            )
        }

        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = h * .075f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.width(116.dp).height(3.dp).clip(RoundedCornerShape(4.dp))
                    .background(Color(0x553F4B65))
            ) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f))
                        .clip(RoundedCornerShape(4.dp))
                        .background(Brush.horizontalGradient(
                            listOf(Color(0xFFFFA45E), Color(0xFFFF5D83), Color(0xFF9B65F5))
                        ))
                )
            }
        }
    }
}

@Composable
fun MainShell(onLogout: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(NavTab.HOME) }
    val stack = remember { mutableStateListOf<Nav>() }

    val onPlay: (Item) -> Unit = { target ->
        scope.launch {
            val ep = if (target.type == "Series" || target.type == "Season")
                runCatching { Api.nextEpisode(target.id, target.type) }.getOrNull() else target
            if (ep != null) ctx.startActivity(
                Intent(ctx, PlayerActivity::class.java).putExtra("id", ep.id).putExtra("title", ep.name)
            )
        }
    }
    val onOpen: (Item) -> Unit = { target ->
        stack.add(if (target.type in detailTypes || !target.isFolder) Nav.Detail(target) else Nav.Grid(target))
    }
    val back: () -> Unit = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    val signOut: () -> Unit = { stack.clear(); onLogout() }
    val openSettings: () -> Unit = { stack.add(Nav.Settings) }

    BackHandler(enabled = stack.isNotEmpty()) { back() }
    BackHandler(enabled = stack.isEmpty() && tab != NavTab.HOME) { tab = NavTab.HOME }

    val top = stack.lastOrNull()
    val showBar = top == null || top is Nav.Detail || top is Nav.Grid

    Column(Modifier.fillMaxSize().background(BgDark)) {
        Box(Modifier.weight(1f)) {
            when (top) {
                null -> when (tab) {
                    NavTab.HOME -> AllervueHome(
                        onOpen = onOpen,
                        onPlay = onPlay,
                        onSearch = { stack.add(Nav.Search) },
                        onSettings = openSettings,
                        onLogout = signOut,
                        onSeeAllContinueWatching = { entries -> stack.add(Nav.ContinueWatching(entries)) }
                    )
                    NavTab.MOVIES -> LibraryTab("Movies", "Movie", onOpen, onSearch = { stack.add(Nav.Search) }, onSettings = openSettings, libraryNames = listOf("Movies", "Kid's Movies"))
                    NavTab.SHOWS -> LibraryTab("TV Shows", "Series", onOpen, onSearch = { stack.add(Nav.Search) }, onSettings = openSettings, isShows = true, libraryNames = listOf("Series"))
                    NavTab.ANIME -> LibraryTab("Anime", "Series", onOpen, onSearch = { stack.add(Nav.Search) }, onSettings = openSettings, isShows = true, animeOnly = true, libraryNames = listOf("Anime"))
                    NavTab.LIST -> MyListTab(onOpen, onSettings = openSettings)
                }
                is Nav.Grid -> key(top) { GridScreen(top.item, onOpen, back) }
                is Nav.Detail -> key(top) { DetailScreen(top.item, onOpen, onPlay, back) }
                is Nav.ContinueWatching -> key(top) { ContinueWatchingAllScreen(top.entries, onPlay, onOpen, back) }
                Nav.Search -> SearchScreen(onOpen, back)
                Nav.Settings -> SettingsMenuScreen(
                    back, onRequest = { stack.add(Nav.RequestShow) }, onClient = { stack.add(Nav.ClientSettings) },
                    onPlayback = { stack.add(Nav.PlaybackSettings) }, onDiagnostics = { stack.add(Nav.Diagnostics) }, onSignOut = signOut,
                    onWeb = { u, t -> stack.add(Nav.Web(u, t)) },
                    onProfile = { stack.add(Nav.Profile) }, onAppearance = { stack.add(Nav.Appearance) }
                )
                Nav.Profile -> ProfileScreen(
                    back = back,
                    onServer = { stack.add(Nav.ClientSettings) },
                    onPortal = { stack.add(Nav.Web(Api.ACCOUNT_URL, "My account")) },
                    onSignOut = signOut
                )
                Nav.Appearance -> AppearanceSettingsScreen(back)
                Nav.ParentalControls -> ParentalControlsScreen(back)
                Nav.RequestShow -> RequestShowScreen(back)
                Nav.ClientSettings -> ClientSettingsScreen(
                    back, onServerChanged = signOut, loggedIn = true,
                    onWeb = { u, t -> stack.add(Nav.Web(u, t)) }
                )
                is Nav.Web -> key(top) { WebScreen(top.url, top.title, back) }
                Nav.PlaybackSettings -> PlaybackSettingsScreen(back)
                Nav.Diagnostics -> DiagnosticScreen(back)
                Nav.About -> AllervueAboutScreen(back)
            }
        }
        if (showBar) BottomBar(tab) { selected -> stack.clear(); tab = selected }
    }
}

@Composable
fun BottomBar(selected: NavTab, onTab: (NavTab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xF2101014)).padding(top = 8.dp, bottom = 6.dp)
    ) {
        NavTab.values().forEach { t ->
            val on = t == selected
            Column(
                Modifier.weight(1f).clickable { onTab(t) }.padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SmallIcon(t.icon, if (on) Red else Dim, 24)
                Text(t.label, color = if (on) Red else Dim, fontSize = 10.sp)
            }
        }
    }
}


@Composable
fun CrashRecoveryScreen(report: String, onContinue: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().background(BgDark).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            "Allervue recovered from a crash",
            color = Color.White,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "A crash report was saved locally. Share it so we can identify why the app closed. The report does not include your password or Jellyfin token.",
            color = Dim,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Surface(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            color = Color(0xFF17171D),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(
                report,
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                color = Color(0xFFD8D8DE),
                fontSize = 11.sp
            )
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Allervue crash report")
                    putExtra(Intent.EXTRA_TEXT, report)
                }
                context.startActivity(Intent.createChooser(send, "Share crash report"))
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Red)
        ) {
            Text("Share crash report", color = Color.White)
        }
        TextButton(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
            Text("Continue to Allervue", color = Color.White)
        }
    }
}
