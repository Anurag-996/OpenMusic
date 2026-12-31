package com.openmusic.app.ui.screen.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.openmusic.app.R
import com.openmusic.app.ui.theme.OpenMusicTheme

@Composable
private fun sheetPanelColor(pureOled: Boolean): Color =
    if (pureOled) Color(0xFF121214) else Color(0xFF18181B)

/**
 * 100% opaque flat confirmation bottom sheet matching HTML `.sheet-panel`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlatConfirmBottomSheet(
    title: String,
    message: String,
    confirmLabel: String,
    destructive: Boolean,
    pureOled: Boolean,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
    dismissLabel: String = "Cancel",
    onDismissAction: (() -> Unit)? = null
) {
    val colors = OpenMusicTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        containerColor = sheetPanelColor(pureOled),
        scrimColor = Color.Black.copy(alpha = 0.68f),
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
                )
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = Color.White
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                ),
                color = Color(0xFF8E8E93)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable(
                            role = Role.Button,
                            onClick = { onDismissAction?.invoke() ?: onDismissRequest() }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = dismissLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.textPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(CircleShape)
                        .background(if (destructive) colors.error else colors.accent)
                        .clickable(role = Role.Button, onClick = onConfirm),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = confirmLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (destructive) Color.White else colors.onAccent
                    )
                }
            }
        }
    }
}

/**
 * 100% opaque modal sheet displaying Open Source Licenses matching HTML `#modal-backdrop`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlatLicensesBottomSheet(
    pureOled: Boolean,
    onDismissRequest: () -> Unit
) {
    val libraries = listOf(
        "Kotlin & Coroutines" to "Apache License 2.0",
        "Jetpack Compose" to "Apache License 2.0",
        "AndroidX Media3 / ExoPlayer" to "Apache License 2.0",
        "Coil 2.7 Image Loader" to "Apache License 2.0",
        "Haze Blur" to "Apache License 2.0",
        "OkHttp & Kotlinx Serialization" to "Apache License 2.0",
        "Zemer Cipher" to "GNU General Public License v3.0",
        "LRCLIB Lyrics API" to "Open-source community lyrics database",
        "SimpMusic & KuGou Lyrics" to "Third-party public lyrics endpoints"
    )
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        containerColor = sheetPanelColor(pureOled),
        scrimColor = Color.Black.copy(alpha = 0.68f),
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
                )
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Open Source Licenses",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = Color.White
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Close",
                            onClick = onDismissRequest
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = OpenMusicTheme.colors.textPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                libraries.forEach { (name, license) ->
                    Column {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = Color.White
                        )
                        Text(
                            text = license,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                            color = Color(0xFF8E8E93)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Flat modal bottom sheet for picking Download Quality or Playback Speed or Sleep Timer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlatPickerBottomSheet(
    title: String,
    pureOled: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        containerColor = sheetPanelColor(pureOled),
        scrimColor = Color.Black.copy(alpha = 0.68f),
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
                )
                .padding(top = 18.dp, bottom = 12.dp)
                .navigationBarsPadding()
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = Color.White,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            content()
        }
    }
}

/**
 * Centered modal dialog shown when a newer GitHub Release is available.
 */
@Composable
fun UpdateAvailableDialog(
    currentVersion: String,
    latestVersion: String,
    apkSizeBytes: Long?,
    pureOled: Boolean,
    onDownload: () -> Unit,
    onChangelog: () -> Unit,
    onDismissRequest: () -> Unit
) {
    val colors = OpenMusicTheme.colors
    val cardShape = RoundedCornerShape(24.dp)
    val badgeShape = RoundedCornerShape(16.dp)
    val badgeBrush = if (pureOled) {
        Brush.verticalGradient(listOf(Color(0xFF17171B), Color(0xFF0A0A0D)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF222227), Color(0xFF141417)))
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .shadow(
                        elevation = 24.dp,
                        shape = cardShape,
                        ambientColor = Color.Black,
                        spotColor = Color.Black
                    )
                    .clip(cardShape)
                    .background(sheetPanelColor(pureOled))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), cardShape)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Close",
                            onClick = onDismissRequest
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 22.dp, top = 28.dp, bottom = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(badgeShape)
                            .background(badgeBrush)
                            .border(1.dp, Color.White.copy(alpha = 0.12f), badgeShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.openmusic_logo_mark),
                            contentDescription = "OpenMusic logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.accentSoft)
                            .border(1.dp, colors.accent.copy(alpha = 0.24f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "UPDATE AVAILABLE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.9.sp
                            ),
                            color = colors.accent
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "OpenMusic v$latestVersion",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp
                        ),
                        color = Color(0xFFF5F5F7),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    val sizeText = apkSizeBytes?.let { "  ·  ${formatStorageSize(it)}" }.orEmpty()
                    Text(
                        text = buildAnnotatedString {
                            append("v$currentVersion  →  ")
                            withStyle(
                                SpanStyle(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            ) {
                                append("v$latestVersion")
                            }
                            append(sizeText)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = Color(0xFF98989F),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "A newer signed release is ready to download from GitHub Releases.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        ),
                        color = Color(0xFF8E8E93),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(18.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable(role = Role.Button, onClick = onChangelog),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Changelog",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.textPrimary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                                .clickable(role = Role.Button, onClick = onDownload),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Download",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.onAccent
                            )
                        }
                    }
                }
            }
        }
    }
}
