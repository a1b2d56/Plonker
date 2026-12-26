package com.music.bitchord.ui.components

import android.provider.Settings
import com.music.bitchord.ui.player.PlayerBackHandler
import com.music.bitchord.ui.utils.containSheetGestures
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.colorControls
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.backdrop.backdrops.SnapshotBackdrop
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.STEADY_WAIT_POPOVER_MS
import com.music.bitchord.ui.motion.awaitSteadyTransitionStart
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * The colours of an iOS-style menu panel: a charcoal or frost slab with its
 * own label greys, rather than the theme's surface roles — the panel floats
 * over artwork as often as over a page, and the theme's containers were tuned
 * for neither.
 */
@Immutable
data class IosMenuColors(
    val dark: Boolean,
    val fill: Color,
    val rim: Color,
    val label: Color,
    val secondaryLabel: Color,
    val separator: Color,
    /** The rounded fill under the row a finger is on. */
    val pressed: Color,
)

private val DarkMenu = IosMenuColors(
    dark = true,
    fill = Color(0xFF1C1C1E),
    rim = Color.White.copy(alpha = 0.10f),
    // Keep a little of the frosted background visible through the labels.
    label = Color.White.copy(alpha = 0.75f),
    secondaryLabel = Color.White.copy(alpha = 0.60f),
    separator = Color.White.copy(alpha = 0.10f),
    pressed = Color.White.copy(alpha = 0.10f),
)

/** [DarkMenu] with "Disable blend effects" on: the rows laid over the frost at full strength again. */
private val PlainDarkMenu = DarkMenu.copy(
    label = Color.White,
    secondaryLabel = Color.White.copy(alpha = 0.70f),
)

private val LightMenu = IosMenuColors(
    dark = false,
    fill = Color(0xFFF6F6F7),
    rim = Color.Black.copy(alpha = 0.06f),
    label = Color(0xFF1A1A1A),
    secondaryLabel = Color(0xFF1A1A1A).copy(alpha = 0.55f),
    separator = Color.Black.copy(alpha = 0.09f),
    pressed = Color.Black.copy(alpha = 0.07f),
)

/** The panel colours for the theme in force. */
@Composable
fun iosMenuColors(): IosMenuColors {
    val plain by AppSettings.disableBlendEffects.collectAsStateWithLifecycle()
    return when {
        MaterialTheme.colorScheme.background.luminance() >= 0.5f -> LightMenu
        plain -> PlainDarkMenu
        else -> DarkMenu
    }
}

/** The panel's silhouette: a large, continuously curved corner. */
val IosMenuShape: Shape = RoundedCornerShape(30.dp).continuous()

/** [IosMenuShape]'s plain rounded-rect twin, for a shadow drawn while it scales. */
private val IosMenuShadowShape: Shape = RoundedCornerShape(30.dp)

/** Wide enough for "Remove from listening history" on one line or two. */
val IosMenuWidth = 256.dp

/**
 * Shadow, slab and rim — the menu's material, without its contents.
 *
 * [translucent] lets what is behind show through the slab, as iOS menus do.
 * Something behind has to be blurred for that to read as frost rather than as
 * a page seen through tinted glass, so it is only translucent when it can blur
 * what is under it, under the slab only and for as long as the panel is up:
 * [backdrop] — the player recorded live, blurred with the page's hue drawn up —
 * or else [hazeState], the page's own haze, which every page is a source of.
 *
 * "Reduce dynamic blur" turns the frost off and the slab opaque: an unblurred
 * page seen through it is exactly what the frost was there to prevent.
 */
