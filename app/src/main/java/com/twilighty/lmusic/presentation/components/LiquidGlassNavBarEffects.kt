package com.twilighty.lmusic.presentation.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.RuntimeShader
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/*
 * "Liquid glass effects" for the bottom bar (Settings › Appearance, off by default).
 *
 * The plain glass bar (PlayerInternalNavigationBar.kt) is a Haze blur with a tint, a sheen and a rim.
 * This mode keeps Haze as the backdrop source and adds:
 *
 *  1. Refraction. The Haze output (blurred less than usual, so there is detail left to bend) is drawn
 *     in its own layer and run through one AGSL shader. The shader treats the bar as a rounded-rect
 *     lens: inside a rim band along the outline each pixel samples the backdrop further inside, by an
 *     amount that is large at the edge and falls to nothing in the middle. Red and blue are sampled
 *     slightly further/nearer than green (dispersion) and the rim gets a top-left specular highlight.
 *  2. A droplet. The selected-tab capsule is a second, smaller lens in the same shader pass. It lifts
 *     while a finger is down, stretches with its speed and settles with an overshoot.
 *  3. Squish. The bar and the pressed icon answer a touch with a short spring.
 *
 * Nothing here runs on its own: the shader re-runs when Haze redraws the backdrop or while a spring
 * is moving, and every spring settles and stops. Battery saver turns the mode off, "remove
 * animations" keeps the lens but drops the motion, and a shader that fails to compile falls back to
 * the plain glass bar.
 */

/** Blur behind the refractive bar. Much lighter than [LiquidGlassBlurRadius]: a heavy blur hides the bending. */
internal val LiquidGlassRefractiveBlurRadius = 9.dp

/** Depth of the bar's refracting rim, and how far the backdrop is displaced at the very edge. */
private val BarLensBand = 18.dp
private val BarLensStrength = 22.dp

/** The same for the droplet over the selected tab. */
private val DropletLensBand = 10.dp
private val DropletLensStrength = 9.dp

/** Width of the specular highlight hugging each rim. */
private val SpecularRimWidth = 2.5.dp

/** How far the droplet grows on each side while a finger is down. */
private val DropletLiftGrowX = 5.dp
private val DropletLiftGrowY = 5.dp

/** Droplet stretch while moving: reaches [DropletMaxStretch] at about this many dp per second. */
private val DropletStretchSpeed = 2400.dp
private const val DropletMaxStretch = 0.26f
private const val DropletSquash = 0.5f

/** Bar scale change at a full press: a little shorter and a touch wider, like pressing on gel. */
private const val BarPressScaleX = 0.012f
private const val BarPressScaleY = -0.045f

private const val LensShaderInput = "content"

/**
 * One pass over the bar's blurred backdrop. All distances are pixels of the layer.
 *
 * Kept deliberately simple: AGSL errors only show at runtime. Every uniform declared here is read in
 * main() and set in [LiquidGlassNavBarState.lensRenderEffect]; setting a uniform the shader does not
 * have throws.
 */
