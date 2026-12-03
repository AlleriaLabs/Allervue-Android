package com.allerix.app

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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    resume: List<Item>,
    onSelect: (Item) -> Unit,
    onPlay: (Item) -> Unit,
    onOpen: (Item) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit
) {
    val hero = resume.firstOrNull() ?: selected ?: featured ?: candidates.firstOrNull()
    val picks = remember(candidates, resume, hero) {
        candidates.filterNot { item -> item.id == hero?.id || resume.any { it.id == item.id } }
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
            Spacer(Modifier.width(14.dp))
            TvHeaderAction("Profile", onSettings)
        }

        // Ten-foot solar-system hero: large center feature with eight
        // remote-focusable content planets arranged in stable orbital lanes.
        TvSolarSystemHero(
            featured = selected ?: featured ?: hero,
            orbitItems = picks,
            onSelect = onSelect,
            onPlay = onPlay,
            onOpen = onOpen
        )

        if (resume.isNotEmpty()) {
            TvHomeShelf(
                title = "Continue watching",
                items = resume,
                resumeItems = true,
                onFocusItem = onSelect,
                onOpen = onOpen,
                onPlay = onPlay
            )
        }

        if (picks.isNotEmpty()) {
            TvHomeShelf(
                title = "Picks for tonight",
                items = picks,
                resumeItems = false,
                onFocusItem = onSelect,
                onOpen = onOpen,
                onPlay = onPlay
            )
        }

        if (resume.isEmpty() && picks.isEmpty()) {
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
                        .then(
                            if (focused) Modifier.border(3.dp, Color.White, RoundedCornerShape(15.dp))
                            else Modifier
                        )
                        .clip(RoundedCornerShape(15.dp))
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
                            LinearProgressIndicator(
                                progress = { itemProgress },
                                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(5.dp),
                                color = TvCoral,
                                trackColor = Color(0xAAFFFFFF)
                            )
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        item.name,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
            .background(if (focused) Color(0x553A3049) else Color.Transparent)
            .border(if (focused) 2.dp else 1.dp, if (focused) TvCoral else Color(0x557D748C), RoundedCornerShape(22.dp))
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
            .border(
                if (focused) 3.dp else 1.dp,
                if (focused) Color.White else if (secondary) Color(0x887E7891) else Color.Transparent,
                RoundedCornerShape(28.dp)
            )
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
    val planetNames = listOf("MERCURY", "VENUS", "EARTH", "MARS", "JUPITER", "SATURN", "URANUS", "NEPTUNE")
    val planetSizes = listOf(54.dp, 64.dp, 70.dp, 60.dp, 92.dp, 84.dp, 74.dp, 72.dp)
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(390.dp).padding(horizontal = 26.dp)
    ) {
        val w = maxWidth
        val h = maxHeight
        val cx = w * .5f
        val cy = h * .51f
        val centerSize = 190.dp
        Canvas(Modifier.fillMaxSize()) {
            val center = androidx.compose.ui.geometry.Offset(cx.toPx(), cy.toPx())
            val rx = size.width * .47f
            val ry = size.height * .43f
            for (i in 0 until 8) {
                val fraction = .48f + i * .065f
                drawOval(
                    color = Color(0xFFFF8BAE).copy(alpha = .23f - i * .012f),
                    topLeft = androidx.compose.ui.geometry.Offset(
                        center.x - rx * fraction,
                        center.y - ry * fraction
                    ),
                    size = androidx.compose.ui.geometry.Size(rx * fraction * 2f, ry * fraction * 2f),
                    style = Stroke(width = if (i == 7) 1.8.dp.toPx() else 1.dp.toPx())
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFFF8A68).copy(alpha = .24f), Color(0xFF9C67E8).copy(alpha = .08f), Color.Transparent),
                    center, rx * .42f
                ),
                radius = rx * .42f,
                center = center
            )
        }
        orbitItems.take(8).forEachIndexed { index, item ->
            val angle = Math.toRadians((-90.0 + index * 45.0).toDouble())
            val fraction = .48f + index * .065f
            val xRadius = (w * .47f) * fraction
            val yRadius = (h * .43f) * fraction
            val size = planetSizes[index]
            val x = (cx + xRadius * kotlin.math.cos(angle).toFloat() - size / 2)
                .coerceIn(0.dp, (w - size).coerceAtLeast(0.dp))
            val y = (cy + yRadius * kotlin.math.sin(angle).toFloat() - (size + 25.dp) / 2)
                .coerceIn(0.dp, (h - size - 25.dp).coerceAtLeast(0.dp))
            Column(
                Modifier.offset(x = x, y = y).width(size + 8.dp)
                    .onFocusChanged { }
                    .clickable { onSelect(item); onOpen(item) }
                    .focusable(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.size(size).clip(CircleShape)
                        .border(2.dp, if (index == 4) Color(0xFFFFB36B) else Color(0xFFB58BFF), CircleShape)
                        .background(Color(0xFF211A34))
                ) {
                    AsyncImage(
                        model = Api.orbitPoster(item),
                        contentDescription = "${planetNames[index]}: ${item.name}",
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                }
                Text(
                    planetNames[index],
                    color = Color(0xFFE5DDF0),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
        if (featured != null) {
            Column(
                Modifier.offset(x = cx - centerSize / 2, y = cy - centerSize / 2)
                    .width(centerSize).clip(CircleShape)
                    .border(3.dp, Color(0xFFFFA66E), CircleShape)
                    .background(Color(0xFF171126))
                    .clickable { onOpen(featured) }
                    .focusable(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.size(centerSize).clip(CircleShape)) {
                    AsyncImage(
                        model = Api.homeCenterImage(featured),
                        contentDescription = featured.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD100B1D)))
                    ))
                    Column(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            featured.name,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "FEATURED",
                            color = Color(0xFFFFB3C8),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp
                        )
                    }
                }
            }
            TvHeroButton("▶  Play now", modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)) { onPlay(featured) }
        }
    }
}
