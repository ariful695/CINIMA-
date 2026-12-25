package com.ariful.euthopiar.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import com.ariful.euthopiar.R
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.MediaItem
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.NavTab
import com.ariful.euthopiar.data.WatchProgressItem
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private fun computeRubberOffset(raw: Float, maxLimit: Float = 135f): Float {
    if (raw == 0f) return 0f
    val sign = if (raw > 0f) 1f else -1f
    return sign * minOf(maxLimit, abs(raw).pow(0.78f) * 1.15f)
}

/**
 * Matches web `usePageRubber.ts`: whole-page vertical overscroll rubber stretch
 * with overshoot spring snap-back (`dampingRatio = 0.52f, stiffness = 320f`).
 */
@Composable
fun Modifier.rubberPageOverscroll(): Modifier {
    val scope = rememberCoroutineScope()
    val rawOverscroll = remember { mutableFloatStateOf(0f) }
    val visualOffset = remember { Animatable(0f) }

    val connection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val raw = rawOverscroll.floatValue
                if (raw != 0f && ((raw > 0f && available.y < 0f) || (raw < 0f && available.y > 0f))) {
                    val delta = available.y
                    val nextRaw = raw + delta
                    val crossedZero = (raw > 0f && nextRaw <= 0f) || (raw < 0f && nextRaw >= 0f)
                    val consumedY = if (crossedZero) -raw else delta
                    rawOverscroll.floatValue = if (crossedZero) 0f else nextRaw
                    scope.launch {
                        visualOffset.snapTo(computeRubberOffset(rawOverscroll.floatValue))
                    }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && abs(available.y) > 0.4f) {
                    rawOverscroll.floatValue += available.y * 0.55f
                    scope.launch {
                        visualOffset.snapTo(computeRubberOffset(rawOverscroll.floatValue))
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rawOverscroll.floatValue != 0f || abs(visualOffset.value) > 0.5f) {
                    rawOverscroll.floatValue = 0f
                    scope.launch {
                        visualOffset.animateTo(
                            0f,
                            animationSpec = spring(dampingRatio = 0.52f, stiffness = 320f)
                        )
                    }
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (rawOverscroll.floatValue != 0f || abs(visualOffset.value) > 0.5f) {
                    rawOverscroll.floatValue = 0f
                    scope.launch {
                        visualOffset.animateTo(
                            0f,
                            animationSpec = spring(dampingRatio = 0.52f, stiffness = 320f)
                        )
                    }
                }
                return Velocity.Zero
            }
        }
    }

    return this
        .nestedScroll(connection)
        .graphicsLayer {
            val v = visualOffset.value
            translationY = v
            if (abs(v) > 0.5f) {
                transformOrigin = TransformOrigin(0.5f, if (v >= 0f) 0f else 1f)
                scaleY = 1f + (abs(v) / 2600f).coerceAtMost(0.032f)
            }
        }
}

/**
 * Matches web `useLogoRubber.ts`: pullable elastic logo/title with volume-preserving
 * squash & stretch, ±3.2° dynamic tilt, and playful tap-squash overshoot rebound.
 */
