package com.openmusic.app.ui.screen.home

import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.HomeChip
import com.openmusic.app.domain.model.HomeSection
import com.openmusic.app.domain.model.MoodGenreItem
import com.openmusic.app.domain.model.Song
import kotlinx.serialization.Serializable

internal val defaultFallbackChips = listOf(
    HomeChip("Podcasts", "ggNCSgQIDBADSgQIDRABSgQICBABSgQIDhABSgQIBxABSgQICRABSgQIAxABSgQIBBABSgQIChABSgQIBhABSgQIBRAB"),
    HomeChip("Relax", "ggNCSgQIDBABSgQICBABSgQIDRABSgQIBxADSgQICRABSgQIDhABSgQIBBABSgQIAxABSgQIChABSgQIBhABSgQIBRAB"),
    HomeChip("Energize", "ggNCSgQIDBABSgQICBABSgQIDRABSgQIBxABSgQICRADSgQIDhABSgQIBBABSgQIAxABSgQIChABSgQIBhABSgQIBRAB"),
    HomeChip("Workout", "ggNCSgQIDBABSgQICBABSgQIDRABSgQIBxABSgQICRABSgQIDhABSgQIBBADSgQIAxABSgQIChABSgQIBhABSgQIBRAB"),
    HomeChip("Focus", "ggNCSgQIDBABSgQICBABSgQIDRABSgQIBxABSgQICRABSgQIDhABSgQIBBABSgQIAxABSgQIChABSgQIBhADSgQIBRAB"),
    HomeChip("Commute", "ggNCSgQIDBABSgQICBABSgQIDRABSgQIBxABSgQICRABSgQIDhABSgQIBBABSgQIAxADSgQIChABSgQIBhABSgQIBRAB"),
    HomeChip("Party", "ggNCSgQIDBABSgQICBABSgQIDRABSgQIBxABSgQICRABSgQIDhADSgQIBBABSgQIAxABSgQIChABSgQIBhABSgQIBRAB"),
    HomeChip("Romance", "ggNCSgQIDBABSgQICBABSgQIDRADSgQIBxABSgQICRABSgQIDhABSgQIBBABSgQIAxABSgQIChABSgQIBhABSgQIBRAB"),
    HomeChip("Feel Good", "ggNCSgQIDBABSgQICBADSgQIDRABSgQIBxABSgQICRABSgQIDhABSgQIBBABSgQIAxABSgQIChABSgQIBhABSgQIBRAB"),
    HomeChip("Sleep", "ggNCSgQIDBABSgQICBABSgQIDRABSgQIBxABSgQICRABSgQIDhABSgQIBBABSgQIAxABSgQIChABSgQIBhABSgQIBRAD")
)

// ── Curated Multi-Genre Pools for Speed Dial & Balanced Mix ──
internal val phonkAnthems = listOf(
    Song(id = "OSbhFr5TzkQ", title = "Close Eyes", artists = listOf(ArtistRef("dvrst", "DVRST")), album = null, durationSeconds = 132, artworkUrl = "https://i.ytimg.com/vi/OSbhFr5TzkQ/hqdefault.jpg"),
    Song(id = "w-sQRS-Lc9k", title = "Murder In My Mind", artists = listOf(ArtistRef("kordhell", "KORDHELL")), album = null, durationSeconds = 145, artworkUrl = "https://i.ytimg.com/vi/w-sQRS-Lc9k/hqdefault.jpg"),
    Song(id = "60ItHLz5WEA", title = "Faded", artists = listOf(ArtistRef("alan_walker", "Alan Walker")), album = null, durationSeconds = 212, artworkUrl = "https://i.ytimg.com/vi/60ItHLz5WEA/hqdefault.jpg")
)