private const val LiquidGlassLensShaderSource = """
uniform shader content;
uniform float4 barRect;
uniform float4 barRadii;
uniform float2 barLens;
uniform float4 dropRect;
uniform float2 dropLens;
uniform float4 dropLook;
uniform float4 optics;

float3 lensField(float2 p, float2 halfSize, float4 r) {
    float2 side = (p.x > 0.0) ? r.yz : r.xw;
    float rad = (p.y > 0.0) ? side.y : side.x;
    float2 q = abs(p) - halfSize + float2(rad, rad);
    float2 s = float2((p.x < 0.0) ? -1.0 : 1.0, (p.y < 0.0) ? -1.0 : 1.0);
    float2 n = float2(0.0, 1.0);
    if (q.x > 0.0 && q.y > 0.0) {
        n = q / max(length(q), 0.0001);
    } else if (q.x > q.y) {
        n = float2(1.0, 0.0);
    }
    float d = min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0, 0.0))) - rad;
    return float3(d, n * s);
}

half4 main(float2 xy) {
    float2 light = float2(-0.7071, -0.7071);

    float2 barHalf = (barRect.zw - barRect.xy) * 0.5;
    float2 barCenter = (barRect.xy + barRect.zw) * 0.5;
    float3 bf = lensField(xy - barCenter, barHalf, barRadii);
    float bt = clamp(1.0 + bf.x / barLens.x, 0.0, 1.0);
    float bk = 1.0 - sqrt(1.0 - bt * bt);
    float2 bend = -bf.yz * (barLens.y * bk);

    float2 dropHalf = (dropRect.zw - dropRect.xy) * 0.5;
    float2 dropCenter = (dropRect.xy + dropRect.zw) * 0.5;
    float dropRad = min(dropHalf.x, dropHalf.y);
    float2 dp = xy - dropCenter;
    float3 df = lensField(dp, dropHalf, float4(dropRad, dropRad, dropRad, dropRad));
    float inside = (1.0 - smoothstep(-1.5, 0.5, df.x)) * dropLook.x;
    float dt = clamp(1.0 + df.x / dropLens.x, 0.0, 1.0);
    float dk = 1.0 - sqrt(1.0 - dt * dt);
    bend += (-df.yz * (dropLens.y * dk) - dp * dropLook.y) * inside;

    float4 mid = float4(content.eval(xy + bend));
    float red = float4(content.eval(xy + bend * (1.0 + optics.x))).r;
    float blue = float4(content.eval(xy + bend * (1.0 - optics.x))).b;
    float3 rgb = float3(red, mid.g, blue);

    float barFacing = dot(bf.yz, light);
    float barSpec = smoothstep(-optics.z, 0.0, bf.x)
        * (max(barFacing, 0.0) + 0.35 * max(-barFacing, 0.0));
    float dropFacing = dot(df.yz, light);
    float dropSpec = smoothstep(-optics.z, 0.0, df.x)
        * (max(dropFacing, 0.0) + 0.45 * max(-dropFacing, 0.0)) * inside;
    float add = optics.y * (barSpec + dropSpec) + dropLook.w * inside;

    float outside = step(0.0, df.x) * (1.0 - smoothstep(0.0, dropLens.x, df.x));
    float shade = optics.w * dropLook.x * dropLook.z * outside;

    rgb = rgb * (1.0 - shade) + float3(add, add, add) * mid.a;
    return half4(clamp(float4(rgb, mid.a), 0.0, 1.0));
}
"""

/**
 * State shared between the bar's glass modifier (squish), the tab row (touch, droplet) and the
 * refractive backdrop while liquid glass effects are on. It exists only while the mode is in effect:
 * [rememberLiquidGlassNavBarState] returns null when it is off, in battery saver, or when the shader
 * could not be created, and every caller treats null as "the plain glass bar".
 */