@Composable
fun Modifier.elasticLogoRubber(
    activeKey: Any?,
    onPauseAutoRotate: (Boolean) -> Unit = {}
): Modifier {
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    val scaleXAnim = remember { Animatable(1f) }
    val scaleYAnim = remember { Animatable(1f) }
    val rotZAnim = remember { Animatable(0f) }
    val bounceSpring = remember {
        spring<Float>(dampingRatio = 0.42f, stiffness = 280f)
    }

    suspend fun springReset() {
        coroutineScope {
            launch { offsetX.animateTo(0f, bounceSpring) }
            launch { offsetY.animateTo(0f, bounceSpring) }
            launch { scaleXAnim.animateTo(1f, bounceSpring) }
            launch { scaleYAnim.animateTo(1f, bounceSpring) }
            launch { rotZAnim.animateTo(0f, bounceSpring) }
        }
    }

    return this
        .pointerInput(activeKey) {
            detectTapGestures(
                onTap = {
                    scope.launch {
                        scaleXAnim.snapTo(1.07f)
                        scaleYAnim.snapTo(0.92f)
                        springReset()
                    }
                }
            )
        }
        .pointerInput("${activeKey}_drag") {
            var rawDx = 0f
            var rawDy = 0f
            detectDragGestures(
                onDragStart = {
                    rawDx = 0f
                    rawDy = 0f
                    onPauseAutoRotate(true)
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    rawDx += dragAmount.x
                    rawDy += dragAmount.y
                    val rx = (if (rawDx >= 0f) 1f else -1f) * minOf(96f, abs(rawDx).pow(0.76f) * 1.12f)
                    val ry = (if (rawDy >= 0f) 1f else -1f) * minOf(116f, abs(rawDy).pow(0.76f) * 1.12f)
                    val nx = minOf(1f, abs(rx) / 96f)
                    val ny = minOf(1f, abs(ry) / 116f)
                    val sx = (1f + nx * 0.16f - ny * 0.065f).coerceIn(0.90f, 1.18f)
                    val sy = (1f + ny * 0.18f - nx * 0.055f).coerceIn(0.90f, 1.20f)
                    val rot = (rx * 0.04f * (if (ry >= 0f) 1f else -1f)).coerceIn(-3.2f, 3.2f)
                    scope.launch {
                        offsetX.snapTo(rx)
                        offsetY.snapTo(ry)
                        scaleXAnim.snapTo(sx)
                        scaleYAnim.snapTo(sy)
                        rotZAnim.snapTo(rot)
                    }
                },
                onDragEnd = {
                    onPauseAutoRotate(false)
                    scope.launch { springReset() }
                },
                onDragCancel = {
                    onPauseAutoRotate(false)
                    scope.launch { springReset() }
                }
            )
        }
        .graphicsLayer {
            translationX = offsetX.value
            translationY = offsetY.value
            scaleX = scaleXAnim.value
            scaleY = scaleYAnim.value
            rotationZ = rotZAnim.value
        }
}

@Composable
fun rememberSpringTapModifier(onClick: () -> Unit, scaleDown: Float = 0.94f): Modifier {
    val prefsContext = LocalContext.current
    val prefs = remember(prefsContext) { com.ariful.euthopiar.data.AppPreferences(prefsContext) }
    val effectiveScaleDown = if (prefs.getSettingBoolean("reduce_motion", false)) 1f else scaleDown
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) effectiveScaleDown else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "tapScale"
    )
    return Modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
}

/**
 * GPU-composited quintic deceleration curves & springs.
 */
object EuthopiarMotionTokens {
    val EaseOutQuint = androidx.compose.animation.core.CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val AppleDecelCurve = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val SpringPress = spring<Float>(dampingRatio = 0.72f, stiffness = 900f)
    val SpringSheet = spring<Float>(dampingRatio = 0.85f, stiffness = 360f)
    val SpringSmooth = spring<Float>(dampingRatio = 0.82f, stiffness = 420f)
}

@Composable
fun Modifier.gpuStaggeredEntrance(index: Int, maxStagger: Int = 8): Modifier {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        com.ariful.euthopiar.data.AppPreferences(context).getSettingBoolean("reduce_motion", false)
    }
    if (reduceMotion) return this
    val progress = remember { Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 190, easing = EuthopiarMotionTokens.EaseOutQuint)
        )
    }
    return this.graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * 10f
    }
}

/**
 * 10-lobe or 12-lobe cookie/scallop silhouette matching `MusicArtwork.tsx` ScallopArtwork.
 */
