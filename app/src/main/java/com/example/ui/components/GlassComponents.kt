package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.BrandOrangeEnd
import com.example.ui.theme.BrandOrangeGlow
import com.example.ui.theme.BrandOrangeMid
import com.example.ui.theme.BrandOrangeStart
import com.example.ui.theme.ChakraPetchFontFamily
import com.example.ui.theme.LauncherGlassBorder
import com.example.ui.theme.LauncherGlassFill
import com.example.ui.theme.LauncherObsidian
import com.example.ui.theme.SecondaryButtonBorder
import com.example.ui.theme.SecondaryButtonFill
import com.example.ui.theme.TextOnOrange
import com.example.ui.theme.TextPrimary
import kotlin.math.sin
import kotlin.random.Random

private data class AmbientParticle(
    val xFraction: Float,
    val yOffset: Float,
    val speedFactor: Float,
    val radiusDp: Float,
    val alpha: Float,
    val driftPhase: Float,
)

@Composable
fun LauncherBackdrop(
    @DrawableRes fallbackRes: Int,
    remoteUrl: String?,
    dimAlpha: Float = 0.28f,
    showParticles: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(fallbackRes) else null
    val model: Any = if (!remoteUrl.isNullOrBlank()) remoteUrl else fallbackRes

    Box(modifier = modifier.fillMaxSize().background(LauncherObsidian)) {
        AsyncImage(
            model = model,
            contentDescription = null,
            placeholder = previewPainter,
            error = previewPainter ?: painterResource(fallbackRes),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Subtle atmospheric vignette for crisp text contrast without dulling the artwork
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = (dimAlpha + 0.12f).coerceAtMost(0.85f)),
                        0.4f to Color.Black.copy(alpha = dimAlpha),
                        1f to Color.Black.copy(alpha = (dimAlpha + 0.28f).coerceAtMost(0.92f)),
                    ),
                ),
        )

        if (showParticles) {
            AtmosphericParticlesOverlay(modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
fun AtmosphericParticlesOverlay(modifier: Modifier = Modifier) {
    val particles = remember {
        val rng = Random(42)
        List(44) {
            AmbientParticle(
                xFraction = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                speedFactor = 0.35f + rng.nextFloat() * 0.9f,
                radiusDp = 1.1f + rng.nextFloat() * 2.6f,
                alpha = 0.28f + rng.nextFloat() * 0.58f,
                driftPhase = rng.nextFloat() * 6.283f,
            )
        }
    }
    val transition = rememberInfiniteTransition(label = "ambient_particles")
    val tick by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "particle_tick",
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        particles.forEach { p ->
            val y = ((p.yOffset + tick * p.speedFactor) % 1f) * h
            val drift = sin((tick * 6.283f) + p.driftPhase) * 14.dp.toPx()
            val x = (p.xFraction * w + drift).coerceIn(0f, w)
            drawCircle(
                color = Color.White.copy(alpha = p.alpha),
                radius = p.radiusDp.dp.toPx(),
                center = Offset(x, y),
            )
        }
    }
}

/**
 * Original floating server emblem + wordmark (transparent overlay — works over both dark
 * street scenes and bright sunset skylines). Replaces itself with the backend logo URL
 * when configured from the Admin Panel.
 */
@Composable
fun ServerBrandLogo(
    serverName: String,
    logoUrl: String?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val displayTitle = serverName.ifBlank { "ميامي ار بي" }
    val containsArabic = remember(displayTitle) {
        displayTitle.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }
    }
    if (!logoUrl.isNullOrBlank()) {
        AsyncImage(
            model = logoUrl,
            contentDescription = displayTitle,
            contentScale = ContentScale.Fit,
            modifier = modifier.height(if (compact) 46.dp else 64.dp),
        )
        return
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        // Custom vector horizon crest badge
        val badgeSize = if (compact) 38.dp else 50.dp
        Box(
            modifier = Modifier
                .size(badgeSize)
                .shadow(elevation = 10.dp, shape = CircleShape, ambientColor = BrandOrangeGlow, spotColor = BrandOrangeGlow)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF141B29), Color(0xFF0A0D13)),
                    ),
                )
                .border(
                    width = 2.dp,
                    brush = Brush.linearGradient(listOf(BrandOrangeStart, BrandOrangeEnd)),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(badgeSize * 0.68f)) {
                val cw = size.width
                val ch = size.height
                // Rising sunset half-disc
                drawCircle(
                    brush = Brush.verticalGradient(listOf(BrandOrangeStart, BrandOrangeEnd)),
                    radius = cw * 0.34f,
                    center = Offset(cw * 0.5f, ch * 0.56f),
                )
                // Sleek horizon skyline slash / wave
                val road = Path().apply {
                    moveTo(cw * 0.08f, ch * 0.72f)
                    lineTo(cw * 0.92f, ch * 0.72f)
                    lineTo(cw * 0.78f, ch * 0.88f)
                    lineTo(cw * 0.22f, ch * 0.88f)
                    close()
                }
                drawPath(road, color = Color(0xFF0A0D13))
                // Twin road dashes
                drawLine(
                    color = BrandOrangeStart,
                    start = Offset(cw * 0.32f, ch * 0.8f),
                    end = Offset(cw * 0.68f, ch * 0.8f),
                    strokeWidth = cw * 0.06f,
                )
            }
        }

        Spacer(modifier = Modifier.width(if (compact) 8.dp else 12.dp))

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = 0.56f), Color.Black.copy(alpha = 0.22f)),
                    ),
                )
                .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = 4.dp),
        ) {
            if (containsArabic) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = displayTitle,
                        fontFamily = com.example.ui.theme.CairoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = if (compact) 20.sp else 27.sp,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                Brush.linearGradient(listOf(BrandOrangeStart, BrandOrangeEnd)),
                            )
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = "RP",
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compact) 11.sp else 14.sp,
                            color = TextOnOrange,
                        )
                    }
                }
            } else {
                val upper = displayTitle.uppercase()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val parts = upper.split(" ").filter { it.isNotBlank() }
                    val mainPart = parts.firstOrNull() ?: "MIAMI"
                    val suffixPart = parts.drop(1).joinToString(" ").ifBlank { "RP" }

                    Text(
                        text = mainPart,
                        fontFamily = ChakraPetchFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (compact) 20.sp else 28.sp,
                        letterSpacing = 1.6.sp,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                Brush.linearGradient(listOf(BrandOrangeStart, BrandOrangeEnd)),
                            )
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = suffixPart,
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compact) 12.sp else 15.sp,
                            color = TextOnOrange,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    fillColor: Color = LauncherGlassFill,
    borderColor: Color = LauncherGlassBorder,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier,
        shape = shape,
        color = fillColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 12.dp,
    ) {
        Box(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun OrangeGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 58.dp,
    cornerRadius: Dp = 18.dp,
    showPlayBadge: Boolean = false,
    leadingIcon: ImageVector? = null,
    testTag: String? = null,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val gradient = if (enabled) {
        Brush.horizontalGradient(listOf(BrandOrangeEnd, BrandOrangeMid, BrandOrangeStart))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF4F5561), Color(0xFF3A3F49)))
    }

    Box(
        modifier = modifier
            .height(height)
            .shadow(
                elevation = if (enabled) 14.dp else 0.dp,
                shape = shape,
                ambientColor = BrandOrangeGlow,
                spotColor = BrandOrangeGlow,
            )
            .clip(shape)
            .background(gradient)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = null,
                indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                onClick = onClick,
            )
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (enabled) TextOnOrange else Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (showPlayBadge) 21.sp else 16.sp,
                ),
                color = if (enabled) TextOnOrange else Color.White.copy(alpha = 0.6f),
            )
            if (showPlayBadge) {
                Spacer(modifier = Modifier.width(14.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = TextOnOrange,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun DarkGlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp,
    cornerRadius: Dp = 18.dp,
    leadingIcon: ImageVector? = null,
    testTag: String? = null,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier
            .height(height)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(shape)
            .clickable(
                role = Role.Button,
                interactionSource = null,
                indication = ripple(color = Color.White.copy(alpha = 0.16f)),
                onClick = onClick,
            ),
        shape = shape,
        color = SecondaryButtonFill,
        border = BorderStroke(1.dp, SecondaryButtonBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                ),
                color = TextPrimary,
            )
        }
    }
}