@Stable
internal class LiquidGlassNavBarState(
    private val shader: RuntimeShader,
    /** False when the system has animations removed: the lens stays, squish and stretch go. */
    val motion: Boolean,
    private val scope: CoroutineScope
) {
    /** 0 = released, 1 = a finger is on the bar. Overshoots slightly while it settles. */
    val press = Animatable(0f)

    /** The tab row inside the backdrop, in the backdrop's pixels. */
    var rowBounds by mutableStateOf(Rect.Zero)
    private var itemCount by mutableIntStateOf(0)
    private var dropletX by mutableStateOf<Animatable<Float, AnimationVector1D>?>(null)
    private var dropletAlpha by mutableStateOf<Animatable<Float, AnimationVector1D>?>(null)

    /** Set when a uniform or the effect could not be built; the backdrop then stays un-refracted. */
    private var broken = false

    fun attachDroplet(
        x: Animatable<Float, AnimationVector1D>,
        alpha: Animatable<Float, AnimationVector1D>,
        count: Int
    ) {
        dropletX = x
        dropletAlpha = alpha
        itemCount = count
    }

    fun detachDroplet(x: Animatable<Float, AnimationVector1D>) {
        if (dropletX === x) {
            dropletX = null
            dropletAlpha = null
        }
    }

    fun onPress() {
        if (!motion) return
        scope.launch { press.animateTo(1f, PressSpring) }
    }

    fun onRelease() {
        if (!motion) return
        scope.launch { press.animateTo(0f, ReleaseSpring) }
    }

    /**
     * The droplet capsule in the tab row's pixels. Shared by the row (which draws its tint and
     * border) and the shader (which bends the backdrop inside it), so the two always line up.
     */
    fun dropletGeometry(
        centerX: Float,
        velocity: Float,
        rowWidth: Float,
        rowHeight: Float,
        count: Int,
        density: Density
    ): NavBarLensGeometry? = with(density) {
        navBarLensGeometry(
            centerX = centerX,
            rowWidth = rowWidth,
            rowHeight = rowHeight,
            itemCount = count,
            insetX = LiquidGlassLensInsetX.toPx(),
            insetY = LiquidGlassLensInsetY.toPx(),
            maxWidth = LiquidGlassLensMaxWidth.toPx(),
            stretch = if (motion) {
                navBarLensStretch(
                    velocity = velocity,
                    velocityPerUnit = DropletStretchSpeed.toPx() / DropletMaxStretch,
                    maxStretch = DropletMaxStretch
                )
            } else {
                0f
            },
            squash = DropletSquash,
            lift = if (motion) press.value else 0f,
            liftGrowX = DropletLiftGrowX.toPx(),
            liftGrowY = DropletLiftGrowY.toPx()
        )
    }

    /** Applies the press squish to the bar's layer. */
    fun applyBarSquish(layer: GraphicsLayerScope) {
        if (!motion) return
        val amount = press.value
        layer.scaleX = liquidPressScale(amount, BarPressScaleX)
        layer.scaleY = liquidPressScale(amount, BarPressScaleY)
    }

    /**
     * The lens effect for the backdrop layer. Called from a `graphicsLayer` block, so it re-runs only
     * when something it read changed (layer size, a moving spring, the row's bounds). Returns null,
     * leaving the blurred backdrop as it is, if the effect cannot be built.
     */
    fun lensRenderEffect(
        layer: GraphicsLayerScope,
        fullWidth: Boolean,
        topRadius: Dp,
        bottomRadius: Dp,
        darkGlass: Boolean
    ): RenderEffect? {
        if (broken) return null
        val width = layer.size.width
        val height = layer.size.height
        if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f) return null

        val row = rowBounds
        val pill = dropletX
        val alpha = (dropletAlpha?.value ?: 0f).coerceIn(0f, 1f)
        val droplet = if (pill != null && alpha > 0f && row.width > 0f && row.height > 0f) {
            dropletGeometry(
                centerX = pill.value,
                velocity = pill.velocity,
                rowWidth = row.width,
                rowHeight = row.height,
                count = itemCount,
                density = layer
            )
        } else {
            null
        }
        val lift = if (motion) press.value.coerceIn(0f, 1f) else 0f

        return runCatching {
            with(layer) {
                val band = min(BarLensBand.toPx(), height * 0.45f).coerceAtLeast(1f)
                val box = liquidLensBox(width, height, fullWidth, overhang = band * 2f)
                val boxWidth = box[2] - box[0]
                val boxHeight = box[3] - box[1]
                val top = clampLensCornerRadius(topRadius.toPx(), boxWidth, boxHeight)
                val bottom = if (fullWidth) 0f else clampLensCornerRadius(bottomRadius.toPx(), boxWidth, boxHeight)
                shader.setFloatUniform("barRect", box[0], box[1], box[2], box[3])
                shader.setFloatUniform("barRadii", top, top, bottom, bottom)
                shader.setFloatUniform("barLens", band, BarLensStrength.toPx())

                if (droplet != null) {
                    val left = row.left + droplet.left
                    val topEdge = row.top + droplet.top
                    shader.setFloatUniform(
                        "dropRect",
                        left,
                        topEdge,
                        left + droplet.width,
                        topEdge + droplet.height
                    )
                    val dropBand = min(DropletLensBand.toPx(), droplet.height * 0.4f).coerceAtLeast(1f)
                    shader.setFloatUniform(
                        "dropLens",
                        dropBand,
                        DropletLensStrength.toPx() * (0.65f + 0.35f * lift)
                    )
                    shader.setFloatUniform(
                        "dropLook",
                        alpha,
                        0.04f + 0.05f * lift, // magnification towards the droplet's centre
                        lift,
                        (if (darkGlass) 0.035f else 0.05f) * lift // a lifted droplet catches more light
                    )
                } else {
                    shader.setFloatUniform("dropRect", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("dropLens", 1f, 0f)
                    shader.setFloatUniform("dropLook", 0f, 0f, 0f, 0f)
                }
                shader.setFloatUniform(
                    "optics",
                    0.12f, // dispersion: red/blue sample this much further/nearer than green
                    if (darkGlass) 0.13f else 0.2f, // specular strength
                    SpecularRimWidth.toPx().coerceAtLeast(1f),
                    if (darkGlass) 0.16f else 0.09f // shade around a lifted droplet
                )
            }
            // The effect copies the uniforms, so a new one is needed whenever they change.
            android.graphics.RenderEffect
                .createRuntimeShaderEffect(shader, LensShaderInput)
                .asComposeRenderEffect()
        }.getOrElse {
            broken = true
            null
        }
    }

    private companion object {
        val PressSpring = spring<Float>(dampingRatio = 0.6f, stiffness = 700f)
        // Low damping: the bar and droplet wobble once or twice past rest, then stop.
        val ReleaseSpring = spring<Float>(dampingRatio = 0.4f, stiffness = 260f)
    }
}

