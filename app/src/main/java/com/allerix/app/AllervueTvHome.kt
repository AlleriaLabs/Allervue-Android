package com.allerix.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

private val TvCoral = Color(0xFFFF668A)
private val TvCyan = Color(0xFF52D8D1)
private val TvNight = Color(0xFF090D1B)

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
    val hero = selected ?: featured ?: candidates.firstOrNull()
    val initialFocusRequester = remember { FocusRequester() }

    // Give a TV remote a deterministic starting point instead of requiring a touch input.
    LaunchedEffect(Unit) {
        initialFocusRequester.requestFocus()
    }
    val visible = candidates.filter { item ->
        when (category) {
            "Movies" -> item.type == "Movie"
            "Series", "Anime" -> item.type == "Series" || item.type == "Episode"
            else -> true
        }
    }.filterNot { it.id == hero?.id }.take(12)

    BoxWithConstraints(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(Color(0xFF20203B), Color(0xFF11172C), TvNight))
        )
    ) {
        val wide = maxWidth
        // Cinematic ambient artwork fills the right side without obscuring the controls.
        if (hero != null) {
            AsyncImage(
                model = Api.poster(hero),
                contentDescription = null,
                modifier = Modifier.fillMaxHeight().fillMaxWidth(.66f)
                    .align(Alignment.CenterEnd),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                alpha = .25f
            )
        }
        Box(Modifier.fillMaxSize().background(
            Brush.horizontalGradient(
                listOf(Color(0xFF111426), Color(0xEE111426), Color(0x66111629), Color(0x22111629))
            )
        ))
        Column(
            Modifier.fillMaxSize().padding(start = 38.dp, end = 44.dp, top = 28.dp, bottom = 24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ALLERVUE", color = Color.White, fontSize = 21.sp,
                    fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Spacer(Modifier.width(34.dp))
                categories.forEachIndexed { index, label ->
                    TvCategoryPill(
                        label = label,
                        selected = category == label,
                        focusRequester = if (index == 0) initialFocusRequester else null
                    ) { category = label }
                    Spacer(Modifier.width(9.dp))
                }
                Spacer(Modifier.weight(1f))
                TvAction("Search", onSearch)
                Spacer(Modifier.width(10.dp))
                TvAction("Settings", onSettings)
            }
            Spacer(Modifier.weight(.20f))
            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(.92f).padding(end = 26.dp)) {
                    Text("FEATURED FOR YOU", color = TvCyan, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 2.3.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(hero?.name ?: "Your next story awaits",
                        color = Color.White, fontSize = 38.sp, lineHeight = 44.sp,
                        fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(12.dp))
                    Text(listOfNotNull(hero?.type, hero?.year?.toString(), hero?.officialRating)
                        .joinToString("  •  "), color = Color(0xFFD4D1E0), fontSize = 15.sp)
                    Spacer(Modifier.height(13.dp))
                    Text(hero?.overview?.takeIf { it.isNotBlank() }
                        ?: "Discover something worth watching from your Jellyfin library.",
                        color = Color(0xFFD0CDDA), fontSize = 15.sp, lineHeight = 22.sp,
                        maxLines = 4, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(22.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TvPrimaryButton("▶  PLAY NOW") { hero?.let(onPlay) }
                        Spacer(Modifier.width(12.dp))
                        TvSecondaryButton("+  MY LIST") { hero?.let(onOpen) }
                    }
                }
                Column(Modifier.weight(1.08f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("DISCOVER", color = Color.White.copy(alpha = .65f),
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Spacer(Modifier.height(14.dp))
                    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                        val center = androidx.compose.ui.geometry.Offset(
                            constraints.maxWidth / 2f, constraints.maxHeight / 2f
                        )
                        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                            drawCircle(Color.White.copy(alpha = .12f), size.minDimension * .30f, center,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                            drawCircle(Color.White.copy(alpha = .08f), size.minDimension * .46f, center,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                        }
                        if (hero != null) {
                            TvOrbitItem(hero, true, Modifier.align(Alignment.Center)) { onOpen(hero) }
                        }
                        val positions = listOf(
                            Alignment.TopStart, Alignment.TopCenter, Alignment.TopEnd,
                            Alignment.CenterStart, Alignment.CenterEnd,
                            Alignment.BottomStart, Alignment.BottomCenter, Alignment.BottomEnd
                        )
                        visible.take(8).forEachIndexed { index, item ->
                            TvOrbitItem(item, false,
                                Modifier.align(positions[index]).padding(5.dp)) { onSelect(item) }
                        }
                    }
                    Text("Select a title to explore", color = Color(0xFFB9B5C9),
                        fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            if (resume.isNotEmpty()) {
                Text("CONTINUE WATCHING", color = Color.White, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
                Spacer(Modifier.height(9.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(resume.take(7), key = { it.id }) { item ->
                        var focused by remember { mutableStateOf(false) }
                        Row(
                            Modifier.width(210.dp).clip(RoundedCornerShape(12.dp))
                                .background(Color(0xAA24243A))
                                .border(if (focused) 2.dp else 1.dp,
                                    if (focused) TvCoral else Color(0x335F6680), RoundedCornerShape(12.dp))
                                .onFocusChanged { focused = it.isFocused }
                                .clickable { onPlay(item) }.focusable().padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(Api.poster(item), null,
                                Modifier.size(54.dp, 64.dp).clip(RoundedCornerShape(7.dp)),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                            Text(item.name, color = Color.White, fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 2,
                                modifier = Modifier.padding(start = 9.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(5.dp))
            Text("↑ ↓ ← →  NAVIGATE     OK  SELECT     BACK  RETURN     MENU  OPTIONS",
                color = Color(0xFF9998AE), fontSize = 10.sp, letterSpacing = 1.sp)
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
    Box(Modifier.clip(RoundedCornerShape(30.dp))
        .background(if (selected) Color(0xFFFF668A) else Color(0x332E3048))
        .border(if (focused) 2.dp else 1.dp,
            if (focused) Color.White else Color(0x446E718D), RoundedCornerShape(30.dp))
        .onFocusChanged { focused = it.isFocused }.clickable(onClick = onClick)
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .focusable()
        .padding(horizontal = 15.dp, vertical = 8.dp)) {
        Text(label, color = if (selected) Color(0xFF230F1D) else Color.White,
            fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TvAction(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Text(label, color = Color.White, fontSize = 13.sp,
        modifier = Modifier.clip(RoundedCornerShape(9.dp))
            .background(if (focused) Color(0x44FF668A) else Color(0x222D3048))
            .onFocusChanged { focused = it.isFocused }.clickable(onClick = onClick).focusable()
            .padding(horizontal = 14.dp, vertical = 10.dp))
}

@Composable
private fun TvPrimaryButton(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Text(label, color = Color(0xFF210D19), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.clip(RoundedCornerShape(10.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFFFF8A65), TvCoral)))
            .border(if (focused) 3.dp else 1.dp, Color(0xFFFFD2D9), RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }.clickable(onClick = onClick).focusable()
            .padding(horizontal = 22.dp, vertical = 14.dp))
}

@Composable
private fun TvSecondaryButton(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(10.dp))
            .background(Color(0xAA292A43))
            .border(if (focused) 3.dp else 1.dp,
                if (focused) TvCoral else Color(0x667E7895), RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }.clickable(onClick = onClick).focusable()
            .padding(horizontal = 22.dp, vertical = 14.dp))
}

@Composable
private fun TvOrbitItem(item: Item, center: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val size = if (center) 126.dp else 72.dp
    Box(modifier.size(size).drawBehind {
        if (center || focused) drawCircle(
            Brush.radialGradient(listOf(TvCoral.copy(alpha = .62f), Color.Transparent)),
            radius = this.size.minDimension * .72f
        )
    }.clip(CircleShape)
        .border(if (focused || center) 3.dp else 1.dp,
            if (focused || center) TvCoral else Color(0x8898A1BD), CircleShape)
        .onFocusChanged { focused = it.isFocused }
        .clickable(onClick = onClick).focusable()
    ) {
        AsyncImage(Api.poster(item), item.name, Modifier.fillMaxSize().clip(CircleShape),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        if (center) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .background(Color(0xAA141426)).padding(vertical = 4.dp),
            contentAlignment = Alignment.Center) {
            Text("FEATURED", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
    }
}