@Composable
fun CircleGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = TextPrimary,
    badgeDot: Color? = null,
    testTag: String? = null,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics { this.contentDescription = contentDescription }
            .clip(CircleShape)
            .background(LauncherGlassFill)
            .border(1.dp, LauncherGlassBorder, CircleShape)
            .clickable(
                role = Role.Button,
                interactionSource = null,
                indication = ripple(color = Color.White.copy(alpha = 0.2f)),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        if (badgeDot != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(badgeDot)
                    .border(1.dp, LauncherObsidian, CircleShape),
            )
        }
    }
}

@Composable
fun AnimatedAmberProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp,
) {
    val clamped by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 280),
        label = "dl_progress",
    )
    val shimmerTransition = rememberInfiniteTransition(label = "bar_shimmer")
    val shimmerShift by shimmerTransition.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer_shift",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f)),
    ) {
        val visualFraction = clamped.coerceAtLeast(0.025f)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(visualFraction)
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        listOf(BrandOrangeEnd, BrandOrangeMid, BrandOrangeStart),
                    ),
                ),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width * shimmerShift
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.45f),
                            Color.Transparent,
                        ),
                        startX = centerX - 48.dp.toPx(),
                        endX = centerX + 48.dp.toPx(),
                    ),
                )
            }
        }
    }
}