internal val hipHopAnthems = listOf(
    Song(id = "B9synWjqBn8", title = "FE!N", artists = listOf(ArtistRef("travis", "Travis Scott")), album = null, durationSeconds = 192, artworkUrl = "https://i.ytimg.com/vi/B9synWjqBn8/hqdefault.jpg"),
    Song(id = "T6eK-2OQtew", title = "Not Like Us", artists = listOf(ArtistRef("kendrick", "Kendrick Lamar")), album = null, durationSeconds = 274, artworkUrl = "https://i.ytimg.com/vi/T6eK-2OQtew/hqdefault.jpg"),
    Song(id = "ApXoWvfEYVU", title = "Sunflower", artists = listOf(ArtistRef("post_malone", "Post Malone")), album = null, durationSeconds = 158, artworkUrl = "https://i.ytimg.com/vi/ApXoWvfEYVU/hqdefault.jpg")
)

internal val bollywoodAnthems = listOf(
    Song(id = "NJAv_7lHUIU", title = "Kesariya", artists = listOf(ArtistRef("arijit", "Arijit Singh")), album = null, durationSeconds = 268, artworkUrl = "https://i.ytimg.com/vi/NJAv_7lHUIU/hqdefault.jpg"),
    Song(id = "VAdGW7QDJiU", title = "Chaleya", artists = listOf(ArtistRef("anirudh", "Anirudh Ravichander")), album = null, durationSeconds = 200, artworkUrl = "https://i.ytimg.com/vi/VAdGW7QDJiU/hqdefault.jpg"),
    Song(id = "ElZfdU54Cp8", title = "Apna Bana Le", artists = listOf(ArtistRef("arijit", "Arijit Singh")), album = null, durationSeconds = 261, artworkUrl = "https://i.ytimg.com/vi/ElZfdU54Cp8/hqdefault.jpg"),
    Song(id = "NUo8CKI34o4", title = "Tum Hi Ho", artists = listOf(ArtistRef("arijit", "Arijit Singh")), album = null, durationSeconds = 262, artworkUrl = "https://i.ytimg.com/vi/NUo8CKI34o4/hqdefault.jpg"),
    Song(id = "RLzC55ai0eo", title = "Heeriye", artists = listOf(ArtistRef("jasleen", "Jasleen Royal")), album = null, durationSeconds = 194, artworkUrl = "https://i.ytimg.com/vi/RLzC55ai0eo/hqdefault.jpg"),
    Song(id = "gvyUuxdRdR4", title = "Raataan Lambiyan", artists = listOf(ArtistRef("jubin", "Jubin Nautiyal")), album = null, durationSeconds = 230, artworkUrl = "https://i.ytimg.com/vi/gvyUuxdRdR4/hqdefault.jpg")
)

internal val internationalHits = listOf(
    Song(id = "34Na4j8AVgA", title = "Starboy", artists = listOf(ArtistRef("the_weeknd", "The Weeknd")), album = null, durationSeconds = 230, artworkUrl = "https://i.ytimg.com/vi/34Na4j8AVgA/hqdefault.jpg"),
    Song(id = "4NRXx6U8ABQ", title = "Blinding Lights", artists = listOf(ArtistRef("the_weeknd", "The Weeknd")), album = null, durationSeconds = 200, artworkUrl = "https://i.ytimg.com/vi/4NRXx6U8ABQ/hqdefault.jpg"),
    Song(id = "TUVcZfQe-Kw", title = "Levitating", artists = listOf(ArtistRef("dua_lipa", "Dua Lipa")), album = null, durationSeconds = 203, artworkUrl = "https://i.ytimg.com/vi/TUVcZfQe-Kw/hqdefault.jpg"),
    Song(id = "H5v3kku4y6Q", title = "As It Was", artists = listOf(ArtistRef("harry_styles", "Harry Styles")), album = null, durationSeconds = 167, artworkUrl = "https://i.ytimg.com/vi/H5v3kku4y6Q/hqdefault.jpg"),
    Song(id = "G7KNmW9a75Y", title = "Flowers", artists = listOf(ArtistRef("miley_cyrus", "Miley Cyrus")), album = null, durationSeconds = 200, artworkUrl = "https://i.ytimg.com/vi/G7KNmW9a75Y/hqdefault.jpg")
)

