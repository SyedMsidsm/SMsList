package com.smlist.app.ui.logo

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.smlist.app.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TickEaseOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@Composable
fun SmOpeningScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }

    val markPaths = remember {
        SmLogoGeometry.MARK_PATHS.map { PathParser().parsePathString(it).toPath() }
    }
    val wordmarkContours = remember {
        SmLogoGeometry.WORDMARK_PATHS.map { letter ->
            SmLogoGeometry.splitContours(letter).map { PathParser().parsePathString(it).toPath() }
        }
    }

    val markProgress = remember { List(4) { Animatable(if (reducedMotion) 1f else 0f) } }
    val wordmarkProgress = remember { List(4) { Animatable(if (reducedMotion) 1f else 0f) } }
    val popScale = remember { Animatable(1f) }
    val screenAlpha = remember { Animatable(if (reducedMotion) 0f else 1f) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            screenAlpha.animateTo(1f, tween(SmLogoGeometry.REDUCED_MOTION_FADE_IN_MS))
            delay(SmLogoGeometry.REDUCED_MOTION_HOLD_MS.toLong())
            screenAlpha.animateTo(0f, tween(SmLogoGeometry.REDUCED_MOTION_FADE_OUT_MS))
            onFinished()
            return@LaunchedEffect
        }

        launch {
            delay(SmLogoGeometry.S_START_MS.toLong())
            markProgress[0].animateTo(1f, tween(SmLogoGeometry.S_DURATION_MS, easing = FastOutSlowInEasing))
        }
        launch {
            delay(SmLogoGeometry.M_START_MS.toLong())
            markProgress[1].animateTo(1f, tween(SmLogoGeometry.M_DURATION_MS, easing = FastOutSlowInEasing))
        }
        launch {
            delay(SmLogoGeometry.TICK_START_MS.toLong())
            markProgress[2].animateTo(1f, tween(SmLogoGeometry.TICK_DURATION_MS, easing = TickEaseOut))
        }
        launch {
            delay(SmLogoGeometry.STEM_START_MS.toLong())
            markProgress[3].animateTo(1f, tween(SmLogoGeometry.STEM_DURATION_MS, easing = LinearOutSlowInEasing))
        }
        launch {
            delay(SmLogoGeometry.POP_START_MS.toLong())
            popScale.animateTo(
                SmLogoGeometry.POP_PEAK_SCALE,
                tween(SmLogoGeometry.POP_DURATION_MS / 2, easing = LinearOutSlowInEasing),
            )
            popScale.animateTo(
                1f,
                tween(SmLogoGeometry.POP_DURATION_MS / 2, easing = FastOutSlowInEasing),
            )
        }
        wordmarkProgress.forEachIndexed { idx, anim ->
            launch {
                val startMs = SmLogoGeometry.WORDMARK_START_MS + idx * SmLogoGeometry.WORDMARK_STAGGER_MS
                delay(startMs.toLong())
                anim.animateTo(
                    1f,
                    tween(SmLogoGeometry.WORDMARK_STROKE_DURATION_MS, easing = LinearOutSlowInEasing),
                )
            }
        }

        delay(SmLogoGeometry.FADE_OUT_START_MS.toLong())
        screenAlpha.animateTo(0f, tween(SmLogoGeometry.FADE_OUT_DURATION_MS))
        onFinished()
    }

    val strokeColor = MaterialTheme.colorScheme.onBackground
    val skipLabel = stringResource(R.string.opening_skip_action)
    val segmentPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .alpha(screenAlpha.value)
            .background(MaterialTheme.colorScheme.background)
            .semantics { contentDescription = skipLabel }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = skipLabel,
                onClick = onFinished,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .width(180.dp)
                .aspectRatio(SmLogoGeometry.CANVAS_SIZE / SmLogoGeometry.STACKED_VIEW_HEIGHT),
        ) {
            val scaleFactor = size.width / SmLogoGeometry.CANVAS_SIZE

            // 1. SM mark with pop scale around its centre (128, 128).
            withTransform({
                scale(scaleFactor, scaleFactor, pivot = androidx.compose.ui.geometry.Offset.Zero)
                scale(
                    scaleX = popScale.value,
                    scaleY = popScale.value,
                    pivot = androidx.compose.ui.geometry.Offset(128f, 128f),
                )
            }) {
                val markStroke = Stroke(
                    width = SmLogoGeometry.STROKE_WIDTH,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                markPaths.forEachIndexed { idx, path ->
                    drawPartialPath(
                        source = path,
                        progress = markProgress[idx].value,
                        color = strokeColor,
                        stroke = markStroke,
                        pathMeasure = pathMeasure,
                        scratch = segmentPath,
                    )
                }
            }

            // 2. "List" wordmark underneath.
            withTransform({
                scale(scaleFactor, scaleFactor, pivot = androidx.compose.ui.geometry.Offset.Zero)
                translate(left = SmLogoGeometry.WORDMARK_TRANSLATE_X, top = SmLogoGeometry.WORDMARK_BASELINE)
                scale(
                    scaleX = SmLogoGeometry.WORDMARK_SCALE,
                    scaleY = SmLogoGeometry.WORDMARK_SCALE,
                    pivot = androidx.compose.ui.geometry.Offset.Zero,
                )
            }) {
                val wordStroke = Stroke(
                    width = SmLogoGeometry.WORDMARK_STROKE_WIDTH,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                wordmarkContours.forEachIndexed { idx, contours ->
                    val p = wordmarkProgress[idx].value
                    contours.forEach { contour ->
                        drawPartialPath(
                            source = contour,
                            progress = p,
                            color = strokeColor,
                            stroke = wordStroke,
                            pathMeasure = pathMeasure,
                            scratch = segmentPath,
                        )
                    }
                }
            }
        }
    }
}

/** Static SM app-icon tile (white SM on Ink in light mode; Ink SM on Paper in dark mode). */
@Composable
fun SmMarkTile(
    size: Dp = 72.dp,
    modifier: Modifier = Modifier,
) {
    val tileColor = MaterialTheme.colorScheme.primary
    val strokeColor = MaterialTheme.colorScheme.onPrimary
    val markPaths = remember {
        SmLogoGeometry.MARK_PATHS.map { PathParser().parsePathString(it).toPath() }
    }
    val logoDescription = stringResource(R.string.cd_sm_logo)

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.24f))
            .background(tileColor)
            .semantics { contentDescription = logoDescription },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scaleFactor = this.size.width / SmLogoGeometry.CANVAS_SIZE
            withTransform({
                scale(scaleFactor, scaleFactor, pivot = androidx.compose.ui.geometry.Offset.Zero)
            }) {
                val stroke = Stroke(
                    width = SmLogoGeometry.STROKE_WIDTH,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                markPaths.forEach { path ->
                    drawPath(path = path, color = strokeColor, style = stroke)
                }
            }
        }
    }
}

private fun DrawScope.drawPartialPath(
    source: Path,
    progress: Float,
    color: Color,
    stroke: Stroke,
    pathMeasure: PathMeasure,
    scratch: Path,
) {
    if (progress <= 0f) return
    if (progress >= 1f) {
        drawPath(path = source, color = color, style = stroke)
        return
    }
    pathMeasure.setPath(source, forceClosed = false)
    scratch.reset()
    pathMeasure.getSegment(
        startDistance = 0f,
        stopDistance = pathMeasure.length * progress,
        destination = scratch,
        startWithMoveTo = true,
    )
    drawPath(path = scratch, color = color, style = stroke)
}
