package com.openmusic.app.ui.screen.settings

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.Animatable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openmusic.app.data.settings.AppSettings
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.ui.theme.OpenMusicTheme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Resolves standard vs compact row height matching HTML `--row-height` (54px vs 46px).
 */
@Composable
internal fun rememberSettingsRowHeight(compactRows: Boolean): Dp =
    if (compactRows) 46.dp else 54.dp

/**
 * Resolves header bar surface matching the active app background (#0A0A0B default, #000000 OLED).
 */
@Composable
internal fun rememberSettingsHeaderColor(pureOled: Boolean): Color =
    if (pureOled) Color(0xFF000000) else OpenMusicTheme.colors.background

/**
 * Resolves app surface matching the active app background (#0A0A0B default, #000000 OLED).
 */
@Composable
internal fun rememberSettingsBackgroundColor(pureOled: Boolean): Color =
    if (pureOled) Color(0xFF000000) else OpenMusicTheme.colors.background

/**
 * Sticky flat 52dp top header bar shared by root Settings (supporting inline search mode)
 * and all 12 sub-pages.
 */
@Composable
fun FlatSettingsTopBar(
    title: String,
    pureOled: Boolean,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    searchOpen: Boolean = false,
    searchQuery: String = "",
    onSearchOpenClick: (() -> Unit)? = null,
    onSearchQueryChange: (String) -> Unit = {},
    onSearchCancel: () -> Unit = {}
) {
    val colors = OpenMusicTheme.colors
    val headerBg by animateColorAsState(
        targetValue = rememberSettingsHeaderColor(pureOled),
        animationSpec = tween(200),
        label = "SettingsHeaderBg"
    )
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(headerBg)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(52.dp)
        ) {
            AnimatedContent(
                targetState = searchOpen,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                label = "SettingsHeaderMode"
            ) { isSearch ->
                if (isSearch) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 16.dp, end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = Color(0xFF8E8E93),
                            modifier = Modifier.size(18.dp)
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search settings",
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Normal
                                    ),
                                    color = Color(0xFF71717A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = colors.textPrimary
                                ),
                                cursorBrush = SolidColor(colors.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = "Clear",
                                        onClick = { onSearchQueryChange("") }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button, onClick = onSearchCancel)
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = colors.accent
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Back",
                                    onClick = onBackClick
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.25).sp
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                        )

                        if (onSearchOpenClick != null) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = "Search settings",
                                        onClick = onSearchOpenClick
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search settings",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.size(40.dp))
                        }
                    }
                }
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = Color.White.copy(alpha = 0.06f)
        )
    }
}

/**
 * Full-width hairline divider matching HTML `.flat-divider` (`rgba(255,255,255,0.08)`).
 */
@Composable
fun FlatDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        thickness = 1.dp,
        color = Color.White.copy(alpha = 0.08f)
    )
}

/**
 * Flat Title-Case section header matching HTML `.flat-sec-title`.
 */
@Composable
fun FlatSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    trailingHint: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = buildAnnotatedString {
                append(text)
                if (!trailingHint.isNullOrBlank()) {
                    append(" ")
                    withStyle(
                        SpanStyle(
                            color = OpenMusicTheme.colors.accent,
                            fontWeight = FontWeight.Medium
                        )
                    ) {
                        append(trailingHint)
                    }
                }
            },
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.1.sp
            ),
            color = Color(0xFF8E8E93),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Muted explanatory caption used below divider sections.
 */
@Composable
fun FlatHelperCaption(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            fontSize = 12.5.sp,
            lineHeight = 18.5.sp
        ),
        color = Color(0xFF71717A),
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp)
    )
}

/**
 * Flat edge-to-edge root Settings list row matching HTML `.root-row` (zero cards, zero boxes).
 */
