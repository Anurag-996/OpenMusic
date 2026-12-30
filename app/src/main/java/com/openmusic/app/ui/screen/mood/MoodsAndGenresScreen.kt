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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openmusic.app.domain.model.MoodGenreItem
import com.openmusic.app.repository.MusicRepository
import com.openmusic.app.ui.component.MoodGenreCard
import com.openmusic.app.ui.screen.content.DetailTopBar
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.ui.theme.OpenMusicTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Screen displaying Moods & Moments and Genres & Styles grouped into two distinct
 * sections on the same page.
 *
 * @param musicRepository Catalog repository for retrieving dynamic categories.
 * @param onCategoryClick Invoked when a mood/genre category is clicked.
 * @param onBackClick Invoked when the user taps back.
 */
@Composable
fun MoodsAndGenresScreen(
    musicRepository: MusicRepository,
    onCategoryClick: (title: String, params: String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var moods by remember { mutableStateOf(curatedMoodCategories) }
    var genres by remember { mutableStateOf(curatedGenreCategories) }

    val moodKeywords = remember {
        setOf(
            "chill", "focus", "workout", "feel good", "energize", "commute",
            "party", "romance", "sleep", "gaming", "relax", "study", "meditation"
        )
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            musicRepository.getMoodAndGenres()
                .onSuccess { items ->
                    if (items.isNotEmpty()) {
                        val (fetchedMoods, fetchedGenres) = items.partition {
                            it.title.lowercase() in moodKeywords
                        }
                        if (fetchedMoods.isNotEmpty()) moods = fetchedMoods
                        if (fetchedGenres.isNotEmpty()) genres = fetchedGenres
                    }
                }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OpenMusicTheme.colors.background,
        topBar = {
            DetailTopBar(
                kind = "Moods & Genres",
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
                key = "moods_header",
                contentType = "category_header",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                CategoryGroupHeader(
                    title = "Moods & Moments",
                    subtitle = "Music for every feeling, vibe, and activity"
                )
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

            item(
                key = "genres_header",
                contentType = "category_header",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column(modifier = Modifier.padding(top = 18.dp)) {
                    CategoryGroupHeader(
                        title = "Genres & Styles",
                        subtitle = "Discover sounds, genres, and stylistic traditions"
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

@Composable
private fun CategoryGroupHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, bottom = 6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.5.sp,
                lineHeight = 22.sp,
                letterSpacing = (-0.3).sp
            ),
            color = OpenMusicTheme.colors.textPrimary
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = OpenMusicTheme.colors.textSecondary
        )
    }
}