class ScallopCookieShape(
    private val lobes: Int = 10,
    private val outerRatio: Float = 0.495f,
    private val innerRatio: Float = 0.422f
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val minDim = minOf(w, h)
        val rOuter = minDim * outerRatio
        val rInner = minDim * innerRatio
        val ctrlR = rOuter + (rOuter - rInner) * 0.48f
        val step = (PI * 2.0) / lobes
        val path = Path()
        for (i in 0 until lobes) {
            val a0 = i * step - PI / 2.0
            val aMid = a0 + step / 2.0
            val a1 = a0 + step
            val x0 = cx + (cos(a0) * rInner).toFloat()
            val y0 = cy + (sin(a0) * rInner).toFloat()
            val xc = cx + (cos(aMid) * ctrlR).toFloat()
            val yc = cy + (sin(aMid) * ctrlR).toFloat()
            val x1 = cx + (cos(a1) * rInner).toFloat()
            val y1 = cy + (sin(a1) * rInner).toFloat()
            if (i == 0) path.moveTo(x0, y0)
            // Promote quadratic Bezier (p0, ctrl, p1) to cubic Bezier
            val c1x = x0 + (2f / 3f) * (xc - x0)
            val c1y = y0 + (2f / 3f) * (yc - y0)
            val c2x = x1 + (2f / 3f) * (xc - x1)
            val c2y = y1 + (2f / 3f) * (yc - y1)
            path.cubicTo(c1x, c1y, c2x, c2y, x1, y1)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * Smooth organic Peanut / Double-Stadium shape matching `MusicArtwork.tsx` PeanutArtwork.
 */
object PeanutDoubleShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0.24f * w, 0.08f * h)
            cubicTo(0.38f * w, 0.03f * h, 0.45f * w, 0.14f * h, 0.50f * w, 0.14f * h)
            cubicTo(0.55f * w, 0.14f * h, 0.62f * w, 0.03f * h, 0.76f * w, 0.08f * h)
            cubicTo(0.92f * w, 0.14f * h, 0.96f * w, 0.34f * h, 0.90f * w, 0.46f * h)
            cubicTo(0.87f * w, 0.50f * h, 0.87f * w, 0.50f * h, 0.90f * w, 0.54f * h)
            cubicTo(0.96f * w, 0.66f * h, 0.92f * w, 0.86f * h, 0.76f * w, 0.92f * h)
            cubicTo(0.62f * w, 0.97f * h, 0.55f * w, 0.86f * h, 0.50f * w, 0.86f * h)
            cubicTo(0.45f * w, 0.86f * h, 0.38f * w, 0.97f * h, 0.24f * w, 0.92f * h)
            cubicTo(0.08f * w, 0.86f * h, 0.04f * w, 0.66f * h, 0.10f * w, 0.54f * h)
            cubicTo(0.13f * w, 0.50f * h, 0.13f * w, 0.50f * h, 0.10f * w, 0.46f * h)
            cubicTo(0.04f * w, 0.34f * h, 0.08f * w, 0.14f * h, 0.24f * w, 0.08f * h)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * Animated 3-bar equalizer (`EqualizerBars` from `MusicArtwork.tsx`).
 */
@Composable
fun EqualizerBars(
    color: Color = Color(0xFFC9BEFF),
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "eqBars")
    val bar1 by infinite.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "eq1"
    )
    val bar2 by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 0.32f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "eq2"
    )
    val bar3 by infinite.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.98f,
        animationSpec = infiniteRepeatable(tween(370), RepeatMode.Reverse),
        label = "eq3"
    )
    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(bar1, bar2, bar3).forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(2.6.dp)
                    .fillMaxHeight(fraction)
                    .clip(RoundedCornerShape(50))
                    .background(color)
            )
        }
    }
}

/**
 * Scallop skip/action button rotating cleanly on tap (`ScallopActionButton`).
 */
@Composable
fun ScallopActionButton(
    icon: ImageVector,
    contentDescription: String,
    rotateDirection: Float = 1f,
    onClick: () -> Unit,
    size: Dp = 54.dp,
    containerColor: Color = Color(0xFF282238),
    iconTint: Color = Color(0xFFDFD7FF)
) {
    val scope = rememberCoroutineScope()
    val rotation = remember { Animatable(0f) }
    val scale = remember { Animatable(1f) }
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                rotationZ = rotation.value
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(ScallopCookieShape(lobes = 10))
            .background(containerColor)
            .clickable {
                onClick()
                scope.launch {
                    launch {
                        scale.snapTo(0.88f)
                        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 340f))
                    }
                    rotation.animateTo(
                        rotation.value + (36f * rotateDirection),
                        spring(dampingRatio = 0.52f, stiffness = 280f)
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier
                .size(size * 0.48f)
                .graphicsLayer { rotationZ = -rotation.value }
        )
    }
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp)
) {
    val transition = rememberInfiniteTransition(label = "liquidShimmer")
    val translate by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF101420),
            Color(0xFF1B2235),
            Color(0xFF101420)
        ),
        start = Offset(translate, 0f),
        end = Offset(translate + 260f, 180f)
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

@Composable
fun CarouselRowHeader(
    title: String,
    subtitle: String? = null,
    rightAction: (@Composable () -> Unit)? = null
) {
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val headerStyle = remember(context) {
        AppPreferences(context).getSettingString("section_label_style", "accent_bar")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            when (headerStyle) {
                "eyebrow" -> {
                    Text(
                        text = (subtitle ?: "CURATED").uppercase(),
                        color = accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3).sp
                    )
                }
                "rule_line" -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 18.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(1.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(accent.copy(alpha = 0.65f), Color.White.copy(alpha = 0.14f), Color.Transparent)
                                    )
                                )
                        )
                    }
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = AvoColors.TextSecondary,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
                else -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(20.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(accent, accent.copy(alpha = 0.55f))
                                    )
                                )
                        )
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 18.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp
                        )
                    }
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = AvoColors.TextSecondary,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(start = 13.5.dp, top = 2.dp)
                        )
                    }
                }
            }
        }
        if (rightAction != null) {
            rightAction()
        }
    }
}

