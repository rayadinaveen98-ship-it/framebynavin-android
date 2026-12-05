package com.framebynavin.app.ui

import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/** Screen 01 / D11: founder-approved Living Signature 04.2, Living intensity.
 * Coordinates are in the original 108-unit logo viewBox. All animated paths
 * remain in the same layer tree: no assembled-logo substitution or crossfade.
 * Normal launch policy, opt-in sound and reduced-motion behavior are unchanged.
 */
internal object P3SignatureTimeline {
    const val DURATION_MS = 4_000L
    const val REDUCED_DURATION_MS = 350L

    data class PanelSpec(
        val start: Long, val end: Long, val x: Float, val y: Float,
        val rotation: Float, val initialScale: Float,
        val cx: Float, val cy: Float, val bend: Float,
    )
    data class PanelFrame(
        val x: Float, val y: Float, val rotation: Float, val scale: Float,
        val opacity: Float, val highlight: Float,
    )
    val panels = listOf(
        PanelSpec(100L, 1690L, -34f, -31f, -12f, .77f, 54f, 31f, 11f),
        PanelSpec(300L, 1840L, 40f, -6f, 10f, .76f, 45f, 55f, -9f),
        PanelSpec(510L, 2050L, -30f, 36f, -9f, .80f, 55f, 75f, 12f),
    )

    /** Quintic smoothstep: zero velocity and acceleration at either endpoint. */
    fun smooth(ms: Long, start: Long, end: Long): Float {
        val p = ((ms - start).toDouble() / (end - start).coerceAtLeast(1L)).coerceIn(0.0, 1.0)
        return (p * p * p * (10.0 + p * (-15.0 + 6.0 * p))).toFloat().coerceIn(0f, 1f)
    }

    fun panel(ms: Long, index: Int): PanelFrame {
        val spec = panels[index]
        val p = smooth(ms, spec.start, spec.end)
        val remaining = 1f - p
        // Exact endpoints avoid residual floating-point trigonometric motion.
        val arc = if (p == 0f || p == 1f) 0f else sin(PI * p).toFloat()
        val turn = if (p == 0f || p == 1f) 0f else sin(2 * PI * p).toFloat()
        return PanelFrame(
            x = spec.x * remaining + spec.bend * arc,
            y = spec.y * remaining - (if (index == 1) -7f else 8f) * arc,
            rotation = spec.rotation * remaining + turn * .85f,
            scale = 1f - (1f - spec.initialScale) * remaining,
            opacity = smooth(ms, spec.start, spec.start + 620L),
            highlight = smooth(ms, spec.start + 150L, spec.start + 700L) *
                (1f - smooth(ms, spec.end - 300L, spec.end + 350L)) * .65f,
        )
    }

    fun top(ms: Long) = smooth(ms, panels[0].start, panels[0].end)
    fun middle(ms: Long) = smooth(ms, panels[1].start, panels[1].end)
    fun lower(ms: Long) = smooth(ms, panels[2].start, panels[2].end)
    fun spine(ms: Long) = smooth(ms, 900L, 2210L)
    fun wordmark(ms: Long) = smooth(ms, 1680L, 2670L)
    fun tagline(ms: Long) = smooth(ms, 2240L, 3100L)
    fun markScale(ms: Long) = .93f + .07f * smooth(ms, 0L, 2520L)
    fun compositionY(ms: Long) = 6f * (1f - smooth(ms, 0L, 2450L))
    fun atmosphere(ms: Long) = .25f + .5f * smooth(ms, 300L, 2100L)
    fun light(ms: Long) = smooth(ms, 280L, 1300L) * (1f - .63f * smooth(ms, 2400L, 3450L))
}

private val livingBase = Color(0xFF0C0D11)
private val livingPanelDrawables = listOf(
    R.drawable.p3_backlot_top_panel,
    R.drawable.p3_backlot_middle_panel,
    R.drawable.p3_backlot_lower_panel,
)
private val livingEdgePaths = listOf(
    "M27,21 C27,16 31,15 37,15 H70 C77,15 81,19 81,25",
    "M27,49 C27,45 30,43 34,43 H55 C60,43 63,46 63,51",
    "M27,74 C27,70 30,68 35,67 L75,62 C81,61 84,65 84,69",
)

/** Elliptical radial light. No offscreen blur or additional image assets. */
internal fun DrawScope.livingGlow(
    center: Offset, rx: Float, ry: Float, brush: Brush, opacity: Float,
) {
    if (opacity <= 0f || rx <= 0f || ry <= 0f) return
    scale(rx, ry, pivot = center) {
        // The shader's normalized center/radius are mapped along with the circle.
        // A local origin is used so gradient and circle centers stay coincident.
        drawContext.transform.translate(center.x, center.y)
        try {
            drawCircle(brush = brush, radius = 1f, center = Offset.Zero, alpha = opacity)
        } finally {
            drawContext.transform.translate(-center.x, -center.y)
        }
    }
}

