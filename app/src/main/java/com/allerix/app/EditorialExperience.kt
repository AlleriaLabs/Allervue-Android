package com.allerix.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val EditorialBg = Color(0xFF20151F)
private val EditorialPanel = Color(0xFF2B2024)
private val EditorialCoral = Color(0xFFFF8078)
private val EditorialMuted = Color(0xFFC8BFC0)

private tailrec fun findEditorialActivity(context: Context): Activity? = when (context) {
    is Activity -> context
    is ContextWrapper -> findEditorialActivity(context.baseContext)
    else -> null
}

internal enum class EditorialCategory(val label: String) {
    HOME("Home"), MOVIES("Movies"), KIDS("Kid's Movies"), SERIES("Series"), ANIME("Anime")
}

@Composable
internal fun EditorialHeader(
    selected: EditorialCategory,
    onCategory: (EditorialCategory) -> Unit,
    onProfile: () -> Unit,
    overlay: Boolean = false
) {
    val device = LocalAllervueDeviceProfile.current
    val gutter = if (device.isTablet) device.horizontalGutterDp.dp else 22.dp
    Column(Modifier.fillMaxWidth()
        .background(if (overlay) Color.Transparent else EditorialBg)
        .padding(top = if (device.isTablet) 12.dp else 8.dp, bottom = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = gutter, end = gutter, top = 8.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("•", color = EditorialCoral, fontSize = 30.sp, lineHeight = 30.sp)
            Text(
                "allervue", color = Color(0xFFF7EEEE), fontSize = if (device.isTablet) 34.sp else 29.sp,
                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 5.dp)
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(Color.Transparent)
                    .clickable(onClick = onProfile),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(44.dp).clip(CircleShape)
                    .background(Color(0xFF21191C))) {}
                Box(Modifier.size(44.dp).clip(CircleShape)
                    .background(Color.Transparent)) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        drawCircle(
                            color = Color(0xFFB96A64),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx())
                        )
                    }
                }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(if (device.isTablet) 12.dp else 9.dp)
        ) {
            items(EditorialCategory.values().toList()) { category ->
                val active = category == selected
                Text(
                    category.label,
                    color = if (active) Color(0xFF210F10) else Color(0xFFE1D7D8),
                    fontSize = if (device.isTablet) 16.sp else 14.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    modifier = Modifier.clip(CircleShape)
                        .background(if (active) EditorialCoral else Color(0xFF211A1D))
                        .padding(horizontal = if (device.isTablet) 20.dp else 17.dp, vertical = if (device.isTablet) 11.dp else 9.dp)
                        .clickable { onCategory(category) }
                )
            }
        }
    }
}