@Composable
fun ResilientUrlImage(
    urls: List<String>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    shape: Shape? = null,
    showShimmerWhileLoading: Boolean = false,
    onImageLoaded: (() -> Unit)? = null,
    loadingContent: (@Composable () -> Unit)? = null,
    fallbackContent: (@Composable () -> Unit)? = null,
    maxSizePx: Int? = null
) {
    val cleanUrls = remember(urls) { urls.map { it.trim() }.filter { it.isNotBlank() }.distinct() }
    if (cleanUrls.isEmpty()) {
        Box(modifier = modifier, contentAlignment = alignment) {
            fallbackContent?.invoke()
        }
        return
    }
    val context = LocalContext.current
    var attemptIndex by remember(cleanUrls) { mutableIntStateOf(0) }
    val activeUrl = cleanUrls.getOrNull(attemptIndex)

    if (activeUrl == null) {
        Box(modifier = modifier, contentAlignment = alignment) {
            fallbackContent?.invoke()
        }
        return
    }

    var state by remember(activeUrl) { mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty) }
    val request = remember(activeUrl, context, maxSizePx) {
        ImageRequest.Builder(context)
            .data(activeUrl)
            .precision(Precision.INEXACT)
            .apply {
                if (maxSizePx != null && maxSizePx > 0) {
                    size(maxSizePx, maxSizePx)
                }
            }
            .crossfade(180)
            .build()
    }

    Box(modifier = modifier, contentAlignment = alignment) {
        val isLoadingState = state is AsyncImagePainter.State.Loading || state is AsyncImagePainter.State.Empty
        if (isLoadingState) {
            if (showShimmerWhileLoading) {
                ShimmerBox(
                    modifier = Modifier.fillMaxSize(),
                    shape = shape ?: RoundedCornerShape(0.dp)
                )
            } else {
                loadingContent?.invoke()
            }
        }
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = contentScale,
            alignment = alignment,
            onLoading = { state = it },
            onSuccess = {
                state = it
                onImageLoaded?.invoke()
            },
            onError = { err ->
                state = err
                if (activeUrl.contains("image.tmdb.org", ignoreCase = true)) {
                    AvoRepository.preferTmdbImageProxy = true
                }
                attemptIndex += 1
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun ResilientTmdbImage(
    primaryPath: String?,
    secondaryPath: String? = null,
    size: String = "w500",
    serverBaseUrl: String? = null,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    shape: Shape? = null,
    showShimmerWhileLoading: Boolean = false,
    fallbackContent: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val base = serverBaseUrl ?: remember(context) { AppPreferences(context).getServerBaseUrl() }
    val candidates = remember(primaryPath, secondaryPath, size, base, AvoRepository.preferTmdbImageProxy) {
        AvoRepository.tmdbImageCandidates(
            path = primaryPath,
            secondaryPath = secondaryPath,
            size = size,
            serverBaseUrl = base
        )
    }
    ResilientUrlImage(
        urls = candidates,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        alignment = alignment,
        shape = shape,
        showShimmerWhileLoading = showShimmerWhileLoading,
        fallbackContent = fallbackContent
    )
}

@Composable
fun PosterMediaCard(
    item: MediaItem,
    isInWatchlist: Boolean,
    onCardClick: () -> Unit,
    onQuickPlay: () -> Unit,
    onToggleWatchlist: () -> Unit,
    width: Dp = 142.dp
) {
    val tapMod = rememberSpringTapModifier(onClick = onCardClick, scaleDown = 0.96f)
    val scaleContext = LocalContext.current
    val cardScaleMode = remember(scaleContext) {
        AppPreferences(scaleContext).getSettingString("card_scale_mode", "flagship")
    }
    val effectiveWidth = when (cardScaleMode) {
        "compact" -> width * 0.80f
        "balanced" -> width * 0.91f
        else -> width
    }
    val cardShape = RoundedCornerShape(14.dp)

    Box(
        modifier = Modifier
            .width(effectiveWidth)
            .aspectRatio(2f / 3f)
            .then(tapMod)
            .shadow(14.dp, cardShape, spotColor = Color.Black.copy(alpha = 0.85f))
            .clip(cardShape)
            .background(AvoColors.CardDark)
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f))
                ),
                cardShape
            )
    ) {
        ResilientTmdbImage(
            primaryPath = item.posterPath,
            secondaryPath = item.backdropPath,
            size = "w500",
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            shape = cardShape,
            showShimmerWhileLoading = true,
            modifier = Modifier.fillMaxSize(),
            fallbackContent = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF171B2A), Color(0xFF080A10))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.title,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        )

        // Subtle cinema edge scrim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                    )
                )
        )
    }
}

