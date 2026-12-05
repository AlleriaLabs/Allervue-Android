package com.allerix.app

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Local parental policy. Only a salted verifier is stored; the PIN itself is never persisted. */
object ParentalControls {
    private const val PREFS = "allervue_parental"
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hasPin(context: Context): Boolean = !prefs(context).getString("pin_hash", null).isNullOrBlank()

    fun setPin(context: Context, pin: String): Boolean {
        if (pin.length !in 4..8 || pin.any { !it.isDigit() }) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = digest(salt, pin)
        prefs(context).edit()
            .putString("pin_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("pin_hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
        return true
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val p = prefs(context)
        val salt = runCatching { Base64.decode(p.getString("pin_salt", null), Base64.NO_WRAP) }.getOrNull() ?: return false
        val expected = runCatching { Base64.decode(p.getString("pin_hash", null), Base64.NO_WRAP) }.getOrNull() ?: return false
        return MessageDigest.isEqual(expected, digest(salt, pin))
    }

    private fun digest(salt: ByteArray, pin: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(salt + pin.toByteArray(Charsets.UTF_8))

    fun maxRating(context: Context): String = prefs(context).getString("max_rating", "NC-17") ?: "NC-17"
    fun setMaxRating(context: Context, value: String) { prefs(context).edit().putString("max_rating", value).apply() }
    fun kidsMode(context: Context): Boolean = prefs(context).getBoolean("kids_mode", false)
    fun setKidsMode(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("kids_mode", enabled).apply()
        if (enabled) setMaxRating(context, "PG")
    }
    fun categoryEnabled(context: Context, category: String): Boolean =
        prefs(context).getBoolean("allow_$category", true)
    fun setCategoryEnabled(context: Context, category: String, enabled: Boolean) {
        prefs(context).edit().putBoolean("allow_$category", enabled).apply()
    }

    fun isAllowed(context: Context, item: Item): Boolean = isParentalContentAllowed(
        type = item.type,
        officialRating = item.officialRating,
        genres = item.genres,
        tags = item.tags,
        parentId = item.parentId,
        maxRating = maxRating(context),
        kidsMode = kidsMode(context),
        moviesEnabled = categoryEnabled(context, "movies"),
        seriesEnabled = categoryEnabled(context, "series"),
        animeEnabled = categoryEnabled(context, "anime")
    )

    fun filter(context: Context, items: List<Item>): List<Item> = items.filter { isAllowed(context, it) }
}

@Composable
fun ParentalControlsScreen(back: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var hasPin by remember { mutableStateOf(ParentalControls.hasPin(context)) }
    var unlocked by remember { mutableStateOf(!hasPin) }
    var pin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var maxRating by remember { mutableStateOf(ParentalControls.maxRating(context)) }
    var kids by remember { mutableStateOf(ParentalControls.kidsMode(context)) }
    var movies by remember { mutableStateOf(ParentalControls.categoryEnabled(context, "movies")) }
    var series by remember { mutableStateOf(ParentalControls.categoryEnabled(context, "series")) }
    var anime by remember { mutableStateOf(ParentalControls.categoryEnabled(context, "anime")) }

    if (!unlocked) {
        AlertDialog(
            onDismissRequest = back,
            title = { Text("Parental PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter your PIN to manage content restrictions.")
                    OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) }, label = { Text("PIN") },
                        visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    if (error.isNotBlank()) Text(error, color = Color(0xFFFF7D89))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (ParentalControls.verifyPin(context, pin)) { unlocked = true; error = ""; pin = "" }
                    else error = "Incorrect PIN"
                }) { Text("Unlock") }
            },
            dismissButton = { TextButton(onClick = back) { Text("Cancel") } }
        )
    }

    if (unlocked) {
        Column(Modifier.fillMaxSize().background(Color(0xFF0B0A16)).verticalScroll(rememberScrollState()).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.clickable(onClick = back).padding(end = 14.dp))
                Column {
                    Text("Parental Controls", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Manage what can be discovered and played", color = Color(0xFFBEB2C8), fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(22.dp))
            ParentalGroup {
                ParentalSwitch("Kids profile", "Use a child-friendly rating limit and block unrated titles", kids) {
                    kids = it; ParentalControls.setKidsMode(context, it)
                    maxRating = ParentalControls.maxRating(context)
                }
                ParentalDivider()
                Column(Modifier.padding(18.dp)) {
                    Text("Maximum content rating", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    listOf("G", "PG", "PG-13", "R", "NC-17").forEach { rating ->
                        Row(Modifier.fillMaxWidth().clickable {
                            maxRating = rating; ParentalControls.setMaxRating(context, rating)
                        }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = maxRating == rating, onClick = {
                                maxRating = rating; ParentalControls.setMaxRating(context, rating)
                            }, colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFFF6681)))
                            Text(rating, color = Color.White)
                        }
                    }
                }
                ParentalDivider()
                ParentalSwitch("Allow movies", "Show movie titles", movies) {
                    movies = it; ParentalControls.setCategoryEnabled(context, "movies", it)
                }
                ParentalDivider()
                ParentalSwitch("Allow series", "Show TV series and episodes", series) {
                    series = it; ParentalControls.setCategoryEnabled(context, "series", it)
                }
                ParentalDivider()
                ParentalSwitch("Allow anime", "Show anime titles", anime) {
                    anime = it; ParentalControls.setCategoryEnabled(context, "anime", it)
                }
            }
            Spacer(Modifier.height(18.dp))
            ParentalGroup {
                Column(Modifier.padding(18.dp)) {
                    Text(if (hasPin) "Change parental PIN" else "Set parental PIN", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("Use 4–8 digits. The PIN is stored only as a salted hash on this device.", color = Color(0xFFBEB2C8), fontSize = 12.sp,
                        modifier = Modifier.padding(top = 5.dp, bottom = 12.dp))
                    OutlinedTextField(newPin, { newPin = it.filter(Char::isDigit).take(8) },
                        label = { Text("New PIN") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(confirmPin, { confirmPin = it.filter(Char::isDigit).take(8) },
                        label = { Text("Confirm PIN") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    if (error.isNotBlank()) Text(error, color = Color(0xFFFF7D89), modifier = Modifier.padding(top = 6.dp))
                    Button(onClick = {
                        error = when {
                            newPin.length !in 4..8 -> "PIN must contain 4–8 digits."
                            newPin != confirmPin -> "PINs do not match."
                            !ParentalControls.setPin(context, newPin) -> "Couldn't save PIN."
                            else -> ""
                        }
                        if (error.isEmpty()) {
                            hasPin = true; newPin = ""; confirmPin = ""
                        }
                    }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF587B))) {
                        Text(if (hasPin) "Update PIN" else "Save PIN")
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("Restrictions are applied before opening or playing a title, and filtered from the catalog and search results. Unrated titles are hidden in Kids profile mode.",
                color = Color(0xFFBEB2C8), fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun ParentalGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().border(1.dp, Color(0x554F4564), RoundedCornerShape(22.dp))
        .background(Color(0xD91A1530), RoundedCornerShape(22.dp)), content = content)
}

@Composable
private fun ParentalSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color(0xFFBEB2C8), fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFFFF6681)))
    }
}
@Composable private fun ParentalDivider() { Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x334F4564))) }


