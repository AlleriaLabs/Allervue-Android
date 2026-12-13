package com.allerix.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class RecommendationMood(val label: String, val keywords: Set<String>) {
    SURPRISE("Surprise me", emptySet()),
    FEEL_GOOD("Feel-good", setOf("comedy", "family", "animation", "music", "adventure")),
    ACTION("Action", setOf("action", "adventure", "crime", "war")),
    THRILLER("Thriller", setOf("thriller", "mystery", "crime", "horror")),
    ROMANCE("Romance", setOf("romance", "romantic", "drama", "comedy")),
    MIND_BENDING("Mind-bending", setOf("science fiction", "sci-fi", "mystery", "fantasy", "thriller")),
    EMOTIONAL("Emotional", setOf("drama", "romance", "history", "war", "biography"))
}

object RecommendationMoodStore {
    private const val PREFS = "allervue_recommendations"
    fun load(context: Context, userId: String): RecommendationMood {
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("mood_$userId", RecommendationMood.SURPRISE.name)
        return RecommendationMood.values().firstOrNull { it.name == name }
            ?: RecommendationMood.SURPRISE
    }
    fun save(context: Context, userId: String, mood: RecommendationMood) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("mood_$userId", mood.name).apply()
    }
}

@Composable
fun RecommendationMoodPicker(
    selected: RecommendationMood,
    onSelected: (RecommendationMood) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        RecommendationMood.values().forEach { mood ->
            val active = mood == selected
            Text(
                text = mood.label,
                color = if (active) Color.White else Color(0xFFD8CDE5),
                fontSize = 10.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(18.dp))
                    .background(if (active) Color(0xAAE94F91) else Color(0x551D1830))
                    .border(1.dp, if (active) Color(0xFFFFA3C4) else Color(0x557D718F), RoundedCornerShape(18.dp))
                    .clickable { onSelected(mood) }
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            )
        }
    }
}