@Composable
internal fun EditorialHomeScreen(
    onOpen: (Item) -> Unit,
    onPlay: (Item) -> Unit,
    onCategory: (EditorialCategory) -> Unit,
    onProfile: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var featured by remember(Api.userId) { mutableStateOf<Item?>(null) }
    var resume by remember(Api.userId) { mutableStateOf(emptyList<Item>()) }
    var movies by remember(Api.userId) { mutableStateOf(emptyList<Item>()) }
    var series by remember(Api.userId) { mutableStateOf(emptyList<Item>()) }
    var anime by remember(Api.userId) { mutableStateOf(emptyList<Item>()) }
    var picks by remember(Api.userId) { mutableStateOf(emptyList<Item>()) }
    var mood by remember(Api.userId) { mutableStateOf(RecommendationMoodStore.load(context, Api.userId)) }
    var loading by remember(Api.userId) { mutableStateOf(true) }

    LaunchedEffect(Api.userId) {
        loading = true
        runCatching {
            coroutineScope {
                val heroTask = async { Api.featured().firstOrNull() }
                val resumeTask = async { Api.resume().filterNot { it.id in ContinueWatching.hiddenIds(context) } }
                val moviesTask = async { Api.latestFromLibraries(listOf("Jellyfin Movies Library"), listOf("Movie")) }
                val seriesTask = async { Api.latestFromLibraries(listOf("Jellyfin Series Library"), listOf("Series")) }
                val animeTask = async { Api.latestFromLibraries(listOf("Jellyfin Anime Library"), listOf("Movie", "Series")) }
                featured = heroTask.await()?.takeIf { ParentalControls.isAllowed(context, it) }
                resume = ParentalControls.filter(context, resumeTask.await())
                movies = ParentalControls.filter(context, moviesTask.await())
                series = ParentalControls.filter(context, seriesTask.await())
                anime = ParentalControls.filter(context, animeTask.await())
                picks = ParentalControls.filter(context, Api.personalizedPicks((resume + movies + series + anime).map { it.id }.toSet(), mood))
            }
        }
        loading = false
    }

    // The editorial Home hero must be driven by the personalized recommendation
    // pool. Previously it was pinned to resume.firstOrNull()/Api.featured(), so
    // the large projected title never changed even while other shelves refreshed.
    val heroCandidates = remember(picks, movies, series, featured, resume) {
        (picks + movies + series + listOfNotNull(featured))
            .filterNot { item -> resume.any { it.id == item.id } }
            .distinctBy { it.id }
    }
    var rotatingHero by remember(Api.userId) { mutableStateOf<Item?>(null) }
    LaunchedEffect(heroCandidates.map { it.id }, mood, Api.userId) {
        if (heroCandidates.isNotEmpty()) {
            var index = 0
            rotatingHero = heroCandidates[index]
            while (heroCandidates.size > 1) {
                delay(30_000L)
                index = (index + 1) % heroCandidates.size
                rotatingHero = heroCandidates[index]
            }
        } else {
            rotatingHero = resume.firstOrNull() ?: featured ?: movies.firstOrNull() ?: series.firstOrNull()
        }
    }
    val hero = rotatingHero ?: resume.firstOrNull() ?: featured ?: movies.firstOrNull() ?: series.firstOrNull()
    Box(Modifier.fillMaxSize().background(EditorialBg)) {
        EditorialAtmosphere(Modifier.matchParentSize())
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 22.dp)
        ) {
            if (hero != null) item {
                Column(Modifier.fillMaxWidth()) {
                    EditorialHeader(EditorialCategory.HOME, onCategory, onProfile)
                    EditorialHero(
                        hero,
                        eyebrow = if (resume.isNotEmpty() && hero == resume.firstOrNull()) "CONTINUE WATCHING" else "FEATURED",
                        onPlay = { onPlay(hero) },
                        onMore = { onOpen(hero) }
                    )
                }
            } else item {
                EditorialHeader(EditorialCategory.HOME, onCategory, onProfile)
            }
            if (movies.isNotEmpty()) item { EditorialShelf("Latest movies", movies.take(12), onOpen) }
            if (resume.isNotEmpty()) item { EditorialShelf("Continue watching", resume, onOpen, landscape = true) }
            if (picks.isNotEmpty()) item {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 22.dp, end = 20.dp, top = 26.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("More for you", color = Color(0xFFF5ECEC), fontSize = 22.sp, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f))
                        Text(mood.label, color = EditorialCoral, fontSize = 11.sp,
                            modifier = Modifier.clip(CircleShape).background(Color(0xFF382327))
                                .clickable {
                                    val next = RecommendationMood.values()[(RecommendationMood.values().indexOf(mood) + 1) % RecommendationMood.values().size]
                                    mood = next
                                    RecommendationMoodStore.save(context, Api.userId, next)
                                    scope.launch {
                                        picks = runCatching {
                                            Api.personalizedPicks((resume + movies + series + anime).map { it.id }.toSet(), next)
                                        }.getOrDefault(picks)
                                    }
                                }.padding(horizontal = 11.dp, vertical = 7.dp))
                    }
                    EditorialPosterRow(picks.take(12), onOpen)
                }
            }
            if (series.isNotEmpty()) item { EditorialShelf("Trending series", series.take(12), onOpen) }
            if (anime.isNotEmpty()) item { EditorialShelf("Anime worth discovering", anime.take(12), onOpen) }
            if (loading) item { Box(Modifier.fillMaxWidth().padding(35.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = EditorialCoral)
            } }
        }
    }
}