/**
 * Euthopiar-style Ranked Top-10 Poster Card with large overlapping stylized rank numerals.
 */
@Composable
fun RankedPosterMediaCard(
    rank: Int,
    item: MediaItem,
    isInWatchlist: Boolean,
    onCardClick: () -> Unit,
    onQuickPlay: () -> Unit,
    onToggleWatchlist: () -> Unit,
    width: Dp = 136.dp
) {
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val top10Style = remember(context) {
        AppPreferences(context).getSettingString("top10_style", "poster_tinted")
    }
    val cardScaleMode = remember(context) {
        AppPreferences(context).getSettingString("card_scale_mode", "flagship")
    }
    val effectivePosterWidth = when (cardScaleMode) {
        "compact" -> width * 0.82f
        "balanced" -> width * 0.91f
        else -> width
    }
    val posterHeight = effectivePosterWidth * 1.5f
    val rankLeftGutter = if (rank >= 10) 44.dp else 30.dp
    val totalWidth = effectivePosterWidth + rankLeftGutter
    val cardShape = RoundedCornerShape(14.dp)
    val tapMod = rememberSpringTapModifier(onClick = onCardClick, scaleDown = 0.96f)
    val rankText = rank.toString()

    Box(
        modifier = Modifier
            .width(totalWidth)
            .height(posterHeight)
            .then(tapMod)
    ) {
        // Poster sits slightly to the right so the monumental rank numeral overlaps the bottom-left corner cleanly
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(effectivePosterWidth)
                .fillMaxHeight()
                .shadow(14.dp, cardShape, spotColor = Color.Black)
                .clip(cardShape)
                .background(AvoColors.CardDark)
                .border(
                    1.dp,
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
                    ),
                    cardShape
                )
        ) {
            ResilientTmdbImage(
                primaryPath = item.posterPath,
                secondaryPath = item.backdropPath,
                size = "w500",
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                shape = cardShape,
                showShimmerWhileLoading = true,
                modifier = Modifier.fillMaxSize(),
                fallbackContent = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF171B2A), Color(0xFF080A10))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = item.title,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                        )
                    )
            )
        }

        // Euthopiar Monumental Rank Numeral — unique vibrant color per rank (1..10)
        val numeralFontSize = if (rank >= 10) 68.sp else 78.sp
        val (topRankCol, midRankCol, botRankCol) = when (rank) {
            1 -> Triple(Color(0xFFFFE57F), Color(0xFFF59E0B), Color(0xFF78350F)) // Imperial Gold
            2 -> Triple(Color(0xFFFFFFFF), Color(0xFFCBD5E1), Color(0xFF475569)) // Liquid Silver
            3 -> Triple(Color(0xFFFDBA74), Color(0xFFEA580C), Color(0xFF7C2D12)) // Rose Bronze
            4 -> Triple(Color(0xFF67E8F9), Color(0xFF06B6D4), Color(0xFF164E63)) // Electric Cyan
            5 -> Triple(Color(0xFF6EE7B7), Color(0xFF10B981), Color(0xFF064E3B)) // Emerald Mint
            6 -> Triple(Color(0xFFD8B4FE), Color(0xFFA855F7), Color(0xFF4C1D95)) // Violet Orchid
            7 -> Triple(Color(0xFFFDA4AF), Color(0xFFF43F5E), Color(0xFF881337)) // Coral Rose
            8 -> Triple(Color(0xFF93C5FD), Color(0xFF3B82F6), Color(0xFF1E3A8A)) // Sky Azure
            9 -> Triple(Color(0xFFBEF264), Color(0xFF84CC16), Color(0xFF365314)) // Lime Chartreuse
            10 -> Triple(Color(0xFFF0ABFC), Color(0xFFD946EF), Color(0xFF701A75)) // Magenta Fuchsia
            else -> Triple(Color.White, Color(0xFFCBD5E1), Color(0xFF334155))
        }
        val fillBrush = if (top10Style == "poster_tinted") {
            Brush.verticalGradient(listOf(topRankCol, midRankCol, botRankCol))
        } else {
            Brush.verticalGradient(
                listOf(
                    topRankCol.copy(alpha = 0.24f),
                    Color(0xFF080A0F).copy(alpha = 0.90f)
                )
            )
        }
        val strokeColor = if (top10Style == "poster_tinted") {
            Color(0xFF050608).copy(alpha = 0.96f)
        } else {
            midRankCol.copy(alpha = 0.92f)
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-2).dp, y = 10.dp)
                .zIndex(2f)
        ) {
            Text(
                text = rankText,
                style = TextStyle(
                    fontSize = numeralFontSize,
                    fontWeight = FontWeight.Black,
                    letterSpacing = if (rank >= 10) (-5).sp else (-2).sp,
                    color = strokeColor,
                    drawStyle = Stroke(width = 7f, join = StrokeJoin.Round)
                )
            )
            Text(
                text = rankText,
                style = TextStyle(
                    fontSize = numeralFontSize,
                    fontWeight = FontWeight.Black,
                    letterSpacing = if (rank >= 10) (-5).sp else (-2).sp,
                    brush = fillBrush
                )
            )
        }
    }
}

