package com.allerix.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.BitmapDrawable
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
    var selected by remember(Api.userId) {
        mutableStateOf(cachedHome?.picks?.firstOrNull() ?: cachedHome?.featured
            ?: cachedHome?.resume?.firstOrNull() ?: cachedHome?.recent?.firstOrNull())
    }
    var loading by remember(Api.userId) { mutableStateOf(cachedHome == null) }
    var failure by remember { mutableStateOf(false) }
    val orbitRotation = remember { mutableFloatStateOf(0f) }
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
    val isDaytime = deviceMinuteOfDay >= 360f && deviceMinuteOfDay < 1080f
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

    val orbitMotion = rememberInfiniteTransition(label = "home-orbit-motion")
    val automaticRotation by orbitMotion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 52000, easing = LinearEasing)),
        label = "home-orbit-rotation"
    )
    val orbitPulse by orbitMotion.animateFloat(
        initialValue = .28f,
        targetValue = .82f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "home-orbit-pulse"
    )

    LaunchedEffect(Api.userId) {
        val accountId = Api.userId
        try {
            // Fetch the first three Home sections in parallel. Render the hero as
            // soon as the first result arrives instead of serially waiting for all.
            coroutineScope {
                val featuredTask = async { runCatching { Api.featured().firstOrNull() }.getOrNull() }
                val resumeTask = async {
                    runCatching {
                        Api.resume().filterNot { it.id in ContinueWatching.hiddenIds(context) }
                    }.getOrDefault(emptyList())
                }
                val recentTask = async { runCatching { Api.trending() }.getOrDefault(emptyList()) }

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
                    Api.personalizedPicks((resume + recent).map { it.id }.toSet())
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

    val allItems = remember(featured, resume, recent, picks) {
        (listOfNotNull(featured) + resume + recent + picks).distinctBy { it.id }
    }
    // PersonalizedPicks are ranked locally from this Jellyfin user's watched titles
    // and favorites. Fall back to Jellyfin's random featured results when history
    // is unavailable or too sparse.
    val centerCandidates = remember(picks, featured, recent, resume) {
        (picks + listOfNotNull(featured) + recent + resume).distinctBy { it.id }
    }
    var synchronizedCycle by remember { mutableIntStateOf(0) }
    LaunchedEffect(centerCandidates.map { it.id }) {
        if (centerCandidates.size > 1) {
            while (true) {
                delay(8_000)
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
    val centerItem = selected ?: centerCandidates.firstOrNull() ?: allItems.firstOrNull()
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
    // Keep the orbit's artwork stable across the 8-second center rotation.
    // Previously every center change reshuffled all six visible nodes, forcing
    // six new remote image downloads even though most titles were already shown.
    // Only replace the node that becomes the new center item.
    val orbitPool = remember(allItems) { allItems.shuffled() }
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
            resume = resume,
            onSelect = { selected = it },
            onPlay = onPlay,
            onOpen = onOpen,
            onSearch = onSearch,
            onSettings = onSettings
        )
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).drawBehind {
            // Day and night use deliberately distinct full-screen palettes.
            // Daylight is bright and airy rather than a slightly warmer version of night.
            drawRect(
                Brush.verticalGradient(
                    when (homeWeather?.kind) {
                        "rain", "storm" -> if (isDaytime) listOf(Color(0xFF71818C), Color(0xFF465B70), Color(0xFF24384E)) else listOf(Color(0xFF111B2B), Color(0xFF172236), Color(0xFF091421))
                        "cloudy", "fog" -> if (isDaytime) listOf(Color(0xFF9AA9AC), Color(0xFF647C89), Color(0xFF344B5D)) else listOf(Color(0xFF182234), Color(0xFF1B2235), Color(0xFF0C1826))
                        "snow" -> if (isDaytime) listOf(Color(0xFFB8C9D0), Color(0xFF829BAA), Color(0xFF4A6579)) else listOf(Color(0xFF202B40), Color(0xFF1B263A), Color(0xFF101C2B))
                        else -> if (isDaytime) listOf(Color(0xFFB9A17F), Color(0xFF668E9A), Color(0xFF294B60)) else listOf(Color(0xFF10182F), Color(0xFF17152D), Color(0xFF071522))
                    }
                )
            )
            // A visible sun or moon is part of the ambient background, not a UI icon.
            // Day arc runs east-to-west from 06:00 to 18:00. The moon
            // follows the same sky arc in reverse from sunset to sunrise.
            val arc = kotlin.math.sin(Math.PI * celestialProgress).toFloat()
            val skyX = if (isDaytime) {
                .08f + .84f * celestialProgress
            } else {
                .92f - .84f * celestialProgress
            }
            val skyBody = androidx.compose.ui.geometry.Offset(
                size.width * skyX,
                size.height * (.43f - .29f * arc)
            )
            val skyRadius = size.minDimension * .105f
            if (isDaytime) {
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFFFFE6A6).copy(alpha = .42f), Color(0xFFFFD28A).copy(alpha = .13f), Color.Transparent),
                        center = skyBody, radius = skyRadius * 3.2f
                    ),
                    radius = skyRadius * 3.2f, center = skyBody
                )
                drawCircle(Color(0xFFFFE7B0).copy(alpha = .88f), skyRadius, skyBody)
                drawCircle(Color.White.copy(alpha = .18f), skyRadius * .72f,
                    androidx.compose.ui.geometry.Offset(skyBody.x - skyRadius * .22f, skyBody.y - skyRadius * .25f))
            } else {
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFFB9D4FF).copy(alpha = .24f), Color(0xFF8D9DDA).copy(alpha = .07f), Color.Transparent),
                        center = skyBody, radius = skyRadius * 3.0f
                    ),
                    radius = skyRadius * 3.0f, center = skyBody
                )
                drawCircle(Color(0xFFE1E9FF).copy(alpha = .88f), skyRadius, skyBody)
                drawCircle(Color(0xFF17203A), skyRadius * .88f,
                    androidx.compose.ui.geometry.Offset(skyBody.x + skyRadius * .42f, skyBody.y - skyRadius * .24f))
            }
            // Weather is the artwork: moving cloud banks, drifting fog, rain,
            // snow and storm light are painted into the full-screen sky itself.
            val weatherKind = homeWeather?.kind
            val weatherPhase = automaticRotation
            val isOvercast = weatherKind in setOf("cloudy", "fog", "rain", "storm", "snow")
            if (isOvercast) {
                val cloudAlpha = when (weatherKind) {
                    "rain", "storm" -> .43f
                    "fog" -> .28f
                    "snow" -> .34f
                    else -> .36f
                }
                // Broad, layered cloud masses travel at different speeds and heights.
                for (cloud in 0 until 9) {
                    val drift = weatherPhase * (if (cloud % 2 == 0) .19f else -.12f)
                    val rawX = cloud * size.width * .17f + drift * size.width / 360f
                    val cloudX = ((rawX % (size.width * 1.45f)) + size.width * 1.45f) % (size.width * 1.45f) - size.width * .20f
                    val cloudY = size.height * (.105f + (cloud % 4) * .062f)
                    val cloudRadius = size.width * (.19f + (cloud % 3) * .035f)
                    val cloudCenter = androidx.compose.ui.geometry.Offset(cloudX, cloudY)
                    drawCircle(
                        Brush.radialGradient(
                            listOf(
                                Color(0xFFDCE7F0).copy(alpha = cloudAlpha),
                                Color(0xFFAABBCB).copy(alpha = cloudAlpha * .52f),
                                Color(0xFF71869A).copy(alpha = cloudAlpha * .12f),
                                Color.Transparent
                            ),
                            center = cloudCenter, radius = cloudRadius
                        ),
                        radius = cloudRadius, center = cloudCenter
                    )
                    // A soft underside gives the cloud bank depth instead of flat dots.
                    drawOval(
                        Brush.verticalGradient(
                            listOf(Color(0xFF25394C).copy(alpha = cloudAlpha * .08f), Color(0xFF101B2B).copy(alpha = cloudAlpha * .28f), Color.Transparent)
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(cloudX - cloudRadius, cloudY),
                        size = androidx.compose.ui.geometry.Size(cloudRadius * 2f, cloudRadius * .72f)
                    )
                }
            }
            if (weatherKind == "fog") {
                // Fog sheets slide slowly across the horizon and veil distant light.
                for (layer in 0 until 4) {
                    val drift = weatherPhase * (if (layer % 2 == 0) .11f else -.075f)
                    val x = size.width * (.5f + kotlin.math.sin(Math.toRadians((drift + layer * 83f).toDouble())).toFloat() * .22f)
                    val y = size.height * (.30f + layer * .105f)
                    val fogRadius = size.maxDimension * (.42f + layer * .055f)
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color(0xFFDCE6E8).copy(alpha = .16f), Color(0xFFC5D3D9).copy(alpha = .075f), Color.Transparent),
                            center = androidx.compose.ui.geometry.Offset(x, y), radius = fogRadius
                        ),
                        radius = fogRadius,
                        center = androidx.compose.ui.geometry.Offset(x, y)
                    )
                }
            }
            if (weatherKind == "rain" || weatherKind == "storm") {
                // Slanted rain spans the sky and foreground, with varied lengths and speeds.
                for (drop in 0 until 105) {
                    val speed = 2.1f + (drop % 5) * .42f
                    val x = (drop * 47f + weatherPhase * speed) % size.width
                    val y = (drop * 31f + weatherPhase * (speed + .9f)) % (size.height * .92f)
                    val length = (9 + drop % 9).dp.toPx()
                    drawLine(
                        Color(0xFFD6E8F7).copy(alpha = if (weatherKind == "storm") .31f else .23f),
                        androidx.compose.ui.geometry.Offset(x, y),
                        androidx.compose.ui.geometry.Offset(x - length * .34f, y + length),
                        strokeWidth = if (drop % 4 == 0) 1.45.dp.toPx() else .85.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
            if (weatherKind == "snow") {
                // Snowflakes fall at different speeds and drift sideways in the wind.
                for (flake in 0 until 72) {
                    val speed = .55f + (flake % 6) * .16f
                    val x = (flake * 59f + kotlin.math.sin(Math.toRadians((weatherPhase * .8f + flake * 29f).toDouble())).toFloat() * 24f + weatherPhase * .22f) % size.width
                    val y = (flake * 37f + weatherPhase * speed) % (size.height * .88f)
                    val radius = (.8f + (flake % 4) * .42f).dp.toPx()
                    drawCircle(Color(0xFFEAF5FF).copy(alpha = .48f + (flake % 3) * .12f), radius, androidx.compose.ui.geometry.Offset(x, y))
                }
                drawRect(Color(0xFFDAEAF5).copy(alpha = .045f))
            }
            if (weatherKind == "storm") {
                // A restrained distant lightning glow illuminates the cloud deck periodically.
                val lightningPulse = (kotlin.math.sin(Math.toRadians((weatherPhase * 3.7f).toDouble())).toFloat() - .965f).coerceAtLeast(0f) / .035f
                if (lightningPulse > 0f) {
                    drawRect(Color(0xFFDCEBFF).copy(alpha = lightningPulse * .12f))
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color(0xFFBBD8FF).copy(alpha = lightningPulse * .22f), Color.Transparent),
                            center = androidx.compose.ui.geometry.Offset(size.width * .72f, size.height * .24f),
                            radius = size.width * .58f
                        ),
                        radius = size.width * .58f,
                        center = androidx.compose.ui.geometry.Offset(size.width * .72f, size.height * .24f)
                    )
                }
            }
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
        Box(Modifier.fillMaxWidth().height(420.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width * .5f
                val cy = size.height * .55f
                val maxRadiusX = size.width * .47f
                val maxRadiusY = size.height * .43f
                val center = androidx.compose.ui.geometry.Offset(cx, cy)
                // Top-down ecliptic view: each path is an ellipse with the Sun at
                // one focus. Distances are compressed logarithmically for legibility.
                SolarPlanets.forEachIndexed { index, planet ->
                    val orbitX = maxRadiusX * solarOrbitFraction(planet.semiMajorAxisAu)
                    val orbitY = maxRadiusY * solarOrbitFraction(planet.semiMajorAxisAu)
                    val eccentricOffset = orbitX * planet.eccentricity
                    val path = androidx.compose.ui.graphics.Path()
                    for (step in 0..96) {
                        val angle = (step / 96f) * (Math.PI * 2.0)
                        val x = cx - eccentricOffset + kotlin.math.cos(angle).toFloat() * orbitX
                        val y = cy + kotlin.math.sin(angle).toFloat() * orbitY
                        if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    path.close()
                    drawPath(
                        path,
                        Color(0xFFFF8BAE).copy(alpha = .20f + index * .012f),
                        style = Stroke(width = if (index == 7) 1.35.dp.toPx() else .8.dp.toPx())
                    )
                }
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFFFF9C67).copy(alpha = .20f), Color(0xFFB36BFF).copy(alpha = .08f), Color.Transparent),
                        center, maxRadiusX * .72f
                    ),
                    maxRadiusX * .72f,
                    center
                )
                // A small moving highlight makes the orbital system feel alive
                // without repainting a large particle field every animation frame.
                val sweep = Math.toRadians((automaticRotation * .55f - 90f).toDouble())
                val sweepPoint = androidx.compose.ui.geometry.Offset(
                    cx + kotlin.math.cos(sweep).toFloat() * maxRadiusX * .92f,
                    cy + kotlin.math.sin(sweep).toFloat() * maxRadiusY * .92f
                )
                drawCircle(Color(0xFFFFB4C5).copy(alpha = .8f), 2.6.dp.toPx(), sweepPoint)
            }

            Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp).zIndex(2f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AllervueWordmark(
                    emblemSize = 38.dp,
                    textSize = 25.sp,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .clickable(onClick = onSearch),
                    contentAlignment = Alignment.Center
                ) { Text("⌕", color = Color.White, fontSize = 28.sp) }
                Spacer(Modifier.width(10.dp))
                AllervueNotificationBell(
                    entries = notificationEntries,
                    onRefresh = {
                        notificationEntries = runCatching { AllervueNotificationStore.sync(context) }
                            .getOrDefault(AllervueNotificationStore.load(context))
                    },
                    onOpenContent = { itemId ->
                        scope.launch {
                            runCatching { Api.item(itemId) }.getOrNull()?.let(onOpen)
                        }
                    }
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .clickable(onClick = onSettings),
                    contentAlignment = Alignment.Center
                ) { Text("♙", color = Color.White, fontSize = 23.sp) }
            }

            Text("DISCOVER", Modifier.align(Alignment.TopCenter).padding(top = 86.dp), color = Color.White.copy(alpha = .48f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text("GENTLE", Modifier.align(Alignment.CenterStart).padding(start = 8.dp), color = Color.White.copy(alpha = .50f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text("INTENSE", Modifier.align(Alignment.CenterEnd).padding(end = 8.dp), color = Color.White.copy(alpha = .50f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text("LATE NIGHT", Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), color = Color.White.copy(alpha = .42f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)

            BoxWithConstraints(
                // Keep the orbit gesture surface below the top action row so it
                // cannot intercept taps on Search or Settings.
                Modifier.fillMaxSize().padding(top = 82.dp).pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        // Pinch inward (zoom out) reveals more planets; pinch
                        // outward (zoom in) reduces the visible orbit to its core.
                        orbitZoom.floatValue =
                            (orbitZoom.floatValue * zoomChange).coerceIn(.72f, 1.28f)
                        if (kotlin.math.abs(pan.x) > 0.5f) {
                            orbitRotation.floatValue =
                                (orbitRotation.floatValue + pan.x / 3.2f) % 360f
                        }
                    }
                }
            ) {
                val w = maxWidth
                val h = maxHeight
                // Readable, responsive solar-system geometry. True AU distances
                // and planet diameters are compressed, never randomized, so every
                // device preserves planetary order and recognizable proportions.
                val compact = w < 430.dp
                val centerSize = (minOf(w, h) * if (compact) .34f else .31f)
                    .coerceIn(if (compact) 104.dp else 126.dp, if (compact) 132.dp else 190.dp)
                val orbitCenterX = w * .5f
                val orbitCenterY = h * .50f
                val maxRadiusX = ((w - 58.dp) / 2).coerceAtLeast(36.dp)
                val maxRadiusY = ((h - 58.dp) / 2).coerceAtLeast(38.dp)
                val daysSinceJ2000 = (System.currentTimeMillis() / 86_400_000.0) - 10_957.5
                visibleOrbitItems.take(SolarPlanets.size).forEachIndexed { index, item ->
                    val planet = SolarPlanets[index]
                    val position = solarPosition(planet, daysSinceJ2000)
                    val orbitFraction = solarOrbitFraction(planet.semiMajorAxisAu)
                    val nodeSize = solarPlanetSize(planet) * orbitZoom.floatValue.coerceIn(.88f, 1.12f)
                    val nodeOuterSize = nodeSize + 30.dp
                    val normalizedX = (position.xAu / planet.semiMajorAxisAu).coerceIn(-1.2f, 1.2f)
                    val normalizedY = (position.yAu / planet.semiMajorAxisAu).coerceIn(-1.2f, 1.2f)
                    val xRadius = maxRadiusX * orbitFraction
                    val yRadius = maxRadiusY * orbitFraction
                    val x = (orbitCenterX + xRadius * normalizedX - nodeOuterSize / 2f)
                        .coerceIn(2.dp, (w - nodeOuterSize - 2.dp).coerceAtLeast(2.dp))
                    val y = (orbitCenterY + yRadius * normalizedY - nodeOuterSize / 2)
                        .coerceIn(2.dp, (h - nodeOuterSize - 2.dp).coerceAtLeast(2.dp))
                    Column(
                        Modifier.offset(x = x, y = y).width(nodeOuterSize)
                            .clickable { selected = item; synchronizedCycle++ },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(nodeOuterSize).drawBehind {
                                val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                                val pulse = orbitPulse.coerceIn(.28f, .95f)
                                val glowRadius = size.minDimension * (.58f + pulse * .22f)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            AHot.copy(alpha = .14f + pulse * .16f),
                                            Color(0xFF8067F2).copy(alpha = .10f + pulse * .12f),
                                            Color.Transparent
                                        ),
                                        center = c, radius = glowRadius
                                    ),
                                    radius = glowRadius, center = c
                                )
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier.size(nodeSize + 8.dp).clip(CircleShape)
                                    .background(Brush.sweepGradient(
                                        listOf(Color(0xFF43D9D0), Color(0xFF8067F2), Color(0xFFFF5D91),
                                            Color(0xFFFFB36B), Color(0xFF43D9D0))
                                    )).padding(2.dp)
                            ) {
                                Box(Modifier.fillMaxSize().clip(CircleShape)
                                    .background(Color(0xFF151329)).padding(2.dp)) {
                                    HomeArtwork(
                                        model = Api.orbitPoster(item),
                                        contentDescription = "${planet.name}: ${item.name}",
                                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                                            .background(Color(0xFF25213A)),
                                        contentScale = ContentScale.Crop,
                                        fallbackModel = Api.heroImage(item),
                                        onArtworkColor = { }
                                    )
                                }
                            }
                        }
                        Text(
                            planet.name.uppercase(),
                            color = Color.White.copy(alpha = .82f),
                            fontSize = if (compact) 7.sp else 8.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = .6.sp,
                            maxLines = 1
                        )
                    }
                }

                if (centerItem != null) {
                    val centerArtworkGlow = AHot
                    // The central star/moon follows the device's local clock.
                    Box(
                        Modifier.offset(
                            x = orbitCenterX - (centerSize + 72.dp) / 2,
                            y = orbitCenterY - (centerSize + 72.dp) / 2
                        ).size(centerSize + 72.dp).drawBehind {
                            val glowCenter = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                            val glowRadius = size.minDimension * .50f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        centerArtworkGlow.copy(alpha = .78f),
                                        centerArtworkGlow.copy(alpha = .48f),
                                        centerArtworkGlow.copy(alpha = .22f),
                                        centerArtworkGlow.copy(alpha = .08f),
                                        Color.Transparent
                                    ),
                                    center = glowCenter,
                                    radius = glowRadius
                                ),
                                radius = glowRadius,
                                center = glowCenter
                            )
                        }
                    )
                    Box(
                        Modifier.offset(
                            x = orbitCenterX - (centerSize + 20.dp) / 2,
                            y = orbitCenterY - (centerSize + 20.dp) / 2
                        ).size(centerSize + 20.dp).clip(CircleShape)
                            .background(Brush.sweepGradient(
                                listOf(Color(0xFF43D9D0), Color(0xFF8067F2), Color(0xFFFF5D91),
                                    Color(0xFFFFB36B), Color(0xFF43D9D0))
                            )).padding(2.5.dp)
                    ) {
                        Box(Modifier.fillMaxSize().clip(CircleShape)
                            .background(Color(0xFF100E20)).padding(2.dp)) {
                            Box(
                                Modifier.fillMaxSize().clip(CircleShape)
                                    .clickable { shownCenterItem?.let(onOpen) }
                            ) {
                                HomeArtwork(
                                    model = Api.homeCenterImage(centerItem),
                                    contentDescription = centerItem.name,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    contentScale = ContentScale.Crop,
                                    fallbackModel = Api.heroImage(centerItem),
                                    onModelLoaded = {
                                        if (selected?.id == centerItem.id) displayedCenterItem = centerItem
                                    },
                                    onArtworkColor = { }
                                )
                                Box(Modifier.fillMaxSize().background(
                                    Brush.verticalGradient(listOf(
                                        Color(0x220B0915), Color.Transparent, Color(0x660B0915)
                                    ))
                                ))
                            }
                        }
                    }

                } else if (loading) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center), color = AAccent)
                } else if (failure) {
                    Text("Your library isn't available", Modifier.align(Alignment.Center), color = Color.White)
                }
            }
        }

        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .border(
                    1.dp,
                    Brush.horizontalGradient(listOf(Color(0x6643D9D0), Color(0x55A77AFF), Color(0x66FF6E9D))),
                    RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
                )
                .drawBehind {
                    drawRect(Brush.verticalGradient(if (isDaytime) listOf(Color(0xF22B293D), Color(0xE61B3040)) else listOf(Color(0xF2141930), Color(0xE60D1D2B))))
                    val phase = Math.toRadians((automaticRotation * .52f).toDouble())
                    val glowA = androidx.compose.ui.geometry.Offset(
                        size.width * (.22f + .58f * ((kotlin.math.sin(phase).toFloat() + 1f) / 2f)),
                        size.height * (.18f + .42f * ((kotlin.math.cos(phase * .7).toFloat() + 1f) / 2f))
                    )
                    val glowB = androidx.compose.ui.geometry.Offset(
                        size.width * (.78f - .48f * ((kotlin.math.sin(phase + 1.8).toFloat() + 1f) / 2f)),
                        size.height * (.82f - .35f * ((kotlin.math.cos(phase + 1.2).toFloat() + 1f) / 2f))
                    )
                    val radius = size.maxDimension * .72f
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF6E9D).copy(alpha = .22f), Color(0xFFB56CFF).copy(alpha = .08f), Color.Transparent), glowA, radius), radius, glowA)
                    drawCircle(Brush.radialGradient(listOf(Color(0xFF53D8D5).copy(alpha = .18f), Color(0xFF668BFF).copy(alpha = .07f), Color.Transparent), glowB, radius * .82f), radius * .82f, glowB)
                }
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp)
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
                    "FEATURED FOR YOU",
                    color = Color(0xFF9BE7E6),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.8.sp
                )
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(Color(0x22FF7FA8))
                        .border(1.dp, Color(0x66FF8BAE), RoundedCornerShape(50))
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text("CURATED", color = Color(0xFFFFB4C8), fontSize = 8.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 116.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    Modifier.weight(1f).fillMaxHeight().padding(end = 10.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    val title = shownCenterItem?.name ?: if (loading) "Finding your next story" else "Your library"
                    val titleSize = when {
                        title.length >  30 -> 19.sp
                        title.length > 22 -> 21.sp
                        else -> 25.sp
                    }
                    Text(
                        title,
                        Modifier.fillMaxWidth(),
                        color = Color(0xFFF7F3FF),
                        fontSize = titleSize,
                        lineHeight = (titleSize.value * 1.12f).sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-.55).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(5.dp))
                    val metaParts = shownCenterItem?.let {
                        listOfNotNull(it.type, it.year?.toString(), it.officialRating)
                    } ?: listOf("Explore your Jellyfin library")
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        metaParts.forEachIndexed { index, part ->
                            Box(
                                Modifier.clip(RoundedCornerShape(6.dp))
                                    .background(if (index == 0) Color(0x3343D9D0) else Color(0x332B2942))
                                    .border(
                                        1.dp,
                                        if (index == 0) Color(0x5543D9D0) else Color(0x445F5878),
                                        RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    part.uppercase(),
                                    color = if (index == 0) Color(0xFF9BE7E6) else Color(0xFFD0CBDA),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Box(
                    Modifier.size(116.dp).drawBehind {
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
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        Modifier.size(58.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFFFF7654), AHot)))
                            .border(1.dp, Color(0xFFFFC0D0).copy(alpha = .72f), CircleShape)
                            .clickable { shownCenterItem?.let(onPlay) },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(Modifier.size(23.dp)) {
                            val play = androidx.compose.ui.graphics.Path().apply {
                                moveTo(size.width * .29f, size.height * .12f)
                                lineTo(size.width * .92f, size.height * .50f)
                                lineTo(size.width * .29f, size.height * .88f)
                                close()
                            }
                            drawPath(play, Color(0xFF170D1B))
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Text("PLAY NOW", color = Color(0xFFFFC0D0), fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = 1.1.sp)
                }
                }
            }
            // Reserve the synopsis slot even when an item has no description so
            // the panel geometry never shifts between featured titles.
            Text(
                shownCenterItem?.overview?.takeIf { it.isNotBlank() }
                    ?: "Explore a story selected from your library.",
                Modifier.fillMaxWidth().height(60.dp).padding(top = 7.dp),
                color = Color(0xFFD0CBDA),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                Modifier.fillMaxWidth().height(36.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "MORE IN THIS MOOD",
                        Modifier.clip(RoundedCornerShape(50))
                            .clickable {
                                val mood = shownCenterItem?.genres.orEmpty()
                                val next = allItems.firstOrNull { candidate ->
                                    candidate.id != shownCenterItem?.id &&
                                        (mood.isEmpty() || candidate.genres.orEmpty().any { g ->
                                            mood.any { it.equals(g, ignoreCase = true) }
                                        })
                                } ?: allItems.firstOrNull { it.id != shownCenterItem?.id }
                                if (next != null) {
                                    selected = next
                                    displayedCenterItem = next
                                }
                            }
                            .padding(horizontal = 5.dp, vertical = 7.dp),
                        color = Color(0xFF8CE0E2), fontSize = 9.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp
                    )
                    (shownCenterItem?.genres.orEmpty().take(2)).forEach { genre ->
                        Box(
                            Modifier.clip(RoundedCornerShape(50))
                                .background(Color(0xFF302A48))
                                .clickable {
                                    val next = allItems.firstOrNull { candidate ->
                                        candidate.id != shownCenterItem?.id &&
                                            candidate.genres.orEmpty().any { it.equals(genre, ignoreCase = true) }
                                    }
                                    if (next != null) {
                                        selected = next
                                        displayedCenterItem = next
                                    }
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(genre, color = Color(0xFFE1DCEC), fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
            }
            ContinueWatchingShelf(
                entries = resume,
                onPlay = onPlay,
                onSeeAll = { onSeeAllContinueWatching(resume) },
                onHide = { item ->
                    ContinueWatching.hide(context, item.id)
                    resume = resume.filterNot { it.id == item.id }
                },
                onDoneWatching = { item ->
                    // Only remove the card after Jellyfin confirms it was marked played.
                    scope.launch {
                        runCatching { Api.markPlayed(item.id) }
                            .onSuccess {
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
                                Modifier.size(58.dp).clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(Color(0xFFFF7654), AHot)))
                                    .border(1.dp, Color(0xFFFFC0D0).copy(alpha = .72f), CircleShape)
                                    .clickable { onPlay(item) },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(Modifier.size(23.dp)) {
                                    val play = androidx.compose.ui.graphics.Path().apply {
                                        moveTo(size.width * .29f, size.height * .12f)
                                        lineTo(size.width * .92f, size.height * .50f)
                                        lineTo(size.width * .29f, size.height * .88f)
                                        close()
                                    }
                                    drawPath(play, Color(0xFF170D1B))
                                }
                            }
                        }
                    }
                    Text(
                        item.seriesName?.takeIf { it.isNotBlank() }?.let { "$it · ${item.name}" } ?: item.name,
                        Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 8.dp),
                        color = Color(0xFFF7F3FF), fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier.weight(1f).height(4.dp).clip(CircleShape),
                            color = AHot,
                            trackColor = Color(0x665F596C)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            remainingMinutes?.let { "${it}m left" } ?: "${progress.toInt()}%",
                            color = Color(0xFFD0CBDA), fontSize = 10.sp,
                            maxLines = 1
                        )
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
                            Modifier.size(58.dp).clip(CircleShape)
                                .background(Brush.linearGradient(listOf(Color(0xFFFF7654), AHot)))
                                .border(1.dp, Color(0xFFFFC0D0).copy(alpha = .72f), CircleShape)
                                .clickable { onPlay(item) },
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(Modifier.size(23.dp)) {
                                val play = androidx.compose.ui.graphics.Path().apply {
                                    moveTo(size.width * .29f, size.height * .12f)
                                    lineTo(size.width * .92f, size.height * .50f)
                                    lineTo(size.width * .29f, size.height * .88f)
                                    close()
                                }
                                drawPath(play, Color(0xFF170D1B))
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