/**
 * The liquid glass state for the bottom bar, or null when the plain glass bar should be used:
 * the setting is off, battery saver is on, or this device cannot build the lens shader.
 */
@Composable
internal fun rememberLiquidGlassNavBarState(enabled: Boolean): LiquidGlassNavBarState? {
    if (!enabled) return null
    val context = LocalContext.current
    val powerSave = rememberPowerSaveMode(context)
    var animationsRemoved by remember { mutableStateOf(systemAnimationsRemoved(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        animationsRemoved = systemAnimationsRemoved(context)
    }
    val scope = rememberCoroutineScope()
    // A shader that does not compile must never crash the app: no shader, no liquid mode.
    val shader = remember { runCatching { RuntimeShader(LiquidGlassLensShaderSource) }.getOrNull() }
    if (powerSave || shader == null) return null
    return remember(shader, animationsRemoved, scope) {
        LiquidGlassNavBarState(shader = shader, motion = !animationsRemoved, scope = scope)
    }
}

/**
 * The refractive backdrop of the bar: Haze's blurred, tinted copy of the page, bent by the lens
 * shader, with the bar's sheen on top. It sits behind the tab row as a sibling, so icons and labels
 * are never run through the shader. The parent clips it to the bar's shape.
 */
@Composable
internal fun LiquidGlassNavBarBackdrop(
    state: LiquidGlassNavBarState,
    hazeState: HazeState,
    colors: LiquidGlassNavBarColors,
    fullWidth: Boolean,
    topCornerRadiusProvider: () -> Dp,
    bottomCornerRadiusProvider: () -> Dp,
    modifier: Modifier = Modifier
) {
    val darkGlass = colors.background.luminance() < 0.5f
    val style = remember(colors) {
        HazeStyle(
            backgroundColor = colors.background,
            // A little clearer than the plain bar so the bent backdrop reads through the tint.
            tints = listOf(HazeTint(colors.tint.copy(alpha = colors.tint.alpha * 0.85f))),
            blurRadius = LiquidGlassRefractiveBlurRadius,
            noiseFactor = 0.03f,
            fallbackTint = HazeTint(colors.fallbackTint)
        )
    }
    Box(
        modifier = modifier
            .drawWithCache {
                val sheenBrush = Brush.verticalGradient(
                    0f to colors.innerHighlight,
                    1f to Color.Transparent,
                    startY = 0f,
                    endY = (size.height * 0.55f).coerceAtLeast(1f)
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(sheenBrush)
                }
            }
            .graphicsLayer {
                renderEffect = state.lensRenderEffect(
                    layer = this,
                    fullWidth = fullWidth,
                    topRadius = topCornerRadiusProvider(),
                    bottomRadius = bottomCornerRadiusProvider(),
                    darkGlass = darkGlass
                )
            }
            .hazeEffect(state = hazeState, style = style)
    )
}

private fun systemAnimationsRemoved(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

private fun isPowerSaveMode(context: Context): Boolean = runCatching {
    (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
}.getOrDefault(false)

/** Battery saver state, kept current through the system broadcast while in composition. */
@Composable
private fun rememberPowerSaveMode(context: Context): Boolean {
    val appContext = context.applicationContext
    var powerSave by remember(appContext) { mutableStateOf(isPowerSaveMode(appContext)) }
    DisposableEffect(appContext) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                powerSave = isPowerSaveMode(appContext)
            }
        }
        val registered = runCatching {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }.isSuccess
        powerSave = isPowerSaveMode(appContext)
        onDispose {
            if (registered) runCatching { appContext.unregisterReceiver(receiver) }
        }
    }
    return powerSave
}