@Composable
internal fun EditorialBrowseScreen(
    category: EditorialCategory,
    onCategory: (EditorialCategory) -> Unit,
    onOpen: (Item) -> Unit,
    onProfile: () -> Unit
) {
    val context = LocalContext.current
    val device = LocalAllervueDeviceProfile.current
    val gutter = if (device.isTablet) device.horizontalGutterDp.dp else 22.dp
    var entries by remember(category) { mutableStateOf(emptyList<Item>()) }
    var loading by remember(category) { mutableStateOf(true) }
    LaunchedEffect(category, Api.userId) {
        loading = true
        entries = runCatching {
            when (category) {
                EditorialCategory.MOVIES -> Api.libraryItems(listOf("Jellyfin Movies Library"), listOf("Movie"))
                EditorialCategory.KIDS -> Api.libraryItems(listOf("Jellyfin Kid's Movies Library"), listOf("Movie"))
                EditorialCategory.SERIES -> Api.libraryItems(listOf("Jellyfin Series Library"), listOf("Series"))
                EditorialCategory.ANIME -> Api.libraryItems(listOf("Jellyfin Anime Library"), listOf("Movie", "Series"))
                EditorialCategory.HOME -> Api.libraryItems(listOf("Jellyfin Movies Library"), listOf("Movie"))
            }.let { ParentalControls.filter(context, it) }
        }.getOrDefault(emptyList())
        loading = false
    }
    Box(Modifier.fillMaxSize().background(EditorialBg)) {
        EditorialAtmosphere(Modifier.matchParentSize())
        Column(Modifier.fillMaxSize()) {
        EditorialHeader(category, onCategory, onProfile)
        Column(Modifier.fillMaxSize()) {
            Text(
                when (category) {
                    EditorialCategory.MOVIES -> "Films worth the big screen"
                    EditorialCategory.KIDS -> "Adventures for the whole family"
                    EditorialCategory.SERIES -> "Stories that take their time"
                    EditorialCategory.ANIME -> "Worlds worth getting lost in"
                    EditorialCategory.HOME -> "Browse your library"
                },
                color = Color(0xFFF5ECEC), fontSize = if (device.isTablet) 34.sp else 27.sp, lineHeight = if (device.isTablet) 40.sp else 32.sp,
                fontFamily = FontFamily.Serif,
                modifier = Modifier.padding(start = gutter, end = gutter, top = if (device.isTablet) 28.dp else 22.dp, bottom = 18.dp)
            )
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = EditorialCoral)
                }
                entries.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No titles found in this library.", color = EditorialMuted)
                }
                else -> if (device.isTablet) {
                    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                        columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(
                            minSize = if (device.widthClass == AllervueWindowClass.EXPANDED) 170.dp else 145.dp
                        ),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = gutter, end = gutter, top = 8.dp, bottom = 30.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            Text("All titles", color = Color(0xFFF5ECEC), fontSize = 24.sp,
                                fontFamily = FontFamily.Serif, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                        }
                        items(entries, key = { it.id }) { item ->
                            Column(Modifier.fillMaxWidth().clickable { onOpen(item) }) {
                                AsyncImage(Api.poster(item), item.name,
                                    Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(14.dp)),
                                    contentScale = ContentScale.Crop)
                                Text(item.name, color = Color.White, fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 2,
                                    modifier = Modifier.padding(top = 7.dp))
                                Text(listOfNotNull(item.year?.toString(), item.genres?.firstOrNull()).joinToString(" · "),
                                    color = EditorialMuted, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                } else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    item { EditorialShelf(
                        when (category) {
                            EditorialCategory.MOVIES -> "Just released"
                            EditorialCategory.KIDS -> "Family night picks"
                            EditorialCategory.SERIES -> "Trending series"
                            EditorialCategory.ANIME -> "Currently airing"
                            EditorialCategory.HOME -> "Your library"
                        }, entries.take(18), onOpen
                    ) }
                    item { EditorialShelf("More for you", entries.drop(18).take(18), onOpen) }
                    item {
                        Text("All titles", color = Color(0xFFF5ECEC), fontSize = 21.sp,
                            fontFamily = FontFamily.Serif, modifier = Modifier.padding(start = 22.dp, top = 28.dp, bottom = 12.dp))
                    }
                    items(entries, key = { it.id }) { item ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onOpen(item) }
                                .padding(horizontal = 22.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(Api.poster(item), item.name,
                                Modifier.width(58.dp).height(86.dp).clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop)
                            Column(Modifier.weight(1f).padding(start = 13.dp)) {
                                Text(item.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(listOfNotNull(item.year?.toString(), item.genres?.firstOrNull()).joinToString(" · "),
                                    color = EditorialMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
internal fun EditorialLiveScreen(onProfile: () -> Unit) {
    var section by remember { mutableStateOf("Now") }
    Box(Modifier.fillMaxSize().background(EditorialBg)) {
        EditorialAtmosphere(Modifier.matchParentSize())
        Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 24.dp, top = 16.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("•", color = EditorialCoral, fontSize = 30.sp)
            Text("live", color = Color(0xFFF7EEEE), fontSize = 29.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF21191C)).clickable(onClick = onProfile)) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Color(0xFFB96A64), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx()))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            listOf("Now", "News", "Sport", "Movies").forEach { label ->
                val active = section == label
                Text(label, color = if (active) Color(0xFF210F10) else Color(0xFFE1D7D8),
                    modifier = Modifier.clip(CircleShape).background(if (active) EditorialCoral else Color(0xFF211A1D))
                        .clickable { section = label }.padding(horizontal = 17.dp, vertical = 9.dp))
            }
        }
        Spacer(Modifier.height(30.dp))
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(180.dp)
                .clip(RoundedCornerShape(25.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF332328), Color(0xFF1B1518)))),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("LIVE TV", color = EditorialCoral, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text("Your live channels", color = Color.White, fontSize = 24.sp, fontFamily = FontFamily.Serif,
                    modifier = Modifier.padding(top = 8.dp))
                Text("Connect a supported channel playlist to get started.",
                    color = EditorialMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp))
            }
        }
        Text("Channels", color = Color(0xFFF5ECEC), fontSize = 21.sp, fontFamily = FontFamily.Serif,
            modifier = Modifier.padding(start = 22.dp, top = 28.dp, bottom = 8.dp))
        Text("No live channel source is configured yet. Your channel list will appear here when one is connected.",
            color = EditorialMuted, fontSize = 13.sp, lineHeight = 19.sp,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun EditorialAtmosphere(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "ambientBackdrop")
    val drift = transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Reverse),
        label = "ambientDrift"
    )
    val shimmer = transition.animateFloat(
        initialValue = .55f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200), RepeatMode.Reverse),
        label = "ambientShimmer"
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val travel = drift.value
        drawRect(brush = Brush.verticalGradient(listOf(Color(0xFF321923), Color(0xFF211B35), Color(0xFF142B31))))
        val glows = listOf(
            Triple(Offset(w * (.12f + .05f * travel), h * .16f), w * .72f, Color(0xDFFF647D)),
            Triple(Offset(w * (.94f - .06f * travel), h * .48f), w * .66f, Color(0xCC7965FF)),
            Triple(Offset(w * .48f, h * (.91f - .025f * travel)), w * .58f, Color(0xB84DD8CB))
        )
        glows.forEach { (center, radius, tint) ->
            drawCircle(
                brush = Brush.radialGradient(listOf(tint.copy(alpha = tint.alpha / 255f * .88f * shimmer.value), Color.Transparent), center, radius),
                radius = radius, center = center
            )
        }
        repeat(46) { index ->
            val x = ((index * 73 + 19) % 997) / 997f * w
            val y = ((index * 137 + 41) % 991) / 991f * h
            val radius = if (index % 7 == 0) 1.45f else .7f
            val alpha = (.16f + ((index * 13) % 7) * .035f) * shimmer.value
            drawCircle(
                color = if (index % 5 == 0) Color(0xFFFFA69E).copy(alpha = alpha) else Color(0xFFD8D5F5).copy(alpha = alpha * .72f),
                radius = radius,
                center = Offset((x + travel * (index % 3 + 1) * 8f) % w, y)
            )
        }
    }
}