@Composable
fun FlatRootRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconContent: (@Composable () -> Unit)? = null,
    inlineValue: String? = null,
    rightValue: String? = null,
    compactRows: Boolean = false
) {
    val rowHeight = rememberSettingsRowHeight(compactRows)
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = rowHeight)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.12f)),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier.size(22.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    iconContent != null -> iconContent()
                    icon != null -> Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color(0xFFD4D4D8),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = OpenMusicTheme.colors.textPrimary,
                            fontWeight = FontWeight.Normal
                        )
                    ) {
                        append(title)
                    }
                    if (!inlineValue.isNullOrBlank()) {
                        withStyle(
                            SpanStyle(
                                color = Color(0xFF8E8E93),
                                fontWeight = FontWeight.Normal
                            )
                        ) {
                            append(": $inlineValue")
                        }
                    }
                },
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    letterSpacing = (-0.12).sp,
                    lineHeight = 19.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!rightValue.isNullOrBlank()) {
                Text(
                    text = rightValue,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color(0xFF8E8E93),
                    maxLines = 1
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = Color(0xFF71717A),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Modifier helper implementing the 1.4s `hit-pulse` search-jump row highlight.
 */
@Composable
internal fun Modifier.hitPulseHighlight(active: Boolean): Modifier {
    val accentSoft = OpenMusicTheme.colors.accentSoft
    val bg = remember { Animatable(Color.Transparent) }
    LaunchedEffect(active, accentSoft) {
        if (active) {
            bg.snapTo(accentSoft)
            delay(350L)
            bg.animateTo(Color.Transparent, animationSpec = tween(1050))
        }
    }
    return this.background(bg.value)
}

/**
 * Flat edge-to-edge sub-page row supporting interactive taps, disabled dimming,
 * right value/chevron/custom slot, and search-jump pulse highlight.
 */
@Composable
fun FlatSubRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleColor: Color = Color(0xFF8E8E93),
    titleColor: Color? = null,
    titleWeight: FontWeight = FontWeight.Normal,
    leading: (@Composable () -> Unit)? = null,
    rightValue: String? = null,
    showChevron: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    compactRows: Boolean = false,
    highlightPulse: Boolean = false,
    role: Role = Role.Button,
    onClick: (() -> Unit)? = null
) {
    val colors = OpenMusicTheme.colors
    val rowHeight = rememberSettingsRowHeight(compactRows)
    val interactionSource = remember { MutableInteractionSource() }
    val resolvedTitleColor = titleColor ?: if (destructive) colors.error else colors.textPrimary

    val clickMod = if (onClick != null && enabled) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(color = Color.White.copy(alpha = 0.12f)),
            role = role,
            onClick = onClick
        )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = rowHeight)
            .hitPulseHighlight(highlightPulse)
            .then(clickMod)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (leading != null) {
            leading()
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = titleWeight,
                    lineHeight = 19.sp
                ),
                color = resolvedTitleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    ),
                    color = subtitleColor
                )
            }
        }

        if (!rightValue.isNullOrBlank()) {
            Text(
                text = rightValue,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = Color(0xFF8E8E93),
                maxLines = 1
            )
        }

        if (trailing != null) {
            trailing()
        } else if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = Color(0xFF71717A),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Spotify-style smooth 46x26dp pill switch row matching HTML `.pill-toggle`.
 */