@Composable
fun Modifier.iosMenuPanel(
    colors: IosMenuColors = iosMenuColors(),
    translucent: Boolean = false,
    backdrop: Backdrop? = null,
    hazeState: HazeState? = null,
    /** Paints the slab in this instead, as the held-item menu does to match its item's plate. */
    fillOverride: Color? = null,
    rimOverride: Color? = null,
    /** False where the caller casts [iosMenuShadow] itself, apart from the panel. */
    castsShadow: Boolean = true,
    /** Dynamic morphing corner radius in pixels; null keeps resting [IosMenuShape]. */
    dynamicCornerPx: (() -> Float)? = null,
): Modifier {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val plain by AppSettings.disableBlendEffects.collectAsStateWithLifecycle()
    val blurs = translucent && !reduceDynamicBlur
    val backdropFrost = blurs && backdrop != null && isGlassSupported()
    val hazeFrost = blurs && !backdropFrost && hazeState != null
    val fill = fillOverride ?: if (backdropFrost || hazeFrost) {
        // Thinner on a dark panel while its rows are blended, which takes them
        // further into the colour behind; plain rows want the denser slab back.
        colors.fill.copy(alpha = if (!colors.dark) 0.72f else if (plain) 0.80f else 0.60f)
    } else {
        colors.fill
    }
    val rimColor = rimOverride ?: colors.rim
    if (dynamicCornerPx == null) {
        val shadowed = if (castsShadow) iosMenuShadow() else this
        val surface = if (hazeFrost) {
            val style = remember(colors, fill) { menuFrost(colors.fill, alpha = fill.alpha) }
            shadowed.clip(IosMenuShape).optimizedHazeEffect(state = hazeState, style = style)
        } else if (backdropFrost) {
            shadowed.menuBackdropFrost(backdrop, IosMenuShape, fill)
        } else {
            shadowed.clip(IosMenuShape).background(fill)
        }
        return surface
            .clip(IosMenuShape)
            .border(0.5.dp, rimColor, IosMenuShape)
    }

    // Morphing slab path: read dynamic corner exclusively in draw/graphicsLayer phases so
    // the glass pours smoothly from a 44dp circle out to 30dp corners without per-frame recomposition.
    val dynamicShapeProvider: () -> Shape = { MorphBoxShape(dynamicCornerPx()) }
    val shadowed = if (castsShadow) iosMenuShadow() else this
    val surface = if (hazeFrost) {
        val style = remember(colors, fill) { menuFrost(colors.fill, alpha = fill.alpha) }
        shadowed
            .graphicsLayer {
                shape = dynamicShapeProvider()
                clip = true
            }
            .optimizedHazeEffect(state = hazeState, style = style)
    } else if (backdropFrost) {
        shadowed.drawBackdrop(
            backdrop = backdrop,
            shape = dynamicShapeProvider,
            effects = {
                colorControls(saturation = 1.8f)
                blur(MENU_BLUR.toPx() * MENU_BACKDROP_SCALE)
            },
            highlight = null,
            shadow = null,
            onDrawSurface = { drawRect(fill) },
            backdropScale = MENU_BACKDROP_SCALE,
        )
    } else {
        shadowed
            .graphicsLayer {
                shape = dynamicShapeProvider()
                clip = true
            }
            .background(fill)
    }
    return surface
        .graphicsLayer {
            shape = dynamicShapeProvider()
            clip = true
        }
        .drawWithContent {
            drawContent()
            val strokePx = 0.5.dp.toPx()
            val r = CornerRadius(dynamicCornerPx().coerceIn(0f, minOf(size.width, size.height) / 2f))
            drawRoundRect(
                color = rimColor,
                topLeft = Offset(strokePx / 2f, strokePx / 2f),
                size = Size(
                    (size.width - strokePx).coerceAtLeast(0f),
                    (size.height - strokePx).coerceAtLeast(0f),
                ),
                cornerRadius = r,
                style = Stroke(width = strokePx),
            )
        }
}

/** The shadow the menu panel casts. */
fun Modifier.iosMenuShadow(shape: Shape = IosMenuShape): Modifier = shadow(
    elevation = 24.dp,
    shape = shape,
    ambientColor = Color.Black.copy(alpha = 0.30f),
    spotColor = Color.Black.copy(alpha = 0.30f),
)

/**
 * The menu panel's frost drawn from a recorded [backdrop], in [shape] under
 * [fill] — the panel's own, and the player's drawers' and popups', so the two
 * are one material (see [com.music.bitchord.ui.player.PlayerFrost]).
 */
