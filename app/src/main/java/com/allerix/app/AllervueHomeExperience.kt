package com.allerix.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.BitmapDrawable
import android.content.ContextWrapper
import android.view.ViewGroup
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.random.Random

private val AAccent = AllervueDesign.Cyan
private val AHot = Color(0xFFFF4D86)
private val AInk = Color(0xFF100E20)
private val APanel = Color(0xFF17152C)

private data class HomeMeteor(val startX: Float, val startY: Float)

private data class SolarPlanetSpec(
    val name: String,
    val semiMajorAxisAu: Float,
    val diameterEarth: Float,
    val eccentricity: Float,
    val orbitalPeriodDays: Float,
    val meanAnomalyJ2000: Float,
    val inclinationDegrees: Float
)

private val SolarPlanets = listOf(
    SolarPlanetSpec("Mercury", .387f, .383f, .2056f, 87.969f, 174.796f, 7.00f),
    SolarPlanetSpec("Venus", .723f, .949f, .0068f, 224.701f, 50.416f, 3.39f),
    SolarPlanetSpec("Earth", 1.000f, 1.000f, .0167f, 365.256f, 357.517f, 0f),
    SolarPlanetSpec("Mars", 1.524f, .532f, .0934f, 686.980f, 19.373f, 1.85f),
    SolarPlanetSpec("Jupiter", 5.203f, 11.21f, .0489f, 4332.59f, 20.020f, 1.30f),
    SolarPlanetSpec("Saturn", 9.537f, 9.45f, .0565f, 10759.2f, 317.020f, 2.49f),
    SolarPlanetSpec("Uranus", 19.19f, 4.01f, .0463f, 30688.5f, 142.238f, .77f),
    SolarPlanetSpec("Neptune", 30.07f, 3.88f, .0095f, 60182f, 256.228f, 1.77f)
)

private data class SolarPosition(val xAu: Float, val yAu: Float)

private fun solarPosition(planet: SolarPlanetSpec, daysSinceJ2000: Double): SolarPosition {
    val mean = Math.toRadians(
        (planet.meanAnomalyJ2000 + daysSinceJ2000 / planet.orbitalPeriodDays * 360.0) % 360.0
    )
    val eccentricity = planet.eccentricity.toDouble()
    var eccentricAnomaly = mean
    repeat(5) {
        eccentricAnomaly -= (eccentricAnomaly - eccentricity * kotlin.math.sin(eccentricAnomaly) - mean) /
            (1.0 - eccentricity * kotlin.math.cos(eccentricAnomaly))
    }
    val trueAnomaly = 2.0 * kotlin.math.atan2(
        kotlin.math.sqrt(1.0 + eccentricity) * kotlin.math.sin(eccentricAnomaly / 2.0),
        kotlin.math.sqrt(1.0 - eccentricity) * kotlin.math.cos(eccentricAnomaly / 2.0)
    )
    val radius = planet.semiMajorAxisAu * (1.0 - eccentricity * kotlin.math.cos(eccentricAnomaly))
    val inclination = Math.toRadians(planet.inclinationDegrees.toDouble())
    return SolarPosition(
        (radius * kotlin.math.cos(trueAnomaly)).toFloat(),
        (radius * kotlin.math.sin(trueAnomaly) * kotlin.math.cos(inclination)).toFloat()
    )
}

private fun solarOrbitFraction(axisAu: Float): Float {
    val inner = kotlin.math.sqrt(.387f)
    val outer = kotlin.math.sqrt(30.07f)
    val normalized = ((kotlin.math.sqrt(axisAu) - inner) / (outer - inner)).coerceIn(0f, 1f)
    return .64f + normalized * .36f
}

private fun solarPlanetSize(planet: SolarPlanetSpec): androidx.compose.ui.unit.Dp {
    val normalized = (kotlin.math.ln(planet.diameterEarth) / kotlin.math.ln(11.21f)).coerceIn(0f, 1f)
    return (30f + normalized * 34f).dp
}

private fun sampleArtworkGlow(drawable: android.graphics.drawable.Drawable): Color? = runCatching {
    // Draw any Coil drawable (BitmapDrawable, wrapped/crossfade drawable, etc.)
    // into a small software bitmap. This avoids HARDWARE bitmap pixel access
    // and does not depend on Coil's concrete drawable type.
    val sampleSize = 48
    val bitmap = android.graphics.Bitmap.createBitmap(
        sampleSize, sampleSize, android.graphics.Bitmap.Config.ARGB_8888
    )
    val oldBounds = android.graphics.Rect(drawable.bounds)
    try {
        drawable.setBounds(0, 0, sampleSize, sampleSize)
        drawable.draw(android.graphics.Canvas(bitmap))
    } finally {
        drawable.bounds = oldBounds
    }

    var red = 0L
    var green = 0L
    var blue = 0L
    var samples = 0L
    val step = 6
    for (y in step until sampleSize step step) {
        for (x in step until sampleSize step step) {
            val pixel = bitmap.getPixel(x, y)
            red += android.graphics.Color.red(pixel)
            green += android.graphics.Color.green(pixel)
            blue += android.graphics.Color.blue(pixel)
            samples++
        }
    }
    bitmap.recycle()
    if (samples == 0L) return@runCatching null
    Color(android.graphics.Color.rgb(
        (red / samples).toInt(), (green / samples).toInt(), (blue / samples).toInt()
    ))
}.getOrNull()


private data class HomeSnapshot(
    val userId: String,
    val featured: Item?,
    val resume: List<Item>,
    val recent: List<Item>,
    val picks: List<Item>
)

private object HomeSnapshotCache {
    @Volatile var snapshot: HomeSnapshot? = null
}

@Composable
private fun HomeArtwork(
    model: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallbackModel: String? = null,
    onModelLoaded: (() -> Unit)? = null,
    onArtworkColor: ((Color) -> Unit)? = null
) {
    // Keep the last successfully decoded artwork underneath the next request.
    // The new image is drawn over it and becomes the displayed model only after
    // Coil reports success, avoiding a blank/black frame during movie changes.
    var displayedModel by remember { mutableStateOf(model) }
    var pendingModel by remember { mutableStateOf<String?>(null) }
    var pendingUsesFallback by remember { mutableStateOf(false) }

    LaunchedEffect(model) {
        if (model != displayedModel) {
            pendingModel = model
            pendingUsesFallback = false
        }
    }

    Box(
        modifier.background(
            Brush.radialGradient(
                listOf(Color(0xFF59435F), Color(0xFF263E50), Color(0xFF17152C))
            )
        )
    ) {
        AsyncImage(
            model = displayedModel,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale,
            onSuccess = { state ->
                sampleArtworkGlow(state.result.drawable)?.let { onArtworkColor?.invoke(it) }
            }
        )

        val requestModel = pendingModel
        if (requestModel != null) {
            val requestFallback = pendingUsesFallback
            AsyncImage(
                model = if (requestFallback) fallbackModel ?: requestModel else requestModel,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
                onSuccess = { state ->
                    sampleArtworkGlow(state.result.drawable)?.let { onArtworkColor?.invoke(it) }
                    if (pendingModel == requestModel) {
                        displayedModel = requestModel
                        pendingModel = null
                        pendingUsesFallback = false
                        onModelLoaded?.invoke()
                    }
                },
                onError = {
                    if (pendingModel == requestModel) {
                        if (!requestFallback && !fallbackModel.isNullOrBlank()) {
                            pendingUsesFallback = true
                        } else {
                            // Keep the previous successful artwork if both
                            // the primary and fallback artwork fail.
                            pendingModel = null
                            pendingUsesFallback = false
                        }
                    }
                }
            )
        }
    }
}


/**
 * Fills the circular centerpiece edge-to-edge with a softly blurred ambient
 * layer beneath the sharp, stretched poster artwork.
 */
@Composable
internal fun HomeCenterArtwork(
    model: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    fallbackModel: String? = null,
    onModelLoaded: (() -> Unit)? = null,
    onArtworkColor: ((Color) -> Unit)? = null
) {
    Box(modifier.clip(CircleShape).background(Color(0xFF171126))) {
        HomeArtwork(
            model = model,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize().blur(22.dp),
            contentScale = ContentScale.Crop,
            fallbackModel = fallbackModel
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(
                    listOf(Color.Transparent, Color(0x440B0815), Color(0x990B0815))
                )
            )
        )
        // Stretch the sharp poster to fill the entire circular canvas edge-to-edge.
        HomeArtwork(
            model = model,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
            fallbackModel = fallbackModel,
            onModelLoaded = onModelLoaded,
            onArtworkColor = onArtworkColor
        )
    }
}