@Composable
fun FlatSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    compactRows: Boolean = false,
    highlightPulse: Boolean = false
) {
    val colors = OpenMusicTheme.colors
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.accent else Color(0xFF3A3A3F),
        animationSpec = tween(180),
        label = "FlatSwitchTrack"
    )
    val knobOffset by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = tween(180),
        label = "FlatSwitchKnob"
    )

    FlatSubRow(
        title = title,
        subtitle = subtitle,
        enabled = enabled,
        compactRows = compactRows,
        highlightPulse = highlightPulse,
        role = Role.Switch,
        onClick = if (enabled) { { onCheckedChange(!checked) } } else null,
        modifier = modifier,
        trailing = {
            Box(
                modifier = Modifier
                    .width(46.dp)
                    .height(26.dp)
                    .clip(CircleShape)
                    .background(trackColor)
                    .padding(3.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .offset(x = knobOffset)
                        .size(20.dp)
                        .shadow(2.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }
    )
}

/**
 * Single-select flat option row with trailing 22dp accent checkmark slot.
 */
@Composable
fun FlatCheckRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    titleColor: Color? = null,
    titleWeight: FontWeight = FontWeight.Normal,
    compactRows: Boolean = false,
    highlightPulse: Boolean = false
) {
    val colors = OpenMusicTheme.colors
    FlatSubRow(
        title = title,
        subtitle = subtitle,
        leading = leading,
        titleColor = titleColor,
        titleWeight = titleWeight,
        compactRows = compactRows,
        highlightPulse = highlightPulse,
        role = Role.RadioButton,
        onClick = onClick,
        modifier = modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        trailing = {
            Box(
                modifier = Modifier.size(22.dp),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    )
}

/**
 * Spotify-style section heading with white title, muted explanatory subtitle,
 * and optional accent notice (used on Audio Quality).
 */
@Composable
fun FlatRadioSectionHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    accentNote: String? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.25).sp,
                lineHeight = 22.sp
            ),
            color = OpenMusicTheme.colors.textPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Normal,
                lineHeight = 18.5.sp
            ),
            color = Color(0xFFA1A1AA)
        )
        if (!accentNote.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = accentNote,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp
                ),
                color = OpenMusicTheme.colors.accent
            )
        }
    }
}

/**
 * Spotify-style single-select radio row with crisp circular ring indicator on the right
 * (hollow gray outline when unselected, double-ring accent circle when selected).
 */
@Composable
fun FlatRadioRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    titleColor: Color? = null,
    titleWeight: FontWeight = FontWeight.Medium,
    enabled: Boolean = true,
    compactRows: Boolean = false,
    highlightPulse: Boolean = false
) {
    val colors = OpenMusicTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val ringColor by animateColorAsState(
        targetValue = if (selected) colors.accent else Color(0xFF9E9EA4),
        animationSpec = tween(180),
        label = "FlatRadioRingColor"
    )
    val dotScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "FlatRadioDotScale"
    )
    val verticalPadding = if (compactRows) 10.dp else 13.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .hitPulseHighlight(highlightPulse)
            .selectable(
                selected = selected,
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.12f)),
                role = Role.RadioButton,
                onClick = onClick
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .padding(horizontal = 16.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (leading != null) {
            leading()
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.5.sp,
                    fontWeight = titleWeight,
                    letterSpacing = (-0.15).sp,
                    lineHeight = 20.sp
                ),
                color = titleColor ?: colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Normal,
                        lineHeight = 18.sp
                    ),
                    color = Color(0xFFA1A1AA)
                )
            }
        }

        Canvas(
            modifier = Modifier.size(20.dp)
        ) {
            val strokePx = 1.6.dp.toPx()
            val outerRadius = (size.minDimension - strokePx) / 2f
            drawCircle(
                color = ringColor,
                radius = outerRadius,
                style = Stroke(width = strokePx)
            )
            if (dotScale > 0.01f) {
                drawCircle(
                    color = colors.accent,
                    radius = (size.minDimension * 0.235f) * dotScale
                )
            }
        }
    }
}

/**
 * Flat discrete horizontal slider row matching HTML `.slider-row` / `.flat-range`.
 */