@Composable
fun LandscapeContinueCard(
    progress: WatchProgressItem,
    onResume: () -> Unit,
    onRemove: () -> Unit
) {
    val accent = LocalAccentColor.current
    val ratio = if (progress.durationSec > 0) {
        (progress.currentTimeSec.toFloat() / progress.durationSec.toFloat()).coerceIn(0.05f, 1f)
    } else 0.15f
    val tapMod = rememberSpringTapModifier(onClick = onResume, scaleDown = 0.96f)

    Column(
        modifier = Modifier
            .width(248.dp)
            .then(tapMod)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(AvoColors.CardDark)
                .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(16.dp))
        ) {
            ResilientTmdbImage(
                primaryPath = progress.backdropPath,
                secondaryPath = progress.posterPath,
                size = "w780",
                contentDescription = progress.title,
                contentScale = ContentScale.Crop,
                shape = RoundedCornerShape(16.dp),
                showShimmerWhileLoading = true,
                modifier = Modifier.fillMaxSize(),
                fallbackContent = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF192033), Color(0xFF0A0D16))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = progress.title,
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                        )
                    }
                }
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
            )

            // Type / S·E badge
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (progress.mediaType == MediaType.TV) Icons.Rounded.Tv else Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = if (progress.mediaType == MediaType.TV) {
                        "S${progress.seasonNumber ?: 1} · E${progress.episodeNumber ?: 1}"
                    } else "Movie",
                    color = Color.White,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Remove X button
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.75f))
                    .clickable { onRemove() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }

            // Center play icon
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.7f))
                    .border(1.2.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Resume",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Progress bar
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color.White.copy(alpha = 0.2f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(ratio)
                        .background(accent)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, start = 2.dp, end = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = progress.title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (progress.durationSec > 0) {
                val remainingSec = (progress.durationSec - progress.currentTimeSec).coerceAtLeast(0L)
                Text(
                    text = if (remainingSec == 0L) {
                        "Completed"
                    } else {
                        "${(remainingSec + 59L) / 60L}m left"
                    },
                    color = AvoColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
fun FloatingMobileTopBar(
    scrolled: Boolean,
    onLogoClick: () -> Unit,
    onSearchClick: () -> Unit,
    onProfileClick: () -> Unit
) {
    val scrolledAlpha by animateFloatAsState(
        targetValue = if (scrolled) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "topBarBgAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.Black.copy(alpha = 0.78f * (1f - scrolledAlpha)),
                        Color.Black.copy(alpha = 0.30f * (1f - scrolledAlpha)),
                        Color.Transparent
                    )
                )
            )
            .background(Color(0xEB07080D).copy(alpha = 0.92f * scrolledAlpha))
            .border(0.6.dp, Color.White.copy(alpha = 0.10f * scrolledAlpha))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(60.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .clickable { onLogoClick() }
                .padding(vertical = 4.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color.White.copy(alpha = 0.09f))
                    .border(
                        1.dp,
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.12f))
                        ),
                        RoundedCornerShape(11.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.avoplay_logo),
                    contentDescription = "AVOPLAY",
                    modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp))
                )
            }
            Column {
                Text(
                    text = "AVOPLAY",
                    color = Color.White,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 3.sp
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xBF0E111B))
                    .border(
                        1.dp,
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
                        ),
                        CircleShape
                    )
                    .clickable { onSearchClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.09f))
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.44f), CircleShape)
                    .clickable { onProfileClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = "Profile & Settings",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        }
    }
}