fun Modifier.menuBackdropFrost(backdrop: Backdrop, shape: Shape, fill: Color): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        // iOS menus carry the page's hue through more strongly than the page
        // has it.
        colorControls(saturation = 1.8f)
        blur(MENU_BLUR.toPx() * MENU_BACKDROP_SCALE)
    },
    highlight = null,
    shadow = null,
    onDrawSurface = { drawRect(fill) },
    // Sampled small: the blur hides the upscale, and the effect then runs over
    // a fraction of the pixels.
    backdropScale = MENU_BACKDROP_SCALE,
)

private val MENU_BLUR = 24.dp
private const val MENU_BACKDROP_SCALE = 0.25f

/** The longest a menu waits for its frost's still before growing without it. */
/** The break between groups: a hairline inset from the panel's edges, with air either side. */
@Composable
fun IosMenuSeparator(colors: IosMenuColors = iosMenuColors()) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(17.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.separator),
        )
    }
}

/** The tiles across the top of a menu: the actions reached for most, side by side. */
@Composable
fun IosMenuQuickActions(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/** One tile of [IosMenuQuickActions]: the glyph over a short label. */
@Composable
fun RowScope.IosMenuQuickAction(
    icon: ImageVector,
    label: String,
    tint: Color? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = iosMenuColors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val color = if (enabled) colors.label else colors.secondaryLabel
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(if (pressed) colors.pressed else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: color,
            modifier = Modifier.size(23.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = color,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * One line of an iOS-style menu: the glyph leading in a fixed column, so the
 * labels line up whether a row has one or not, then the label with an
 * optional dimmer line under it, and an optional value at the far end.
 *
 * Pressing paints a rounded fill under the row rather than a ripple, the way
 * the panel's own platform does it.
 */
@Composable
fun IosMenuRow(
    label: String,
    icon: ImageVector?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    description: String? = null,
    value: String? = null,
    iconTint: Color? = null,
    labelColor: Color? = null,
    valueColor: Color? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = iosMenuColors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha = if (enabled) 1f else 0.4f
    val foreground = labelColor ?: colors.label
    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed) colors.pressed else Color.Transparent)
            .heightIn(min = 44.dp)
            .padding(start = 12.dp, end = 14.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
            // A glyph that changes — a tick moving to the row just chosen, a
            // heart filling — grows into place rather than cutting in.
            AnimatedContent(
                targetState = icon,
                contentAlignment = Alignment.Center,
                transitionSpec = {
                    val swap = if (!reduceMotion) {
                        (
                            scaleIn(
                                animationSpec = MornyeMotion.glassPressSpring(pace = pace),
                                initialScale = 0.4f,
                            ) + fadeIn(MornyeMotion.effectsFastSpring(pace = pace))
                            ).togetherWith(
                            scaleOut(
                                MornyeMotion.effectsFastSpring(pace = pace),
                                targetScale = 0.4f,
                            ) + fadeOut(MornyeMotion.effectsFastSpring(pace = pace)),
                        )
                    } else {
                        EnterTransition.None togetherWith ExitTransition.None
                    }
                    swap.using(null)
                },
                label = "menuRowGlyph",
            ) { glyph ->
                if (glyph != null) {
                    Icon(
                        imageVector = glyph,
                        contentDescription = null,
                        tint = (iconTint ?: foreground).let { it.copy(alpha = it.alpha * alpha) },
                        modifier = Modifier.size(21.dp),
                    )
                } else {
                    // Something to measure, so the leaving glyph has a size to shrink in.
                    Spacer(Modifier.size(21.dp))
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                color = foreground.copy(alpha = foreground.alpha * alpha),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 17.sp,
                    lineHeight = 21.sp,
                    letterSpacing = (-0.3).sp,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (description != null) {
                Text(
                    text = description,
                    color = colors.secondaryLabel.copy(alpha = colors.secondaryLabel.alpha * alpha),
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = value,
                color = (valueColor ?: colors.secondaryLabel).let { it.copy(alpha = it.alpha * alpha) },
                fontSize = 15.sp,
                maxLines = 1,
            )
        }
        trailing?.invoke()
    }
}

private data class MorphBoxShape(val cornerRadiusPx: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = cornerRadiusPx.coerceIn(0f, minOf(size.width, size.height) / 2f)
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r)))
    }
}