/** Pure policy evaluator so rating/category behavior can be regression-tested on the CI JVM. */
internal fun isParentalContentAllowed(
    type: String,
    officialRating: String?,
    genres: List<String>?,
    tags: List<String>?,
    parentId: String?,
    maxRating: String,
    kidsMode: Boolean,
    moviesEnabled: Boolean,
    seriesEnabled: Boolean,
    animeEnabled: Boolean
): Boolean {
    if (type !in setOf("Movie", "Series", "Episode", "Season", "Video", "MusicVideo")) return true
    val isAnime = (genres.orEmpty() + tags.orEmpty()).any { it.contains("anime", true) } ||
        parentId?.contains("anime", true) == true
    val categoryAllowed = when {
        isAnime -> animeEnabled
        type in setOf("Series", "Episode", "Season") -> seriesEnabled
        else -> moviesEnabled
    }
    if (!categoryAllowed) return false
    val rating = officialRating?.trim()?.uppercase().orEmpty()
    if (rating.isBlank()) return !kidsMode
    return parentalRatingRank(rating) <= parentalRatingRank(maxRating)
}

internal fun parentalRatingRank(value: String): Int = when (value.uppercase().trim()) {
    "G", "TV-Y", "TV-G", "TV-Y7", "TV-Y7-FV" -> 0
    "PG", "TV-PG" -> 1
    "PG-13", "TV-14" -> 2
    "R", "TV-MA" -> 3
    "NC-17", "X" -> 4
    else -> 4
}