@Composable
internal fun AllervueHome(
    onOpen: (Item) -> Unit,
    onPlay: (Item) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onLogout: () -> Unit,
    onSeeAllContinueWatching: (List<Item>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var notificationEntries by remember(Api.userId) {
        mutableStateOf(AllervueNotificationStore.load(context))
    }
    LaunchedEffect(Api.userId) {
        notificationEntries = runCatching {
            AllervueNotificationStore.sync(context)
        }.getOrDefault(AllervueNotificationStore.load(context))
    }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasLocationPermission = granted }
    var homeWeather by remember { mutableStateOf<HomeWeather?>(null) }
    var weatherLoading by remember { mutableStateOf(false) }
    var weatherRefresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }
    LaunchedEffect(hasLocationPermission, weatherRefresh) {
        if (hasLocationPermission) {
            while (true) {
                weatherLoading = homeWeather == null
                homeWeather = HomeWeatherRepository.load(context)
                weatherLoading = false
                delay(30 * 60 * 1000L)
            }
        } else {
            homeWeather = null
            weatherLoading = false
        }
    }
    val cachedHome = remember(Api.userId) {
        HomeSnapshotCache.snapshot?.takeIf { it.userId == Api.userId }
    }
    var featured by remember(Api.userId) { mutableStateOf(cachedHome?.featured) }
    var resume by remember(Api.userId) { mutableStateOf(cachedHome?.resume ?: emptyList()) }
    var recent by remember(Api.userId) { mutableStateOf(cachedHome?.recent ?: emptyList()) }
    var picks by remember(Api.userId) { mutableStateOf(cachedHome?.picks ?: emptyList()) }
    var selectedMood by remember(Api.userId) {
        mutableStateOf(RecommendationMoodStore.load(context, Api.userId))
    }
    var latestMovies by remember(Api.userId) { mutableStateOf(emptyList<Item>()) }
    var latestSeries by remember(Api.userId) { mutableStateOf(emptyList<Item>()) }
    var latestAnime by remember(Api.userId) { mutableStateOf(emptyList<Item>()) }
    var selected by remember(Api.userId) {
        mutableStateOf((cachedHome?.picks.orEmpty() + listOfNotNull(cachedHome?.featured) + cachedHome?.resume.orEmpty() + cachedHome?.recent.orEmpty())
            .firstOrNull { it.type.equals("Movie", ignoreCase = true) })
    }
    var loading by remember(Api.userId) { mutableStateOf(cachedHome == null) }
    var failure by remember { mutableStateOf(false) }
    val orbitZoom = remember { mutableFloatStateOf(1f) }
    // The solar system always has the same eight planets; pinch gestures adjust
    // the composition scale rather than adding/removing arbitrary orbiting nodes.
    val visiblePlanetCount = SolarPlanets.size
    // Track local device time to the second so the celestial bodies move
    // continuously along their daily arcs and resume at the correct position.
    var deviceMinuteOfDay by remember {
        mutableFloatStateOf(
            Calendar.getInstance().let {
                it.get(Calendar.HOUR_OF_DAY) * 60f +
                    it.get(Calendar.MINUTE) + it.get(Calendar.SECOND) / 60f
            }
        )
    }
    LaunchedEffect(Unit) {
        while (true) {
            val now = Calendar.getInstance()
            deviceMinuteOfDay = now.get(Calendar.HOUR_OF_DAY) * 60f +
                now.get(Calendar.MINUTE) + now.get(Calendar.SECOND) / 60f
            delay(1_000)
        }
    }
    val isDaytime = homeWeather?.isDay ?: (deviceMinuteOfDay >= 6f * 60f && deviceMinuteOfDay < 18f * 60f)
    val celestialProgress = if (isDaytime) {
        ((deviceMinuteOfDay - 360f) / 720f).coerceIn(0f, 1f)
    } else {
        val nightMinutes = if (deviceMinuteOfDay >= 1080f) {
            deviceMinuteOfDay - 1080f
        } else {
            deviceMinuteOfDay + 360f
        }
        (nightMinutes / 720f).coerceIn(0f, 1f)
    }

    // A fixed star map twinkles at different rates. Meteors are occasional,
    // independently randomized events and only run while the local sky is dark.
    val starField = remember {
        List(115) { Triple(Random.nextFloat(), Random.nextFloat() * .72f, Random.nextFloat()) }
    }
    var meteor by remember { mutableStateOf<HomeMeteor?>(null) }
    val meteorProgress = remember { Animatable(0f) }
    val meteorWeatherAllowsSky = homeWeather?.kind == null ||
        (homeWeather?.kind?.let { it in setOf("clear", "partly", "fog") } == true)
    LaunchedEffect(isDaytime, meteorWeatherAllowsSky) {
        if (isDaytime || !meteorWeatherAllowsSky) {
            meteor = null
            meteorProgress.snapTo(0f)
        } else {
            while (true) {
                delay(Random.nextLong(18_000L, 55_001L))
                meteor = HomeMeteor(
                    startX = Random.nextFloat() * .72f + .12f,
                    startY = Random.nextFloat() * .30f + .06f
                )
                meteorProgress.snapTo(0f)
                meteorProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = Random.nextInt(750, 1_201), easing = LinearEasing)
                )
                meteor = null
            }
        }
    }

    // Accumulate revolutions so orbital phase never jumps back at 360 degrees.
    val orbitRotation = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            orbitRotation.animateTo(
                targetValue = orbitRotation.value + 360f,
                animationSpec = tween(durationMillis = 52000, easing = LinearEasing)
            )
        }
    }
    val automaticRotation = orbitRotation.value
    val orbitMotion = rememberInfiniteTransition(label = "home-orbit-motion")
    val orbitPulse by orbitMotion.animateFloat(
        initialValue = .28f,
        targetValue = .82f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "home-orbit-pulse"
    )

    val onMoodSelected: (RecommendationMood) -> Unit = { mood ->
        if (mood != selectedMood) {
            selectedMood = mood
            RecommendationMoodStore.save(context, Api.userId, mood)
            scope.launch {
                val refreshed = runCatching {
                    ParentalControls.filter(
                        context,
                        Api.personalizedPicks((resume + recent).map { it.id }.toSet(), mood)
                    )
                }.getOrDefault(emptyList())
                picks = refreshed
                refreshed.firstOrNull { it.type.equals("Movie", true) }?.let { selected = it }
                if (Api.userId.isNotBlank()) {
                    HomeSnapshotCache.snapshot = HomeSnapshot(
                        userId = Api.userId, featured = featured, resume = resume,
                        recent = recent, picks = picks
                    )
                }
            }
        }
    }

    LaunchedEffect(Api.userId) {
        val accountId = Api.userId
        try {
            // Fetch the first three Home sections in parallel. Render the hero as
            // soon as the first result arrives instead of serially waiting for all.
            coroutineScope {
                val featuredTask = async { runCatching { Api.featured().firstOrNull()?.takeIf { ParentalControls.isAllowed(context, it) } }.getOrNull() }
                val resumeTask = async {
                    runCatching {
                        ParentalControls.filter(context, Api.resume().filterNot { it.id in ContinueWatching.hiddenIds(context) })
                    }.getOrDefault(emptyList())
                }
                val recentTask = async { runCatching { ParentalControls.filter(context, Api.trending()) }.getOrDefault(emptyList()) }

                featured = featuredTask.await()
                if (selected == null) selected = featured
                resume = resumeTask.await()
                if (selected == null) selected = resume.firstOrNull()
                recent = recentTask.await()
                if (selected == null) selected = recent.firstOrNull()

                // The primary experience is now usable. Personalized ranking is
                // secondary work and must not hold the Home hero behind it.
                loading = false
                failure = featured == null && resume.isEmpty() && recent.isEmpty()
                if (failure) return@coroutineScope

                // Persist the usable first-paint data immediately; do not make
                // the next Home visit wait for the slower taste-ranking request.
                if (Api.userId == accountId) {
                    HomeSnapshotCache.snapshot = HomeSnapshot(
                        userId = accountId, featured = featured, resume = resume,
                        recent = recent, picks = picks
                    )
                }

                val loadedPicks = runCatching {
                    ParentalControls.filter(context, Api.personalizedPicks((resume + recent).map { it.id }.toSet(), selectedMood))
                }.getOrDefault(emptyList())
                picks = loadedPicks
                selected = loadedPicks.firstOrNull() ?: selected ?: featured
                if (Api.userId == accountId) {
                    HomeSnapshotCache.snapshot = HomeSnapshot(
                        userId = accountId, featured = featured, resume = resume,
                        recent = recent, picks = picks
                    )
                }
            }
        } catch (error: Exception) {
            if (error.message?.contains("401") == true) onLogout() else failure = true
        } finally {
            loading = false
        }
    }

    // Load newest titles from their configured Jellyfin libraries independently.
    // This keeps Anime separate from Movies and Series and does not block the hero.
    LaunchedEffect(Api.userId) {
        coroutineScope {
            val moviesTask = async {
                runCatching {
                    Api.latestFromLibraries(
                        listOf("Jellyfin Movies Library", "Jellyfin Kid's Movies Library"),
                        listOf("Movie")
                    )
                }.getOrDefault(emptyList()).let { ParentalControls.filter(context, it) }
            }
            val seriesTask = async {
                runCatching {
                    Api.latestFromLibraries(listOf("Jellyfin Series Library"), listOf("Series"))
                }.getOrDefault(emptyList()).let { ParentalControls.filter(context, it) }
            }
            val animeTask = async {
                runCatching {
                    Api.latestFromLibraries(listOf("Jellyfin Anime Library"), listOf("Movie", "Series"))
                }.getOrDefault(emptyList()).let { ParentalControls.filter(context, it) }
            }
            latestMovies = moviesTask.await()
            latestSeries = seriesTask.await()
            latestAnime = animeTask.await()
        }
    }

    val allItems = remember(featured, resume, recent, picks) {
        (listOfNotNull(featured) + resume + recent + picks).distinctBy { it.id }
    }
    // PersonalizedPicks are ranked locally from this Jellyfin user's watched titles
    // and favorites. Fall back to Jellyfin's random featured results when history
    // is unavailable or too sparse.
    // TV and mobile/tablet must use the same personalized ranking first.
    // Only fall back to general featured/recent/resume titles if no personal picks exist.
    // The timed Home feature rotation is a movie showcase. Keep the same
    // selected Item as the source for the center artwork, title and suggestion.
    val centerCandidates = remember(picks, featured, recent, resume, allItems) {
        val personalMovies = picks.filter { it.type.equals("Movie", ignoreCase = true) }
        (personalMovies.ifEmpty { listOfNotNull(featured) + recent + resume + allItems })
            .filter { it.type.equals("Movie", ignoreCase = true) }
            .distinctBy { it.id }
    }
    var synchronizedCycle by remember { mutableIntStateOf(0) }
    LaunchedEffect(centerCandidates.map { it.id }) {
        if (centerCandidates.size > 1) {
            while (true) {
                delay(30_000L)
                val currentId = selected?.id
                val next = centerCandidates
                    .filterNot { it.id == currentId }
                    .shuffled()
                    .firstOrNull()
                if (next != null) {
                    selected = next
                    synchronizedCycle++
                }
            }
        }
    }
    val centerItem = selected ?: centerCandidates.firstOrNull() ?: allItems.firstOrNull { it.type.equals("Movie", ignoreCase = true) }
    // Keep the center artwork and its title/metadata as one atomic selection.
    // The text panel changes only after the matching image has decoded.
    var displayedCenterItem by remember(Api.userId) {
        mutableStateOf(cachedHome?.picks?.firstOrNull() ?: cachedHome?.featured
            ?: cachedHome?.resume?.firstOrNull() ?: cachedHome?.recent?.firstOrNull())
    }
    val shownCenterItem = displayedCenterItem
    // On a cold Home launch there may be no cached selection yet. Seed the
    // displayed item as soon as the first Jellyfin item arrives; otherwise the
    // text panel stays empty until an unrelated navigation causes recomposition.
    // After this initial seed, keep the artwork/text handoff atomic on rotations.
    LaunchedEffect(centerItem?.id) {
        if (displayedCenterItem == null && centerItem != null) {
            displayedCenterItem = centerItem
        }
    }
    // Keep the orbit's artwork stable across the one-minute center rotation.
    // Previously every center change reshuffled all six visible nodes, forcing
    // six new remote image downloads even though most titles were already shown.
    // Only replace the node that becomes the new center item.
    val orbitPool = remember(picks, allItems) {
        val personalMovies = picks.filter { it.type.equals("Movie", ignoreCase = true) }
        (personalMovies.ifEmpty { allItems.filter { it.type.equals("Movie", ignoreCase = true) } })
            .shuffled()
    }
    val visibleOrbitItems = remember(orbitPool, centerItem?.id) {
        orbitPool.filter { it.id != centerItem?.id }.take(15)
    }
    val related = allItems.filter { it.id != centerItem?.id }.take(3)

    // TV gets a dedicated 10-foot interface while phone and tablet keep
    // the existing adaptive home experience and its ambient/orbit interactions.
    if (LocalAllervueDeviceProfile.current.isTv) {
        AllervueTvHome(
            featured = featured,
            selected = shownCenterItem ?: centerItem,
            candidates = centerCandidates,
            personalizedPicks = picks,
            mood = selectedMood,
            onMoodSelected = onMoodSelected,
            resume = resume,
            latestMovies = latestMovies,
            latestSeries = latestSeries,
            latestAnime = latestAnime,
            onSelect = { selected = it },
            onPlay = onPlay,
            onOpen = onOpen,
            onSearch = onSearch,
            onSettings = onSettings
        )
        return
    }

    val isTabletHome = LocalAllervueDeviceProfile.current.isTablet
    // Keep the selected movie poster as the static artwork behind the orbit.
    // The moving trailer now lives only inside the circular centerpiece.
    val heroArtworkHeight = if (isTabletHome) 650.dp else 552.dp
    Box(Modifier.fillMaxSize().background(AInk)) {
        Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).drawBehind {
            // Day and night use deliberately distinct full-screen palettes.
            // Daylight is bright and airy rather than a slightly warmer version of night.
            val backgroundColors = when (homeWeather?.kind) {
                "rain", "storm" -> listOf(Color(0xFF101B32), Color(0xFF15172E), Color(0xFF080D1B))
                "cloudy", "fog" -> listOf(Color(0xFF17152D), Color(0xFF19162F), Color(0xFF090D1B))
                "snow" -> listOf(Color(0xFF18213A), Color(0xFF17182F), Color(0xFF090D1B))
                else -> listOf(Color(0xFF120A25), Color(0xFF17112F), Color(0xFF070B1B))
            }
            // A translucent space tint keeps the selected artwork integrated with the orbit.
            drawRect(Brush.verticalGradient(backgroundColors.map { it.copy(alpha = .62f) }))
            // Deep-space nebula and planetary horizon from the approved mockup.
            val galaxyCenter = androidx.compose.ui.geometry.Offset(size.width * .20f, size.height * .17f)
            drawOval(
                Brush.radialGradient(
                    listOf(Color(0xFFDDA4FF).copy(alpha = .38f), Color(0xFF8D3CC6).copy(alpha = .24f),
                        Color(0xFF48266F).copy(alpha = .13f), Color.Transparent),
                    galaxyCenter, size.width * .34f
                ),
                topLeft = androidx.compose.ui.geometry.Offset(galaxyCenter.x - size.width * .34f, galaxyCenter.y - size.height * .15f),
                size = androidx.compose.ui.geometry.Size(size.width * .68f, size.height * .30f)
            )
            for (arm in 0..5) {
                val angle = Math.toRadians((automaticRotation * .05f + arm * 31f).toDouble())
                val p = androidx.compose.ui.graphics.Path()
                for (step in 0..60) {
                    val t = step / 60f
                    val radius = size.width * (.035f + t * .28f)
                    val a = angle + t * 4.2
                    val x = galaxyCenter.x + kotlin.math.cos(a).toFloat() * radius
                    val y = galaxyCenter.y + kotlin.math.sin(a).toFloat() * radius * .34f
                    if (step == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                drawPath(p, Color(0xFFFFB1E2).copy(alpha = .12f), style = Stroke(width = (1.5f + arm % 3).dp.toPx()))
            }
            // Large blue-violet planet horizon anchors the lower-right of the screen.
            val horizon = androidx.compose.ui.geometry.Offset(size.width * 1.02f, size.height * 1.04f)
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFFB9B6FF), Color(0xFF6C72D6), Color(0xFF293D91),
                        Color(0xFF111A4B), Color.Transparent),
                    androidx.compose.ui.geometry.Offset(size.width * .88f, size.height * .82f),
                    size.width * .70f
                ),
                size.width * .70f, horizon
            )
            drawOval(
                Brush.verticalGradient(listOf(Color(0xFFEEA1FF).copy(alpha = .35f),
                    Color(0xFF7779E8).copy(alpha = .12f), Color.Transparent)),
                topLeft = androidx.compose.ui.geometry.Offset(size.width * .45f, size.height * .78f),
                size = androidx.compose.ui.geometry.Size(size.width * .65f, size.height * .26f)
            )
            val weatherKind = homeWeather?.kind
            if (!isDaytime) {
                // Stars have individually phased, restrained twinkle.
                starField.forEachIndexed { index, star ->
                    val twinkle = (.42f + .34f * kotlin.math.sin(
                        Math.toRadians((automaticRotation * (1.1f + star.third * 1.8f) + index * 47f).toDouble())
                    ).toFloat()).coerceIn(.12f, .82f)
                    drawCircle(
                        Color(0xFFEAF2FF).copy(alpha = twinkle * when (weatherKind) {
                            "cloudy", "fog" -> .58f
                            "rain", "storm", "snow" -> .18f
                            else -> 1f
                        }),
                        radius = .65f + star.third * 1.15f,
                        center = androidx.compose.ui.geometry.Offset(size.width * star.first, size.height * star.second)
                    )
                }
                meteor?.let { shootingStar ->
                    val progress = meteorProgress.value
                    val travel = androidx.compose.ui.geometry.Offset(size.width * .34f, size.height * .25f)
                    val tip = androidx.compose.ui.geometry.Offset(
                        size.width * shootingStar.startX + travel.x * progress,
                        size.height * shootingStar.startY + travel.y * progress
                    )
                    val tail = androidx.compose.ui.geometry.Offset(tip.x - travel.x * .24f, tip.y - travel.y * .24f)
                    drawLine(Color(0xFFB9D8FF).copy(alpha = .24f), tail, tip, 7.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(Color.White, tail, tip, 2.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(Color.White, radius = 2.1.dp.toPx(), center = tip)
                }
            }

            // Ambient lighting drifts across the entire Home surface, including
            // the lower information area. Motion is slow and continuous, never flashing.
            val phase = Math.toRadians((automaticRotation * .38f).toDouble())
            val ambientA = androidx.compose.ui.geometry.Offset(
                size.width * (.5f + kotlin.math.cos(phase).toFloat() * .22f),
                size.height * (.48f + kotlin.math.sin(phase).toFloat() * .20f)
            )
            val ambientB = androidx.compose.ui.geometry.Offset(
                size.width * (.5f + kotlin.math.cos(phase + 2.5).toFloat() * .30f),
                size.height * (.55f + kotlin.math.sin(phase + 2.5).toFloat() * .24f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    (if (isDaytime) listOf(Color(0xFFFFC66A).copy(alpha = .25f), Color(0xFFFF9B68).copy(alpha = .06f), Color.Transparent) else listOf(Color(0xFF9BBFFF).copy(alpha = .22f), Color(0xFF8C8FE0).copy(alpha = .07f), Color.Transparent)),
                    center = ambientA, radius = size.maxDimension * .72f
                ),
                radius = size.maxDimension * .72f, center = ambientA
            )
            drawCircle(
                brush = Brush.radialGradient(
                    (if (isDaytime) listOf(Color(0xFFFFDDA0).copy(alpha = .16f), Color(0xFF75C6D1).copy(alpha = .06f), Color.Transparent) else listOf(Color(0xFF8D78C7).copy(alpha = .19f), Color(0xFF4B8EAA).copy(alpha = .06f), Color.Transparent)),
                    center = ambientB, radius = size.maxDimension * .66f
                ),
                radius = size.maxDimension * .66f, center = ambientB
            )
        }
    ) {
        AllervueMockupHero(
            items = visibleOrbitItems,
            centerItem = centerItem,
            shownCenterItem = shownCenterItem,
            orbitPulse = orbitPulse,
            automaticRotation = automaticRotation,
            onSelect = { selected = it; synchronizedCycle++ },
            onPlay = onPlay,
            onOpen = onOpen,
            onSearch = onSearch,
            notificationEntries = notificationEntries,
            onRefreshNotifications = {
                notificationEntries = runCatching { AllervueNotificationStore.sync(context) }
                    .getOrDefault(AllervueNotificationStore.load(context))
            },
            onOpenNotification = { itemId ->
                scope.launch { runCatching { Api.item(itemId) }.getOrNull()?.let(onOpen) }
            },
            onSettings = onSettings,
            onCenterArtworkLoaded = { item ->
                if (selected?.id == item.id) displayedCenterItem = item
            },
            onArtworkColor = { },
            pageIndex = synchronizedCycle % 5
        )

        AllervueMockupShelves(
            resume = resume,
            featuredItems = (if (picks.isNotEmpty()) picks else (listOfNotNull(featured) + recent)).distinctBy { it.id },
            mood = selectedMood,
            onMoodSelected = onMoodSelected,
            latestMovies = latestMovies,
            latestSeries = latestSeries,
            latestAnime = latestAnime,
            onPlay = onPlay,
            onOpen = onOpen,
            onSeeAllContinueWatching = { onSeeAllContinueWatching(resume) },
            onHide = { item ->
                ContinueWatching.hide(context, item.id)
                resume = resume.filterNot { it.id == item.id }
            },
            onDoneWatching = { item ->
                scope.launch {
                    runCatching { Api.markPlayed(item.id) }.onSuccess {
                        ContinueWatching.hide(context, item.id)
                        resume = resume.filterNot { it.id == item.id }
                    }
                }
            }
        )

        }
    }
}