private data class DockEntry(
    val tab: NavTab,
    val label: String,
    val icon: ImageVector
)

private val DOCK_ENTRIES = listOf(
    DockEntry(NavTab.HOME, "Home", Icons.Rounded.Home),
    DockEntry(NavTab.ANIME, "Anime", Icons.Rounded.LocalFireDepartment),
    DockEntry(NavTab.MUSIC, "Music", Icons.Rounded.MusicNote),
    DockEntry(NavTab.LIVE, "Live TV", Icons.Rounded.LiveTv),
    DockEntry(NavTab.DOWNLOADS, "Vault", Icons.Rounded.Download)
)

@Composable
fun FloatingBottomDock(
    visible: Boolean,
    activeTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
    navbarStyle: String = "floating",
    glassStyle: String = "liquid",
    uiBlurEnabled: Boolean = true,
    activeDownloadsCount: Int = 0
) {
    val accent = LocalAccentColor.current
    val isDocked = navbarStyle.equals("docked", ignoreCase = true)
    val dockShape = if (isDocked) RoundedCornerShape(0.dp) else RoundedCornerShape(24.dp)
    val dockBg = when {
        !uiBlurEnabled -> Brush.verticalGradient(listOf(Color(0xFF0A0D16), Color(0xFF080A11)))
        glassStyle.equals("frosted", ignoreCase = true) -> Brush.linearGradient(
            listOf(Color(0xEB151A28), Color(0xDF0C101B), Color(0xEA090C15))
        )
        else -> Brush.linearGradient(
            listOf(
                Color(0xC41A2236),
                Color(0xB80E1422),
                Color(0xCC090D18)
            )
        )
    }
    val dockSheenBrush = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (uiBlurEnabled) 0.16f else 0.06f),
        0.38f to Color(0xFFBAE6FD).copy(alpha = if (uiBlurEnabled) 0.04f else 0.01f),
        1f to Color.Transparent
    )
    // Subtle chromatic prism edge dispersion inspired by rust-glass
    val borderBrush = Brush.linearGradient(
        0f to Color.White.copy(alpha = if (glassStyle.equals("frosted", true)) 0.42f else 0.56f),
        0.26f to Color(0xFF93E0FF).copy(alpha = 0.34f),
        0.52f to Color.White.copy(alpha = 0.10f),
        0.78f to Color(0xFFC4B5FD).copy(alpha = 0.30f),
        1f to Color.White.copy(alpha = 0.38f)
    )
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = spring(stiffness = 350f, dampingRatio = 0.8f)
        ) + fadeIn(tween(180)),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = spring(stiffness = 350f, dampingRatio = 0.85f)
        ) + fadeOut(tween(150)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = if (isDocked) 0.dp else 12.dp, vertical = if (isDocked) 0.dp else 10.dp)
                .height(64.dp)
                .shadow(
                    elevation = if (isDocked) 10.dp else 26.dp,
                    shape = dockShape,
                    ambientColor = Color.Black.copy(alpha = 0.72f),
                    spotColor = Color(0xFF1E293B).copy(alpha = 0.55f)
                )
                .clip(dockShape)
                .background(dockBg)
                .background(dockSheenBrush)
                .border(1.dp, borderBrush, dockShape)
                .padding(horizontal = if (isDocked) 12.dp else 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DOCK_ENTRIES.forEach { entry ->
                val isSelected = activeTab == entry.tab
                val tapMod = rememberSpringTapModifier(
                    onClick = { onSelectTab(entry.tab) },
                    scaleDown = 0.90f
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.09f else 1f,
                    animationSpec = spring(stiffness = 420f, dampingRatio = 0.72f),
                    label = "dockIconScale"
                )
                val fgColor by animateColorAsState(
                    targetValue = if (isSelected) Color.White else AvoColors.TextSecondary,
                    animationSpec = tween(durationMillis = 180),
                    label = "dockFgColor"
                )
                val pillBg = if (isSelected) {
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.32f),
                        0.48f to Color(0xFFE0F2FE).copy(alpha = 0.16f),
                        1f to Color.White.copy(alpha = 0.10f)
                    )
                } else {
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                }

                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .then(tapMod)
                        .clip(RoundedCornerShape(16.dp))
                        .background(pillBg)
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    0.95.dp,
                                    Brush.linearGradient(
                                        0f to Color.White.copy(alpha = 0.72f),
                                        0.35f to Color(0xFFBAE6FD).copy(alpha = 0.38f),
                                        1f to Color.White.copy(alpha = 0.20f)
                                    ),
                                    RoundedCornerShape(16.dp)
                                )
                            } else Modifier
                        )
                        .padding(horizontal = if (isSelected) 14.dp else 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box {
                        Icon(
                            imageVector = entry.icon,
                            contentDescription = entry.label,
                            tint = fgColor,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        if (entry.tab == NavTab.DOWNLOADS && activeDownloadsCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .align(Alignment.TopEnd)
                                    .offset(x = 3.dp, y = (-2).dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF38BDF8))
                                    .border(1.dp, Color(0xFF0A0B10), CircleShape)
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = isSelected,
                        enter = fadeIn(tween(180)) + scaleIn(
                            initialScale = 0.88f,
                            animationSpec = spring(stiffness = 400f, dampingRatio = 0.78f)
                        ),
                        exit = fadeOut(tween(120))
                    ) {
                        Text(
                            text = entry.label,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GenreChipsRow(
    genres: List<com.ariful.euthopiar.data.Genre>,
    selectedId: Int,
    onSelect: (Int) -> Unit
) {
    val accent = LocalAccentColor.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(genres, key = { it.id }) { genre ->
            val selected = genre.id == selectedId
            val tapMod = rememberSpringTapModifier(onClick = { onSelect(genre.id) }, scaleDown = 0.95f)
            Box(
                modifier = Modifier
                    .height(38.dp)
                    .then(tapMod)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (selected) Color.White.copy(alpha = 0.22f)
                        else Color.White.copy(alpha = 0.06f)
                    )
                    .border(
                        1.dp,
                        if (selected) Color.White.copy(alpha = 0.60f) else Color.White.copy(alpha = 0.14f),
                        RoundedCornerShape(50)
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = genre.name,
                    color = if (selected) Color.White else AvoColors.TextSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

/**
 * Material 3 Expressive morphing shape loader: smoothly cycles between
 * a rounded superellipse, 4-lobe clover, 6-scallop flower, and 8-petal burst.
 */
@Composable
fun Material3ExpressiveLoader(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    color: Color = LocalAccentColor.current,
    containerColor: Color = Color.Transparent
) {
    val transition = rememberInfiniteTransition(label = "m3ExpressiveLoader")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "m3MorphPhase"
    )
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "m3MorphRotation"
    )
    val morphPath = remember { Path() }

    Box(
        modifier = modifier
            .size(size)
            .then(
                if (containerColor != Color.Transparent) {
                    Modifier
                        .clip(CircleShape)
                        .background(containerColor)
                        .padding((size * 0.22f))
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val rBase = minOf(w, h) * 0.42f

            // Morph weights across 4 M3 shapes cleanly without abrupt jumps
            val t4 = 0.5f - 0.5f * cos(phase * 2.0 * PI).toFloat()
            val t8 = 0.5f - 0.5f * cos((phase * 2.0 * PI) + PI * 0.65).toFloat()
            val squircleWeight = (1f - t4) * 0.12f

            morphPath.reset()
            val steps = 72
            for (i in 0..steps) {
                val theta = (i.toDouble() / steps.toDouble()) * (2.0 * PI)
                val cosT = cos(theta)
                val sinT = sin(theta)
                val cos4 = cos(4.0 * theta)
                val cos8 = cos(8.0 * theta)
                val squircle = squircleWeight * (cos4.toFloat())
                val clover4 = (t4 * 0.22f) * (cos4.toFloat())
                val scallop8 = (t8 * 0.14f) * (cos8.toFloat())
                val r = rBase * (1f + clover4 + scallop8 - squircle)
                val px = cx + (r * cosT.toFloat())
                val py = cy + (r * sinT.toFloat())
                if (i == 0) morphPath.moveTo(px, py) else morphPath.lineTo(px, py)
            }
            morphPath.close()

            rotate(degrees = rotation, pivot = Offset(cx, cy)) {
                drawPath(path = morphPath, color = color)
            }
        }
    }
}

