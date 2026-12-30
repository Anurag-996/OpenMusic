package com.openmusic.app.ui.screen.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.openmusic.app.ui.theme.OpenMusicTheme
import com.openmusic.app.ui.theme.DesignTokens
import com.openmusic.app.util.resize

/**
 * Renders an ultra-realistic, premium vintage "Picture Disc" vinyl record:
 * - Multi-layered directional drop shadows & ambient accent backlight.
 * - Full-bleed album artwork base with dark acetate depth tint.
 * - Velvety acoustic micro-grooves with track gaps and physical trough shadows.
 * - Anisotropic "bowtie" dual-cone specular light reflection anchored to room lighting.
 * - Beveled outer rim highlight simulating heavy 180g vinyl thickness.
 * - Polished chrome turntable spindle pin with specular glint.
 *
 * @param artworkUrl URL of the album cover art.
 * @param songTitle Song title for accessibility descriptions.
 * @param rotation Rotation angle holder, read only inside the disc's graphics
 *   layer block so per-frame updates invalidate just the GPU layer and never
 *   recompose the player.
 * @param size Square dimension of the vinyl record.
 * @param modifier Composable modifier.
 */
@Composable
internal fun VinylRecordView(
    artworkUrl: String?,
    songTitle: String?,
    rotation: FloatState,
    size: Dp,
    modifier: Modifier = Modifier,
    is45Rpm: Boolean = false
) {
    val vinyl = OpenMusicTheme.colors.vinyl

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // 1. Multi-Layered Drop Shadows & Ambient Accent Glow (static under the disc)
        Canvas(modifier = Modifier.size(size * 1.25f)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val recordR = size.toPx() / 2f

            // A. Ambient Accent Glow (barely-there mood light — neutral charcoal/silver lead)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        vinyl.accent.copy(alpha = 0.08f),
                        vinyl.accent.copy(alpha = 0.02f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = recordR * 1.20f
                ),
                radius = recordR * 1.20f,
                center = center
            )

            // B. Soft Diffuse Drop Shadow (feathered falloff, no dark halo)
            val diffuseShadowOffset = Offset(center.x, center.y + 12.dp.toPx())
            drawCircle(
                brush = Brush.radialGradient(
                    0.00f to Color.Black.copy(alpha = 0.52f),
                    0.68f to Color.Black.copy(alpha = 0.22f),
                    1.00f to Color.Transparent,
                    center = diffuseShadowOffset,
                    radius = recordR * 1.12f
                ),
                radius = recordR * 1.12f,
                center = diffuseShadowOffset
            )

            // C. Tight Grounding Contact Shadow (soft-edged grounding pool)
            val contactShadowOffset = Offset(center.x, center.y + 6.dp.toPx())
            drawCircle(
                brush = Brush.radialGradient(
                    0.00f to Color.Black.copy(alpha = 0.65f),
                    0.80f to Color.Black.copy(alpha = 0.35f),
                    1.00f to Color.Transparent,
                    center = contactShadowOffset,
                    radius = recordR * 1.02f
                ),
                radius = recordR * 1.02f,
                center = contactShadowOffset
            )
        }

        // 2. Rotating Vinyl Disc (artwork, micro-grooves, dead-wax bands, and outer rim rotate together).
        // The angle is read inside the layer block: state writes here re-drive
        // only this GPU layer, with zero recomposition of the player UI.
        Box(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    rotationZ = rotation.floatValue
                }
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            val hasArtwork = !artworkUrl.isNullOrBlank()

            if (hasArtwork) {
                // A. Base Album Artwork (1080x1080 high-res picture disc)
                val context = LocalContext.current
                val highResArtworkUrl = remember(artworkUrl) {
                    artworkUrl?.resize(1080, 1080)
                }
                val imageRequest = remember(highResArtworkUrl) {
                    ImageRequest.Builder(context)
                        .data(highResArtworkUrl)
                        .crossfade(true)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .networkCachePolicy(CachePolicy.ENABLED)
                        .build()
                }

                AnimatedContent(
                    targetState = imageRequest,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(450)) togetherWith fadeOut(animationSpec = tween(450))
                    },
                    label = "VinylArtworkCrossfade",
                    modifier = Modifier.fillMaxSize()
                ) { request ->
                    AsyncImage(
                        model = request,
                        contentDescription = songTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                // A. Fallback: Premium Black Vinyl Base with Archival Center Label
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(vinyl.backdrop),
                    contentAlignment = Alignment.Center
                ) {
                    // Deep vinyl radial gradient, dead-wax runout band, & archival center label
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val r = this.size.width / 2f
                        val c = this.center
                        val labelR = r * 0.30f

                        // 1. Pressed black vinyl substrate gradient
                        drawCircle(
                            brush = Brush.radialGradient(
                                0.00f to vinyl.baseStops[0],
                                0.28f to vinyl.baseStops[1],
                                0.65f to vinyl.baseStops[2],
                                0.88f to vinyl.baseStops[3],
                                1.00f to vinyl.baseStops[4],
                                center = c,
                                radius = r
                            ),
                            radius = r,
                            center = c
                        )

                        // 2. Rotational pressed vinyl sheen (subtle accent & silver anisotropic accents)
                        drawCircle(
                            brush = Brush.sweepGradient(
                                0.00f to Color.Transparent,
                                0.12f to vinyl.accent.copy(alpha = 0.07f),
                                0.24f to Color.White.copy(alpha = 0.04f),
                                0.36f to Color.Transparent,
                                0.50f to Color.Transparent,
                                0.62f to vinyl.accent.copy(alpha = 0.07f),
                                0.74f to Color.White.copy(alpha = 0.04f),
                                0.86f to Color.Transparent,
                                1.00f to Color.Transparent
                            ),
                            radius = r * 0.96f,
                            center = c
                        )

                        // 3. Mirror-Gloss Dead-Wax Run-Out Zone (between label and music grooves)
                        // Runout lead-out spiral grooves
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.70f),
                            radius = labelR + 4.dp.toPx(),
                            center = c,
                            style = Stroke(width = 0.8.dp.toPx())
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.08f),
                            radius = labelR + 4.4.dp.toPx(),
                            center = c,
                            style = Stroke(width = 0.4.dp.toPx())
                        )
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.60f),
                            radius = labelR + 8.5.dp.toPx(),
                            center = c,
                            style = Stroke(width = 0.9.dp.toPx())
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.06f),
                            radius = labelR + 8.9.dp.toPx(),
                            center = c,
                            style = Stroke(width = 0.4.dp.toPx())
                        )

                        // 4. Archival Paper Center Label
                        // Rich matte gradient
                        drawCircle(
                            brush = Brush.radialGradient(
                                0.00f to vinyl.labelStops[0],
                                0.65f to vinyl.labelStops[1],
                                0.92f to vinyl.labelStops[2],
                                1.00f to vinyl.labelStops[3],
                                center = c,
                                radius = labelR
                            ),
                            radius = labelR,
                            center = c
                        )

                        // Outer metallic accent foil ring
                        drawCircle(
                            color = vinyl.accent.copy(alpha = 0.75f),
                            radius = labelR,
                            center = c,
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                        // Inner metallic accent pinstripe
                        drawCircle(
                            color = vinyl.labelTextPrimary.copy(alpha = 0.30f),
                            radius = labelR - 2.5.dp.toPx(),
                            center = c,
                            style = Stroke(width = 0.6.dp.toPx())
                        )
                        // Spindle border collar shadow on label
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.50f),
                            radius = (this.size.width * 0.085f) / 2f + 2.dp.toPx(),
                            center = c,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }

                    // Branded Archival Typography on the Center Label (rotates with vinyl)
                    val labelSize = size * 0.30f
                    Box(
                        modifier = Modifier.size(labelSize),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = labelSize * 0.15f)
                        ) {
                            // Top Section: Audiophile Header & Brand
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "AUDIOPHILE PRESSING",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 4.2.sp,
                                        letterSpacing = 0.8.sp
                                    ),
                                    color = vinyl.labelTextSecondary.copy(alpha = 0.75f)
                                )
                                Text(
                                    text = "OPENMUSIC",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 7.5.sp,
                                        letterSpacing = 1.6.sp
                                    ),
                                    color = vinyl.accent
                                )
                            }

                            // Middle Section: Flanking text on sides of center spindle
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = labelSize * 0.09f),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "SIDE A",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 5.sp,
                                        letterSpacing = 0.4.sp
                                    ),
                                    color = vinyl.labelTextSecondary.copy(alpha = 0.85f)
                                )
                                Text(
                                    text = "STEREO",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 5.sp,
                                        letterSpacing = 0.4.sp
                                    ),
                                    color = vinyl.labelTextSecondary.copy(alpha = 0.85f)
                                )
                            }

                            // Bottom Section: Speed & Fidelity
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (is45Rpm) "45 RPM" else "33⅓ RPM",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 6.sp,
                                        letterSpacing = 0.6.sp
                                    ),
                                    color = vinyl.labelTextPrimary.copy(alpha = 0.90f)
                                )
                                Text(
                                    text = "HIGH FIDELITY",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Normal,
                                        fontSize = 4.sp,
                                        letterSpacing = 0.8.sp
                                    ),
                                    color = vinyl.labelTextSecondary.copy(alpha = 0.65f)
                                )
                            }
                        }
                    }
                }
            }

            // B. Translucent Vinyl Overlay Canvas: Dark Acetate Tint, Micro-Grooves & Physical Rim
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = this.size.minDimension / 2f
                val center = Offset(this.size.width / 2f, this.size.height / 2f)

                if (hasArtwork) {
                    // 1. Dark Acetate Tint: rich translucent charcoal finish.
                    // Deepened midrange for vinyl depth, eased outer stop so bright
                    // artwork stays readable instead of crushing to black.
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.00f to Color.Black.copy(alpha = 0.28f),
                            0.16f to Color.Black.copy(alpha = 0.16f),
                            0.68f to Color.Black.copy(alpha = 0.18f),
                            0.88f to Color.Black.copy(alpha = 0.32f),
                            0.96f to Color.Black.copy(alpha = 0.65f),
                            1.00f to vinyl.tint,
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                }

                // 2. Realistic Micro-Groove Bands with organic track groupings
                // When artwork is present: 35 grooves across full disc (0.19f to 0.94f)
                // When fallback black vinyl: 18 spacious grooves across vinyl surface (0.38f to 0.94f) for breathing room
                val grooveCount = if (hasArtwork) 35 else 18
                val minGrooveR = if (hasArtwork) radius * 0.19f else radius * 0.38f
                val maxGrooveR = radius * 0.94f

                for (i in 0 until grooveCount) {
                    val progress = i.toFloat() / (grooveCount - 1)
                    val r = minGrooveR + (maxGrooveR - minGrooveR) * progress

                    // Inter-track separation bands (major rings: 1.4–1.6dp with deeper cut & highlight edge)
                    val isTrackGap = if (hasArtwork) {
                        i == 9 || i == 18 || i == 27
                    } else {
                        i == 5 || i == 11
                    }

                    if (isTrackGap) {
                        // Thicker, pronounced major separation ring (1.5dp) with stronger dark depth
                        drawCircle(
                            color = Color.Black.copy(alpha = if (hasArtwork) 0.42f else 0.60f),
                            radius = r,
                            center = center,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                        // Very subtle highlight edge catching light naturally
                        drawCircle(
                            color = Color.White.copy(alpha = if (hasArtwork) 0.16f else 0.26f),
                            radius = r + 0.55.dp.toPx(),
                            center = center,
                            style = Stroke(width = 0.5.dp.toPx())
                        )
                    } else {
                        // Subtle organic modulation for natural pressed-vinyl hierarchy
                        val modulation = (kotlin.math.sin(i * 1.8f) * 0.035f).toFloat()
                        val shadowAlpha = if (hasArtwork) {
                            (0.22f + modulation).coerceIn(0.16f, 0.28f)
                        } else {
                            (0.36f + modulation).coerceIn(0.28f, 0.44f)
                        }
                        val highlightAlpha = if (hasArtwork) {
                            (0.11f + modulation * 0.5f).coerceIn(0.08f, 0.16f)
                        } else {
                            (0.22f + modulation * 0.6f).coerceIn(0.16f, 0.28f)
                        }

                        // Fine micro-groove trough shadow (thin and subtle)
                        drawCircle(
                            color = Color.Black.copy(alpha = shadowAlpha),
                            radius = r,
                            center = center,
                            style = Stroke(width = 0.45.dp.toPx())
                        )
                        // Fine micro-groove ridge highlight (thin and subtle)
                        drawCircle(
                            color = Color.White.copy(alpha = highlightAlpha),
                            radius = r + 0.35.dp.toPx(),
                            center = center,
                            style = Stroke(width = 0.35.dp.toPx())
                        )
                    }
                }

                // 3. Physical Outer Rim Lip (180g heavy vinyl record thickness)
                drawCircle(
                    color = vinyl.edge,
                    radius = radius - 1.dp.toPx(),
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
                // Subtle accent bead along the rim
                drawCircle(
                    color = vinyl.accent.copy(alpha = 0.12f),
                    radius = radius - 2.5.dp.toPx(),
                    center = center,
                    style = Stroke(width = 0.75.dp.toPx())
                )

                // 4. Run-out groove inner boundary ring (for picture disc)
                if (hasArtwork) {
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.40f),
                        radius = radius * 0.16f,
                        center = center,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
            }

            // C. Spindle Collar Ring (embossed metallic collar on the disc)
            val spindleSize = size * 0.085f
            Box(
                modifier = Modifier
                    .size(spindleSize)
                    .clip(CircleShape)
                    .background(
                        brush = Brush.sweepGradient(
                            0.0f to vinyl.spindleStops[0],
                            0.25f to vinyl.spindleStops[1],
                            0.5f to vinyl.spindleStops[2],
                            0.75f to vinyl.spindleStops[3],
                            1.0f to vinyl.spindleStops[4]
                        )
                    )
                    .padding(2.5.dp),
                contentAlignment = Alignment.Center
            ) {
                // Pitch black bore
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(vinyl.bore)
                )
            }
        }

        // 3. Physical Lighting & Acetate Gloss Overlays (STATIC, anchored to room lighting)
        Canvas(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
        ) {
            val radius = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // A. Soft Overhead Key-Light: Subtle static linear gradient (top-left +0.03 white to bottom-right -0.10 black)
            drawCircle(
                brush = Brush.linearGradient(
                    0.0f to Color.White.copy(alpha = 0.03f),
                    0.5f to Color.Transparent,
                    1.0f to Color.Black.copy(alpha = 0.10f),
                    start = Offset(0f, 0f),
                    end = Offset(this.size.width, this.size.height)
                ),
                radius = radius,
                center = center
            )

            // B. Primary Anisotropic "Bowtie" Specular Light Reflection (toned down for realistic vinyl sheen)
            // Anchored diagonally across room light axis (top-left ~38° to bottom-right ~218°)
            drawCircle(
                brush = Brush.sweepGradient(
                    0.00f to Color.Transparent,
                    0.06f to Color.White.copy(alpha = 0.015f),
                    0.10f to Color.White.copy(alpha = 0.08f),
                    0.14f to vinyl.sheenAccent.copy(alpha = 0.03f),
                    0.18f to Color.Transparent,
                    0.32f to Color.Transparent,
                    0.36f to Color.White.copy(alpha = 0.02f),
                    0.40f to Color.Transparent,
                    0.50f to Color.Transparent,
                    0.56f to Color.White.copy(alpha = 0.015f),
                    0.60f to Color.White.copy(alpha = 0.08f),
                    0.64f to vinyl.sheenAccent.copy(alpha = 0.03f),
                    0.68f to Color.Transparent,
                    0.82f to Color.Transparent,
                    0.86f to Color.White.copy(alpha = 0.02f),
                    0.90f to Color.Transparent,
                    1.00f to Color.Transparent
                ),
                radius = radius * 0.98f,
                center = center
            )

            // C. Directional Rim Light (subtle overhead glint with bottom edge shadow preserved)
            drawCircle(
                brush = Brush.sweepGradient(
                    0.00f to Color.White.copy(alpha = 0.14f),
                    0.25f to Color.White.copy(alpha = 0.03f),
                    0.50f to Color.Black.copy(alpha = 0.45f),
                    0.75f to Color.White.copy(alpha = 0.03f),
                    1.00f to Color.White.copy(alpha = 0.14f)
                ),
                radius = radius - 1.5.dp.toPx(),
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }

        // 4. Refined Stationary Dark-Anodized Center Hub + Machined Spindle Pin (~10.5% of disc)
        val hubSize = size * 0.105f
        val hubRingSize = hubSize * 0.78f
        val spindleMetalSize = hubRingSize * 0.48f
        val spindleCoreSize = spindleMetalSize * 0.30f

        Box(
            modifier = Modifier
                .size(hubSize)
                .shadow(elevation = 6.dp, shape = CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(CircleShape)
                .background(
                    brush = Brush.radialGradient(
                        0.0f to Color(0xFF34343D),
                        0.60f to Color(0xFF141419),
                        1.0f to Color(0xFF070709)
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(hubRingSize)
                    .clip(CircleShape)
                    .background(
                        brush = Brush.radialGradient(
                            0.0f to Color.White.copy(alpha = 0.06f),
                            1.0f to Color.Black.copy(alpha = 0.38f)
                        )
                    )
                    .border(0.75.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(spindleMetalSize)
                        .shadow(elevation = 2.dp, shape = CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                        .clip(CircleShape)
                        .background(
                            brush = Brush.radialGradient(
                                0.0f to Color(0xFFFFFFFF),
                                0.44f to Color(0xFFCFD0D8),
                                0.82f to Color(0xFF6D6D7A),
                                1.0f to Color(0xFF24242C)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(spindleCoreSize)
                            .clip(CircleShape)
                            .background(Color(0xFF141418))
                    )
                }
            }
        }
    }
}
