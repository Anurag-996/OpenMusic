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
 * Curated list of dedicated musical genres and stylistic traditions.
 * Kept strictly distinct from moods and moments.
 */
val curatedGenreCategories = listOf(
    MoodGenreItem("Pop", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX3Yyc1Z5ckVqNjlN"),
    MoodGenreItem("Hip-Hop", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX3h1SDRiMEtSMmNr"),
    MoodGenreItem("Rock", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX21yN0Y4UWp4bUdv"),
    MoodGenreItem("Indie", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX3VId3U3c2xXMVk4"),
    MoodGenreItem("Electronic", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX2JpRWNqZ3RDbWtr"),
    MoodGenreItem("R&B", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX1l1QmlnYW9EaWNz"),
    MoodGenreItem("Bollywood", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX3VOQWxsblVZTFNE"),
    MoodGenreItem("Latin", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX2xhdGluX2NhdGVnb3J5"),
    MoodGenreItem("Classical", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX2NsYXNzaWNhbF9jYXRlZ29yeQ"),
    MoodGenreItem("Metal", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX21ldGFsX2NhdGVnb3J5"),
    MoodGenreItem("Jazz", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX2phenpfY2F0ZWdvcnk"),
    MoodGenreItem("Dance", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX2RhbmNlX2NhdGVnb3J5")
)

/**
 * Dedicated genre and style category grid in the OpenMusic design language.
 *
 * @param onCategoryClick Invoked when a genre is clicked.
 * @param onBackClick Invoked when the back button is tapped.
 * @param modifier Composable modifier.
 */
@Composable
fun GenresScreen(
    onCategoryClick: (title: String, params: String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val genres = remember { curatedGenreCategories }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OpenMusicTheme.colors.background,
        topBar = {
            DetailTopBar(
                kind = "Genres & Styles",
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
                key = "genres_intro",
                contentType = "genres_intro",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, bottom = 6.dp)
                ) {
                    Text(
                        text = "Explore music across genres, scenes, and cultures.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = OpenMusicTheme.colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${genres.size} collections",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            letterSpacing = 0.3.sp
                        ),
                        color = OpenMusicTheme.colors.textMuted
                    )
                }
            }

            items(
                items = genres,
                key = { "genre_${it.title}" },
                contentType = { "genre_card" }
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