// Record the rows in the normal draw pass. A nested, initially transparent
// offscreen layer can keep an empty display list until the first press.
private fun Modifier.revealMenuRows(pose: () -> MornyeMenuMorphPose): Modifier = drawWithCache {
    val outline = Path()
    val fade = Paint()
    val bounds = Rect(Offset.Zero, size)
    onDrawWithContent {
        val frame = pose()
        outline.reset()
        outline.addRoundRect(
            RoundRect(
                left = frame.offsetX,
                top = frame.offsetY,
                right = frame.offsetX + frame.widthPx,
                bottom = frame.offsetY + frame.heightPx,
                cornerRadius = CornerRadius(frame.cornerRadiusPx),
            ),
        )
        clipPath(outline) {
            if (frame.contentAlpha >= 1f) {
                this@onDrawWithContent.drawContent()
            } else if (frame.contentAlpha > 0f) {
                fade.alpha = frame.contentAlpha
                drawContext.canvas.saveLayer(bounds, fade)
                try {
                    this@onDrawWithContent.drawContent()
                } finally {
                    drawContext.canvas.restore()
                }
            }
        }
    }
}

internal const val MENU_WIDTH_POUR_LAG = 0.08f

internal fun computeMornyeWidthPourProgress(heightProgress: Float): Float {
    val h = heightProgress.coerceAtLeast(0f)
    return (h - MENU_WIDTH_POUR_LAG * (1f - h.coerceIn(0f, 1f))).coerceAtLeast(0f)
}

internal data class MornyeMenuMorphPose(
    val widthPx: Float,
    val heightPx: Float,
    val offsetX: Float,
    val offsetY: Float,
    val cornerRadiusPx: Float,
    val glassAlpha: Float,
    val contentAlpha: Float,
)

internal fun smoothStepFraction(start: Float, end: Float, value: Float): Float {
    if (end <= start) return if (value >= end) 1f else 0f
    return ((value - start) / (end - start)).coerceIn(0f, 1f)
}

internal fun computeMornyeMenuMorphPose(
    widthProgress: Float,
    heightProgress: Float,
    contentAlpha: Float,
    panelWidthPx: Float,
    panelHeightPx: Float,
    dropSizePx: Float,
    dropOffsetX: Float,
    dropOffsetY: Float,
    restingCornerPx: Float,
    reduceMotion: Boolean,
): MornyeMenuMorphPose {
    if (reduceMotion) {
        val p = heightProgress.coerceIn(0f, 1f)
        return MornyeMenuMorphPose(
            widthPx = panelWidthPx.coerceAtLeast(1f),
            heightPx = panelHeightPx.coerceAtLeast(1f),
            offsetX = 0f,
            offsetY = 0f,
            cornerRadiusPx = restingCornerPx,
            glassAlpha = p,
            contentAlpha = contentAlpha.coerceIn(0f, 1f),
        )
    }
    val w = widthProgress.coerceIn(0f, 1f)
    val h = heightProgress.coerceIn(0f, 1f)
    val currW = lerp(dropSizePx, panelWidthPx, w).coerceAtLeast(1f)
    val currH = lerp(dropSizePx, panelHeightPx, h).coerceAtLeast(1f)
    val currLeft = dropOffsetX * (1f - w)
    val currTop = dropOffsetY * (1f - h)
    val shortest = minOf(currW, currH)
    val easeInCubicW = w * w * w
    val cornerPx = minOf(
        shortest / 2f,
        lerp(shortest / 2f, restingCornerPx, easeInCubicW),
    )
    val glassAlpha = (maxOf(w, h) / 0.10f).coerceIn(0f, 1f)
    return MornyeMenuMorphPose(
        widthPx = currW,
        heightPx = currH,
        offsetX = currLeft,
        offsetY = currTop,
        cornerRadiusPx = cornerPx,
        glassAlpha = glassAlpha,
        contentAlpha = contentAlpha.coerceIn(0f, 1f),
    )
}

private val TOOLBAR_DROP_SIZE = 44.dp
private val MENU_RESTING_RADIUS = 30.dp

/** Keep the same edge attached to the button while a submenu changes height. */
internal class MenuPlacement {
    private var opensDown: Boolean? = null

