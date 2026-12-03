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
import androidx.compose.ui.draw.drawBehind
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
    val planetNames = listOf("Mercury", "Venus", "Earth", "Mars", "Jupiter", "Saturn", "Uranus", "Neptune")
    val planetX = listOf(.075f, .16f, .255f, .355f, .645f, .745f, .845f, .94f)
    val planetY = listOf(.69f, .57f, .47f, .40f, .38f, .47f, .49f, .58f)
    val planetSizes = listOf(48.dp, 60.dp, 72.dp, 54.dp, 96.dp, 88.dp, 76.dp, 72.dp)
    BoxWithConstraints(Modifier.fillMaxWidth().height(440.dp).padding(horizontal = 24.dp)) {
        val w = maxWidth
        val h = maxHeight
        val centerSize = 236.dp
        val centerX = (w - centerSize) / 2
        val centerY = 64.dp
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width * .5f
            val cy = size.height * .48f
            val rx = size.width * .48f
            val ry = size.height * .43f
            for (i in 0 until 8) {
                val fraction = .48f + i * .075f
                val path = androidx.compose.ui.graphics.Path()
                for (step in 0..160) {
                    val a = step / 160f * (Math.PI * 2.0)
                    val x = cx + kotlin.math.cos(a).toFloat() * rx * fraction
                    val y = cy + kotlin.math.sin(a).toFloat() * ry * fraction
                    if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, Color(0xFFFF9BBD).copy(alpha = .22f + i * .009f),
                    style = Stroke(width = if (i == 0) 1.5.dp.toPx() else 1.dp.toPx()))
            }
            drawCircle(Brush.radialGradient(
                listOf(Color(0xFFFFA45F).copy(alpha = .30f), Color(0xFFFF5C9A).copy(alpha = .10f), Color.Transparent),
                androidx.compose.ui.geometry.Offset(cx, cy), rx * .50f),
                rx * .50f, androidx.compose.ui.geometry.Offset(cx, cy))
        }
        planetNames.forEachIndexed { index, name ->
            val size = planetSizes[index]
            val item = orbitItems.getOrNull(index)
            val x = (w * planetX[index] - size / 2).coerceIn(0.dp, (w - size).coerceAtLeast(0.dp))
            val y = (h * planetY[index] - size / 2).coerceIn(30.dp, (h - size - 25.dp).coerceAtLeast(30.dp))
            var focused by remember { mutableStateOf(false) }
            Column(
                Modifier.offset(x = x, y = y).width(size + 20.dp)
                    .onFocusChanged { focused = it.isFocused }
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        item?.let {
                            onSelect(it)
                            onOpen(it)
                        }
                    }
                    .focusable()
                    .padding(3.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.border(if (focused) 3.dp else 0.dp,
                    if (focused) Color.White else Color.Transparent, CircleShape).padding(2.dp)) {
                    PlanetVisual(name, size, if (focused) .9f else .5f)
                }
                Text(name, color = Color.White, fontSize = 13.sp,
                    fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            }
        }
        if (featured != null) {
            Box(
                Modifier.offset(x = centerX - 22.dp, y = centerY - 22.dp).size(centerSize + 44.dp)
                    .drawBehind {
                        val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                        drawCircle(Brush.radialGradient(
                            listOf(Color(0xFFFFC56D).copy(alpha = .88f), Color(0xFFFF7D61).copy(alpha = .34f),
                                Color(0xFFB34DFF).copy(alpha = .12f), Color.Transparent),
                            c, size.minDimension * .52f), size.minDimension * .52f, c)
                    }
            )
            Column(
                Modifier.offset(x = centerX, y = centerY).size(centerSize)
                    .clip(CircleShape)
                    .background(Brush.sweepGradient(listOf(Color(0xFFFFE18A), Color(0xFFFF865B), Color(0xFFFFD77A))))
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF171126))
                    .clickable { onOpen(featured) }
                    .focusable(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.weight(1f).fillMaxWidth().clip(CircleShape)) {
                    AsyncImage(
                        model = Api.homeCenterImage(featured),
                        contentDescription = featured.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Color(0xDD100817)))))
                    Text(featured.name, Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 12.dp),
                        color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(featured.overview?.takeIf { it.isNotBlank() } ?: "A new story is waiting to be discovered.",
                    Modifier.widthIn(max = 580.dp), color = Color(0xFFE2DCEB), fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                TvHeroButton("▶  Play Now", modifier = Modifier.width(190.dp)) { onPlay(featured) }
            }
        }
    }
}

