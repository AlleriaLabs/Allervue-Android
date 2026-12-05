package com.allerix.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import coil.compose.AsyncImage

// Ten-foot Home layout: resume-first hero followed by remote-focusable horizontal shelves.
private val TvCoral = Color(0xFFFF668A)
private val TvNight = Color(0xFF090810)
private val TvMuted = Color(0xFFBEB8CB)

@Composable
internal fun AllervueTvHome(
    featured: Item?,
    selected: Item?,
    candidates: List<Item>,
    personalizedPicks: List<Item>,
    resume: List<Item>,
    latestMovies: List<Item>,
    latestSeries: List<Item>,
    latestAnime: List<Item>,
    onSelect: (Item) -> Unit,
    onPlay: (Item) -> Unit,
    onOpen: (Item) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var notificationEntries by remember(Api.userId) {
        mutableStateOf(AllervueNotificationStore.load(context))
    }
    LaunchedEffect(Api.userId) {
        notificationEntries = runCatching { AllervueNotificationStore.sync(context) }
            .getOrDefault(AllervueNotificationStore.load(context))
    }
    val hero = resume.firstOrNull() ?: selected ?: featured ?: candidates.firstOrNull()
    // Use the same watch-history/favorites ranked recommendations as mobile.
    // General candidates are only a fallback for accounts with no recommendations yet.
    val picks = remember(personalizedPicks, candidates, resume, hero) {
        val source = personalizedPicks.ifEmpty { candidates }
        source.filterNot { item -> item.id == hero?.id || resume.any { it.id == item.id } }
            .distinctBy { it.id }.take(16)
    }
    val progress = hero?.let { item ->
        val total = item.runTimeTicks ?: 0L
        val position = item.userData?.positionTicks ?: 0L
        if (total > 0L) (position.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        else (item.userData?.playedPercentage?.toFloat()?.div(100f) ?: 0f).coerceIn(0f, 1f)
    } ?: 0f
    val remainingMinutes = hero?.let { item ->
        val total = item.runTimeTicks ?: 0L
        val position = item.userData?.positionTicks ?: 0L
        if (total > 0L) (((total - position).coerceAtLeast(0L)) / 10_000_000L / 60L).toInt()
        else 0
    } ?: 0

    Column(
        Modifier.fillMaxSize()
            .background(TvNight)
            .verticalScroll(rememberScrollState())
    ) {
        // Top utility header mirrors the reference's clean, restrained chrome.
        Row(
            Modifier.fillMaxWidth().padding(start = 34.dp, end = 34.dp, top = 22.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("allervue", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            Text(".", color = TvCoral, fontSize = 29.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.weight(1f))
            TvHeaderAction("Search", onSearch)
            Spacer(Modifier.width(10.dp))
            AllervueNotificationBell(
                entries = notificationEntries,
                onRefresh = {
                    notificationEntries = runCatching { AllervueNotificationStore.sync(context) }
                        .getOrDefault(AllervueNotificationStore.load(context))
                },
                onOpenContent = { itemId ->
                    scope.launch { runCatching { Api.item(itemId) }.getOrNull()?.let(onOpen) }
                }
            )
            Spacer(Modifier.width(10.dp))
            TvHeaderAction("Profile", onSettings)
        }

        // Put the personalized feature directly under the app header so it
        // is the first destination users see when Home opens.
        Text(
            "FEATURED FOR YOU",
            color = Color(0xFFFF9AB8),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            modifier = Modifier.padding(start = 34.dp, top = 8.dp, bottom = 2.dp)
        )

        // Ten-foot solar-system hero: large center feature with eight
        // remote-focusable content planets arranged in stable orbital lanes.
        TvSolarSystemHero(
            featured = selected ?: featured ?: hero,
            orbitItems = picks,
            onSelect = onSelect,
            onPlay = onPlay,
            onOpen = onOpen
        )

        if (resume.isNotEmpty() || picks.isNotEmpty() || latestMovies.isNotEmpty() || latestSeries.isNotEmpty() || latestAnime.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(Color(0x66100A20))
                    .padding(vertical = 12.dp)
            ) {
                if (picks.isNotEmpty()) {
                    TvHomeShelf(
                        title = "Featured For You",
                        items = picks,
                        resumeItems = false,
                        onFocusItem = onSelect,
                        onOpen = onOpen,
                        onPlay = onPlay
                    )
                }
                if (resume.isNotEmpty()) {
                    TvHomeShelf(
                        title = "Continue Watching",
                        items = resume,
                        resumeItems = true,
                        onFocusItem = onSelect,
                        onOpen = onOpen,
                        onPlay = onPlay
                    )
                }
                if (latestMovies.isNotEmpty()) {
                    TvHomeShelf("Newly Added Movies", latestMovies, false, onSelect, onOpen, onPlay)
                }
                if (latestSeries.isNotEmpty()) {
                    TvHomeShelf("Newly Added Series", latestSeries, false, onSelect, onOpen, onPlay)
                }
                if (latestAnime.isNotEmpty()) {
                    TvHomeShelf("Newly Added Anime", latestAnime, false, onSelect, onOpen, onPlay)
                }
            }
        }

        if (resume.isEmpty() && picks.isEmpty() && latestMovies.isEmpty() && latestSeries.isEmpty() && latestAnime.isEmpty()) {
            Text(
                "Your Jellyfin library is ready. Add titles to discover something to watch.",
                color = TvMuted,
                fontSize = 18.sp,
                modifier = Modifier.padding(horizontal = 34.dp, vertical = 38.dp)
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun TvHomeShelf(
    title: String,
    items: List<Item>,
    resumeItems: Boolean,
    onFocusItem: (Item) -> Unit,
    onOpen: (Item) -> Unit,
    onPlay: (Item) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        Text(
            title,
            color = Color(0xFFF7F3FA),
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 34.dp, bottom = 10.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 30.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(items, key = { it.id }) { item ->
                var focused by remember { mutableStateOf(false) }
                val itemProgress = run {
                    val total = item.runTimeTicks ?: 0L
                    val position = item.userData?.positionTicks ?: 0L
                    if (total > 0L) (position.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    else (item.userData?.playedPercentage?.toFloat()?.div(100f) ?: 0f).coerceIn(0f, 1f)
                }
                Column(
                    Modifier.width(255.dp)
                        .onFocusChanged { focused = it.isFocused }
                        .clip(RoundedCornerShape(15.dp))
                        .background(if (focused) Color(0x66FF4F91) else Color.Transparent)
                        .then(if (focused) Modifier.border(2.dp, Color(0xCCFF8EBB), RoundedCornerShape(15.dp)) else Modifier)
                        .clickable {
                            onFocusItem(item)
                            if (resumeItems) onPlay(item) else onOpen(item)
                        }
                        .focusable()
                        .padding(3.dp)
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(142.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color(0xFF211C2C))
                    ) {
                        AsyncImage(
                            model = Api.poster(item),
                            contentDescription = item.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        if (resumeItems) {
                            Box(
                                Modifier.align(Alignment.Center)
                                    .size(width = 78.dp, height = 56.dp)
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(Brush.horizontalGradient(listOf(Color(0xFFFFA66B), Color(0xFFFF548F), Color(0xFFD43DB4))))
                                    .border(1.dp, Color.White.copy(alpha = .58f), RoundedCornerShape(28.dp))
                                    .clickable { onPlay(item) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("▶", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                            }
                            LinearProgressIndicator(
                                progress = { itemProgress },
                                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(5.dp),
                                color = TvCoral,
                                trackColor = Color(0xAAFFFFFF)
                            )
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    val seriesTitle = item.seriesName?.takeIf { resumeItems && item.type.equals("Episode", ignoreCase = true) && it.isNotBlank() }
                    Text(
                        seriesTitle ?: item.name,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (seriesTitle != null) {
                        Text(item.name, color = Color(0xFFE3D9EF), fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val subline = if (resumeItems && item.runTimeTicks != null) {
                        val total = item.runTimeTicks ?: 0L
                        val position = item.userData?.positionTicks ?: 0L
                        val left = if (total > 0L) (((total - position).coerceAtLeast(0L)) / 10_000_000L / 60L).toInt() else 0
                        if (left > 0) "$left min left" else item.type
                    } else item.year?.toString() ?: item.type
                    Text(
                        subline,
                        color = Color(0xFFBEB8CB),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TvHeaderAction(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Text(
        label,
        color = if (focused) Color.White else TvMuted,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(22.dp))
            .background(if (focused) Color(0x66FF4F91) else Color.Transparent)
            .border(1.dp, if (focused) Color(0x99FF8EBB) else Color(0x557D748C), RoundedCornerShape(22.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 18.dp, vertical = 10.dp)
    )
}

@Composable
private fun TvHeroButton(label: String, secondary: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Text(
        label,
        color = if (secondary) Color.White else Color(0xFF200D18),
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier.clip(RoundedCornerShape(28.dp))
            .then(
                if (secondary) Modifier.background(Color(0xAA171326))
                else Modifier.background(Brush.horizontalGradient(listOf(Color(0xFFFF875A), Color(0xFFFF3D7B))))
            )
            .background(if (focused) Color(0x66FF4F91) else Color.Transparent)
            .border(1.dp, if (focused) Color(0x99FF8EBB) else if (secondary) Color(0x887E7891) else Color.Transparent,
                RoundedCornerShape(28.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 25.dp, vertical = 13.dp)
    )
}



@Composable
private fun TvSolarSystemHero(
    featured: Item?,
    orbitItems: List<Item>,
    onSelect: (Item) -> Unit,
    onPlay: (Item) -> Unit,
    onOpen: (Item) -> Unit
) {
    val planetNames = listOf("Mercury", "Venus", "Earth", "Mars", "Jupiter", "Saturn", "Uranus", "Neptune")
    val planetSizes = listOf(40.dp, 52.dp, 64.dp, 48.dp, 88.dp, 78.dp, 66.dp, 64.dp)
    // Keep orbital phase accumulated between revolutions to avoid snapping.
    val orbitRotation = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            orbitRotation.animateTo(
                targetValue = orbitRotation.value + 360f,
                animationSpec = tween(52000, easing = LinearEasing)
            )
        }
    }
    val rotation = orbitRotation.value
    BoxWithConstraints(Modifier.fillMaxWidth().height(570.dp).padding(horizontal = 24.dp)) {
        val w = maxWidth
        val orbitRadius = minOf(w.value * .34f, 218f)
        val orbitCenterX = w.value * .70f
        val orbitCenterY = 275f
        val centerSize = 326.dp
        val centerX = (orbitCenterX - centerSize.value / 2f).dp
        val centerY = (orbitCenterY - centerSize.value / 2f).dp
        Canvas(Modifier.fillMaxSize()) {
            val cx = orbitCenterX.dp.toPx()
            val cy = orbitCenterY.dp.toPx()
            val maxRadius = orbitRadius.dp.toPx()
            for (i in 0 until 8) {
                drawCircle(
                    Color(0xFFFF9BBD).copy(alpha = .17f + i * .012f),
                    maxRadius * (.30f + i * .10f),
                    androidx.compose.ui.geometry.Offset(cx, cy),
                    style = Stroke(width = if (i == 7) 1.35.dp.toPx() else .9.dp.toPx())
                )
            }
            val sun = androidx.compose.ui.geometry.Offset(cx, cy)
            drawCircle(Brush.radialGradient(
                0f to Color(0xFFFFD18A).copy(alpha = .30f),
                .30f to Color(0xFFFF8C70).copy(alpha = .20f),
                .62f to Color(0xFFDB55C8).copy(alpha = .10f),
                1f to Color.Transparent,
                center = sun, radius = maxRadius * .74f
            ), maxRadius * .74f, sun)
            for (i in 0 until 5) {
                val angle = Math.toRadians((rotation * (if (i % 2 == 0) 1f else -.72f) + i * 73f).toDouble())
                val r = maxRadius * (.48f + i * .105f)
                drawCircle(Color(0xFFFFB6D0).copy(alpha = .75f), 2.dp.toPx(),
                    androidx.compose.ui.geometry.Offset(cx + kotlin.math.cos(angle).toFloat() * r,
                        cy + kotlin.math.sin(angle).toFloat() * r))
            }
        }
        val randomOrbitItems = remember(orbitItems, featured?.id) {
            orbitItems.filter { it.id != featured?.id }.shuffled().take(8)
        }
        planetNames.forEachIndexed { index, name ->
            val size = planetSizes[index]
            val item = randomOrbitItems.getOrNull(index)
            val orbit = .30f + index * .10f
            val phase = Math.toRadians((index * 47f + rotation * (1.12f - index * .105f)).toDouble())
            val radius = orbitRadius * orbit
            val px = (orbitCenterX + kotlin.math.cos(phase).toFloat() * radius)
                .coerceIn(size.value / 2f + 2f, w.value - size.value / 2f - 2f)
            val py = (orbitCenterY + kotlin.math.sin(phase).toFloat() * radius)
                .coerceIn(24f + size.value / 2f, 535f - size.value / 2f)
            var focused by remember { mutableStateOf(false) }
            Box(Modifier.offset(x = (px - size.value / 2f).dp, y = (py - size.value / 2f).dp)
                .size(size + if (name == "Saturn") 24.dp else 0.dp)
                .onFocusChanged { focused = it.isFocused }
                .clickable { item?.let { onSelect(it); onOpen(it) } }
                .focusable().drawBehind {
                    if (focused) drawCircle(Color(0x66FF4F91), minOf(this.size.width, this.size.height) * .62f)
                }) {
                if (item != null) {
                    Box(Modifier.size(size).clip(CircleShape).background(Color(0xFF171126))) {
                        AsyncImage(model = Api.poster(item), contentDescription = item.name,
                            modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                        Box(Modifier.fillMaxSize().drawBehind {
                            drawCircle(Color(0xCCFF8EBB).copy(alpha = if (focused) .75f else .16f),
                                size.toPx() * .48f, style = Stroke(width = if (focused) 2.2.dp.toPx() else 1.2.dp.toPx()))
                        })
                    }
                }
            }
        }
        if (featured != null) {
            // Bold cinematic core with a wide pink-violet bloom and luminous segmented orbit.
            Box(Modifier.offset(x = centerX - 108.dp, y = centerY - 108.dp).size(centerSize + 216.dp)
                .drawBehind {
                    val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                    val r = minOf(size.width, size.height) * .5f
                    drawCircle(Brush.radialGradient(
                        0f to Color(0xFFFFE6A6).copy(alpha = .66f),
                        .22f to Color(0xFFFF7198).copy(alpha = .52f),
                        .48f to Color(0xFFFF3E9D).copy(alpha = .34f),
                        .74f to Color(0xFF8D42FF).copy(alpha = .22f),
                        1f to Color.Transparent, center = c, radius = r
                    ), r, c)
                    drawCircle(Color(0xFFFF58A5).copy(alpha = .40f), r * .70f, c,
                        style = Stroke(width = 10.dp.toPx()))
                    drawCircle(Color(0xFFFFB1D0).copy(alpha = .72f), r * .60f, c,
                        style = Stroke(width = 2.dp.toPx()))
                    drawArc(Brush.sweepGradient(listOf(Color(0xFFFFD58A), Color(0xFFFF4D9D), Color(0xFFB65CFF), Color(0xFFFFD58A))),
                        205f, 116f, false,
                        androidx.compose.ui.geometry.Offset(c.x-r*.69f,c.y-r*.69f),
                        androidx.compose.ui.geometry.Size(r*1.38f,r*1.38f),
                        style = Stroke(width = 6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    drawArc(Color.White.copy(alpha = .92f), 20f, 32f, false,
                        androidx.compose.ui.geometry.Offset(c.x-r*.76f,c.y-r*.76f),
                        androidx.compose.ui.geometry.Size(r*1.52f,r*1.52f),
                        style = Stroke(width = 2.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                })
            var centerFocused by remember { mutableStateOf(false) }
            Box(Modifier.offset(x = centerX, y = centerY).size(centerSize)
                .drawBehind {
                    val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension * .5f
                    drawCircle(Color(0xFFFF4F9A), r, c, style = Stroke(width = 5.dp.toPx()))
                    drawCircle(Color(0xFFFFD9EA), r - 3.dp.toPx(), c, style = Stroke(width = 2.dp.toPx()))
                    drawCircle(Color.White.copy(alpha = .72f), r - 6.dp.toPx(), c, style = Stroke(width = .8.dp.toPx()))
                }
                .padding(7.dp)
                .clip(CircleShape)
                .onFocusChanged { centerFocused = it.isFocused }
                .background(if (centerFocused) Color(0x66FF4F91) else Color.Transparent, CircleShape)
                .clickable { onOpen(featured) }.focusable()) {
                AsyncImage(model = Api.homeCenterImage(featured), contentDescription = featured.name,
                    modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.FillBounds)
                Box(Modifier.fillMaxSize().drawBehind {
                    val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension * .5f
                    drawCircle(Color.White.copy(alpha = .11f), r - 1.dp.toPx(), c,
                        style = Stroke(width = 1.dp.toPx()))
                    drawArc(Color.White.copy(alpha = .46f), 205f, 130f, false,
                        style = Stroke(width = 2.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
                        topLeft = androidx.compose.ui.geometry.Offset(size.width * .10f, size.height * .10f),
                        size = androidx.compose.ui.geometry.Size(size.width * .80f, size.height * .80f))
                    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .12f),
                        Color.Transparent, Color(0xFF10091D).copy(alpha = .30f))))
                })
            }
            Box(Modifier.offset(x = 20.dp, y = 414.dp)
                .size(width = 190.dp, height = 80.dp)
                .drawBehind {
                    val glowCenter = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                    drawCircle(Brush.radialGradient(
                        listOf(Color(0xFF9B4DFF).copy(alpha = .62f), Color(0xFF7137D8).copy(alpha = .30f), Color.Transparent),
                        glowCenter, size.maxDimension * .52f
                    ), size.maxDimension * .52f, glowCenter)
                }, contentAlignment = Alignment.Center) {
                var playFocused by remember { mutableStateOf(false) }
            Box(Modifier.width(168.dp).height(48.dp).clip(RoundedCornerShape(26.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFFA66B), Color(0xFFFF548F), Color(0xFFD43DB4))))
                    .background(if (playFocused) Color(0x66FF4F91) else Color.Transparent)
                    .border(1.dp, if (playFocused) Color(0xCCFF8EBB) else Color.White.copy(alpha = .35f), RoundedCornerShape(26.dp))
                    .onFocusChanged { playFocused = it.isFocused }
                    .clickable { onPlay(featured) }.focusable(),
                    contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("▶", color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.Black)
                        Text("Play Now", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            Column(
                Modifier.offset(x = 22.dp, y = 120.dp)
                    .width((w * .34f).coerceAtLeast(220.dp))
                    .height(250.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start
            ) {
                Text("FEATURED FOR YOU", color = TvCoral, fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                Spacer(Modifier.height(14.dp))
                Text(featured.name, color = Color.White, fontSize = 31.sp, lineHeight = 37.sp,
                    fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                Text(featured.overview?.takeIf { it.isNotBlank() }
                    ?: "A new story is waiting to be discovered.",
                    color = Color(0xFFE7DFEF), fontSize = 16.sp, lineHeight = 23.sp,
                    fontWeight = FontWeight.Medium, maxLines = 5, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

