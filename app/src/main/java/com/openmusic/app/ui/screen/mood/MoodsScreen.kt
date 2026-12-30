package com.openmusic.app.ui.screen.mood

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openmusic.app.domain.model.MoodGenreItem
import com.openmusic.app.ui.component.MoodGenreCard
import com.openmusic.app.ui.screen.content.DetailTopBar
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.ui.theme.OpenMusicTheme

/**
 * Curated list of dedicated mood, moment, and activity categories.
 * Distinct from genres and styles to ensure clean separation.
 */
val curatedMoodCategories = listOf(
    MoodGenreItem("Chill", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX1JOQWZFeDByc2Jm"),
    MoodGenreItem("Focus", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX1RCRWZubU9oWEtS"),
    MoodGenreItem("Workout", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX3NfQk11U251TTVn"),
    MoodGenreItem("Feel Good", null, "FEmusic_moods_and_genres_category", "ggMPOg1uXzNVRFBLQWZ3c2Vl"),
    MoodGenreItem("Energize", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX2lRZUZiMnNrQnJW"),
    MoodGenreItem("Commute", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX044Z2o5WERLckpU"),
    MoodGenreItem("Party", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX2lSOG92T1lTTVRF"),
    MoodGenreItem("Romance", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX3Z4cWc2cUNQOHc5"),
    MoodGenreItem("Sleep", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX3NsZWVwX2NhdGVnb3J5"),
    MoodGenreItem("Gaming", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX2dhbWluZ19jYXRlZ29yeQ")
)

/**
 * Dedicated mood and activity category grid, styled like the OpenMusic
 * library: a 52dp slide-over bar and a two-column tile grid.
 *
 * @param onCategoryClick Invoked when a mood category is clicked.
 * @param onBackClick Invoked when the back button is tapped.
 * @param modifier Composable modifier.
 */
@Composable
fun MoodsScreen(
    onCategoryClick: (title: String, params: String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val moods = remember { curatedMoodCategories }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OpenMusicTheme.colors.background,
        topBar = {
            DetailTopBar(
                kind = "Moods & Moments",
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 10.dp,
                end = 10.dp,
                top = 18.dp,
                bottom = DesignTokens.Layout.dockClearance
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(
                key = "moods_intro",
                contentType = "moods_intro",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, bottom = 6.dp)
                ) {
                    Text(
                        text = "Music curated for every vibe and activity.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = OpenMusicTheme.colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${moods.size} collections",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            letterSpacing = 0.3.sp
                        ),
                        color = OpenMusicTheme.colors.textMuted
                    )
                }
            }

            items(
                items = moods,
                key = { "mood_${it.title}" },
                contentType = { "mood_card" }
            ) { item ->
                MoodGenreCard(
                    item = item,
                    height = 52.dp,
                    onClick = { onCategoryClick(item.title, item.params ?: "") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