@Composable
fun FlatSliderRow(
    title: String,
    valueText: String,
    currentStep: Int,
    maxStep: Int,
    ticks: List<String>,
    onStepChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    highlightPulse: Boolean = false
) {
    val colors = OpenMusicTheme.colors
    val safeMax = maxStep.coerceAtLeast(1)
    val clampedStep = currentStep.coerceIn(0, safeMax)
    val fraction = clampedStep.toFloat() / safeMax.toFloat()
    val density = LocalDensity.current
    var trackWidthPx by remember { mutableIntStateOf(0) }
    val latestStep by rememberUpdatedState(clampedStep)
    val latestOnStepChange by rememberUpdatedState(onStepChange)

    fun updateFromX(xPx: Float) {
        if (trackWidthPx <= 0) return
        val ratio = (xPx / trackWidthPx.toFloat()).coerceIn(0f, 1f)
        val snapped = (ratio * safeMax).roundToInt().coerceIn(0, safeMax)
        if (snapped != latestStep) latestOnStepChange(snapped)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .hitPulseHighlight(highlightPulse)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = colors.textPrimary
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                color = colors.accent
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .onSizeChanged { trackWidthPx = it.width }
                .pointerInput(safeMax) {
                    detectTapGestures { offset -> updateFromX(offset.x) }
                }
                .pointerInput(safeMax) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        updateFromX(change.position.x)
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(colors.accent)
                )
            }
            val thumbSizePx = with(density) { 16.dp.toPx() }
            val xOffsetPx = ((trackWidthPx - thumbSizePx) * fraction).roundToInt().coerceAtLeast(0)
            Box(
                modifier = Modifier
                    .offset { IntOffset(xOffsetPx, 0) }
                    .size(16.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ticks.forEach { tick ->
                Text(
                    text = tick,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color(0xFF71717A)
                )
            }
        }
    }
}

/**
 * Flat 3-way inline pill selector matching HTML `.inline-seg`.
 */
