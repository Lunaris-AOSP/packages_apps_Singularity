/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lunaris.settings.fragments.quicksettings.modular

import android.content.Context
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.telephony.TelephonyManager
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import com.android.settings.R
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import org.lunaris.settings.fragments.quicksettings.modular.ModularQsKeys as Keys

class ModularQsPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private class Gradient(
        val enabled: Boolean,
        val start: Int,
        val end: Int,
        val content: Int,
        val rotation: Int,
    )

    private class State(
        val palette: ModularQsTheme,
        val tileStyle: Int,
        val compact: Boolean,
        val weather: Boolean,
        val carrier: String?,
        val dataUsage: Boolean,
        val percent: Boolean,
        val iconOnly: Boolean,
        val fullDualTarget: Boolean,
        val tileStroke: Boolean,
        val tileStrokeWidth: Int,
        val sliderStroke: Boolean,
        val sliderStrokeWidth: Int,
        val cos: Boolean,
        val active: Gradient,
        val activeSliderOnly: Boolean,
        val tileBg: Gradient,
        val rim: RimValues,
        val gap: Int,
        val sidePadding: Int,
        val topPadding: Int,
        val headerOffset: Int,
        val sliderStyle: Int,
    )

    private val handler = Handler(Looper.getMainLooper())
    private val reload = Runnable { load() }
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            if (!Keys.isObserved(uri)) return
            handler.removeCallbacks(reload)
            handler.post(reload)
        }
    }

    /** Tallest the preview may get, in px; a taller one shrinks in proportion. 0 for no limit. */
    var maxHeight = 0
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    var landscapeSpacing = false
        set(value) {
            if (field == value) return
            field = value
            if (observing) load()
        }

    private var observing = false
    private var state: State? = null
    private val painters = List(PAINTER_COUNT) { ModularQsRimPainter() }
    private var backdrop: Shader? = null

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val inner = RectF()
    private val path = Path()
    private val radii = FloatArray(8)
    private val density = resources.displayMetrics.density

    private val icons: Map<Int, Drawable?> = listOf(
        R.drawable.ic_flashlight,
        R.drawable.ic_wifi_tethering,
        R.drawable.ic_bluetooth,
        R.drawable.ic_battery_charging_full,
        R.drawable.ic_brightness_thumb,
    ).associateWith { context.getDrawable(it)?.mutate() }

    init {
        contentDescription = context.getString(R.string.modular_qs_preview_description)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!observing) {
            observing = true
            val resolver = context.contentResolver
            resolver.registerContentObserver(
                Settings.Secure.CONTENT_URI, true, observer, UserHandle.USER_CURRENT
            )
            resolver.registerContentObserver(
                Settings.System.CONTENT_URI, true, observer, UserHandle.USER_CURRENT
            )
        }
        load()
    }

    override fun onDetachedFromWindow() {
        if (observing) {
            observing = false
            context.contentResolver.unregisterContentObserver(observer)
        }
        handler.removeCallbacks(reload)
        super.onDetachedFromWindow()
    }

    private fun load() {
        val resolver = context.contentResolver
        val palette = ModularQsTheme.read(context)
        val active = readGradient(
            enabled = Keys.secureBool(resolver, Keys.GRADIENT_ENABLED, false),
            mode = Keys.secureInt(resolver, Keys.GRADIENT_COLOR_MODE, 0),
            autoStyle = Keys.secureInt(resolver, Keys.GRADIENT_AUTO_STYLE, 0),
            rotation = Keys.secureInt(resolver, Keys.GRADIENT_ROTATION, 0),
            start = Keys.secureOptionalInt(resolver, Keys.GRADIENT_START_COLOR),
            end = Keys.secureOptionalInt(resolver, Keys.GRADIENT_END_COLOR),
        ) { mode, autoStyle, start, end ->
            when {
                mode == 1 -> (start ?: palette.primary) to (end ?: palette.secondary)
                autoStyle == 1 -> palette.primary to palette.secondary
                else -> lightenAndDarken(palette.primary)
            }
        }.let {
            Gradient(it.enabled, it.start, it.end,
                contentColor(it.start, it.end, palette.surface, null), it.rotation)
        }
        val cos = Keys.secureBool(resolver, Keys.COS_TILE_BACKGROUND, false)
        val baseBg = palette.tileBackgroundStart
        val altBg = palette.tileBackgroundEnd
        val tileBg = readGradient(
            enabled = Keys.secureBool(resolver, Keys.TILE_BG_GRADIENT_ENABLED, false) && !cos,
            mode = Keys.secureInt(resolver, Keys.TILE_BG_GRADIENT_COLOR_MODE, 0),
            autoStyle = Keys.secureInt(resolver, Keys.TILE_BG_GRADIENT_AUTO_STYLE, 0),
            rotation = Keys.secureInt(resolver, Keys.TILE_BG_GRADIENT_ROTATION, 0),
            start = Keys.secureOptionalInt(resolver, Keys.TILE_BG_GRADIENT_START_COLOR),
            end = Keys.secureOptionalInt(resolver, Keys.TILE_BG_GRADIENT_END_COLOR),
        ) { mode, autoStyle, start, end ->
            when {
                mode == 1 -> (start ?: baseBg) to (end ?: altBg)
                autoStyle == 1 -> surfaceToAccent(baseBg, palette.primary)
                else -> subtleSurfaceTone(baseBg)
            }
        }.let {
            Gradient(it.enabled, it.start, it.end,
                contentColor(it.start, it.end, palette.surface, palette.onSurface), it.rotation)
        }
        val carrier =
            if (Keys.secureBool(resolver, Keys.SHOW_CARRIER_LABEL, true)) {
                Settings.Secure.getStringForUser(
                    resolver, Keys.CUSTOM_CARRIER_LABEL, UserHandle.USER_CURRENT
                )?.trim()?.takeIf { it.isNotEmpty() }
                    ?: context.getSystemService(TelephonyManager::class.java)
                        ?.networkOperatorName?.takeIf { it.isNotBlank() }
                    ?: context.getString(R.string.modular_qs_preview_carrier)
            } else {
                null
            }
        val rim = RimValues.read(resolver)
        val next = State(
            palette = palette,
            tileStyle = Keys.secureInt(resolver, Keys.TILE_STYLE, Keys.TILE_STYLE_PILL),
            compact = Keys.secureBool(resolver, Keys.COMPACT_STYLE, false) &&
                !Keys.isSeparate(resolver),
            weather = Keys.secureBool(resolver, Keys.SHOW_WEATHER, true),
            carrier = carrier,
            dataUsage = Keys.systemInt(resolver, Keys.SYSTEM_DATA_USAGE, 1) == 1,
            percent = Keys.secureBool(resolver, Keys.SHOW_SLIDER_PERCENTAGE, false),
            iconOnly = Keys.secureBool(resolver, Keys.ICON_ONLY_ACTIVE_COLOR, false),
            fullDualTarget = Keys.systemInt(resolver, Keys.SYSTEM_DUAL_TARGET, 0) == 1,
            tileStroke = Keys.tileStrokeStyle(resolver, Keys.TILE_STROKE_STYLE),
            tileStrokeWidth = Keys.secureInt(
                resolver, Keys.TILE_STROKE_WIDTH, Keys.DEFAULT_TILE_STROKE_WIDTH
            ).coerceIn(1, 12),
            sliderStroke = Keys.tileStrokeStyle(resolver, Keys.SLIDER_STROKE_STYLE),
            sliderStrokeWidth = Keys.secureInt(
                resolver, Keys.SLIDER_STROKE_WIDTH, Keys.DEFAULT_SLIDER_STROKE_WIDTH
            ).coerceIn(1, 12),
            cos = cos,
            active = active,
            activeSliderOnly = Keys.secureBool(resolver, Keys.GRADIENT_SLIDER_ONLY, false),
            tileBg = tileBg,
            rim = rim,
            gap = Keys.Spacing.TILE_GAP.read(resolver, landscapeSpacing).coerceIn(8, 28),
            sidePadding =
                Keys.Spacing.SIDE_PADDING.read(resolver, landscapeSpacing).coerceIn(8, 40),
            topPadding =
                Keys.Spacing.TOP_PADDING.read(resolver, landscapeSpacing).coerceIn(0, 32),
            headerOffset =
                Keys.Spacing.HEADER_TOP_OFFSET.read(resolver, landscapeSpacing).coerceIn(-64, 64),
            sliderStyle = Keys.secureInt(
                resolver,
                Keys.Layout.QS.brightnessStyleKey,
                Keys.SLIDER_STYLE_EXPRESSIVE,
            ),
        )
        painters.forEach { it.update(rim) }
        if (state?.palette?.backdropStart != palette.backdropStart ||
            state?.palette?.backdropEnd != palette.backdropEnd
        ) {
            backdrop = null
        }
        val heightChanged = state?.let {
            it.compact != next.compact || it.topPadding != next.topPadding ||
                it.headerOffset != next.headerOffset || it.gap != next.gap ||
                it.sidePadding != next.sidePadding
        } ?: true
        state = next
        if (heightChanged) requestLayout()
        invalidate()
    }

    private inline fun readGradient(
        enabled: Boolean,
        mode: Int,
        autoStyle: Int,
        rotation: Int,
        start: Int?,
        end: Int?,
        resolve: (Int, Int, Int?, Int?) -> Pair<Int, Int>,
    ): Gradient {
        val (from, to) = resolve(mode.coerceIn(0, 1), autoStyle.coerceIn(0, 1), start, end)
        return Gradient(enabled, from, to, Color.WHITE, ((rotation % 360) + 360) % 360)
    }

    private fun scale(): Float {
        val screen = max(resources.displayMetrics.widthPixels, 1)
        return (width.takeIf { it > 0 } ?: screen).toFloat() / screen
    }

    private fun dp(value: Float): Float = value * density * scale()

    private fun dp(value: Int): Float = dp(value.toFloat())

    private fun headerHeight(s: State): Float = if (s.compact) dp(36) else dp(78)

    private fun gridTop(s: State): Float =
        dp(PANEL_INSET) + dp(HEADER_TOP) + dp(s.headerOffset) + headerHeight(s) +
            dp(s.topPadding) + dp(8)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = MeasureSpec.getSize(widthMeasureSpec)
        val s = state
        val screen = max(resources.displayMetrics.widthPixels, 1)
        val k = available.toFloat() / screen
        val desired = if (s == null) {
            (360 * density * k).roundToInt()
        } else {
            fun d(value: Float) = value * density * k
            val header = if (s.compact) d(36f) else d(78f)
            val top = d(PANEL_INSET.toFloat()) + d(HEADER_TOP.toFloat()) +
                d(s.headerOffset.toFloat()) + header + d(s.topPadding.toFloat()) + d(8f)
            val tile = d(TILE_HEIGHT.toFloat())
            val gap = d(s.gap.toFloat())
            (top + tile * 4 + gap * 3 + d(PANEL_INSET.toFloat())).roundToInt()
        }
        if (maxHeight in 1 until desired) {
            val width = (available.toFloat() * maxHeight / desired).roundToInt()
            setMeasuredDimension(width, resolveSize(maxHeight, heightMeasureSpec))
        } else {
            setMeasuredDimension(available, resolveSize(desired, heightMeasureSpec))
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        backdrop = null
    }

    override fun onDraw(canvas: Canvas) {
        val s = state ?: return
        val p = s.palette
        val w = width.toFloat()
        val h = height.toFloat()
        val corner = dp(28)

        rect.set(0f, 0f, w, h)
        path.rewind()
        path.addRoundRect(rect, corner, corner, Path.Direction.CW)
        val save = canvas.save()
        canvas.clipPath(path)
        fillPaint.shader = backdrop ?: LinearGradient(0f, 0f, w, h, p.backdropStart,
            p.backdropEnd, Shader.TileMode.CLAMP).also { backdrop = it }
        canvas.drawRect(rect, fillPaint)
        fillPaint.shader = null
        fillPaint.color = if (p.dark) 0x8C000000.toInt() else 0x66FFFFFF
        canvas.drawRect(rect, fillPaint)

        drawHeader(canvas, s)

        val side = dp(s.sidePadding)
        val gap = dp(s.gap)
        val tile = dp(TILE_HEIGHT)
        val gridWidth = w - side * 2
        val cell = (gridWidth - gap * 3) / 4f
        var top = gridTop(s)

        drawTile(canvas, s, 0, side, top, cell * 2 + gap, tile * 2 + gap, rows = 2,
            active = true, chip = s.iconOnly, icon = R.drawable.ic_flashlight,
            label = R.string.modular_qs_preview_flashlight,
            secondary = context.getString(R.string.modular_qs_preview_on), large = true)
        val right = side + cell * 2 + gap * 2
        drawTile(canvas, s, 1, right, top, cell * 2 + gap, tile, rows = 1,
            active = true, chip = !s.fullDualTarget, icon = R.drawable.ic_wifi_tethering,
            label = R.string.modular_qs_preview_internet,
            secondary = if (s.dataUsage) {
                context.getString(R.string.modular_qs_preview_data_usage)
            } else {
                context.getString(R.string.modular_qs_preview_connected)
            })
        drawTile(canvas, s, 2, right, top + tile + gap, cell * 2 + gap, tile, rows = 1,
            active = false, chip = false, icon = R.drawable.ic_bluetooth,
            label = R.string.modular_qs_preview_bluetooth,
            secondary = context.getString(R.string.modular_qs_preview_off))
        top += tile * 2 + gap * 2
        for (i in 0 until 4) {
            drawTile(canvas, s, 3 + i, side + (cell + gap) * i, top, cell, tile, rows = 1,
                active = i % 2 == 0, chip = false,
                icon = if (i % 2 == 0) R.drawable.ic_battery_charging_full
                else R.drawable.ic_bluetooth,
                label = 0, secondary = null)
        }
        top += tile + gap
        drawSlider(canvas, s, PAINTER_COUNT - 1, side, top, gridWidth, tile)
        canvas.restoreToCount(save)
    }

    private fun drawHeader(canvas: Canvas, s: State) {
        val p = s.palette
        val side = dp(s.sidePadding)
        val top = dp(PANEL_INSET) + dp(HEADER_TOP) + dp(s.headerOffset)
        val now = Date()
        val time = DateFormat.getTimeFormat(context).format(now)
        val date = DateFormat.format(
            DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEMMMd"), now
        ).toString()
        textPaint.color = p.onSurface
        textPaint.textAlign = Paint.Align.LEFT
        if (s.compact) {
            textPaint.textSize = dp(20)
            val baseline = top + dp(26)
            canvas.drawText(time, side, baseline, textPaint)
            val timeWidth = textPaint.measureText(time)
            textPaint.textSize = dp(13)
            textPaint.alpha = 190
            canvas.drawText(date, side + timeWidth + dp(10), baseline, textPaint)
        } else {
            textPaint.textSize = dp(44)
            canvas.drawText(time, side, top + dp(46), textPaint)
            textPaint.textSize = dp(14)
            textPaint.alpha = 190
            canvas.drawText(date, side, top + dp(70), textPaint)
        }
        textPaint.alpha = 255
        val end = width - side
        val labels = listOfNotNull(
            s.carrier,
            context.getString(R.string.modular_qs_preview_weather).takeIf { s.weather },
        )
        textPaint.textSize = dp(13)
        textPaint.textAlign = Paint.Align.RIGHT
        var baseline = top + if (s.compact) dp(26) else dp(46)
        for (label in labels.reversed()) {
            val text = TextUtils.ellipsize(label, textPaint, width / 2f, TextUtils.TruncateAt.END)
            canvas.drawText(text, 0, text.length, end, baseline, textPaint)
            baseline -= dp(18)
        }
        textPaint.textAlign = Paint.Align.LEFT
    }

    private fun tileRadius(s: State, height: Float, rows: Int, active: Boolean): Float {
        if (s.rim.enabled && !s.cos && s.rim[RimOption.RADIUS] >= 0) {
            return min(dp(s.rim[RimOption.RADIUS]), height / 2f)
        }
        val pill = rows == 1 && when (s.tileStyle) {
            Keys.TILE_STYLE_ROUNDED -> false
            Keys.TILE_STYLE_DYNAMIC -> active
            Keys.TILE_STYLE_DYNAMIC_INVERTED -> !active
            else -> true
        }
        return if (pill) height / 2f else min(dp(CONTROL_CORNER), height / 2f)
    }

    private fun drawTile(
        canvas: Canvas,
        s: State,
        index: Int,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        rows: Int,
        active: Boolean,
        chip: Boolean,
        icon: Int,
        label: Int,
        secondary: String?,
        large: Boolean = false,
    ) {
        val p = s.palette
        val radius = tileRadius(s, height, rows, active)
        rect.set(left, top, left + width, top + height)
        val activeGradient = s.active.enabled && !s.activeSliderOnly
        val activeContent = if (activeGradient) s.active.content else p.onPrimary
        val inactiveContent = if (s.tileBg.enabled) s.tileBg.content else p.onSurface

        drawInactive(canvas, s, rect, radius)
        val fullActive = active && !chip
        if (fullActive) {
            val inset = if (s.tileStroke) dp(s.tileStrokeWidth) else 0f
            inner.set(rect)
            inner.inset(inset, inset)
            val innerRadius = (radius - inset).coerceAtLeast(0f)
            setActivePaint(s, inner, activeGradient)
            canvas.drawRoundRect(inner, innerRadius, innerRadius, fillPaint)
            fillPaint.shader = null
        }
        if (s.cos) drawCosBorder(canvas, rect, radius)

        val iconSize = dp(24)
        val iconPadding = if (large) dp(20) else if (label == 0) (width - iconSize) / 2f else dp(18)
        val iconCenterY = if (large) top + dp(20) + dp(20) else top + height / 2f
        val iconLeft = left + iconPadding
        if (active && chip) {
            val chipRadius = dp(20)
            val cx = iconLeft + iconSize / 2f
            inner.set(cx - chipRadius, iconCenterY - chipRadius, cx + chipRadius,
                iconCenterY + chipRadius)
            setActivePaint(s, inner, activeGradient)
            canvas.drawOval(inner, fillPaint)
            fillPaint.shader = null
        }
        val iconColor = if (active) activeContent else inactiveContent
        icons[icon]?.let {
            val l = iconLeft.roundToInt()
            val t = (iconCenterY - iconSize / 2f).roundToInt()
            it.setBounds(l, t, l + iconSize.roundToInt(), t + iconSize.roundToInt())
            it.setTint(iconColor)
            it.draw(canvas)
        }
        if (label != 0) {
            val textColor = if (fullActive) activeContent else inactiveContent
            val textLeft = if (large) left + dp(20) else iconLeft + iconSize + dp(14)
            val available = left + width - textLeft - dp(12)
            val titleBaseline = if (large) top + height - dp(40) else top + height / 2f - dp(2)
            textPaint.color = textColor
            textPaint.textSize = dp(15)
            val title = TextUtils.ellipsize(
                context.getString(label), textPaint, available, TextUtils.TruncateAt.END
            )
            canvas.drawText(title, 0, title.length, textLeft, titleBaseline, textPaint)
            if (secondary != null) {
                textPaint.textSize = dp(13)
                textPaint.alpha = 190
                val sub = TextUtils.ellipsize(secondary, textPaint, available,
                    TextUtils.TruncateAt.END)
                canvas.drawText(sub, 0, sub.length, textLeft, titleBaseline + dp(18), textPaint)
                textPaint.alpha = 255
            }
        }
        drawRim(canvas, s, index, rect, radius)
    }

    private fun drawSlider(
        canvas: Canvas,
        s: State,
        index: Int,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
    ) {
        val p = s.palette
        val style = s.sliderStyle
        val pill = style == Keys.SLIDER_STYLE_EXPRESSIVE || style == Keys.SLIDER_STYLE_CLASSIC ||
            style == Keys.SLIDER_STYLE_PILL_FLAT
        val radius = if (s.rim.enabled && !s.cos && s.rim[RimOption.RADIUS] >= 0) {
            min(dp(s.rim[RimOption.RADIUS]), height / 2f)
        } else if (pill) {
            height / 2f
        } else {
            min(dp(CONTROL_CORNER), height / 2f)
        }
        rect.set(left, top, left + width, top + height)
        drawInactive(canvas, s, rect, radius)
        if (s.cos) drawCosBorder(canvas, rect, radius)

        val progress = 0.62f
        val activeContent = if (s.active.enabled) s.active.content else p.onPrimary
        val stroke = s.sliderStroke && style != Keys.SLIDER_STYLE_EXPRESSIVE
        val inset = if (stroke) dp(s.sliderStrokeWidth) else 0f
        val fillEnd = left + width * progress
        if (style == Keys.SLIDER_STYLE_EXPRESSIVE) {
            val handleGap = dp(6)
            val handleWidth = dp(4)
            inner.set(left, top, fillEnd - handleGap, top + height)
            setActivePaint(s, rect, s.active.enabled)
            canvas.drawRoundRect(inner, radius, radius, fillPaint)
            fillPaint.shader = null
            fillPaint.color = if (s.active.enabled) s.active.end else p.primary
            inner.set(fillEnd - handleWidth / 2f, top - dp(4), fillEnd + handleWidth / 2f,
                top + height + dp(4))
            canvas.drawRoundRect(inner, handleWidth, handleWidth, fillPaint)
        } else {
            inner.set(left + inset, top + inset, fillEnd, top + height - inset)
            val innerRadius = (radius - inset).coerceAtLeast(0f)
            setActivePaint(s, rect, s.active.enabled)
            canvas.drawRoundRect(inner, innerRadius, innerRadius, fillPaint)
            fillPaint.shader = null
        }
        val iconSize = dp(24)
        icons[R.drawable.ic_brightness_thumb]?.let {
            val l = (left + dp(18)).roundToInt()
            val t = (top + (height - iconSize) / 2f).roundToInt()
            it.setBounds(l, t, l + iconSize.roundToInt(), t + iconSize.roundToInt())
            it.setTint(activeContent)
            it.draw(canvas)
        }
        if (s.percent) {
            textPaint.color = if (s.tileBg.enabled) s.tileBg.content else p.onSurface
            textPaint.textSize = dp(14)
            textPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("${(progress * 100).roundToInt()}%", left + width - dp(20),
                top + height / 2f + dp(5), textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }
        drawRim(canvas, s, index, rect, radius)
    }

    private fun drawInactive(canvas: Canvas, s: State, bounds: RectF, radius: Float) {
        val p = s.palette
        if (s.tileBg.enabled) {
            fillPaint.shader = rotated(bounds, s.tileBg.start, s.tileBg.end, s.tileBg.rotation)
        } else {
            fillPaint.shader = null
            fillPaint.color = when {
                !p.blur -> p.surfaceBright
                s.cos -> p.effect2
                else -> p.effect1
            }
        }
        canvas.drawRoundRect(bounds, radius, radius, fillPaint)
        fillPaint.shader = null
    }

    private fun setActivePaint(s: State, bounds: RectF, gradient: Boolean) {
        if (gradient) {
            fillPaint.shader = rotated(bounds, s.active.start, s.active.end, s.active.rotation)
        } else {
            fillPaint.shader = null
            fillPaint.color = s.palette.primary
        }
    }

    private fun drawCosBorder(canvas: Canvas, bounds: RectF, radius: Float) {
        val width = dp(1)
        strokePaint.strokeWidth = width
        strokePaint.shader = LinearGradient(0f, bounds.top, 0f, bounds.bottom,
            0x59FFFFFF, 0x0DFFFFFF, Shader.TileMode.CLAMP)
        inner.set(bounds)
        inner.inset(width / 2f, width / 2f)
        canvas.drawRoundRect(inner, radius, radius, strokePaint)
        strokePaint.shader = null
    }

    private fun drawRim(canvas: Canvas, s: State, index: Int, bounds: RectF, radius: Float) {
        if (!s.rim.enabled || s.cos) return
        val painter = painters.getOrNull(index) ?: return
        val r = min(radius, min(bounds.width(), bounds.height()) / 2f)
        radii.fill(r)
        painter.draw(canvas, bounds.left, bounds.top, bounds.width(), bounds.height(), radii,
            density * scale())
    }

    private fun rotated(bounds: RectF, start: Int, end: Int, rotation: Int): Shader {
        val angle = Math.toRadians(rotation.toDouble())
        val dx = if (rotation == 90 || rotation == 270) 0f else cos(angle).toFloat()
        val dy = if (rotation == 0 || rotation == 180) 0f else sin(angle).toFloat()
        val half = max(abs(bounds.width() * dx) + abs(bounds.height() * dy), 1f) / 2f
        val cx = bounds.centerX()
        val cy = bounds.centerY()
        return LinearGradient(cx - dx * half, cy - dy * half, cx + dx * half, cy + dy * half,
            start, end, Shader.TileMode.CLAMP)
    }

    private companion object {
        const val PAINTER_COUNT = 8
        const val TILE_HEIGHT = 72
        const val CONTROL_CORNER = 24
        const val PANEL_INSET = 12
        const val HEADER_TOP = 8
        const val WCAG_AA_CONTRAST = 4.5

        fun lightenAndDarken(color: Int): Pair<Int, Int> {
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(color, hsl)
            val base = hsl[2]
            val alpha = Color.alpha(color)
            hsl[2] = (base + 0.18f).coerceIn(0f, 1f)
            val light = ColorUtils.setAlphaComponent(ColorUtils.HSLToColor(hsl), alpha)
            hsl[2] = (base - 0.18f).coerceIn(0f, 1f)
            val dark = ColorUtils.setAlphaComponent(ColorUtils.HSLToColor(hsl), alpha)
            return light to dark
        }

        fun subtleSurfaceTone(color: Int): Pair<Int, Int> {
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(color, hsl)
            val base = hsl[2]
            val alpha = Color.alpha(color)
            var lightL = (base + 0.10f).coerceAtMost(1f)
            var darkL = (base - 0.10f).coerceAtLeast(0f)
            if (lightL - darkL < 0.12f) {
                if (base >= 0.5f) darkL = (lightL - 0.14f).coerceAtLeast(0f)
                else lightL = (darkL + 0.14f).coerceAtMost(1f)
            }
            hsl[2] = lightL
            val light = ColorUtils.setAlphaComponent(ColorUtils.HSLToColor(hsl), alpha)
            hsl[2] = darkL
            val dark = ColorUtils.setAlphaComponent(ColorUtils.HSLToColor(hsl), alpha)
            return light to dark
        }

        fun surfaceToAccent(surface: Int, accent: Int): Pair<Int, Int> {
            val blended = ColorUtils.blendARGB(
                ColorUtils.setAlphaComponent(surface, 255),
                ColorUtils.setAlphaComponent(accent, 255),
                0.28f,
            )
            return surface to ColorUtils.setAlphaComponent(blended, Color.alpha(surface))
        }

        fun contentColor(start: Int, end: Int, backdrop: Int, default: Int?): Int {
            val opaqueBackdrop = ColorUtils.setAlphaComponent(backdrop, 255)
            var minBlack = Double.POSITIVE_INFINITY
            var minWhite = Double.POSITIVE_INFINITY
            for (i in 0..4) {
                val blended = ColorUtils.blendARGB(start, end, i / 4f)
                val composited = if (Color.alpha(blended) < 255) {
                    ColorUtils.compositeColors(blended, opaqueBackdrop)
                } else {
                    blended
                }
                minBlack = min(minBlack, ColorUtils.calculateContrast(Color.BLACK, composited))
                minWhite = min(minWhite, ColorUtils.calculateContrast(Color.WHITE, composited))
            }
            if (default != null) {
                val defaultIsDark = Color.luminance(default) < 0.5f
                val preferred = if (defaultIsDark) minBlack else minWhite
                val alternate = if (defaultIsDark) minWhite else minBlack
                if (preferred >= WCAG_AA_CONTRAST || preferred >= alternate) return default
            }
            return if (minWhite >= minBlack) Color.WHITE else Color.BLACK
        }
    }
}