@Composable
private fun EditorialHero(item: Item, eyebrow: String, onPlay: () -> Unit, onMore: () -> Unit) {
    val device = LocalAllervueDeviceProfile.current
    val heroGutter = if (device.isTablet) device.horizontalGutterDp.dp else 22.dp
    val heroHeight = if (device.isTablet) 390.dp else 310.dp
    val transition = rememberInfiniteTransition(label = "heroAura")
    val sweep = transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "heroSweep"
    )
    val pulse = transition.animateFloat(
        initialValue = .72f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Reverse),
        label = "heroPulse"
    )
    val shape = RoundedCornerShape(27.dp)
    Box(
        Modifier.fillMaxWidth().padding(horizontal = heroGutter)
            // The card itself owns the height. Text and artwork must never
            // expand the hero vertically on narrow screens or long titles.
            .height(heroHeight)
            .shadow(22.dp, shape, ambientColor = Color(0xFFFF5D91).copy(alpha = .22f),
                spotColor = Color(0xFF8B5CFF).copy(alpha = .20f))
            .clip(shape)
    ) {
        AsyncImage(
            model = Api.landscape(item), contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(heroHeight),
            contentScale = ContentScale.Crop
        )
        Box(Modifier.matchParentSize().background(
            Brush.verticalGradient(listOf(Color(0x33201424), Color(0xD91B1118), Color(0xFF171215)))
        ))
        Box(Modifier.matchParentSize().background(
            Brush.horizontalGradient(listOf(Color(0x553B1D46), Color.Transparent, Color(0x44FF647E)))
        ))
        Column(Modifier.fillMaxWidth().padding(
            start = if (device.isTablet) 34.dp else 24.dp,
            end = if (device.isTablet) 34.dp else 24.dp,
            top = if (device.isTablet) 26.dp else 18.dp,
            bottom = 18.dp
        )) {
            Text(eyebrow, color = Color(0xFFFFC0B8), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp, modifier = Modifier.clip(CircleShape)
                    .background(Color(0x883F292D)).padding(horizontal = 13.dp, vertical = 7.dp))
            Spacer(Modifier.height(if (device.isTablet) 24.dp else 16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPlay, modifier = Modifier.weight(1f).height(48.dp),
                    shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = EditorialCoral, contentColor = Color(0xFF1C1112))) {
                    Text("▶ Play", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onMore, modifier = Modifier.weight(1f).height(48.dp),
                    shape = CircleShape, border = androidx.compose.foundation.BorderStroke(2.dp, Color(0xFFB77A83)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFF4F4))) {
                    Text("More info", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(if (device.isTablet) 24.dp else 16.dp))
            Text(item.name, color = Color(0xFFFFF7F7), fontSize = if (device.isTablet) 42.sp else 32.sp, lineHeight = if (device.isTablet) 48.sp else 37.sp,
                fontFamily = FontFamily.Serif, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!item.overview.isNullOrBlank()) {
                Text(item.overview.trim(), color = Color(0xFFE0D4D8), fontSize = 13.sp,
                    lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 7.dp))
            }
            val meta = listOfNotNull(item.genres?.firstOrNull(), item.year?.toString(),
                if (item.type == "Episode") "Episode ${item.index ?: 1}" else null,
                if (item.type == "Movie") fmtRuntime(item.runTimeTicks) else null).joinToString(" · ")
            if (meta.isNotBlank()) Text(meta, color = Color(0xFFE0D4D8), fontSize = 11.sp,
                modifier = Modifier.padding(top = 5.dp))
        }
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val flare = pulse.value
            // Soft cinematic pools of colored light over the artwork.
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0x99FF668B).copy(alpha = .72f * flare), Color.Transparent),
                    center = Offset(w * .08f, h * .08f), radius = w * .62f
                ),
                radius = w * .62f, center = Offset(w * .08f, h * .08f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0x887B62FF).copy(alpha = .62f * flare), Color.Transparent),
                    center = Offset(w * .94f, h * .28f), radius = w * .48f
                ),
                radius = w * .48f, center = Offset(w * .94f, h * .28f)
            )
            // A subtle diagonal lens flare catches the poster without obscuring text.
            drawLine(
                brush = Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = .12f * flare), Color.Transparent),
                    start = Offset(w * .18f, h * .03f), end = Offset(w * .72f, h * .48f)
                ),
                start = Offset(w * .18f, h * .03f), end = Offset(w * .72f, h * .48f),
                strokeWidth = 24.dp.toPx()
            )
            val colors = listOf(Color(0xFFFFA0A0), Color(0xFFC18AFF), Color(0xFF62E7DE), Color(0xFFFFA0A0))
            drawContext.transform.rotate(sweep.value, pivot = center)
            drawRoundRect(
                brush = Brush.sweepGradient(colors, center = center),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(27.dp.toPx())
            )
        }
        // Small luminous accents give the frame a polished, premium finish.
        Box(Modifier.align(Alignment.TopEnd).padding(top = 13.dp, end = 15.dp)
            .size(7.dp).background(Color(0xFFFFD2CF).copy(alpha = pulse.value), CircleShape)
            .shadow(12.dp, CircleShape, ambientColor = Color(0xFFFF8DAB)))
    }
}