    fun position(anchor: Rect?, room: Rect, panel: Size): Offset {
        val right = (room.right - panel.width).coerceAtLeast(room.left)
        val bottom = (room.bottom - panel.height).coerceAtLeast(room.top)
        if (anchor == null) return Offset((room.left + right) / 2, (room.top + bottom) / 2)

        val below = room.bottom - anchor.top
        val above = anchor.bottom - room.top
        val down = opensDown ?: (below >= panel.height || below >= above).also { opensDown = it }
        val x = anchor.center.x - panel.width / 2
        val y = if (down) anchor.top else anchor.bottom - panel.height
        return Offset(x.coerceIn(room.left, right), y.coerceIn(room.top, bottom))
    }
}

/**
 * A menu hung off a button rather than lifted out of a list — every ⋮ and ⋯ in
 * the app opens its menu this way. Morphs out of a 44dp circular frosted drop
 * centered on [anchor] using Mornye's `_pour` spring (`glassMorphSpring`),
 * elongating vertically before pouring wide while keeping the rows stationary
 * inside until the glass spreads across them.
 */
@Composable
fun <T : Any> IosMenuPopover(
    item: T?,
    anchor: Rect?,
    onDismiss: () -> Unit,
    backdrop: Backdrop? = null,
    hazeState: HazeState? = null,
    content: @Composable (T) -> Unit,
) {
    var last by remember { mutableStateOf<Pair<T, Rect?>?>(null) }
    val requested = item?.let { it to anchor }
    if (requested != null && requested != last) {
        SideEffect { last = requested }
    }
    val shown = requested ?: last ?: return
    val (menuItem, menuAnchor) = shown
    val open = item != null

    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()

    // Use one position in both directions. A dismiss during entry (or a re-open
    // during return) then starts at the exact size and opacity already on screen.
    val progress = remember { Animatable(0f) }
    val scrimAlpha = remember { Animatable(0f) }
    LaunchedEffect(open, pace, reduceMotion) {
        if (open && progress.value <= 0f) {
            val still = (backdrop as? SnapshotBackdrop)?.takeIf {
                isGlassSupported() && !AppSettings.reduceDynamicBlur.value
            }
            awaitSteadyTransitionStart(
                maxWaitMs = STEADY_WAIT_POPOVER_MS,
                reduceMotion = reduceMotion,
                isReady = still?.let { s -> { s.hasStill } },
            )
        }
        val target = if (open) 1f else 0f
        val scrimSpec = if (open) {
            MornyeMotion.overlayFadeInSpec(pace, reduceMotion, fast = true)
        } else {
            MornyeMotion.overlayFadeOutSpec(pace, reduceMotion)
        }
        val panelSpec = when {
            reduceMotion -> scrimSpec
            open -> MornyeMotion.glassMorphSpring<Float>(pace)
            // A quick second tap only has the distance already travelled to undo.
            else -> MornyeMotion.morphReturnSpec(pace, lerp(110f, 270f, progress.value.coerceIn(0f, 1f)).roundToInt())
        }
        coroutineScope {
            launch { scrimAlpha.animateTo(target, scrimSpec) }
            progress.animateTo(target, panelSpec)
        }
        if (!open) last = null
    }

    // Keep the page's edge swipe out of the gesture until the menu has closed.
    RegisterBlockingOverlay(active = true)
    PlayerBackHandler(enabled = open, onBack = onDismiss)

    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scrim = Color.Black.copy(alpha = if (dark) 0.30f else 0.14f)
    val insets = WindowInsets.safeDrawing
    var overlayOffset by remember { mutableStateOf(Offset.Zero) }
    val placement = remember(menuAnchor, overlayOffset) { MenuPlacement() }
    var currentPose by remember {
        mutableStateOf(
            MornyeMenuMorphPose(1f, 1f, 0f, 0f, 0f, 0f, 0f),
        )
    }

    Layout(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { overlayOffset = it.positionInWindow() }
            // Nothing under the menu moves while it is up: a drag that the
            // rows didn't take would otherwise reach the sheet the player is
            // in and pull the whole player down. Taps still go through.
            .containSheetGestures(),
        content = {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = scrimAlpha.value.coerceIn(0f, 1f) }
                    .background(scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = open,
                        onClick = onDismiss,
                    ),
            )
            Box(Modifier.iosMenuShadow(IosMenuShadowShape))
            // Frosted glass slab sized smoothly from the 44dp circular drop without row relayout.
            Box(
                Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .iosMenuPanel(
                        translucent = true,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        castsShadow = false,
                        dynamicCornerPx = { currentPose.cornerRadiusPx },
                    ),
            )
            Box(
                Modifier
                    .revealMenuRows { currentPose }
                    // Taps between rows land on the panel, not the scrim under it.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                propagateMinConstraints = true,
            ) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    content(menuItem)
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val margin = 14.dp.roundToPx()
        val top = insets.getTop(this) + 8.dp.roundToPx()
        val bottom = height - insets.getBottom(this) - 12.dp.roundToPx()

        val scrimPlaceable = measurables[0].measure(Constraints.fixed(width, height))
        val left = insets.getLeft(this, layoutDirection) + margin
        val right = width - insets.getRight(this, layoutDirection) - margin
        val panelWidth = IosMenuWidth.roundToPx().coerceAtMost((right - left).coerceAtLeast(1))
        val rowsPanel = measurables[3].measure(
            Constraints(minWidth = panelWidth, maxWidth = panelWidth, maxHeight = (bottom - top).coerceAtLeast(0)),
        )
        val panelW = rowsPanel.width.toFloat().coerceAtLeast(1f)
        val panelH = rowsPanel.height.toFloat().coerceAtLeast(1f)
        val shadowPlate = measurables[1].measure(Constraints.fixed(rowsPanel.width, rowsPanel.height))

        val anchorBounds = menuAnchor?.translate(-overlayOffset)
        val position = placement.position(
            anchorBounds,
            Rect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat()),
            Size(panelW, panelH),
        )
        val panelX = position.x.roundToInt()
        val panelY = position.y.roundToInt()

        val h = progress.value
        val w = computeMornyeWidthPourProgress(h)
        val dropSizePx = if (anchorBounds != null) {
            minOf(TOOLBAR_DROP_SIZE.toPx(), minOf(panelW, panelH))
        } else {
            0f
        }
        val dropOffsetX = if (anchorBounds != null) {
            anchorBounds.center.x - panelX - dropSizePx / 2f
        } else {
            panelW / 2f
        }
        val dropOffsetY = if (anchorBounds != null) {
            anchorBounds.center.y - panelY - dropSizePx / 2f
        } else {
            panelH / 2f
        }
        val activeContentAlpha = if (reduceMotion) h else smoothStepFraction(0.48f, 0.90f, w)
        val pose = computeMornyeMenuMorphPose(
            widthProgress = w,
            heightProgress = h,
            contentAlpha = activeContentAlpha,
            panelWidthPx = panelW,
            panelHeightPx = panelH,
            dropSizePx = dropSizePx,
            dropOffsetX = dropOffsetX,
            dropOffsetY = dropOffsetY,
            restingCornerPx = MENU_RESTING_RADIUS.toPx(),
            reduceMotion = reduceMotion,
        )
        currentPose = pose

        val slabW = pose.widthPx.roundToInt().coerceAtLeast(1)
        val slabH = pose.heightPx.roundToInt().coerceAtLeast(1)
        val frostSlab = measurables[2].measure(Constraints.fixed(slabW, slabH))

        layout(width, height) {
            scrimPlaceable.place(0, 0)
            shadowPlate.placeWithLayer(panelX, panelY) {
                alpha = pose.glassAlpha
                if (!reduceMotion) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = pose.offsetX
                    translationY = pose.offsetY
                    scaleX = pose.widthPx / panelW
                    scaleY = pose.heightPx / panelH
                }
            }
            frostSlab.placeWithLayer(
                panelX + pose.offsetX.roundToInt(),
                panelY + pose.offsetY.roundToInt(),
            ) {
                alpha = pose.glassAlpha
            }
            rowsPanel.place(panelX, panelY)
        }
    }
}
