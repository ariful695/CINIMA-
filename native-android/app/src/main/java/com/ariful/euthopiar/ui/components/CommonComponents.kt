package com.ariful.euthopiar.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
    onHeaderClick: (() -> Unit)? = null,
    rightAction: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (onHeaderClick != null) {
                        Modifier.clickable { onHeaderClick() }
                    } else {
                        Modifier
                    }
                )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(22.dp)
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = AvoColors.TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp)
                )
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
            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .networkCachePolicy(coil.request.CachePolicy.ENABLED)
            .apply {
                if (maxSizePx != null && maxSizePx > 0) {
                    size(maxSizePx, maxSizePx)
                }
            }
            .crossfade(65)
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
    maxSizePx: Int? = null,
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
        maxSizePx = maxSizePx,
        fallbackContent = fallbackContent
    )
}

fun preloadPosterBatch(
    context: android.content.Context,
    items: List<MediaItem>,
    serverBaseUrl: String = AppPreferences(context).getServerBaseUrl(),
    limit: Int = 24
) {
    if (items.isEmpty()) return
    val loader = coil.Coil.imageLoader(context)
    items.take(limit).forEach { item ->
        val url = AvoRepository.tmdbImageCandidates(
            path = item.posterPath,
            secondaryPath = item.backdropPath,
            size = "w342",
            serverBaseUrl = serverBaseUrl
        ).firstOrNull() ?: return@forEach
        val req = ImageRequest.Builder(context)
            .data(url)
            .precision(Precision.INEXACT)
            .size(360, 540)
            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .build()
        loader.enqueue(req)
    }
}

@Composable
fun PosterMediaCard(
    item: MediaItem,
    isInWatchlist: Boolean,
    onCardClick: () -> Unit,
    onQuickPlay: () -> Unit,
    onToggleWatchlist: () -> Unit,
    width: Dp = 112.dp
) {
    val tapMod = rememberSpringTapModifier(onClick = onCardClick, scaleDown = 0.96f)
    val scaleContext = LocalContext.current
    val cardScaleMode = remember(scaleContext) {
        AppPreferences(scaleContext).getSettingString("card_scale_mode", "flagship")
    }
    val effectiveWidth = when (cardScaleMode) {
        "compact" -> width * 0.86f
        "balanced" -> width * 0.94f
        else -> width
    }
    val effectiveHeight = effectiveWidth * (160f / 112f)
    val cardShape = RoundedCornerShape(14.dp)

    Box(
        modifier = Modifier
            .width(effectiveWidth)
            .height(effectiveHeight)
            .then(tapMod)
            .shadow(4.dp, cardShape, spotColor = Color.Black.copy(alpha = 0.65f))
            .clip(cardShape)
            .background(AvoColors.CardDark)
            .border(
                1.dp,
                Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.42f),
                    0.35f to Color(0xFF67E8F9).copy(alpha = 0.24f),
                    0.7f to Color(0xFFA78BFA).copy(alpha = 0.16f),
                    1f to Color.White.copy(alpha = 0.10f)
                ),
                cardShape
            )
    ) {
        ResilientTmdbImage(
            primaryPath = item.posterPath,
            secondaryPath = item.backdropPath,
            size = "w342",
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            shape = cardShape,
            showShimmerWhileLoading = true,
            maxSizePx = 380,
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
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        )

        // Subtle top-edge luminous glass sheen + bottom depth gradient
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.10f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                    )
                )
        )

        // Top-left compact frosted Rating Pill
        if (item.voteAverage > 0.0) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xB8090B12))
                    .border(0.6.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(7.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = AvoColors.ImdbYellow,
                    modifier = Modifier.size(9.5.dp)
                )
                Text(
                    text = String.format(java.util.Locale.US, "%.1f", item.voteAverage),
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Top-right smart Hindi / Anime / 720p frosted micro-badge
        val isHindiCard = remember(item.originalLanguage, item.title) {
            item.originalLanguage.equals("hi", true) ||
                item.title.contains("hindi", ignoreCase = true)
        }
        val isAnimeCard = remember(item.genreIds, item.originalLanguage, item.title) {
            AvoRepository.isLikelyAnimeTarget(item.genreIds, item.originalLanguage, item.title)
        }
        val badgePair: Pair<String, Color>? = when {
            isHindiCard -> "HINDI" to Color(0xFF10B981)
            isAnimeCard -> "ANIME" to Color(0xFF8B5CF6)
            item.voteAverage >= 7.0 -> "720p" to Color(0xFF06B6D4)
            else -> null
        }
        badgePair?.let { (badgeLabel, badgeTint) ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(badgeTint.copy(alpha = 0.34f))
                    .border(0.7.dp, badgeTint.copy(alpha = 0.78f), RoundedCornerShape(7.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badgeLabel,
                    color = Color.White,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.2.sp
                )
            }
        }
    }
}