@Composable
private fun EditorialShelf(title: String, items: List<Item>, onOpen: (Item) -> Unit, landscape: Boolean = false) {
    if (items.isEmpty()) return
    val device = LocalAllervueDeviceProfile.current
    val gutter = if (device.isTablet) device.horizontalGutterDp.dp else 22.dp
    Column(Modifier.fillMaxWidth().padding(top = if (device.isTablet) 30.dp else 24.dp)) {
        Text(title, color = Color(0xFFF5ECEC), fontSize = if (device.isTablet) 26.sp else 22.sp, fontFamily = FontFamily.Serif,
            modifier = Modifier.padding(start = gutter, end = gutter, bottom = 15.dp))
        EditorialPosterRow(items, onOpen, landscape)
    }
}

@Composable
private fun EditorialPosterRow(items: List<Item>, onOpen: (Item) -> Unit, landscape: Boolean = false) {
    val device = LocalAllervueDeviceProfile.current
    val gutter = if (device.isTablet) device.horizontalGutterDp.dp else 22.dp
    val posterWidth = if (device.isTablet) 178.dp else 132.dp
    val landscapeWidth = if (device.isTablet) 280.dp else 210.dp
    LazyRow(contentPadding = PaddingValues(horizontal = gutter), horizontalArrangement = Arrangement.spacedBy(if (device.isTablet) 18.dp else 14.dp)) {
        items(items, key = { it.id }) { item ->
            Column(Modifier.width(if (landscape) landscapeWidth else posterWidth).clickable { onOpen(item) }) {
                AsyncImage(
                    model = if (landscape) Api.landscape(item) else Api.poster(item),
                    contentDescription = item.name,
                    modifier = Modifier.fillMaxWidth().aspectRatio(if (landscape) 16f / 9f else 2f / 3f)
                        .clip(RoundedCornerShape(15.dp)).background(EditorialPanel),
                    contentScale = ContentScale.Crop
                )
                Text(item.name, color = Color(0xFFE6DCDD), fontSize = 12.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}