@Composable
fun <T> FlatSegmentedRow(
    options: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenMusicTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) colors.accent else Color.Transparent)
                    .then(
                        if (!isSelected) {
                            Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        } else Modifier
                    )
                    .clickable(enabled = enabled, role = Role.RadioButton) { onSelect(value) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (isSelected) colors.onAccent else Color(0xFF8E8E93),
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Flat interactive 5-band Equalizer section with horizontal preset pills and
 * vertical dB sliders matching HTML `.eq-wrap`.
 */
@Composable
fun FlatEqualizerSection(
    activePreset: String,
    bandGainsDb: List<Float>,
    onPresetSelected: (String) -> Unit,
    onBandGainChanged: (Int, Float) -> Unit,
    modifier: Modifier = Modifier,
    highlightPulse: Boolean = false
) {
    val colors = OpenMusicTheme.colors
    val presets = remember { AppSettings.EQ_PRESETS.keys.toList() + "Custom" }
    val density = LocalDensity.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .hitPulseHighlight(highlightPulse)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Equalizer",
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = colors.textPrimary
            )
            Text(
                text = activePreset,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = colors.accent
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { preset ->
                val isSelected = activePreset == preset
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) colors.accent else Color.Transparent)
                        .then(
                            if (!isSelected) {
                                Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                            } else Modifier
                        )
                        .clickable(role = Role.RadioButton) { onPresetSelected(preset) }
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = preset,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (isSelected) colors.onAccent else Color(0xFF8E8E93),
                        maxLines = 1
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AppSettings.EQ_HZ_LABELS.forEachIndexed { index, hzLabel ->
                val db = bandGainsDb.getOrElse(index) { 0f }.coerceIn(-6f, 6f)
                val normalized = ((db + 6f) / 12f).coerceIn(0f, 1f)
                var trackHeightPx by remember { mutableIntStateOf(0) }
                val latestOnBandGainChanged by rememberUpdatedState(onBandGainChanged)

                val thumbPx = with(density) { 15.dp.toPx() }
                fun applyY(yPx: Float) {
                    val usableHeight = (trackHeightPx - thumbPx).coerceAtLeast(1f)
                    if (trackHeightPx <= 0) return
                    val ratio = ((yPx - thumbPx / 2f) / usableHeight).coerceIn(0f, 1f)
                    val stepped = (((1f - ratio) * 12f - 6f) * 2f).roundToInt() / 2f
                    latestOnBandGainChanged(index, stepped.coerceIn(-6f, 6f))
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formatDbLabel(db),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color(0xFF8E8E93),
                        maxLines = 1
                    )

                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(108.dp)
                            .onSizeChanged { trackHeightPx = it.height }
                            .pointerInput(index) {
                                detectTapGestures { offset -> applyY(offset.y) }
                            }
                            .pointerInput(index) {
                                detectVerticalDragGestures { change, _ ->
                                    change.consume()
                                    applyY(change.position.y)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.15f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(normalized)
                                    .align(Alignment.BottomCenter)
                                    .clip(CircleShape)
                                    .background(colors.accent)
                            )
                        }

                        val yOffsetPx = ((trackHeightPx - thumbPx) * (1f - normalized))
                            .roundToInt()
                            .coerceAtLeast(0)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .offset { IntOffset(0, yOffsetPx) }
                                .size(15.dp)
                                .shadow(3.dp, CircleShape)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }

                    Text(
                        text = hzLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color(0xFF71717A),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun formatDbLabel(db: Float): String {
    if (kotlin.math.abs(db) < 0.05f) return "0dB"
    val prefix = if (db > 0f) "+" else ""
    val num = if (db % 1f == 0f) db.toInt().toString() else String.format(java.util.Locale.US, "%.1f", db)
    return "${prefix}${num}dB"
}

/**
 * Floating dark pill toast matching HTML `.toast`, positioned cleanly above bottom dock.
 */
@Composable
fun FlatFloatingToast(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = DesignTokens.Layout.dockClearance
) {
    LaunchedEffect(message) {
        if (!message.isNullOrBlank()) {
            delay(2000L)
            onDismiss()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = bottomPadding),
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(
            visible = !message.isNullOrBlank(),
            enter = fadeIn(tween(160)) + slideInVertically(tween(160)) { it / 2 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { it / 2 }
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .shadow(12.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(0xFF242428))
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Shared sub-page scaffold using flat sticky top bar, zero-card edge-to-edge LazyColumn,
 * focusId scroll-to-row animation, and floating pill toast feedback.
 */
@Composable
internal fun FlatSubScaffold(
    title: String,
    pureOled: Boolean,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusKey: String? = null,
    keyIndexLookup: ((String) -> Int?)? = null,
    toastMessage: String? = null,
    onClearToast: () -> Unit = {},
    content: LazyListScope.() -> Unit
) {
    val listState = rememberLazyListState()
    val bgColor by animateColorAsState(
        targetValue = rememberSettingsBackgroundColor(pureOled),
        animationSpec = tween(200),
        label = "SettingsSubBg"
    )

    LaunchedEffect(focusKey) {
        val targetIdx = focusKey?.let { keyIndexLookup?.invoke(it) }
        if (targetIdx != null && targetIdx >= 0) {
            delay(260L)
            runCatching { listState.animateScrollToItem(targetIdx) }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = bgColor,
            topBar = {
                FlatSettingsTopBar(
                    title = title,
                    pureOled = pureOled,
                    onBackClick = onBackClick
                )
            }
        ) { innerPadding ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(bgColor),
                contentPadding = PaddingValues(
                    top = 6.dp,
                    bottom = DesignTokens.Layout.dockClearance
                ),
                content = content
            )
        }

        FlatFloatingToast(
            message = toastMessage,
            onDismiss = onClearToast
        )
    }
}

/**
 * Minimal concentric vinyl glyph used on About row and About hero.
 */
@Composable
internal fun OpenMusicGlyphIcon(
    accent: Color,
    centerColor: Color,
    showInnerRing: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        drawCircle(
            color = accent,
            radius = r * 0.88f,
            style = Stroke(width = if (showInnerRing) 2.1.dp.toPx() else 1.8.dp.toPx())
        )
        if (showInnerRing) {
            drawCircle(
                color = accent.copy(alpha = 0.55f),
                radius = r * 0.46f,
                style = Stroke(width = 1.15.dp.toPx())
            )
        }
        drawCircle(
            color = centerColor,
            radius = r * 0.22f
        )
    }
}

/**
 * Resolves installed app version string once per composition.
 */
@Composable
fun rememberAppVersion(): String {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val packageManager = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName ?: "1.0"
        }.getOrDefault("1.0")
    }
}