@Composable
private fun AllervueMockupHero(
    items: List<Item>,
    centerItem: Item?,
    shownCenterItem: Item?,
    orbitPulse: Float,
    automaticRotation: Float,
    onSelect: (Item) -> Unit,
    onPlay: (Item) -> Unit,
    onOpen: (Item) -> Unit,
    onSearch: () -> Unit,
    notificationEntries: List<AllervueNotification>,
    onRefreshNotifications: suspend () -> Unit,
    onOpenNotification: (String) -> Unit,
    onSettings: () -> Unit,
    onCenterArtworkLoaded: (Item) -> Unit,
    onArtworkColor: (Color) -> Unit,
    pageIndex: Int
) {
    val device = LocalAllervueDeviceProfile.current
    val orbitThumbnails = remember(items, centerItem?.id) { items.filter { it.id != centerItem?.id }.shuffled().take(8) }
    val dotOrder = remember(pageIndex) { (0 until 5).shuffled() }
    BoxWithConstraints(Modifier.fillMaxWidth().height(if (device.isTablet) 650.dp else 552.dp)) {
        // Keep the orbit hero static and ambient; no trailer playback or WebView.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color(0xFF17112F), Color(0xFF100E20), Color(0xFF070B1B))
                )
            )
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.0f to Color(0x55100E20),
                    0.22f to Color(0x22090810),
                    0.56f to Color(0x33090810),
                    0.78f to Color(0xCC100E20),
                    1.0f to Color(0xFF100E20)
                )
            )
        )
        val w = maxWidth
        val compact = w < 430.dp
        val orbitDiameter = minOf(w.value * .98f, if (device.isTablet) 610f else 470f)
        val orbitRadius = orbitDiameter * .5f
        val orbitCenterX = w.value * .5f
        val orbitCenterY = if (compact) 242f else if (device.isTablet) 260f else 250f
        val centerSize = if (compact) 304.dp else if (device.isTablet) 450.dp else 352.dp
        val centerX = (w - centerSize) / 2
        val centerY = (orbitCenterY - centerSize.value / 2f).dp
        val daysSinceJ2000 = (System.currentTimeMillis() - 946728000000L) / 86_400_000.0 +
            automaticRotation / 360.0 * 365.256
        Canvas(Modifier.fillMaxSize()) {
            val cx = orbitCenterX.dp.toPx()
            val cy = orbitCenterY.dp.toPx()
            val maxRadius = orbitRadius.dp.toPx()
            for (i in 0 until 3) {
                val fraction = .52f + i * .20f
                drawCircle(
                    color = Color(0xFFFF9BBD).copy(alpha = .17f + i * .012f),
                    radius = maxRadius * fraction,
                    center = androidx.compose.ui.geometry.Offset(cx, cy),
                    style = Stroke(width = if (i == 7) 1.25.dp.toPx() else .8.dp.toPx())
                )
            }
            // Faint moving orbital glints, not a solid ring around the featured artwork.
            for (i in 0 until 5) {
                val angle = Math.toRadians((automaticRotation * (if (i % 2 == 0) 1f else -0.72f) + i * 73f).toDouble())
                val r = maxRadius * (.48f + i * .105f)
                drawCircle(
                    Color(0xFFFFB6D0).copy(alpha = .72f),
                    radius = (1.2f + (i % 2) * .6f).dp.toPx(),
                    center = androidx.compose.ui.geometry.Offset(
                        cx + kotlin.math.cos(angle).toFloat() * r,
                        cy + kotlin.math.sin(angle).toFloat() * r
                    )
                )
            }
            // Broad, feathered ambient light behind the central feature.
            val sun = androidx.compose.ui.geometry.Offset(cx, cy)
            drawCircle(
                Brush.radialGradient(
                    0f to Color(0xFFFFD18A).copy(alpha = .30f),
                    .30f to Color(0xFFFF8C70).copy(alpha = .20f),
                    .62f to Color(0xFFDB55C8).copy(alpha = .10f),
                    1f to Color.Transparent,
                    center = sun,
                    radius = maxRadius * .74f
                ),
                radius = maxRadius * .74f,
                center = sun
            )
        }
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth()
            .padding(horizontal = if (compact) 14.dp else 28.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            AllervueWordmark(emblemSize = if (compact) 30.dp else 38.dp,
                textSize = if (compact) 20.sp else 25.sp, modifier = Modifier.weight(1f))
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onSearch),
                contentAlignment = Alignment.Center) { Text("⌕", color = Color.White, fontSize = 28.sp) }
            Spacer(Modifier.width(6.dp))
            AllervueNotificationBell(entries = notificationEntries, onRefresh = onRefreshNotifications,
                onOpenContent = onOpenNotification)
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text("☾  24°C", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(java.text.SimpleDateFormat("EEE, MMM d · h:mm a", java.util.Locale.getDefault())
                    .format(java.util.Date()), color = Color.White.copy(alpha = .78f), fontSize = 8.sp)
            }
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(1.dp).height(36.dp).background(Color.White.copy(alpha = .3f)))
            Box(Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onSettings),
                contentAlignment = Alignment.Center) { Text("⚙", color = Color.White, fontSize = 20.sp) }
        }
        SolarPlanets.take(5).forEachIndexed { index, spec ->
            val position = solarPosition(spec, daysSinceJ2000)
            val orbitFraction = .78f + index * .045f
            val angle = kotlin.math.atan2(position.yAu, position.xAu)
            val planetSize = (solarPlanetSize(spec).value * if (compact) 1.05f else 1.12f).dp
            val orbitItem = orbitThumbnails.getOrNull(index)
            val radius = orbitRadius * orbitFraction
            val px = (orbitCenterX + kotlin.math.cos(angle).toFloat() * radius)
                .coerceIn(planetSize.value / 2f + 3f, w.value - planetSize.value / 2f - 3f)
            val py = (orbitCenterY + kotlin.math.sin(angle).toFloat() * radius)
                .coerceIn(64f + planetSize.value / 2f, 440f - planetSize.value / 2f)
            Box(Modifier.offset(x = (px - planetSize.value / 2f).dp,
                y = (py - planetSize.value / 2f).dp)
                .size(planetSize + if (spec.name == "Saturn") 24.dp else 0.dp)
                .clickable { orbitItem?.let(onSelect) },
                contentAlignment = Alignment.Center) {
                if (orbitItem != null) {
                    Box(Modifier.size(planetSize).clip(CircleShape).background(Color(0xFF171126))) {
                        HomeArtwork(Api.poster(orbitItem), orbitItem.name,
                            Modifier.fillMaxSize().clip(CircleShape), ContentScale.Crop,
                            fallbackModel = Api.landscape(orbitItem))
                        Box(Modifier.fillMaxSize().drawBehind {
                            drawCircle(Color.White.copy(alpha = .16f), size.minDimension * .48f,
                                style = Stroke(width = 1.dp.toPx()))
                        })
                    }
                }
            }
        }
        if (centerItem != null) {
            // High-impact cinematic energy core: broad bloom, bright segmented rings and
            // a floating luminous perimeter that remains visible on dark and bright artwork.
            Box(Modifier.offset(x = centerX - 104.dp, y = centerY - 104.dp)
                .size(centerSize + 208.dp).drawBehind {
                    val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension * .5f
                    drawCircle(Brush.radialGradient(
                        0f to Color(0xFFFFE6A6).copy(alpha = .62f),
                        .22f to Color(0xFFFF7A91).copy(alpha = .48f),
                        .48f to Color(0xFFFF3E9D).copy(alpha = .30f),
                        .72f to Color(0xFF8D42FF).copy(alpha = .20f),
                        1f to Color.Transparent, center = c, radius = r), r, c)
                    drawCircle(Color(0xFFFF6DAB).copy(alpha = .34f), r * .69f, c,
                        style = Stroke(width = 8.dp.toPx()))
                    drawCircle(Color(0xFFFFB1D0).copy(alpha = .62f), r * .59f, c,
                        style = Stroke(width = 1.8.dp.toPx()))
                    drawArc(Brush.sweepGradient(listOf(Color(0xFFFFD58A), Color(0xFFFF4D9D), Color(0xFFB65CFF), Color(0xFFFFD58A))),
                        202f + automaticRotation, 118f, false,
                        androidx.compose.ui.geometry.Offset(c.x-r*.68f,c.y-r*.68f),
                        androidx.compose.ui.geometry.Size(r*1.36f,r*1.36f),
                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round))
                    drawArc(Color.White.copy(alpha = .88f), 18f - automaticRotation*.55f, 34f, false,
                        androidx.compose.ui.geometry.Offset(c.x-r*.75f,c.y-r*.75f),
                        androidx.compose.ui.geometry.Size(r*1.5f,r*1.5f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                })
            Box(Modifier.offset(x = centerX, y = centerY).size(centerSize)
                .drawBehind {
                    val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension * .5f
                    drawCircle(Color(0xFFFF4F9A), r, c, style = Stroke(width = 5.dp.toPx()))
                    drawCircle(Color(0xFFFFD9EA), r - 3.dp.toPx(), c, style = Stroke(width = 1.8.dp.toPx()))
                    drawCircle(Color.White.copy(alpha = .72f), r - 6.dp.toPx(), c, style = Stroke(width = .8.dp.toPx()))
                }
                .padding(7.dp)
                .clip(CircleShape)) {
                // Keep the selected movie poster sharp inside the circular centerpiece.
                if (centerItem != null) {
                    HomeCenterArtwork(
                        model = Api.heroImage(centerItem),
                        contentDescription = centerItem.name,
                        modifier = Modifier.fillMaxSize(),
                        fallbackModel = Api.homeCenterImage(centerItem),
                        onModelLoaded = { onCenterArtworkLoaded(centerItem) }
                    )
                }
                // Fine glass highlight and inner rim preserve the circular hero treatment.
                Box(Modifier.fillMaxSize().drawBehind {
                    val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension * .5f
                    drawCircle(Color.White.copy(alpha = .10f), r - 1.dp.toPx(), c,
                        style = Stroke(width = 1.dp.toPx()))
                    drawArc(Color.White.copy(alpha = .42f), 205f, 130f, false,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                        topLeft = androidx.compose.ui.geometry.Offset(size.width * .10f, size.height * .10f),
                        size = androidx.compose.ui.geometry.Size(size.width * .80f, size.height * .80f))
                    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .10f),
                        Color.Transparent, Color(0xFF10091D).copy(alpha = .18f))))
                })
            }
            // The play action intentionally overlaps the bottom edge of the artwork.
            Box(Modifier.offset(x = (w - 190.dp) / 2, y = centerY + centerSize - 24.dp)
                .size(width = 190.dp, height = 76.dp)
                .drawBehind {
                    val glowCenter = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                    drawCircle(Brush.radialGradient(
                        listOf(Color(0xFF9B4DFF).copy(alpha = .62f), Color(0xFF7137D8).copy(alpha = .30f), Color.Transparent),
                        glowCenter, size.maxDimension * .52f
                    ), size.maxDimension * .52f, glowCenter)
                }, contentAlignment = Alignment.Center) {
                Box(Modifier.width(158.dp).height(46.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFFA66B), Color(0xFFFF548F), Color(0xFFD43DB4))))
                    .border(1.dp, Color.White.copy(alpha = .48f), RoundedCornerShape(24.dp))
                    .clickable { shownCenterItem?.let(onPlay) },
                    contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("▶", color = Color.White, fontSize = 29.sp, fontWeight = FontWeight.Black)
                        Text("Play Now", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            // Title and synopsis sit below the complete circular orbit, aligned left.
            Column(Modifier.offset(y = (orbitCenterY + orbitRadius + 10f).dp).fillMaxWidth()
                .padding(horizontal = if (compact) 22.dp else if (device.isTablet) 52.dp else 34.dp),
                horizontalAlignment = Alignment.Start) {
                Text(shownCenterItem?.name ?: centerItem.name,
                    color = Color.White, fontSize = if (compact) 21.sp else if (device.isTablet) 28.sp else 24.sp,
                    lineHeight = if (compact) 26.sp else 32.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(5.dp))
                val synopsis = shownCenterItem?.overview?.takeIf { it.isNotBlank() }
                    ?: "A new story is waiting to be discovered."
                val synopsisPreview = if (compact && synopsis.length > 150) {
                    synopsis.take(150).substringBeforeLast(' ').trimEnd() + "…"
                } else synopsis
                Text(synopsisPreview,
                    Modifier.fillMaxWidth(),
                    color = Color(0xFFE7DFEF), fontSize = if (compact) 12.sp else if (device.isTablet) 15.sp else 13.sp,
                    lineHeight = if (compact) 17.sp else 20.sp, fontWeight = FontWeight.Medium,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            dotOrder.forEachIndexed { slot, dot ->
                Box(Modifier.size(if (dot == pageIndex) 10.dp else 8.dp).clip(CircleShape)
                    .background(if (dot == pageIndex) Color(0xFFFF6C9E) else Color.White.copy(alpha = .38f)))
            }
        }
    }
}