internal val punjabiAfrobeats = listOf(
    Song(id = "LK7-_dgAVQE", title = "Tauba Tauba", artists = listOf(ArtistRef("karan_aujla", "Karan Aujla")), album = null, durationSeconds = 205, artworkUrl = "https://i.ytimg.com/vi/LK7-_dgAVQE/hqdefault.jpg"),
    Song(id = "mH_LFkWxpI0", title = "Lover", artists = listOf(ArtistRef("diljit", "Diljit Dosanjh")), album = null, durationSeconds = 188, artworkUrl = "https://i.ytimg.com/vi/mH_LFkWxpI0/hqdefault.jpg"),
    Song(id = "WcIcVapfqXw", title = "Calm Down", artists = listOf(ArtistRef("rema", "Rema")), album = null, durationSeconds = 219, artworkUrl = "https://i.ytimg.com/vi/WcIcVapfqXw/hqdefault.jpg"),
    Song(id = "D-YDEyuDxWU", title = "love nwantiti", artists = listOf(ArtistRef("ckay", "CKay")), album = null, durationSeconds = 146, artworkUrl = "https://i.ytimg.com/vi/D-YDEyuDxWU/hqdefault.jpg"),
    Song(id = "5Eqb_-j3FDA", title = "Pasoori", artists = listOf(ArtistRef("ali_sethi", "Ali Sethi")), album = null, durationSeconds = 224, artworkUrl = "https://i.ytimg.com/vi/5Eqb_-j3FDA/hqdefault.jpg")
)

internal val rockIndieAnthems = listOf(
    Song(id = "bpOSxM0rNPM", title = "Do I Wanna Know?", artists = listOf(ArtistRef("arctic_monkeys", "Arctic Monkeys")), album = null, durationSeconds = 272, artworkUrl = "https://i.ytimg.com/vi/bpOSxM0rNPM/hqdefault.jpg"),
    Song(id = "sFMRqxCexDk", title = "Choo Lo", artists = listOf(ArtistRef("the_local_train", "The Local Train")), album = null, durationSeconds = 233, artworkUrl = "https://i.ytimg.com/vi/sFMRqxCexDk/hqdefault.jpg"),
    Song(id = "VuG7ge_8I2Y", title = "Maan Meri Jaan", artists = listOf(ArtistRef("king", "King")), album = null, durationSeconds = 194, artworkUrl = "https://i.ytimg.com/vi/VuG7ge_8I2Y/hqdefault.jpg"),
    Song(id = "u5CVsCnxyXg", title = "No Surprises", artists = listOf(ArtistRef("radiohead", "Radiohead")), album = null, durationSeconds = 229, artworkUrl = "https://i.ytimg.com/vi/u5CVsCnxyXg/hqdefault.jpg")
)

internal val defaultFallbackSongs = (
    internationalHits + bollywoodAnthems + hipHopAnthems + phonkAnthems + punjabiAfrobeats + rockIndieAnthems
).distinctBy { it.id }

