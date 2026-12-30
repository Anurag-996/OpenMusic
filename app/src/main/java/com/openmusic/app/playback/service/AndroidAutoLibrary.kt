package com.openmusic.app.playback.service

import android.net.Uri
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaLibraryService.LibraryParams
import com.openmusic.app.R
import com.openmusic.app.data.download.OfflineDownloadManager
import com.openmusic.app.data.history.LikedSongsManager
import com.openmusic.app.data.history.ListeningHistoryManager
import com.openmusic.app.data.settings.AppSettings
import com.openmusic.app.domain.model.Album
import com.openmusic.app.domain.model.Playlist
import com.openmusic.app.domain.model.Song
import com.openmusic.app.playback.PlaybackManager
import com.openmusic.app.repository.MusicRepository
import com.openmusic.app.ui.screen.home.HomeFeedCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure parsed representation of an Android Auto song media ID (`song:<tab>:<songId>`).
 */
internal data class ParsedAutoMediaId(
    val tab: String,
    val songId: String
)

internal fun buildAutoSongMediaId(tab: String, songId: String): String =
    "song:$tab:$songId"

internal fun buildAutoCollectionId(kind: String, browseId: String): String =
    "$kind:$browseId"

internal fun parseAutoMediaId(mediaId: String): ParsedAutoMediaId? {
    if (!mediaId.startsWith("song:")) return null
    val parts = mediaId.split(":", limit = 3)
    if (parts.size != 3 || parts[1].isBlank() || parts[2].isBlank()) return null
    return ParsedAutoMediaId(tab = parts[1], songId = parts[2])
}

internal fun parseAutoCollectionId(mediaId: String): Pair<String, String>? {
    val idx = mediaId.indexOf(':')
    if (idx <= 0 || idx == mediaId.lastIndex) return null
    val kind = mediaId.substring(0, idx)
    if (kind != "album" && kind != "playlist") return null
    val browseId = mediaId.substring(idx + 1)
    if (browseId.isBlank()) return null
    return kind to browseId
}

internal fun <T> paginateAutoItems(items: List<T>, page: Int, pageSize: Int): List<T> {
    if (items.isEmpty() || page < 0 || pageSize <= 0) return emptyList()
    val from = page.toLong() * pageSize.toLong()
    if (from >= items.size.toLong()) return emptyList()
    val to = (from + pageSize.toLong()).coerceAtMost(items.size.toLong())
    return items.subList(from.toInt(), to.toInt())
}

/**
 * Excludes podcast episodes and raw music-video shelves from Android Auto's music
 * "Quick picks" / "Recommended" lists so car screens show real music tracks with
 * crisp square covers instead of news episodes.
 */
internal fun isNonMusicAutoHomeSection(sectionTitle: String): Boolean {
    val lower = sectionTitle.lowercase()
    return "episode" in lower || "podcast" in lower || "music video" in lower || "video chart" in lower
}

/**
 * Returns `true` when [artworkUrl] points to a YouTube video thumbnail (`i.ytimg.com`),
 * which is commonly 16:9 or 4:3 letterboxed rather than a 1:1 album cover.
 */
internal fun isLikelyNonSquareArtworkUrl(artworkUrl: String?): Boolean {
    if (artworkUrl.isNullOrBlank()) return false
    return artworkUrl.contains("i.ytimg.com", ignoreCase = true)
}

/**
 * Computes `[left, top, size]` for a centered square crop of a `width x height` image.
 */
internal fun computeCenterSquareCrop(width: Int, height: Int): IntArray {
    if (width <= 0 || height <= 0) return intArrayOf(0, 0, 0)
    val side = minOf(width, height)
    val left = (width - side) / 2
    val top = (height - side) / 2
    return intArrayOf(left, top, side)
}

/**
 * Grouped snapshot of Android Auto Home shelves (songs, albums, playlists).
 */
private data class AutoHomeSnapshot(
    val savedAtMs: Long,
    val quickPickSongs: List<Song> = emptyList(),
    val recommendedSongs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList()
)

/**
 * Builds and serves the Android Auto browsable library tree (including grouped Home
 * sections and album/playlist artwork grids), search cache, and media-ID-to-queue
 * resolution for [OpenMusicPlaybackService].
 */