@Composable
internal fun PlanetVisual(name: String, planetSize: androidx.compose.ui.unit.Dp, pulse: Float) {
    val palette = when (name) {
        "Mercury" -> listOf(Color(0xFFE0D6CE), Color(0xFF817A82), Color(0xFF292B3C))
        "Venus" -> listOf(Color(0xFFFFE0A0), Color(0xFFD28B42), Color(0xFF6E3926))
        "Earth" -> listOf(Color(0xFFB2E9FF), Color(0xFF287CC4), Color(0xFF09254F))
        "Mars" -> listOf(Color(0xFFFFB18A), Color(0xFFD44B32), Color(0xFF55202B))
        "Jupiter" -> listOf(Color(0xFFFFE3BE), Color(0xFFC27A4C), Color(0xFF663A37))
        "Saturn" -> listOf(Color(0xFFFFEBC0), Color(0xFFC99B61), Color(0xFF70452F))
        "Uranus" -> listOf(Color(0xFFD0FFFF), Color(0xFF62C9D7), Color(0xFF17617D))
        else -> listOf(Color(0xFF8DB8FF), Color(0xFF2459D6), Color(0xFF071C69))
    }
    val ringed = name == "Saturn"
    Box(Modifier.size(planetSize + if (ringed) 34.dp else 0.dp), contentAlignment = Alignment.Center) {
        if (ringed) {
            Box(Modifier.width(planetSize * 1.9f).height(planetSize * .58f).rotate(-22f)
                .border(5.dp, Color(0xFFE8C18D).copy(alpha = .82f), CircleShape))
            Box(Modifier.width(planetSize * 1.72f).height(planetSize * .42f).rotate(-22f)
                .border(2.dp, Color(0xFF8F684D).copy(alpha = .9f), CircleShape))
        }
        Box(Modifier.size(planetSize).clip(CircleShape)
            .background(Brush.radialGradient(
                0f to palette[0], .34f to palette[1], .78f to palette[2], 1f to Color(0xFF080A1A),
                center = androidx.compose.ui.geometry.Offset(planetSize.value * .30f, planetSize.value * .24f),
                radius = planetSize.value * .92f
            )).drawBehind {
                val w = size.width
                val h = size.height
                // Realistic atmospheric limb and soft directional light.
                drawCircle(Color.White.copy(alpha = .14f + pulse * .06f),
                    radius = size.minDimension * .47f,
                    center = androidx.compose.ui.geometry.Offset(w * .40f, h * .38f),
                    style = Stroke(width = size.minDimension * .018f))
                when (name) {
                    "Earth" -> {
                        drawOval(Color(0xFF54B978), androidx.compose.ui.geometry.Offset(w*.12f,h*.31f),
                            androidx.compose.ui.geometry.Size(w*.32f,h*.23f))
                        drawOval(Color(0xFF64C984), androidx.compose.ui.geometry.Offset(w*.51f,h*.52f),
                            androidx.compose.ui.geometry.Size(w*.25f,h*.18f))
                        drawOval(Color(0xFFB7F1E8).copy(alpha=.75f), androidx.compose.ui.geometry.Offset(w*.08f,h*.12f),
                            androidx.compose.ui.geometry.Size(w*.34f,h*.09f))
                    }
                    "Jupiter", "Saturn" -> {
                        for (band in 0..7) {
                            val y = h * (.18f + band * .09f)
                            drawLine(if (band % 2 == 0) Color(0xFFFFE7C9).copy(alpha=.48f)
                                else Color(0xFF8E503D).copy(alpha=.36f),
                                androidx.compose.ui.geometry.Offset(w*.04f,y),
                                androidx.compose.ui.geometry.Offset(w*.96f,y), h*.055f)
                        }
                        if (name == "Jupiter") drawOval(Color(0xFFB9573D).copy(alpha=.9f),
                            androidx.compose.ui.geometry.Offset(w*.58f,h*.57f),
                            androidx.compose.ui.geometry.Size(w*.23f,h*.12f))
                    }
                    "Uranus", "Neptune" -> {
                        for (band in 0..4) {
                            val y = h * (.25f + band * .12f)
                            drawLine(Color.White.copy(alpha=.12f),
                                androidx.compose.ui.geometry.Offset(0f,y),
                                androidx.compose.ui.geometry.Offset(w,y), h*.025f)
                        }
                    }
                    "Mars", "Mercury" -> {
                        val crater = if (name == "Mars") Color(0xFF692C2C) else Color(0xFF44404B)
                        for (i in 0..5) {
                            val x = w * ((i * 37 % 83 + 8) / 100f)
                            val y = h * ((i * 23 % 79 + 10) / 100f)
                            drawCircle(crater.copy(alpha=.32f), w*.055f, androidx.compose.ui.geometry.Offset(x,y))
                            drawCircle(Color.White.copy(alpha=.10f), w*.043f,
                                androidx.compose.ui.geometry.Offset(x-w*.012f,y-h*.012f), style=Stroke(width=1.dp.toPx()))
                        }
                    }
                    "Venus" -> {
                        for (band in 0..5) {
                            val y = h * (.18f + band * .12f)
                            drawLine(Color(0xFFFFE9B7).copy(alpha=.20f),
                                androidx.compose.ui.geometry.Offset(0f,y),
                                androidx.compose.ui.geometry.Offset(w,y-h*.04f), h*.035f)
                        }
                    }
                }
                drawCircle(Brush.radialGradient(
                    listOf(Color.Transparent, Color(0xFF050716).copy(alpha=.08f), Color(0xFF02030A).copy(alpha=.62f)),
                    center = androidx.compose.ui.geometry.Offset(w*.56f,h*.56f), radius = size.minDimension*.72f),
                    size.minDimension*.72f, androidx.compose.ui.geometry.Offset(w*.56f,h*.56f))
            })
    }
}

