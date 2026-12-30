package com.openmusic.app.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.openmusic.app.domain.model.Artist
import com.openmusic.app.domain.model.ArtistRef
import com.openmusic.app.domain.model.Song
import com.openmusic.app.ui.theme.OpenMusicTheme
import kotlinx.coroutines.launch

private val FeaturedTitleRegex = Regex(
    """(?i)(?:\(|\[|\s)(?:feat\.?|ft\.?|featuring)\s+([^()\[\]]+?)(?:\)|\]|$)"""
)
private val UnlinkedArtistSplitRegex = Regex(
    """\s*(?:,|feat\.?|ft\.?|featuring|×)\s*""",
    RegexOption.IGNORE_CASE
)
private val FeaturedListSplitRegex = Regex(
    """\s*(?:,|&|\band\b|×)\s*""",
    RegexOption.IGNORE_CASE
)

/**
 * Collects distinct selectable artists for [song], preserving channel IDs
 * from credited artists, splitting unlinked comma-separated strings, and
 * extracting featured names from titles like `"(feat. Nate Dogg)"`.
 */
internal fun resolveSelectableArtists(song: Song): List<ArtistRef> {
    val result = mutableListOf<ArtistRef>()
    val indexByLowerName = mutableMapOf<String, Int>()

    fun addArtist(ref: ArtistRef) {
        val cleanName = ref.name.trim()
        if (cleanName.isBlank() || cleanName.equals("Unknown Artist", ignoreCase = true)) return
        val key = cleanName.lowercase()
        val existingIdx = indexByLowerName[key]
        if (existingIdx == null) {
            indexByLowerName[key] = result.size
            result.add(ArtistRef(id = ref.id, name = cleanName))
        } else if (!result[existingIdx].id.startsWith("UC") && ref.id.startsWith("UC")) {
            result[existingIdx] = ArtistRef(id = ref.id, name = cleanName)
        }
    }

    song.artists.forEach { ref ->
        if (ref.id.startsWith("UC")) {
            addArtist(ref)
        } else {
            val parts = ref.name.split(UnlinkedArtistSplitRegex).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size > 1) {
                parts.forEach { addArtist(ArtistRef(id = "", name = it)) }
            } else {
                addArtist(ref)
            }
        }
    }

    FeaturedTitleRegex.findAll(song.title).forEach { match ->
        val rawFeatured = match.groupValues.getOrNull(1).orEmpty()
        rawFeatured.split(FeaturedListSplitRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { addArtist(ArtistRef(id = "", name = it)) }
    }

    if (result.isEmpty()) {
        val cleanTitle = song.title.trim()
        for (sep in listOf(" - ", " – ", " — ")) {
            val parts = cleanTitle.split(sep, limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank()) {
                addArtist(ArtistRef(id = "", name = parts[0].trim()))
                break
            }
        }
    }

    return result
}

/**
 * Clean borderless in-sheet artist picker showing only each artist's circular
 * portrait image and name, with smooth staggered reveal and press spring.
 */
@Composable
internal fun ArtistPickerSheetContent(
    songId: String,
    artists: List<ArtistRef>,
    previews: Map<Int, Artist>,
    loadingStates: Map<Int, Boolean>,
    onResolveArtist: (suspend (ArtistRef) -> Artist?)?,
    onSelectArtist: (artistId: String) -> Unit,
    onDismissSheet: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val shimmer = rememberShimmerBrush()
    var entered by remember(songId) { mutableStateOf(false) }
    var resolvingIndex by remember(songId) { mutableStateOf<Int?>(null) }

    LaunchedEffect(songId) { entered = true }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(top = 10.dp, bottom = 8.dp)
            .heightIn(max = 360.dp)
            .verticalScroll(rememberScrollState())
    ) {
        artists.forEachIndexed { index, ref ->
            val preview = previews[index]
            val isImageLoading = loadingStates[index] == true && preview?.artworkUrl == null

            AnimatedVisibility(
                visible = entered,
                enter = fadeIn(tween(200, delayMillis = index * 45)) +
                    slideInHorizontally(tween(220, delayMillis = index * 45)) { it / 6 }
            ) {
                ArtistPickerRow(
                    name = ref.name,
                    artworkUrl = preview?.artworkUrl,
                    isImageLoading = isImageLoading,
                    shimmer = shimmer,
                    isResolvingTap = resolvingIndex == index,
                    enabled = resolvingIndex == null,
                    onClick = {
                        val directId = preview?.id?.takeIf { it.startsWith("UC") }
                            ?: ref.id.takeIf { it.startsWith("UC") }
                        if (directId != null) {
                            onDismissSheet()
                            onSelectArtist(directId)
                        } else {
                            resolvingIndex = index
                            coroutineScope.launch {
                                val resolved = onResolveArtist?.invoke(ref)
                                resolvingIndex = null
                                val targetId = resolved?.id?.takeIf { it.startsWith("UC") }
                                if (targetId != null) {
                                    onDismissSheet()
                                    onSelectArtist(targetId)
                                }
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ArtistPickerRow(
    name: String,
    artworkUrl: String?,
    isImageLoading: Boolean,
    shimmer: Shimmer,
    isResolvingTap: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = OpenMusicTheme.colors
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "artistSheetRowScale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 20.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(colors.surfaceElevated)
                .border(0.75.dp, colors.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            when {
                artworkUrl != null -> AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(artworkUrl)
                        .crossfade(200)
                        .build(),
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                isImageLoading -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .shimmerBackground(shimmer, CircleShape)
                )
                else -> Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = name,
                    tint = colors.textMuted,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(15.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp
            ),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(10.dp))
        if (isResolvingTap) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = colors.accent
            )
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