/**
 * Apple TV Top-10 Card with clean inset top-left rank number inside a sleek rounded card.
 */
@Composable
fun RankedPosterMediaCard(
    rank: Int,
    item: MediaItem,
    isInWatchlist: Boolean,
    onCardClick: () -> Unit,
    onQuickPlay: () -> Unit,
    onToggleWatchlist: () -> Unit,
    width: Dp = 112.dp
) {
    val context = LocalContext.current
    val cardScaleMode = remember(context) {
        AppPreferences(context).getSettingString("card_scale_mode", "flagship")
    }
    val effectiveWidth = when (cardScaleMode) {
        "compact" -> width * 0.86f
        "balanced" -> width * 0.94f
        else -> width
    }
    val cardHeight = effectiveWidth * (160f / 112f)
    val cardShape = RoundedCornerShape(14.dp)
    val tapMod = rememberSpringTapModifier(onClick = onCardClick, scaleDown = 0.96f)

    Box(
        modifier = Modifier
            .width(effectiveWidth)
            .height(cardHeight)
            .then(tapMod)
            .shadow(6.dp, cardShape, spotColor = Color.Black.copy(alpha = 0.72f))
            .clip(cardShape)
            .background(AvoColors.CardDark)
            .border(
                1.dp,
                Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.44f),
                    0.4f to Color(0xFF67E8F9).copy(alpha = 0.25f),
                    0.75f to Color(0xFFA78BFA).copy(alpha = 0.18f),
                    1f to Color.White.copy(alpha = 0.10f)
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
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        )

        // Subtle top-left vignette for crisp rank number contrast
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .align(Alignment.TopStart)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent)
                    )
                )
        )

        // Bottom cinema legibility gradient + crisp title
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.72f),
                            Color.Black.copy(alpha = 0.94f)
                        )
                    )
                )
        )

        // Clean Apple TV Top-10 Rank Number in top-left corner
        Text(
            text = rank.toString(),
            style = TextStyle(
                color = Color.White.copy(alpha = 0.94f),
                fontSize = if (rank >= 10) 24.sp else 28.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.8).sp,
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.75f),
                    offset = Offset(0f, 3f),
                    blurRadius = 10f
                )
            ),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 11.dp, top = 7.dp)
                .zIndex(2f)
        )

        Text(
            text = item.title.uppercase(),
            color = Color.White,
            fontSize = 11.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.2.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .zIndex(2f)
        )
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
    title: String = "Home",
    profileInitials: String = "",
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
                        Color.Black.copy(alpha = 0.54f * (1f - scrolledAlpha)),
                        Color.Black.copy(alpha = 0.18f * (1f - scrolledAlpha)),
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
                .height(62.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.45f),
                        offset = Offset(0f, 2f),
                        blurRadius = 10f
                    )
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onLogoClick() }
            )

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xD89BB1F7),
                                Color(0xD8768EE0)
                            )
                        )
                    )
                    .border(0.9.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                    .clickable { onProfileClick() },
                contentAlignment = Alignment.Center
            ) {
                if (profileInitials.isNotBlank()) {
                    Text(
                        text = profileInitials,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = "Profile & Settings",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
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
    val appleLiquidBlue = Color(0xFF38A7FF)
    val isDocked = navbarStyle.equals("docked", ignoreCase = true)
    val pillShape = if (isDocked) RoundedCornerShape(0.dp) else RoundedCornerShape(50)

    val glassFill = when {
        !uiBlurEnabled -> Brush.verticalGradient(listOf(Color(0xF00B0D14), Color(0xF507080D)))
        glassStyle.equals("frosted", ignoreCase = true) -> Brush.verticalGradient(
            listOf(Color(0xD8202533), Color(0xDE131722))
        )
        else -> Brush.verticalGradient(
            listOf(Color(0xBE1C202B), Color(0xCC11141C))
        )
    }
    val glassSheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (uiBlurEnabled) 0.14f else 0.05f),
        0.42f to Color.White.copy(alpha = 0.02f),
        1f to Color.Transparent
    )
    val rimBorder = Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.42f),
        0.35f to Color.White.copy(alpha = 0.16f),
        0.70f to Color.White.copy(alpha = 0.10f),
        1f to Color.White.copy(alpha = 0.34f)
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
                .padding(
                    horizontal = if (isDocked) 0.dp else 16.dp,
                    vertical = if (isDocked) 0.dp else 8.dp
                ),
            horizontalArrangement = Arrangement.spacedBy(if (isDocked) 0.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left/Main Liquid Glass Capsule with gliding morphing pill & active glow indicator
            val activeDockIdx = DOCK_ENTRIES.indexOfFirst { it.tab == activeTab }
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .height(62.dp)
                    .shadow(
                        elevation = if (isDocked) 10.dp else 22.dp,
                        shape = pillShape,
                        ambientColor = Color.Black.copy(alpha = 0.72f),
                        spotColor = Color.Black.copy(alpha = 0.75f)
                    )
                    .clip(pillShape)
                    .background(glassFill)
                    .background(glassSheen)
                    .border(0.95.dp, rimBorder, pillShape)
                    .padding(horizontal = 5.dp, vertical = 4.dp)
            ) {
                val tabWidth = maxWidth / DOCK_ENTRIES.size.coerceAtLeast(1)
                val indicatorOffsetX by animateDpAsState(
                    targetValue = if (activeDockIdx >= 0) tabWidth * activeDockIdx else 0.dp,
                    animationSpec = spring(
                        dampingRatio = 0.76f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "dockPillSlideX"
                )
                val indicatorAlpha by animateFloatAsState(
                    targetValue = if (activeDockIdx >= 0) 1f else 0f,
                    animationSpec = tween(180),
                    label = "dockPillAlpha"
                )

                if (indicatorAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffsetX)
                            .width(tabWidth)
                            .fillMaxHeight()
                            .graphicsLayer { alpha = indicatorAlpha }
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF38BDF8).copy(alpha = 0.22f),
                                        Color(0xFF8B5CF6).copy(alpha = 0.14f),
                                        Color.White.copy(alpha = 0.08f)
                                    )
                                )
                            )
                            .border(
                                0.8.dp,
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF67E8F9).copy(alpha = 0.65f),
                                        Color.White.copy(alpha = 0.34f),
                                        Color(0xFFA78BFA).copy(alpha = 0.45f)
                                    )
                                ),
                                RoundedCornerShape(50)
                            )
                    ) {
                        // Top glowing pill rim bar
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 2.dp)
                                .width(22.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF22D3EE), Color(0xFFE0F2FE), Color(0xFFA78BFA))
                                    )
                                )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DOCK_ENTRIES.forEach { entry ->
                        val isSelected = activeTab == entry.tab
                        val tapMod = rememberSpringTapModifier(
                            onClick = { onSelectTab(entry.tab) },
                            scaleDown = 0.91f
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.09f else 1f,
                            animationSpec = spring(stiffness = 420f, dampingRatio = 0.72f),
                            label = "dockIconScale"
                        )
                        val fgColor by animateColorAsState(
                            targetValue = if (isSelected) Color(0xFF7DD3FC) else Color.White.copy(alpha = 0.88f),
                            animationSpec = tween(durationMillis = 180),
                            label = "dockFgColor"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .then(tapMod)
                                .padding(horizontal = 2.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box {
                                Icon(
                                    imageVector = entry.icon,
                                    contentDescription = entry.label,
                                    tint = fgColor,
                                    modifier = Modifier
                                        .size(21.dp)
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
                                            .background(appleLiquidBlue)
                                            .border(1.dp, Color(0xFF0A0B10), CircleShape)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = entry.label,
                                color = fgColor,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Detached Liquid Glass Search Orb (reusing existing Search icon, no extra icons added)
            val isSearchSelected = activeTab == NavTab.SEARCH
            val searchTap = rememberSpringTapModifier(
                onClick = { onSelectTab(NavTab.SEARCH) },
                scaleDown = 0.90f
            )
            val searchFgColor by animateColorAsState(
                targetValue = if (isSearchSelected) appleLiquidBlue else Color.White.copy(alpha = 0.92f),
                animationSpec = tween(durationMillis = 180),
                label = "searchOrbFgColor"
            )
            val searchScale by animateFloatAsState(
                targetValue = if (isSearchSelected) 1.07f else 1f,
                animationSpec = spring(stiffness = 420f, dampingRatio = 0.72f),
                label = "searchOrbScale"
            )
            val searchShape = if (isDocked) RoundedCornerShape(0.dp) else CircleShape

            Box(
                modifier = Modifier
                    .size(width = if (isDocked) 56.dp else 60.dp, height = 60.dp)
                    .then(searchTap)
                    .shadow(
                        elevation = if (isDocked) 10.dp else 24.dp,
                        shape = searchShape,
                        ambientColor = Color.Black.copy(alpha = 0.72f),
                        spotColor = Color.Black.copy(alpha = 0.75f)
                    )
                    .clip(searchShape)
                    .background(glassFill)
                    .background(glassSheen)
                    .border(
                        0.9.dp,
                        if (isSearchSelected) {
                            Brush.verticalGradient(listOf(appleLiquidBlue.copy(alpha = 0.75f), Color.White.copy(alpha = 0.25f)))
                        } else rimBorder,
                        searchShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSearchSelected) {
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.11f))
                                )
                            } else {
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = searchFgColor,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer {
                                scaleX = searchScale
                                scaleY = searchScale
                            }
                    )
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
 * Material 3 Expressive 7-shape morphing loading indicator:
 * smoothly cycles across SoftBurst, Cookie9Sided, Pentagon, Pill,
 * Sunny, Cookie4Sided, and Oval while rotating continuously.
 */
@Composable
fun Material3ExpressiveLoader(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    color: Color = LocalAccentColor.current,
    containerColor: Color = Color.Transparent,
    animate: Boolean = true
) {
    val morphPhase: Float
    val rotationDeg: Float
    if (animate) {
        val transition = rememberInfiniteTransition(label = "m3ExpressiveLoader")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 7f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4550, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "m3MorphPhase"
        )
        val rot by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4550, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "m3MorphRotation"
        )
        morphPhase = p
        rotationDeg = rot
    } else {
        morphPhase = 0f
        rotationDeg = 0f
    }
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
            val rBase = minOf(w, h) * 0.43f

            fun shapeRadius(shapeIdx: Int, theta: Double): Float {
                val c = cos(theta)
                val s = sin(theta)
                return when (shapeIdx % 7) {
                    // 0: SoftBurst (10-point soft rounded starburst)
                    0 -> (0.85 + 0.15 * cos(10.0 * theta)).toFloat()
                    // 1: Cookie9Sided (9-lobed scalloped cookie)
                    1 -> (0.87 + 0.13 * cos(9.0 * theta)).toFloat()
                    // 2: Pentagon (5-sided rounded polygon)
                    2 -> {
                        val sector = (2.0 * PI) / 5.0
                        val local = ((theta % sector) + sector) % sector - (sector / 2.0)
                        val poly = (cos(PI / 5.0) / cos(local)).coerceIn(0.65, 1.05)
                        (0.62 * poly + 0.30).toFloat()
                    }
                    // 3: Pill (rounded capsule / stadium)
                    3 -> {
                        val ax = abs(c) / 1.04
                        val ay = abs(s) / 0.56
                        val denom = (ax.pow(3.2) + ay.pow(3.2)).coerceAtLeast(1e-6)
                        (denom.pow(-1.0 / 3.2)).toFloat().coerceIn(0.48f, 1.05f)
                    }
                    // 4: Sunny (8-ray rounded sun)
                    4 -> (0.82 + 0.18 * cos(8.0 * theta)).toFloat()
                    // 5: Cookie4Sided (4-lobe rounded clover/cookie)
                    5 -> (0.79 + 0.21 * cos(4.0 * theta)).toFloat()
                    // 6: Oval (soft organic oval)
                    else -> {
                        val ax = abs(c) / 1.02
                        val ay = abs(s) / 0.72
                        val denom = (ax.pow(2.2) + ay.pow(2.2)).coerceAtLeast(1e-6)
                        (denom.pow(-1.0 / 2.2)).toFloat().coerceIn(0.55f, 1.04f)
                    }
                }
            }

            val wrapped = ((morphPhase % 7f) + 7f) % 7f
            val idxA = wrapped.toInt().coerceIn(0, 6)
            val idxB = (idxA + 1) % 7
            val localT = wrapped - idxA.toFloat()
            val activeT = ((localT - 0.18f) / 0.82f).coerceIn(0f, 1f)
            val easedT = activeT * activeT * (3f - 2f * activeT)
            val beatRotDeg = (idxA.toFloat() + easedT) * (360f / 7f)

            morphPath.reset()
            val steps = 84
            for (i in 0..steps) {
                val theta = (i.toDouble() / steps.toDouble()) * (2.0 * PI)
                val rA = shapeRadius(idxA, theta)
                val rB = shapeRadius(idxB, theta)
                val r = rBase * (rA + (rB - rA) * easedT)
                val px = cx + (r * cos(theta).toFloat())
                val py = cy + (r * sin(theta).toFloat())
                if (i == 0) morphPath.moveTo(px, py) else morphPath.lineTo(px, py)
            }
            morphPath.close()

            rotate(degrees = rotationDeg + beatRotDeg, pivot = Offset(cx, cy)) {
                drawPath(path = morphPath, color = color)
            }
        }
    }
}