@Composable
private fun AllervueHomeShelfTile(
    accent: Color,
    secondary: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xF51B1832),
                        Color(0xF019172D),
                        Color(0xF5221935)
                    )
                )
            )
            .drawBehind {
                // Separate, softly illuminated corner blooms give each shelf its own identity.
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = .22f), accent.copy(alpha = .07f), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(size.width * .94f, size.height * .08f),
                        radius = size.width * .78f
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(secondary.copy(alpha = .15f), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(size.width * .04f, size.height * .92f),
                        radius = size.width * .68f
                    )
                )
                drawRect(
                    Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = .065f),
                        .06f to Color.Transparent,
                        .90f to Color.Transparent,
                        1.0f to accent.copy(alpha = .10f)
                    )
                )
            }
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = .58f),
                        Color.White.copy(alpha = .13f),
                        secondary.copy(alpha = .42f)
                    )
                ),
                shape = RoundedCornerShape(22.dp)
            )
            .padding(horizontal = 14.dp, vertical = 15.dp),
        content = content
    )
}

@Composable
private fun AllervueMockupShelves(
    resume: List<Item>,
    featuredItems: List<Item>,
    mood: RecommendationMood,
    onMoodSelected: (RecommendationMood) -> Unit,
    latestMovies: List<Item>,
    latestSeries: List<Item>,
    latestAnime: List<Item>,
    onPlay: (Item) -> Unit,
    onOpen: (Item) -> Unit,
    onSeeAllContinueWatching: () -> Unit,
    onHide: (Item) -> Unit,
    onDoneWatching: (Item) -> Unit
) {
    val device = LocalAllervueDeviceProfile.current
    val wide = device.isTablet || androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 720
    // Rotate the first visible Featured For You recommendation every 30 seconds.
    // This is separate from the hero/orbit rotation so the shelf itself visibly updates.
    var featuredRotation by remember(featuredItems.map { it.id }) { mutableIntStateOf(0) }
    LaunchedEffect(featuredItems.map { it.id }) {
        if (featuredItems.size > 1) {
            while (true) {
                delay(30_000L)
                featuredRotation = (featuredRotation + 1) % featuredItems.size
            }
        } else {
            featuredRotation = 0
        }
    }
    val rotatingFeaturedItems = remember(featuredItems, featuredRotation) {
        if (featuredItems.isEmpty()) emptyList()
        else featuredItems.drop(featuredRotation) + featuredItems.take(featuredRotation)
    }
    @Composable
    fun SectionTitle(title: String, action: (() -> Unit)? = null) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(5.dp).height(34.dp).clip(CircleShape).background(Color(0xFFFF4F91)))
            Spacer(Modifier.width(10.dp))
            Text(title, Modifier.weight(1f), color = Color.White,
                fontSize = if (wide) 18.sp else 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (action != null) Text("See All  ›", Modifier.clickable(onClick = action).padding(6.dp),
                color = Color(0xFFD9CBEA), fontSize = 12.sp)
        }
    }
    @Composable
    fun ContinueSection(modifier: Modifier) {
        Column(modifier) {
            SectionTitle("Continue Watching", onSeeAllContinueWatching)
            if (resume.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 4.dp)) {
                    items(resume.take(12), key = { it.id }) { item ->
                        val runtime = item.runTimeTicks ?: 0L
                        val position = item.userData?.positionTicks ?: 0L
                        val progress = (item.userData?.playedPercentage?.toFloat() ?: if (runtime > 0L) position.toFloat() / runtime.toFloat() * 100f else 0f).coerceIn(0f, 100f)
                        Row(Modifier.width(if (wide) 300.dp else 264.dp).height(if (wide) 112.dp else 104.dp).clip(RoundedCornerShape(13.dp)).background(Color(0x66251A39)).border(1.dp, Color(0x44FF83B2), RoundedCornerShape(13.dp))) {
                            Box(Modifier.width(if (wide) 126.dp else 108.dp).fillMaxHeight().clickable { onPlay(item) }) {
                                AsyncImage(Api.landscape(item), item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                Box(
                                    Modifier.align(Alignment.Center)
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    Color(0xFFFFA66B).copy(alpha = .62f),
                                                    Color(0xFFFF548F).copy(alpha = .58f),
                                                    Color(0xFFD43DB4).copy(alpha = .62f)
                                                )
                                            )
                                        )
                                        .border(1.dp, Color.White.copy(alpha = .72f), CircleShape)
                                        .clickable { onPlay(item) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(Modifier.size(19.dp)) {
                                        val play = androidx.compose.ui.graphics.Path().apply {
                                            moveTo(size.width * .30f, size.height * .12f)
                                            lineTo(size.width * .88f, size.height * .50f)
                                            lineTo(size.width * .30f, size.height * .88f)
                                            close()
                                        }
                                        drawPath(play, Color.White)
                                    }
                                }
                                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) { Box(Modifier.fillMaxWidth(progress / 100f).fillMaxHeight().background(Color(0xFFFF4F91))) }
                            }
                            Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 9.dp, vertical = 8.dp), verticalArrangement = Arrangement.Center) {
                                val seriesTitle = item.seriesName?.takeIf { item.type.equals("Episode", ignoreCase = true) && it.isNotBlank() }
                                Text(seriesTitle ?: item.name, color = Color.White, fontSize = if (wide) 13.sp else 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (seriesTitle != null) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(item.name, color = Color(0xFFE3D9EF), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(item.year?.toString() ?: item.type, color = Color(0xFFC9BDD9), fontSize = 9.sp)
                                Spacer(Modifier.height(5.dp))
                                Text("${progress.toInt()}% watched", color = Color(0xFFB9AFC8), fontSize = 9.sp)
                            }
                        }
                    }
                }
            } else Text("Nothing in progress right now", color = Color(0xFFBEB3CC), fontSize = 12.sp)
        }
    }
    @Composable
    fun FeaturedSection(modifier: Modifier) {
        Column(modifier) {
            SectionTitle("Featured For You")
            Text(
                "Personalized from your watch history and current mood",
                color = Color(0xFFBEB3CC), fontSize = 9.sp,
                modifier = Modifier.padding(top = 2.dp, bottom = 5.dp)
            )
            RecommendationMoodPicker(selected = mood, onSelected = onMoodSelected)
            if (featuredItems.isEmpty()) Text("Watch a few titles to build your personal recommendations", color = Color(0xFFBEB3CC), fontSize = 12.sp)
            else LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 4.dp)) {
                items(rotatingFeaturedItems.take(12), key = { it.id }) { item ->
                    Column(Modifier.width(if (wide) 112.dp else 104.dp).clickable { onOpen(item) }) {
                        Box(Modifier.fillMaxWidth().height(if (wide) 150.dp else 138.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF241A38))) {
                            AsyncImage(Api.poster(item), item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(item.name, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            Api.personalizedReason(item.id) ?: "A fresh pick from your library",
                            color = Color(0xFFFFB3C8), fontSize = 8.sp, lineHeight = 10.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
    // Five independent premium glass tiles create a clearer Home hierarchy.
    // Each tile keeps the same visual language but gets its own ambient accent.
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AllervueHomeShelfTile(
            accent = Color(0xFFFF5C91),
            secondary = Color(0xFF9B5BFF)
        ) {
            ContinueSection(Modifier.fillMaxWidth())
        }
        AllervueHomeShelfTile(
            accent = Color(0xFF7D8CFF),
            secondary = Color(0xFFFF78B4)
        ) {
            FeaturedSection(Modifier.fillMaxWidth())
        }
        AllervueHomeShelfTile(
            accent = Color(0xFFFF719D),
            secondary = Color(0xFFFFB36B)
        ) {
            AllervueNewlyAddedShelf("Newly Added Movies", latestMovies, wide, onOpen)
        }
        AllervueHomeShelfTile(
            accent = Color(0xFF8D78FF),
            secondary = Color(0xFF59C8E8)
        ) {
            AllervueNewlyAddedShelf("Newly Added Series", latestSeries, wide, onOpen)
        }
        AllervueHomeShelfTile(
            accent = Color(0xFF54D6CF),
            secondary = Color(0xFF9B78FF)
        ) {
            AllervueNewlyAddedShelf("Newly Added Anime", latestAnime, wide, onOpen)
        }
    }
}

@Composable
private fun AllervueNewlyAddedShelf(
    title: String,
    entries: List<Item>,
    wide: Boolean,
    onOpen: (Item) -> Unit
) {
    if (entries.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(4.dp).height(25.dp).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFFFFB16D), Color(0xFFFF4F91), Color(0xFFB64DDF))))
            )
            Spacer(Modifier.width(10.dp))
            Text(title, Modifier.weight(1f), color = Color.White,
                fontSize = if (wide) 18.sp else 16.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("LATEST", color = Color(0xFFFFB4CB), fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(entries, key = { it.id }) { item ->
                Column(
                    Modifier.width(if (wide) 132.dp else 116.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .clickable { onOpen(item) }
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(if (wide) 184.dp else 160.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(Color(0xFF241A38))
                            .border(1.dp, Color(0x55FF82B5), RoundedCornerShape(13.dp))
                    ) {
                        AsyncImage(
                            model = Api.poster(item),
                            contentDescription = item.name,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(13.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(34.dp)
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC10091D))))
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(item.name, color = Color.White,
                        fontSize = if (wide) 11.sp else 10.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(item.year?.toString() ?: item.type, color = Color(0xFFBEB3CC),
                        fontSize = 9.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingShelf(
    entries: List<Item>,
    onPlay: (Item) -> Unit,
    onHide: (Item) -> Unit,
    onDoneWatching: (Item) -> Unit,
    onSeeAll: () -> Unit
) {
    if (entries.isEmpty()) return
    val device = LocalAllervueDeviceProfile.current
    val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val shelfCardWidth = if (device.isTablet) 380.dp else (screenWidth - 40.dp).coerceAtLeast(280.dp)
    Column(
        Modifier.fillMaxWidth()
            .padding(top = 20.dp, bottom = 22.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(width = 22.dp, height = 3.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(Color(0xFF43D9D0), Color(0xFFFF5D91))))
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "CONTINUE WATCHING",
                Modifier.weight(1f),
                color = Color(0xFF9BE7E6),
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.8.sp,
                maxLines = 1
            )
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(Color(0x22FF7FA8))
                    .border(1.dp, Color(0x66FF8BAE), RoundedCornerShape(50))
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    "SEE ALL",
                    color = Color(0xFFFFB4C8),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(entries, key = { it.id }) { item ->
                val runtime = item.runTimeTicks ?: 0L
                val position = item.userData?.positionTicks ?: 0L
                val progress = (item.userData?.playedPercentage?.toFloat()
                    ?: if (runtime > 0L) position.toFloat() / runtime.toFloat() * 100f else 0f)
                    .coerceIn(0f, 100f)
                val remainingMinutes = if (runtime > 0L) {
                    (((runtime - position).coerceAtLeast(0L) / 10_000_000L) / 60L).toInt()
                } else null
                var menuExpanded by remember(item.id) { mutableStateOf(false) }
                Column(
                    Modifier.width(shelfCardWidth)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0x66100E20))
                ) {
                    Box(Modifier.fillMaxWidth().height(if (device.isTablet) 220.dp else 190.dp)
                        .clickable { onPlay(item) }) {
                        AsyncImage(
                            model = Api.landscape(item),
                            contentDescription = item.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC100E20)))
                        ))
                        Box(
                            Modifier.align(Alignment.TopStart).padding(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xCC17152C))
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            val episode = if (item.index != null && item.parentIndex != null)
                                "S${item.parentIndex} · E${item.index}" else item.type
                            Text(episode, color = Color.White, fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold)
                        }
                        Box(Modifier.align(Alignment.TopEnd).padding(7.dp)) {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Text("⋮", color = Color.White, fontSize = 23.sp,
                                    fontWeight = FontWeight.Bold)
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                modifier = Modifier.background(Color(0xFF211B38))
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Done watching", color = Color(0xFFF7F3FF)) },
                                    onClick = {
                                        menuExpanded = false
                                        onDoneWatching(item)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Remove from list", color = Color(0xFFF7F3FF)) },
                                    onClick = {
                                        menuExpanded = false
                                        onHide(item)
                                    }
                                )
                            }
                        }
                        Box(
                            Modifier.align(Alignment.Center).size(88.dp).drawBehind {
                                val glowCenter = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                                val glowRadius = size.minDimension * .56f
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xFFFF6B78).copy(alpha = .48f),
                                            Color(0xFFD43DB4).copy(alpha = .30f),
                                            Color.Transparent
                                        ),
                                        center = glowCenter,
                                        radius = glowRadius
                                    ),
                                    radius = glowRadius,
                                    center = glowCenter
                                )
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            // Match the featured center-circle Play Now gradient and outline,
                            // keeping only the play symbol for the thumbnail action.
                            Box(
                                Modifier.size(width = 76.dp, height = 54.dp)
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(Brush.horizontalGradient(
                                        listOf(Color(0xFFFFA66B), Color(0xFFFF548F), Color(0xFFD43DB4))
                                    ))
                                    .border(1.dp, Color.White.copy(alpha = .48f), RoundedCornerShape(24.dp))
                                    .clickable { onPlay(item) },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(Modifier.size(28.dp)) {
                                    val play = androidx.compose.ui.graphics.Path().apply {
                                        moveTo(size.width * .30f, size.height * .12f)
                                        lineTo(size.width * .88f, size.height * .50f)
                                        lineTo(size.width * .30f, size.height * .88f)
                                        close()
                                    }
                                    drawPath(play, Color.White)
                                }
                            }
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth()
                            .background(Brush.verticalGradient(
                                listOf(Color(0xF21B172B), Color(0xFF11101E))
                            ))
                            .padding(horizontal = 12.dp, vertical = 11.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    item.name,
                                    color = Color(0xFFF7F3FF),
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    item.seriesName?.takeIf { it.isNotBlank() }
                                        ?: if (item.type.equals("Episode", ignoreCase = true)) "TV episode" else "Movie",
                                    color = Color(0xFFAAA2BC),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 3.dp)
                                )
                            }
                            Box(
                                Modifier.clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x33FF6B91))
                                    .border(1.dp, Color(0x66FF8BAE), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    "${progress.toInt()}%",
                                    color = Color(0xFFFFB4C8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Spacer(Modifier.height(11.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "WATCH PROGRESS",
                                color = Color(0xFF8F879F),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.15.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                remainingMinutes?.let { "${it} MIN LEFT" } ?: "IN PROGRESS",
                                color = Color(0xFFFFA6BE),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = .35.sp
                            )
                        }
                        Spacer(Modifier.height(7.dp))
                        Box(
                            Modifier.fillMaxWidth().height(5.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF40394F))
                        ) {
                            Box(
                                Modifier.fillMaxWidth(progress / 100f).fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(Brush.horizontalGradient(
                                        listOf(Color(0xFFFFA66B), Color(0xFFFF548F), Color(0xFFD43DB4))
                                    ))
                            )
                        }
                    }
                }
            }
        }
    }
}
@Composable
internal fun ContinueWatchingAllScreen(entries: List<Item>, onPlay: (Item) -> Unit, onOpen: (Item) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color(0xFF100E20))
        .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0x332B2942))
                .clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Text("‹", color = Color.White, fontSize = 30.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("YOUR WATCHLIST IN PROGRESS", color = Color(0xFF9BE7E6), fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                Text("Continue Watching", color = Color(0xFFF7F3FF), fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold)
            }
            Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0x22FF7FA8))
                .border(1.dp, Color(0x66FF8BAE), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text("${entries.size} TITLES", color = Color(0xFFFFB4C8), fontSize = 8.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(
            Brush.horizontalGradient(listOf(Color(0xFF43D9D0), Color(0xFF8067F2), Color(0xFFFF5D91)))))
        Spacer(Modifier.height(16.dp))
        if (entries.isEmpty()) {
            Text("You're all caught up.", color = Color(0xFFD0CBDA), fontSize = 14.sp)
        } else entries.forEach { item ->
            val runtime = item.runTimeTicks ?: 0L
            val position = item.userData?.positionTicks ?: 0L
            val progress = (item.userData?.playedPercentage?.toFloat()
                ?: if (runtime > 0L) position.toFloat() / runtime.toFloat() * 100f else 0f).coerceIn(0f, 100f)
            val remaining = if (runtime > 0L) (((runtime - position).coerceAtLeast(0L) / 10_000_000L) / 60L).toInt() else null
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(18.dp))
                .background(Color(0x991B1830)).border(1.dp, Color(0x335F5878), RoundedCornerShape(18.dp))
                .clickable { onOpen(item) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(132.dp).height(82.dp).clip(RoundedCornerShape(12.dp)).clickable { onPlay(item) }) {
                    AsyncImage(model = Api.landscape(item), contentDescription = item.name,
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x990D0B18)))))
                    Box(
                        Modifier.align(Alignment.Center).size(82.dp).drawBehind {
                            val glowCenter = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                            val glowRadius = size.minDimension * .50f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        AHot.copy(alpha = .52f),
                                        AHot.copy(alpha = .78f),
                                        AHot.copy(alpha = .26f),
                                        AHot.copy(alpha = .10f),
                                        Color.Transparent
                                    ),
                                    center = glowCenter,
                                    radius = glowRadius
                                ),
                                radius = glowRadius,
                                center = glowCenter
                            )
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier.size(width = 76.dp, height = 54.dp).clip(RoundedCornerShape(28.dp))
                                .background(Brush.horizontalGradient(listOf(Color(0xFFFFA66B), Color(0xFFFF548F), Color(0xFFD43DB4))))
                                .border(1.dp, Color.White.copy(alpha = .52f), RoundedCornerShape(28.dp))
                                .clickable { onPlay(item) },
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(Modifier.size(28.dp)) {
                                val play = androidx.compose.ui.graphics.Path().apply {
                                    moveTo(size.width * .29f, size.height * .12f)
                                    lineTo(size.width * .92f, size.height * .50f)
                                    lineTo(size.width * .29f, size.height * .88f)
                                    close()
                                }
                                drawPath(play, Color.White)
                            }
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.seriesName?.takeIf { it.isNotBlank() }?.let { "$it · ${item.name}" } ?: item.name,
                        color = Color(0xFFF7F3FF), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    Text(remaining?.let { "${it}m left" } ?: "${progress.toInt()}% watched",
                        color = Color(0xFFBEB8CE), fontSize = 10.sp)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        color = AHot, trackColor = Color(0x665F596C))
                    Spacer(Modifier.height(7.dp))
                    Text("PLAY NOW  ›", color = Color(0xFFFFB4C8), fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
                        modifier = Modifier.clickable { onPlay(item) })
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}


