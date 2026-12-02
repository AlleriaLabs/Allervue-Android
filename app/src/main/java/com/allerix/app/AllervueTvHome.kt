package com.allerix.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

private val TvCoral = Color(0xFFFF668A)
private val TvNight = Color(0xFF090D1B)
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
    var category by remember { mutableStateOf("All") }
    val categories = listOf("All", "Movies", "Kids", "Anime", "Series")
    var rotatingHero by remember(selected?.id, featured?.id) {
        mutableStateOf(selected ?: featured ?: candidates.firstOrNull())
    }
    val initialFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { initialFocusRequester.requestFocus() }

    val categoryItems = remember(candidates, category) {
        candidates.filter { item ->
            when (category) {
                "Movies" -> item.type.equals("Movie", true)
                "Series" -> item.type.equals("Series", true) || item.type.equals("Episode", true)
                "Anime" -> (item.genres.orEmpty() + item.tags.orEmpty()).any { it.contains("anime", true) }
                "Kids" -> item.officialRating in setOf("G", "TV-Y", "TV-Y7", "TV-G") ||
                    (item.genres.orEmpty() + item.tags.orEmpty()).any { it.contains("kids", true) || it.contains("family", true) }
                else -> true
            }
        }
    }
    // The featured title advances automatically every 8 seconds, using the
    // selected category's real Jellyfin candidates rather than a fixed poster.
    LaunchedEffect(category, categoryItems.map { it.id }) {
        if (categoryItems.isNotEmpty()) {
            if (rotatingHero?.id !in categoryItems.map { it.id }) {
                rotatingHero = categoryItems.first()
            }
            while (true) {
                delay(8_000)
                val pool = categoryItems.filterNot { it.id == rotatingHero?.id }
                if (pool.isNotEmpty()) {
                    rotatingHero = pool.first()
                    onSelect(rotatingHero!!)
                }
            }
        }
    }
    val hero = rotatingHero ?: selected ?: featured ?: categoryItems.firstOrNull()
    val visible = categoryItems.filterNot { it.id == hero?.id }.take(12)

    BoxWithConstraints(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(
                listOf(Color(0xFF35131F), Color(0xFF171124), Color(0xFF10132C), Color(0xFF06252B))
            )
        )
    ) {
        // Warm/cool ambient pools reproduce the cinematic colour balance in the reference.
        Box(Modifier.fillMaxSize().drawBehind {
            drawCircle(Color(0x66FF4D61), radius = size.width * .42f, center = Offset(0f, 0f))
            drawCircle(Color(0x553D2C9B), radius = size.width * .48f, center = Offset(size.width, size.height * .18f))
            drawCircle(Color(0x5530A8A0), radius = size.width * .34f, center = Offset(size.width * .43f, size.height))
        })

        val orbitTransition = rememberInfiniteTransition(label = "tv-orbit")
        val orbitAngle by orbitTransition.animateFloat(
            initialValue = 0f, targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(48_000, easing = LinearEasing)),
            label = "tv-orbit-angle"
        )
        val orbitBobA by orbitTransition.animateFloat(
            initialValue = -12f, targetValue = 12f,
            animationSpec = infiniteRepeatable(tween(3_600, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
            label = "tv-orbit-bob-a"
        )
        val orbitBobB by orbitTransition.animateFloat(
            initialValue = 10f, targetValue = -10f,
            animationSpec = infiniteRepeatable(tween(4_400, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
            label = "tv-orbit-bob-b"
        )
        val orbitBobC by orbitTransition.animateFloat(
            initialValue = -8f, targetValue = 8f,
            animationSpec = infiniteRepeatable(tween(2_900, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
            label = "tv-orbit-bob-c"
        )

        val compactPreview = maxWidth < 900.dp
        val previewCanvasWidth = if (compactPreview) 1280.dp else maxWidth
        val previewCanvasHeight = if (compactPreview) 900.dp else maxHeight

        // On phones/tablets previewing TV mode, keep the 16:9 TV composition
        // at a readable design size and allow users to pan in both directions.
        Row(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
        Column(
            Modifier.width(previewCanvasWidth)
                .verticalScroll(rememberScrollState())
                .height(previewCanvasHeight)
                .padding(start = 30.dp, end = 34.dp, top = 22.dp, bottom = 22.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().height(62.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                categories.forEachIndexed { index, label ->
                    TvCategoryPill(
                        label = label,
                        selected = category == label,
                        focusRequester = if (index == 0) initialFocusRequester else null
                    ) { category = label }
                    Spacer(Modifier.width(12.dp))
                }
                Spacer(Modifier.weight(1f))
                TvSearchButton(onSearch)
            }

            Row(
                Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    Modifier.weight(.88f).fillMaxHeight(.78f).padding(end = 26.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        "NOW FOCUSED",
                        color = Color(0xFFD1C2D1),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.8.sp
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        hero?.name ?: "Your next story awaits",
                        color = Color(0xFFFFF8FF),
                        fontSize = 54.sp,
                        lineHeight = 57.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(15.dp))
                    val runtimeMinutes = ((hero?.runTimeTicks ?: 0L) / 10_000_000L / 60L).toInt()
                    val descriptor = listOfNotNull(
                        hero?.genres?.firstOrNull(),
                        if (runtimeMinutes > 0) "$runtimeMinutes min" else null,
                        hero?.overview?.takeIf { it.isNotBlank() }?.let { it.split(".").firstOrNull()?.take(54) }
                    ).joinToString(" · ")
                    Text(
                        descriptor.ifBlank { hero?.type ?: "Discover something worth watching" },
                        color = Color(0xFFD1CAD8),
                        fontSize = 17.sp,
                        lineHeight = 24.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(22.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TvPrimaryButton("▶  Play") { hero?.let(onPlay) }
                        Spacer(Modifier.width(12.dp))
                        TvSecondaryButton("+ My List") { hero?.let(onOpen) }
                    }
                    Spacer(Modifier.height(19.dp))
                    val nearby = visible.take(3).joinToString(" · ") { it.name }
                    if (nearby.isNotBlank()) {
                        Text(
                            "Nearby: $nearby",
                            color = Color(0xFFBEB8C8),
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                BoxWithConstraints(Modifier.weight(1.48f).fillMaxHeight()) {
                    val center = Offset(constraints.maxWidth / 2f, constraints.maxHeight / 2f)
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(
                            Color.White.copy(alpha = .10f),
                            radius = size.minDimension * .44f,
                            center = center,
                            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 12.dp.toPx())))
                        )
                        drawCircle(
                            Color.White.copy(alpha = .08f),
                            radius = size.minDimension * .31f,
                            center = center,
                            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 10.dp.toPx())))
                        )
                        val dots = listOf(
                            Offset(size.width * .08f, size.height * .48f),
                            Offset(size.width * .39f, size.height * .16f),
                            Offset(size.width * .94f, size.height * .87f),
                            Offset(size.width * .58f, size.height * .96f)
                        )
                        dots.forEachIndexed { index, point ->
                            drawCircle(
                                listOf(Color(0xFF71316D), Color(0xFF49318A), Color(0xFF1F6377), Color(0xFF87313B))[index],
                                radius = if (index == 1) 18.dp.toPx() else 22.dp.toPx(),
                                center = point
                            )
                        }
                    }
                    Text(
                        "LIGHT",
                        color = Color(0xFFBFB7CD),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.5.sp,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp)
                    )
                    Text(
                        "HEAVY",
                        color = Color(0xFFBFB7CD),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.5.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
                    )

                    // Satellites drift around the central artwork with independent
                    // motion, so the discovery system is visibly alive at rest.
                    TvSatellite(visible.getOrNull(0), "Salt Road",
                        Modifier.align(Alignment.TopStart).padding(start = 28.dp, top = 82.dp)
                            .offset(x = (kotlin.math.cos(Math.toRadians(orbitAngle.toDouble())).toFloat() * 16f).dp, y = orbitBobA.dp + (kotlin.math.sin(Math.toRadians(orbitAngle.toDouble())).toFloat() * 9f).dp), onSelect)
                    TvSatellite(visible.getOrNull(1), "Lamplighter",
                        Modifier.align(Alignment.TopEnd).padding(end = 48.dp, top = 74.dp)
                            .offset(x = (kotlin.math.cos(Math.toRadians((orbitAngle + 72f).toDouble())).toFloat() * 14f).dp, y = orbitBobB.dp + (kotlin.math.sin(Math.toRadians((orbitAngle + 72f).toDouble())).toFloat() * 8f).dp), onSelect)
                    TvSatellite(visible.getOrNull(2), "Night Ferry",
                        Modifier.align(Alignment.CenterEnd).padding(end = 0.dp, top = 42.dp)
                            .offset(x = (kotlin.math.cos(Math.toRadians((orbitAngle + 144f).toDouble())).toFloat() * 13f).dp, y = orbitBobC.dp + (kotlin.math.sin(Math.toRadians((orbitAngle + 144f).toDouble())).toFloat() * 10f).dp), onSelect)
                    TvSatellite(visible.getOrNull(3), "Quiet Hours",
                        Modifier.align(Alignment.CenterStart).padding(start = 0.dp, top = 92.dp)
                            .offset(x = (kotlin.math.cos(Math.toRadians((orbitAngle + 216f).toDouble())).toFloat() * 15f).dp, y = (kotlin.math.sin(Math.toRadians((orbitAngle + 216f).toDouble())).toFloat() * 11f).dp), onSelect)
                    TvSatellite(visible.getOrNull(4), "Glass Orchard",
                        Modifier.align(Alignment.BottomStart).padding(start = 230.dp, bottom = 34.dp)
                            .offset(x = (kotlin.math.cos(Math.toRadians((orbitAngle + 288f).toDouble())).toFloat() * 12f).dp, y = (kotlin.math.sin(Math.toRadians((orbitAngle + 288f).toDouble())).toFloat() * 9f).dp), onSelect)

                    TvLighthouseArtwork(
                        item = hero,
                        modifier = Modifier.align(Alignment.Center).size(330.dp),
                        onClick = { hero?.let(onOpen) }
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(start = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("◀  ▲  ▼  ▶", color = Color(0xFFD0CBD9), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("   Drift", color = TvMuted, fontSize = 13.sp)
                Spacer(Modifier.width(24.dp))
                Text("OK", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).border(1.dp, Color(0x667E8196), RoundedCornerShape(6.dp)).padding(horizontal = 12.dp, vertical = 5.dp))
                Text("  Play", color = TvMuted, fontSize = 13.sp)
                Spacer(Modifier.width(22.dp))
                Text("Back", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).border(1.dp, Color(0x667E8196), RoundedCornerShape(6.dp)).padding(horizontal = 12.dp, vertical = 5.dp))
                Text("  Menu", color = TvMuted, fontSize = 13.sp)
            }
        }
        }
    }
}

@Composable
private fun TvCategoryPill(
    label: String,
    selected: Boolean,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier.clip(RoundedCornerShape(30.dp))
            .background(if (selected) Brush.horizontalGradient(listOf(Color(0xFFFF875A), Color(0xFFFF3D7B))) else Brush.horizontalGradient(listOf(Color(0x44302B42), Color(0x44302B42))))
            .border(
                if (focused || selected) 3.dp else 1.dp,
                if (focused || selected) Color.White else Color(0x557C7890),
                RoundedCornerShape(30.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .focusable()
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        androidx.compose.material3.Text(
            label,
            color = if (selected) Color(0xFF200D18) else Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun TvSearchButton(onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier.size(58.dp).clip(CircleShape)
            .background(Color(0x332C2C46))
            .border(if (focused) 3.dp else 1.dp, if (focused) Color.White else Color(0x667F7895), CircleShape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick).focusable(),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.material3.Text("⌕", color = Color.White, fontSize = 33.sp)
    }
}

@Composable
private fun TvPrimaryButton(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    androidx.compose.material3.Text(
        label,
        color = Color(0xFF210D19),
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(40.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFFFF875A), Color(0xFFFF3D7B))))
            .border(if (focused) 5.dp else 2.dp, Color.White, RoundedCornerShape(40.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick).focusable()
            .padding(horizontal = 34.dp, vertical = 17.dp)
    )
}

@Composable
private fun TvSecondaryButton(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    androidx.compose.material3.Text(
        label,
        color = Color.White,
        fontSize = 20.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(40.dp))
            .background(Color(0x55332D49))
            .border(if (focused) 4.dp else 1.dp, if (focused) TvCoral else Color(0x667F7895), RoundedCornerShape(40.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick).focusable()
            .padding(horizontal = 29.dp, vertical = 17.dp)
    )
}

@Composable
private fun TvSatellite(item: Item?, fallbackName: String, modifier: Modifier, onSelect: (Item) -> Unit) {
    if (item == null) return
    Column(modifier.width(150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        var focused by remember { mutableStateOf(false) }
        Box(
            Modifier.size(112.dp).drawBehind {
                if (focused) drawCircle(
                    Brush.radialGradient(listOf(TvCoral.copy(alpha = .55f), Color.Transparent)),
                    radius = size.minDimension * .85f
                )
            }.clip(CircleShape)
                .border(if (focused) 4.dp else 2.dp,
                    if (focused) Color.White else Color(0x998F91B5), CircleShape)
                .onFocusChanged { focused = it.isFocused }
                .clickable { onSelect(item) }.focusable()
        ) {
            AsyncImage(Api.poster(item), item.name, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
        androidx.compose.material3.Text(
            item.name.ifBlank { fallbackName },
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp)
        )
    }
}

@Composable
private fun TvLighthouseArtwork(item: Item?, modifier: Modifier, onClick: () -> Unit) {
    val glowTransition = rememberInfiniteTransition(label = "tv-lighthouse-glow")
    val glow by glowTransition.animateFloat(
        initialValue = .78f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_800), repeatMode = RepeatMode.Reverse),
        label = "tv-lighthouse-pulse"
    )
    Box(
        modifier.drawBehind {
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0x66FF5A8A).copy(alpha = glow), Color.Transparent),
                    radius = size.minDimension * .72f
                ),
                radius = size.minDimension * .72f
            )
        }.clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF44205C), Color(0xFFFF784A), Color(0xFF1A0D2B))))
            .border(6.dp, Brush.sweepGradient(listOf(Color(0xFF52D8D1), Color(0xFFFF875A), Color(0xFFFF3D7B), Color(0xFF7650FF), Color(0xFF52D8D1))), CircleShape)
            .clickable(onClick = onClick).focusable()
    ) {
        if (item != null) {
            AsyncImage(
                model = Api.poster(item),
                contentDescription = item.name,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
            // Subtle dark wash keeps the selected title legible over poster art.
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD100817))))
                    .padding(horizontal = 18.dp, vertical = 22.dp)
            ) {
                Text(
                    item.name,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFFFF4C0), Color(0xFFFFA65E), Color.Transparent)),
                radius = w * .22f,
                center = Offset(w * .67f, h * .34f)
            )
            drawCircle(Color(0xFFFFE8A7), radius = w * .075f, center = Offset(w * .67f, h * .34f))
            val beam = Path().apply {
                moveTo(w * .67f, h * .35f)
                lineTo(w * .08f, h * .58f)
                lineTo(w * .67f, h * .58f)
                close()
            }
            drawPath(beam, Brush.horizontalGradient(listOf(Color(0x88FFE8B1), Color(0x00FFE8B1))))
            drawRect(Color(0xFF170B25), topLeft = Offset(0f, h * .72f), size = androidx.compose.ui.geometry.Size(w, h * .28f))
            val tower = Path().apply {
                moveTo(w * .60f, h * .73f)
                lineTo(w * .64f, h * .43f)
                lineTo(w * .70f, h * .43f)
                lineTo(w * .75f, h * .73f)
                close()
            }
            drawPath(tower, Color(0xFF100817))
            drawRect(Color(0xFF100817), topLeft = Offset(w * .58f, h * .42f), size = androidx.compose.ui.geometry.Size(w * .18f, h * .025f))
        }
    }
}