internal val defaultFallbackMoods = listOf(
    MoodGenreItem("Chill", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX1JOQWZFeDByc2Jm"),
    MoodGenreItem("Focus", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX1RCRWZubU9oWEtS"),
    MoodGenreItem("Workout", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX3NfQk11U251TTVn"),
    MoodGenreItem("Feel Good", null, "FEmusic_moods_and_genres_category", "ggMPOg1uXzNVRFBLQWZ3c2Vl"),
    MoodGenreItem("Energize", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX2lRZUZiMnNrQnJW"),
    MoodGenreItem("Commute", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX044Z2o5WERLckpU")
)

internal val defaultFallbackGenres = listOf(
    MoodGenreItem("Pop", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX3Yyc1Z5ckVqNjlN"),
    MoodGenreItem("Hip-Hop", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX3h1SDRiMEtSMmNr"),
    MoodGenreItem("Rock", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX21yN0Y4UWp4bUdv"),
    MoodGenreItem("Indie", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX3VId3U3c2xXMVk4"),
    MoodGenreItem("Electronic", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX2JpRWNqZ3RDbWtr"),
    MoodGenreItem("R&B", null, "FEmusic_moods_and_genres_category", "ggMPOg1uX1l1QmlnYW9EaWNz")
)

/**
 * Quick-access item surfaced in the top Speed Dial grid for 1-tap playback.
 *
 * @property id Unique identifier.
 * @property title Item display title.
 * @property subtitle Secondary subtitle or artist attribution.
 * @property artworkUrl Image URL for artwork.
 * @property song Associated track if this item represents a song.
 * @property isLucky True if this is the dynamic lucky shuffle tile.
 */
data class SpeedDialItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val artworkUrl: String? = null,
    val song: Song? = null,
    val isLucky: Boolean = false
)

/**
 * Dynamic recommendation shelf generated from listening behavior, historical seeds,
 * and related graph queries.
 *
 * @property id Unique shelf identifier.
 * @property title Shelf header title (e.g. "Because You Listened To", "Similar to Coldplay", "Daily Discovery").
 * @property subtitle Contextual description or seed name.
 * @property isSubtitleEmphasized True if subtitle should use brand accent color.
 * @property songs Recommended tracks for this shelf.
 * @property albums Recommended albums for this shelf.
 * @property actionText Optional action button text.
 * @property anchorArtist Artist associated with this shelf (e.g., for "Similar to <Artist>" portraits).
 */
@Serializable
data class RecommendationShelf(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val isSubtitleEmphasized: Boolean = false,
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val actionText: String? = null,
    val anchorArtist: ArtistRef? = null
)

/**
 * Single source of truth for the Home screen feed state.
 *
 * Supports instant local rendering (0ms), progressive personalization,
 * mood & genre exploration, and smooth pull-to-refresh updates.
 *
 * @property chips Mood & moment filter chips shown at the top of the feed.
 * @property selectedChip Currently active filter chip (or null for all).
 * @property moodItems Available mood & moment exploration categories.
 * @property genreItems Available genre & style exploration categories.
 * @property selectedMoodGenre Currently active mood/genre category selection.
 * @property speedDialItems Fast 1-tap access items including Lucky Shuffle and top tracks.
 * @property continueListening Most recently played track for 1-tap quick resumption.
 * @property becauseYouListenedToTitle Track title used as seed for YouTube recommendations.
 * @property becauseYouListenedToSongs Algorithmic recommendations seeded by YouTube Music's recommendation graph.
 * @property quickPicks High-density discovery tracks from catalog or recommendations.
 * @property heavyRotation Tracks played 2+ times, ranked by play count.
 * @property recommendedShelves Personalized algorithmic recommendation shelves.
 * @property catalogSections Rich curated shelves (albums, playlists, themed collections) from catalog.
 * @property isCatalogLoading True if network catalog sections are still loading in background.
 * @property isRecommendationsLoading True if related recommendations are actively fetching.
 * @property isRefreshing True if pull-to-refresh is actively executing.
 * @property errorMessage Error message if initial loading failed completely.
 */
data class HomeFeedState(
    val chips: List<HomeChip> = emptyList(),
    val selectedChip: HomeChip? = null,
    val moodItems: List<MoodGenreItem> = emptyList(),
    val genreItems: List<MoodGenreItem> = emptyList(),
    val selectedMoodGenre: MoodGenreItem? = null,
    val speedDialItems: List<SpeedDialItem> = emptyList(),
    val continueListening: Song? = null,
    val becauseYouListenedToTitle: String? = null,
    val becauseYouListenedToSongs: List<Song> = emptyList(),
    val quickPicks: List<Song> = emptyList(),
    val heavyRotation: List<Song> = emptyList(),
    val recommendedShelves: List<RecommendationShelf> = emptyList(),
    val catalogSections: List<HomeSection> = emptyList(),
    val isCatalogLoading: Boolean = false,
    val isRecommendationsLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val refreshCount: Int = 0,
    val isPersonalized: Boolean = true,
    val errorMessage: String? = null
) {
    /** True if user has any real listening history recorded. */
    val hasHistory: Boolean
        get() = continueListening != null || heavyRotation.isNotEmpty()

    /** True if any content is available to render. */
    val hasAnyContent: Boolean
        get() = hasHistory || speedDialItems.isNotEmpty() || quickPicks.isNotEmpty() || recommendedShelves.isNotEmpty() || catalogSections.isNotEmpty() || moodItems.isNotEmpty() || genreItems.isNotEmpty()
}