internal class AndroidAutoLibrary(
    private val packageName: String,
    private val playbackManager: PlaybackManager,
    private val likedSongsManager: LikedSongsManager,
    private val listeningHistoryManager: ListeningHistoryManager,
    private val musicRepository: MusicRepository,
    private val homeFeedCache: HomeFeedCache,
    private val offlineDownloadManager: OfflineDownloadManager? = null,
    private val appSettings: AppSettings? = null
) {
    companion object {
        const val ROOT_ID = "aa_root"
        const val RECENT_ROOT_ID = "aa_recent_root"
        const val TAB_HOME_ID = "aa_home"
        const val TAB_LIKED_ID = "aa_liked"
        const val TAB_RECENT_ID = "aa_recent"
        const val TAB_QUEUE_ID = "aa_queue"

        private const val TAB_HOME_KEY = "home"
        private const val TAB_LIKED_KEY = "liked"
        private const val TAB_DOWNLOADS_KEY = "downloads"
        private const val TAB_RECENT_KEY = "recent"
        private const val TAB_QUEUE_KEY = "queue"
        private const val TAB_SEARCH_KEY = "search"

        private const val COLLECTION_ALBUM = "album"
        private const val COLLECTION_PLAYLIST = "playlist"

        private const val HOME_MEMORY_TTL_MS = 15 * 60 * 1000L // 15 minutes
        private const val MAX_SEARCH_CACHE_ENTRIES = 100
        private const val MAX_COLLECTION_CACHE_ENTRIES = 30
        private const val MAX_TAB_ITEMS = 100

        private const val MAX_HOME_JUMP_BACK_IN = 3
        private const val MAX_HOME_QUICK_PICKS = 4
        private const val MAX_HOME_RECOMMENDED = 10
        private const val MAX_HOME_ALBUMS = 8
        private const val MAX_HOME_PLAYLISTS = 8

        private const val GROUP_DOWNLOADS = "Downloaded offline"
        private const val GROUP_JUMP_BACK_IN = "Jump back in"
        private const val GROUP_QUICK_PICKS = "Quick picks"
        private const val GROUP_ALBUMS = "Recommended albums"
        private const val GROUP_PLAYLISTS = "Featured playlists"
        private const val GROUP_RECOMMENDED = "Recommended for you"
        private const val GROUP_NOW_PLAYING = "Now playing"
        private const val GROUP_UP_NEXT = "Up next"
        private const val GROUP_PREVIOUSLY = "Previously played"

        // Standard Android Auto content style & explicit badge extras
        private const val EXTRA_CONTENT_STYLE_SUPPORTED = "android.media.browse.CONTENT_STYLE_SUPPORTED"
        private const val EXTRA_CONTENT_STYLE_BROWSABLE = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
        private const val EXTRA_CONTENT_STYLE_PLAYABLE = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
        private const val EXTRA_CONTENT_STYLE_GROUP_TITLE = "android.media.browse.CONTENT_STYLE_GROUP_TITLE_HINT"
        private const val CONTENT_STYLE_LIST_ITEM = 1
        private const val CONTENT_STYLE_GRID_ITEM = 2
        private const val EXTRA_IS_EXPLICIT = "android.media.IS_EXPLICIT"
        private const val EXTRA_EXPLICIT_PRESENT = 1L
    }

    private val searchCache = ConcurrentHashMap<String, Song>()
    private val lastSearchOrder = java.util.Collections.synchronizedList(mutableListOf<Song>())
    private val collectionSongsCache = ConcurrentHashMap<String, List<Song>>()
    private val collectionMetaCache = ConcurrentHashMap<String, MediaItem>()

    @Volatile
    private var cachedHomeSnapshot: AutoHomeSnapshot? = null

    fun buildRootLibraryParams(): LibraryParams =
        buildContentStyleParams(
            browsableStyle = CONTENT_STYLE_LIST_ITEM,
            playableStyle = CONTENT_STYLE_LIST_ITEM
        )

    fun getChildrenLibraryParams(parentId: String): LibraryParams = when (parentId) {
        TAB_HOME_ID -> buildContentStyleParams(
            // Home shows album/playlist folders as square artwork grids and songs as rows.
            browsableStyle = CONTENT_STYLE_GRID_ITEM,
            playableStyle = CONTENT_STYLE_LIST_ITEM
        )
        else -> buildRootLibraryParams()
    }

    private fun buildContentStyleParams(browsableStyle: Int, playableStyle: Int): LibraryParams {
        val extras = Bundle().apply {
            putBoolean(EXTRA_CONTENT_STYLE_SUPPORTED, true)
            putInt(EXTRA_CONTENT_STYLE_BROWSABLE, browsableStyle)
            putInt(EXTRA_CONTENT_STYLE_PLAYABLE, playableStyle)
        }
        return LibraryParams.Builder().setExtras(extras).build()
    }

    fun buildRootItem(isRecent: Boolean = false): MediaItem {
        val id = if (isRecent) RECENT_ROOT_ID else ROOT_ID
        val title = if (isRecent) "Recently played" else "OpenMusic"
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(metadata)
            .build()
    }

    fun getRootTabs(): List<MediaItem> = listOf(
        buildFolderItem(
            id = TAB_HOME_ID,
            title = "Home",
            subtitle = "Quick picks & albums",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
            iconRes = R.drawable.ic_aa_home
        ),
        buildFolderItem(
            id = TAB_LIKED_ID,
            title = "Liked Songs",
            subtitle = countLabel(likedSongsManager.likedFlow.value.size, "song"),
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
            iconRes = R.drawable.ic_aa_favorite_filled
        ),
        buildFolderItem(
            id = TAB_RECENT_ID,
            title = "Recent",
            subtitle = "Recently played",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
            iconRes = R.drawable.ic_aa_history
        ),
        buildFolderItem(
            id = TAB_QUEUE_ID,
            title = "Queue",
            subtitle = countLabel(playbackManager.playbackStatus.value.queue.size, "song"),
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
            iconRes = R.drawable.ic_aa_queue
        )
    )

    suspend fun getChildren(parentId: String, page: Int, pageSize: Int): List<MediaItem> {
        val effectivePageSize = if (pageSize <= 0) MAX_TAB_ITEMS else pageSize
        val all: List<MediaItem> = when (parentId) {
            ROOT_ID -> getRootTabs()
            RECENT_ROOT_ID -> {
                val song = getResumptionSong()
                if (song != null) listOf(buildSongItem(song, TAB_RECENT_KEY)) else emptyList()
            }
            TAB_HOME_ID -> buildGroupedHomeItems()
            TAB_LIKED_ID -> getLikedSongs().map { buildSongItem(it, TAB_LIKED_KEY) }
            TAB_RECENT_ID -> getRecentSongs().map { buildSongItem(it, TAB_RECENT_KEY) }
            TAB_QUEUE_ID -> buildGroupedQueueItems()
            else -> {
                val collection = parseAutoCollectionId(parentId)
                if (collection != null) {
                    val (kind, browseId) = collection
                    val songs = getCollectionSongs(kind, browseId)
                    songs.map { buildSongItem(it, "$kind~$browseId") }
                } else {
                    emptyList()
                }
            }
        }
        return paginateAutoItems(all, page, effectivePageSize)
    }

    suspend fun getItem(mediaId: String): MediaItem? {
        return when (mediaId) {
            ROOT_ID -> buildRootItem(isRecent = false)
            RECENT_ROOT_ID -> buildRootItem(isRecent = true)
            TAB_HOME_ID, TAB_LIKED_ID, TAB_RECENT_ID, TAB_QUEUE_ID ->
                getRootTabs().firstOrNull { it.mediaId == mediaId }
            else -> {
                collectionMetaCache[mediaId]?.let { return it }
                val collection = parseAutoCollectionId(mediaId)
                if (collection != null) {
                    val (kind, browseId) = collection
                    return if (kind == COLLECTION_ALBUM) {
                        getHomeSnapshot().albums.firstOrNull { it.id == browseId }?.let { buildAlbumItem(it) }
                    } else {
                        getHomeSnapshot().playlists.firstOrNull { it.id == browseId }?.let { buildPlaylistItem(it) }
                    }
                }
                val parsed = parseAutoMediaId(mediaId) ?: return null
                val song = findSongByTabAndId(parsed.tab, parsed.songId) ?: return null
                buildSongItem(song, parsed.tab)
            }
        }
    }

    suspend fun searchSongs(query: String): List<Song> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val songs = musicRepository.search(trimmed)
            .getOrDefault(emptyList())
            .distinctBy { it.id }
            .take(MAX_SEARCH_CACHE_ENTRIES)
        if (songs.isNotEmpty()) {
            if (searchCache.size > MAX_SEARCH_CACHE_ENTRIES) {
                searchCache.clear()
            }
            songs.forEach { searchCache[it.id] = it }
            synchronized(lastSearchOrder) {
                lastSearchOrder.clear()
                lastSearchOrder.addAll(songs)
            }
        }
        songs
    }

    fun getCachedSearchResults(page: Int, pageSize: Int): List<MediaItem> {
        val snapshot = synchronized(lastSearchOrder) { lastSearchOrder.toList() }
        val effectivePageSize = if (pageSize <= 0) MAX_TAB_ITEMS else pageSize
        return paginateAutoItems(
            snapshot.map { buildSongItem(it, TAB_SEARCH_KEY) },
            page,
            effectivePageSize
        )
    }

    suspend fun resolveQueueForMediaId(mediaId: String): Pair<List<Song>, Int>? {
        val parsed = parseAutoMediaId(mediaId)
        if (parsed == null) {
            // Allow direct tap-to-play on an album/playlist fallback or raw song ID.
            val collection = parseAutoCollectionId(mediaId)
            if (collection != null) {
                val tracks = getCollectionSongs(collection.first, collection.second)
                return if (tracks.isNotEmpty()) tracks to 0 else null
            }
            val direct = searchCache[mediaId]
                ?: getLikedSongs().firstOrNull { it.id == mediaId }
                ?: getRecentSongs().firstOrNull { it.id == mediaId }
                ?: getQueueSongs().firstOrNull { it.id == mediaId }
                ?: cachedHomeSnapshot?.let { snap ->
                    (snap.quickPickSongs + snap.recommendedSongs).firstOrNull { it.id == mediaId }
                }
            return direct?.let { listOf(it) to 0 }
        }

        val list: List<Song> = when {
            parsed.tab == TAB_LIKED_KEY -> getLikedSongs()
            parsed.tab == TAB_DOWNLOADS_KEY -> getDownloadedSongs()
            parsed.tab == TAB_RECENT_KEY -> getRecentSongs()
            parsed.tab == TAB_HOME_KEY -> {
                val snap = getHomeSnapshot()
                (snap.quickPickSongs + snap.recommendedSongs).distinctBy { it.id }
            }
            parsed.tab == TAB_QUEUE_KEY -> getQueueSongs()
            parsed.tab == TAB_SEARCH_KEY -> synchronized(lastSearchOrder) { lastSearchOrder.toList() }
            parsed.tab.startsWith("$COLLECTION_ALBUM~") ->
                getCollectionSongs(COLLECTION_ALBUM, parsed.tab.removePrefix("$COLLECTION_ALBUM~"))
            parsed.tab.startsWith("$COLLECTION_PLAYLIST~") ->
                getCollectionSongs(COLLECTION_PLAYLIST, parsed.tab.removePrefix("$COLLECTION_PLAYLIST~"))
            else -> emptyList()
        }
        val idx = list.indexOfFirst { it.id == parsed.songId }
        if (idx >= 0) return list to idx

        val fallback = findSongByTabAndId(parsed.tab, parsed.songId) ?: return null
        return listOf(fallback) to 0
    }

    fun getResumptionSong(): Song? =
        playbackManager.playbackStatus.value.currentSong
            ?: listeningHistoryManager.historyFlow.value.firstOrNull()?.song
            ?: likedSongsManager.likedFlow.value.firstOrNull()?.song

    private fun getLikedSongs(): List<Song> =
        likedSongsManager.likedFlow.value.take(MAX_TAB_ITEMS).map { it.song }

    private fun getDownloadedSongs(): List<Song> =
        offlineDownloadManager?.downloadsFlow?.value?.take(MAX_TAB_ITEMS)?.map { it.song }.orEmpty()

    private fun getRecentSongs(): List<Song> =
        listeningHistoryManager.historyFlow.value
            .distinctBy { it.song.id }
            .take(MAX_TAB_ITEMS)
            .map { it.song }

    private fun getQueueSongs(): List<Song> =
        playbackManager.playbackStatus.value.queue.take(MAX_TAB_ITEMS)

    private fun buildGroupedQueueItems(): List<MediaItem> {
        val status = playbackManager.playbackStatus.value
        val queue = status.queue.take(MAX_TAB_ITEMS)
        if (queue.isEmpty()) return emptyList()
        val activeIdx = status.queueIndex.takeIf { it in queue.indices } ?: 0
        val items = mutableListOf<MediaItem>()
        items.add(buildSongItem(queue[activeIdx], TAB_QUEUE_KEY, groupTitle = GROUP_NOW_PLAYING))
        for (i in (activeIdx + 1) until queue.size) {
            items.add(buildSongItem(queue[i], TAB_QUEUE_KEY, groupTitle = GROUP_UP_NEXT))
        }
        for (i in 0 until activeIdx) {
            items.add(buildSongItem(queue[i], TAB_QUEUE_KEY, groupTitle = GROUP_PREVIOUSLY))
        }
        return items
    }

    private suspend fun buildGroupedHomeItems(): List<MediaItem> = withContext(Dispatchers.IO) {
        val isOffline = appSettings?.offlineMode?.value == true
        val downloaded = getDownloadedSongs()
        if (isOffline) {
            return@withContext downloaded.map { song ->
                buildSongItem(song, TAB_DOWNLOADS_KEY, groupTitle = GROUP_DOWNLOADS)
            }
        }

        val snapshot = getHomeSnapshot()
        val seenSongIds = HashSet<String>()
        val items = mutableListOf<MediaItem>()

        downloaded.take(MAX_HOME_QUICK_PICKS).forEach { song ->
            if (seenSongIds.add(song.id)) {
                items.add(buildSongItem(song, TAB_DOWNLOADS_KEY, groupTitle = GROUP_DOWNLOADS))
            }
        }

        val recent = getRecentSongs().take(MAX_HOME_JUMP_BACK_IN)
        recent.forEach { song ->
            if (seenSongIds.add(song.id)) {
                items.add(buildSongItem(song, TAB_RECENT_KEY, groupTitle = GROUP_JUMP_BACK_IN))
            }
        }

        val quickPicks = snapshot.quickPickSongs
            .filter { seenSongIds.add(it.id) }
            .take(MAX_HOME_QUICK_PICKS)
        quickPicks.forEach { song ->
            items.add(buildSongItem(song, TAB_HOME_KEY, groupTitle = GROUP_QUICK_PICKS))
        }

        val albums = snapshot.albums.take(MAX_HOME_ALBUMS)
        albums.forEach { album ->
            val card = buildAlbumItem(album, groupTitle = GROUP_ALBUMS)
            collectionMetaCache[card.mediaId] = card
            items.add(card)
        }

        val playlists = snapshot.playlists.take(MAX_HOME_PLAYLISTS)
        playlists.forEach { playlist ->
            val card = buildPlaylistItem(playlist, groupTitle = GROUP_PLAYLISTS)
            collectionMetaCache[card.mediaId] = card
            items.add(card)
        }

        val recommended = snapshot.recommendedSongs
            .filter { seenSongIds.add(it.id) }
            .take(MAX_HOME_RECOMMENDED)
        recommended.forEach { song ->
            items.add(buildSongItem(song, TAB_HOME_KEY, groupTitle = GROUP_RECOMMENDED))
        }

        if (items.isEmpty()) {
            getLikedSongs().take(MAX_HOME_RECOMMENDED).forEach { song ->
                items.add(buildSongItem(song, TAB_LIKED_KEY, groupTitle = GROUP_RECOMMENDED))
            }
        }
        items
    }

    private suspend fun getHomeSnapshot(): AutoHomeSnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = cachedHomeSnapshot
        if (cached != null && (now - cached.savedAtMs) < HOME_MEMORY_TTL_MS &&
            (cached.quickPickSongs.isNotEmpty() || cached.albums.isNotEmpty() || cached.playlists.isNotEmpty())
        ) {
            return@withContext cached
        }

        val disk = homeFeedCache.load()
        if (disk != null) {
            val musicCatalogSongs = disk.catalogSections
                .filterNot { isNonMusicAutoHomeSection(it.title) }
                .flatMap { it.songs }
                .distinctBy { it.id }
            val recSongs = buildList {
                disk.recommendedShelves.forEach { addAll(it.songs) }
                addAll(disk.relatedSongs)
            }.distinctBy { it.id }
            val albums = disk.catalogSections
                .flatMap { it.albums }
                .distinctBy { it.id }
            val playlists = disk.catalogSections
                .filterNot { isNonMusicAutoHomeSection(it.title) }
                .flatMap { it.playlists }
                .distinctBy { it.id }
            // Prefer square-artwork music tracks first for Quick picks, keeping video tracks as fallback.
            val squareRecSongs = recSongs.filterNot { isLikelyNonSquareArtworkUrl(it.artworkUrl) }
            val squareCatalogSongs = musicCatalogSongs.filterNot { isLikelyNonSquareArtworkUrl(it.artworkUrl) }
            val orderedQuickPicks = (squareRecSongs + squareCatalogSongs + musicCatalogSongs + recSongs)
                .distinctBy { it.id }
            val orderedRecommended = (squareCatalogSongs + squareRecSongs + recSongs + musicCatalogSongs)
                .distinctBy { it.id }

            if (orderedQuickPicks.isNotEmpty() || albums.isNotEmpty() || playlists.isNotEmpty()) {
                val snap = AutoHomeSnapshot(
                    savedAtMs = now,
                    quickPickSongs = orderedQuickPicks.take(MAX_TAB_ITEMS),
                    recommendedSongs = orderedRecommended.take(MAX_TAB_ITEMS),
                    albums = albums.take(MAX_HOME_ALBUMS),
                    playlists = playlists.take(MAX_HOME_PLAYLISTS)
                )
                cachedHomeSnapshot = snap
                return@withContext snap
            }
        }

        if (appSettings?.offlineMode?.value == true) {
            return@withContext AutoHomeSnapshot(savedAtMs = now)
        }

        val sections = musicRepository.getHomeSections().getOrDefault(emptyList())
        val fetchedSongs = sections
            .filterNot { isNonMusicAutoHomeSection(it.title) }
            .flatMap { it.songs }
            .distinctBy { it.id }
        val squareFetched = fetchedSongs.filterNot { isLikelyNonSquareArtworkUrl(it.artworkUrl) }
        val orderedFetched = (squareFetched + fetchedSongs).distinctBy { it.id }
        val fetchedAlbums = sections.flatMap { it.albums }.distinctBy { it.id }
        val fetchedPlaylists = sections
            .filterNot { isNonMusicAutoHomeSection(it.title) }
            .flatMap { it.playlists }
            .distinctBy { it.id }
        val snap = AutoHomeSnapshot(
            savedAtMs = now,
            quickPickSongs = orderedFetched.take(MAX_TAB_ITEMS),
            recommendedSongs = orderedFetched.drop(MAX_HOME_QUICK_PICKS).ifEmpty { orderedFetched }.take(MAX_TAB_ITEMS),
            albums = fetchedAlbums.take(MAX_HOME_ALBUMS),
            playlists = fetchedPlaylists.take(MAX_HOME_PLAYLISTS)
        )
        if (snap.quickPickSongs.isNotEmpty() || snap.albums.isNotEmpty() || snap.playlists.isNotEmpty()) {
            cachedHomeSnapshot = snap
        }
        snap
    }

    private suspend fun getCollectionSongs(kind: String, browseId: String): List<Song> = withContext(Dispatchers.IO) {
        val cacheKey = "$kind:$browseId"
        collectionSongsCache[cacheKey]?.let { if (it.isNotEmpty()) return@withContext it }

        val songs = if (kind == COLLECTION_ALBUM) {
            musicRepository.getAlbum(browseId).getOrNull()?.songs.orEmpty()
        } else {
            musicRepository.getPlaylist(browseId).getOrNull()?.songs.orEmpty()
        }.distinctBy { it.id }.take(MAX_TAB_ITEMS)

        if (songs.isNotEmpty()) {
            if (collectionSongsCache.size > MAX_COLLECTION_CACHE_ENTRIES) {
                collectionSongsCache.clear()
            }
            collectionSongsCache[cacheKey] = songs
        }
        songs
    }

    private suspend fun findSongByTabAndId(tab: String, songId: String): Song? = when {
        tab == TAB_LIKED_KEY -> getLikedSongs().firstOrNull { it.id == songId }
        tab == TAB_DOWNLOADS_KEY -> getDownloadedSongs().firstOrNull { it.id == songId }
        tab == TAB_RECENT_KEY -> getRecentSongs().firstOrNull { it.id == songId }
        tab == TAB_QUEUE_KEY -> getQueueSongs().firstOrNull { it.id == songId }
        tab == TAB_SEARCH_KEY -> searchCache[songId] ?: synchronized(lastSearchOrder) {
            lastSearchOrder.firstOrNull { it.id == songId }
        }
        tab == TAB_HOME_KEY -> {
            val snap = getHomeSnapshot()
            (snap.quickPickSongs + snap.recommendedSongs).firstOrNull { it.id == songId }
        }
        tab.startsWith("$COLLECTION_ALBUM~") ->
            getCollectionSongs(COLLECTION_ALBUM, tab.removePrefix("$COLLECTION_ALBUM~")).firstOrNull { it.id == songId }
        tab.startsWith("$COLLECTION_PLAYLIST~") ->
            getCollectionSongs(COLLECTION_PLAYLIST, tab.removePrefix("$COLLECTION_PLAYLIST~")).firstOrNull { it.id == songId }
        else -> null
    } ?: searchCache[songId]

    private fun buildFolderItem(
        id: String,
        title: String,
        subtitle: String,
        mediaType: Int,
        @DrawableRes iconRes: Int
    ): MediaItem {
        val artworkUri = Uri.parse("android.resource://$packageName/$iconRes")
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setArtworkUri(artworkUri)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun buildAlbumItem(album: Album, groupTitle: String? = null): MediaItem {
        val extras = Bundle().apply {
            if (!groupTitle.isNullOrBlank()) {
                putString(EXTRA_CONTENT_STYLE_GROUP_TITLE, groupTitle)
            }
        }
        val subtitle = buildList {
            album.artistNames.takeIf { it.isNotBlank() && it != "Various Artists" }?.let { add(it) }
            album.year?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.joinToString(" • ").ifBlank { "Album" }

        val metadata = MediaMetadata.Builder()
            .setTitle(album.title)
            .setSubtitle(subtitle)
            .setArtist(album.artistNames)
            .setArtworkUri(album.artworkUrl?.let { Uri.parse(it) })
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_ALBUM)
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(buildAutoCollectionId(COLLECTION_ALBUM, album.id))
            .setMediaMetadata(metadata)
            .build()
    }

    private fun buildPlaylistItem(playlist: Playlist, groupTitle: String? = null): MediaItem {
        val extras = Bundle().apply {
            if (!groupTitle.isNullOrBlank()) {
                putString(EXTRA_CONTENT_STYLE_GROUP_TITLE, groupTitle)
            }
        }
        val subtitle = playlist.author?.takeIf { it.isNotBlank() }
            ?: playlist.trackCount?.let { countLabel(it, "song") }
            ?: "Playlist"

        val metadata = MediaMetadata.Builder()
            .setTitle(playlist.title)
            .setSubtitle(subtitle)
            .setArtworkUri(playlist.artworkUrl?.let { Uri.parse(it) })
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(buildAutoCollectionId(COLLECTION_PLAYLIST, playlist.id))
            .setMediaMetadata(metadata)
            .build()
    }

    fun buildSongItem(song: Song, tabKey: String, groupTitle: String? = null): MediaItem {
        val artistLine = song.artistNames
        val albumTitle = song.album?.title?.takeIf { it.isNotBlank() }
        val extras = if (song.isExplicit || !groupTitle.isNullOrBlank()) {
            Bundle().apply {
                if (song.isExplicit) {
                    putLong(EXTRA_IS_EXPLICIT, EXTRA_EXPLICIT_PRESENT)
                }
                if (!groupTitle.isNullOrBlank()) {
                    putString(EXTRA_CONTENT_STYLE_GROUP_TITLE, groupTitle)
                }
            }
        } else {
            null
        }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(song.title)
            .setDisplayTitle(song.title)
            .setSubtitle(artistLine)
            .setDescription(albumTitle)
            .setArtist(artistLine)
            .setAlbumArtist(artistLine)
            .setAlbumTitle(albumTitle)
            .setArtworkUri(song.artworkUrl?.let { Uri.parse(it) })
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        if (extras != null) {
            metadataBuilder.setExtras(extras)
        }
        return MediaItem.Builder()
            .setMediaId(buildAutoSongMediaId(tabKey, song.id))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private fun countLabel(count: Int, singular: String): String =
        if (count == 1) "1 $singular" else "$count ${singular}s"
}