@Composable
private fun LivingAtmosphere(ms: Long) {
    val base = remember {
        Brush.radialGradient(
            0f to Color(0xFF202235), .48f to Color(0xFF14151E), 1f to livingBase,
            center = Offset.Zero, radius = 1f,
        )
    }
    val blue = remember {
        Brush.radialGradient(
            listOf(Color(0xFF687BFF).copy(alpha = .22f), Color(0xFF687BFF).copy(alpha = 0f)),
            center = Offset.Zero, radius = 1f,
        )
    }
    val warm = remember {
        Brush.radialGradient(
            listOf(Color(0xFFEAA18A).copy(alpha = .16f), Color(0xFFEAA18A).copy(alpha = 0f)),
            center = Offset.Zero, radius = 1f,
        )
    }
    Canvas(Modifier.fillMaxSize()) {
        val unit = minOf(size.width / 360f, 1.dp.toPx())
        val origin = Offset(size.width / 2f - 180f * unit, size.height / 2f - 390f * unit)
        fun at(x: Float, y: Float) = origin + Offset(x * unit, y * unit)
        val top = P3SignatureTimeline.panel(ms, 0)
        val lower = P3SignatureTimeline.panel(ms, 2)
        val light = P3SignatureTimeline.light(ms)
        livingGlow(at(180f, 360f), 216f * unit, 230f * unit, base, P3SignatureTimeline.atmosphere(ms))
        livingGlow(at(157f + top.x * .7f, 337f + top.y * .7f), 115f * unit, 105f * unit, blue, light * .9f)
        livingGlow(at(190f + lower.x * .7f, 380f + lower.y * .7f), 100f * unit, 100f * unit, warm, light * .73f)
    }
}

@Composable
internal fun LivingPanel(
    index: Int, ms: Long, extraRotation: Float = 0f,
    extraScale: Float = 1f, extraHighlight: Float = 0f,
) {
    val spec = P3SignatureTimeline.panels[index]
    val frame = P3SignatureTimeline.panel(ms, index)
    val highlight = (frame.highlight + extraHighlight).coerceIn(0f, 1f)
    val edge = remember(index) { PathParser().parsePathString(livingEdgePaths[index]).toPath() }
    val edgeBrush = remember {
        Brush.linearGradient(
            0f to Color.White.copy(alpha = .44f),
            .4f to Color.White.copy(alpha = .04f),
            1f to Color.White.copy(alpha = 0f),
            start = Offset.Zero, end = Offset(108f, 108f),
        )
    }
    Box(Modifier.fillMaxSize().graphicsLayer {
        transformOrigin = TransformOrigin(spec.cx / 108f, spec.cy / 108f)
        alpha = frame.opacity
        translationX = frame.x * size.width / 108f
        translationY = frame.y * size.height / 108f
        rotationZ = frame.rotation + extraRotation
        scaleX = frame.scale * extraScale
        scaleY = frame.scale * extraScale
    }) {
        Image(painterResource(livingPanelDrawables[index]), contentDescription = null,
            modifier = Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            if (highlight > 0f) {
                scale(size.width / 108f, size.height / 108f, pivot = Offset.Zero) {
                    drawPath(edge, edgeBrush, alpha = highlight,
                        style = Stroke(width = .65f, cap = StrokeCap.Round))
                }
            }
        }
    }
}

@Composable
internal fun P3BacklotSignatureWelcome(onFinished: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f
            ) == 0f
        }.getOrDefault(false)
    }
    var elapsed by remember { mutableLongStateOf(0L) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            // Show the complete static brand immediately; accessibility avoids
            // both panel motion and a forced four-second startup delay.
            delay(P3SignatureTimeline.REDUCED_DURATION_MS)
            onFinished()
        } else {
            // Keep the existing opt-in launch sound. A failing audio source must
            // never prevent the actual app from opening.
            val track = withContext(Dispatchers.Default) {
                runCatching { V199WelcomeSound.prepare(context) }.getOrNull()
            }
            val startedNs = SystemClock.elapsedRealtimeNanos()
            try {
                runCatching { track?.play() }
                while (elapsed < P3SignatureTimeline.DURATION_MS) {
                    withFrameNanos {
                        elapsed = ((SystemClock.elapsedRealtimeNanos() - startedNs) / 1_000_000L)
                            .coerceAtMost(P3SignatureTimeline.DURATION_MS)
                    }
                }
            } finally {
                runCatching { track?.stop() }
                runCatching { track?.release() }
            }
            onFinished()
        }
    }


    val ms = if (reducedMotion) P3SignatureTimeline.DURATION_MS else elapsed
    val wordmark = P3SignatureTimeline.wordmark(ms)
    val tagline = P3SignatureTimeline.tagline(ms)

    Box(Modifier.fillMaxSize().background(livingBase), contentAlignment = Alignment.Center) {
        LivingAtmosphere(ms)
        Column(
            modifier = Modifier.graphicsLayer {
                translationY = P3SignatureTimeline.compositionY(ms).dp.toPx()
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(152.dp).graphicsLayer {
                scaleX = P3SignatureTimeline.markScale(ms)
                scaleY = P3SignatureTimeline.markScale(ms)
            }, contentAlignment = Alignment.Center) {
                if (reducedMotion) {
                    // Static accessibility path only; never swaps into the moving path.
                    Image(painterResource(R.drawable.backlot_v198_brand_mark),
                        contentDescription = "Backlot logo", modifier = Modifier.fillMaxSize())
                } else {
                    Image(painterResource(R.drawable.p3_backlot_spine),
                        contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer {
                            alpha = P3SignatureTimeline.spine(ms)
                        })
                    for (index in livingPanelDrawables.indices) {
                        LivingPanel(index, ms)
                    }
                }
            }
            Spacer(Modifier.height(1.dp))
            Text(
                text = "Backlot",
                modifier = Modifier.graphicsLayer {
                    alpha = wordmark
                    translationY = (9f * (1f - wordmark)).dp.toPx()
                },
                color = Color(0xFFF6F4F2),
                fontSize = 32.sp, fontWeight = FontWeight.SemiBold,
                letterSpacing = (-.75f + 1.5f * (1f - wordmark)).sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(11.dp))
            Text(
                text = "BUILT FOR CREATORS",
                modifier = Modifier.graphicsLayer {
                    alpha = tagline
                    translationY = (4f * (1f - tagline)).dp.toPx()
                },
                color = Color(0xFFAAA7AF),
                fontSize = 10.sp, fontWeight = FontWeight.Medium,
                letterSpacing = (2.4f + 1.25f * (1f - tagline)).sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}
