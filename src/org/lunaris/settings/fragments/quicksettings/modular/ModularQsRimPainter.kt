/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lunaris.settings.fragments.quicksettings.modular

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.SweepGradient
import androidx.core.graphics.ColorUtils
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class ModularQsRimPainter {
    private var settings: RimValues? = null
    private var intensity = 0f
    private var edgeWidthDp = 0f
    private var glowDepthDp = 0f
    private var glowOpacity = 0f
    private var insetDp = 0f
    private var startColor = 0
    private var colorMode = RimOption.SOLID
    private var spread = 360
    private var stale = true
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sweepMatrix = Matrix()
    private val cachedRadii = FloatArray(8)
    private val contourRadii = FloatArray(8)
    private var effect: RuntimeShader? = null
    private var cachedWidth = -1f
    private var cachedHeight = -1f
    private var cachedDensity = -1f

    fun update(values: RimValues) {
        if (values == settings) return
        settings = values
        intensity = values[RimOption.INTENSITY] / 100f
        edgeWidthDp = values[RimOption.THICKNESS] / 10f
        glowDepthDp = values[RimOption.GLOW_DEPTH] / 10f
        glowOpacity = values[RimOption.GLOW_OPACITY] / 100f
        insetDp = values[RimOption.INSET] / 10f
        startColor = values[RimOption.START_COLOR]
        colorMode = values[RimOption.COLOR_MODE]
        spread = values[RimOption.SPREAD]
        stale = true
    }

    fun draw(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        radii: FloatArray,
        density: Float,
    ) {
        val settings = settings ?: return
        if (!canvas.isHardwareAccelerated) return
        if (width <= 0f || height <= 0f || intensity == 0f ||
            (edgeWidthDp == 0f && (glowDepthDp == 0f || glowOpacity == 0f))
        ) {
            return
        }
        val shader = effect ?: RuntimeShader(GLOW_SHADER).also {
            effect = it
            paint.shader = it
        }
        if (stale) {
            stale = false
            applySettings(shader, settings)
            cachedWidth = -1f
            cachedHeight = -1f
            cachedDensity = -1f
        }
        val sizeChanged = width != cachedWidth || height != cachedHeight
        if (sizeChanged) {
            cachedWidth = width
            cachedHeight = height
            shader.setFloatUniform("tileSize", width, height)
            shader.setInputShader("rimColor", createShader(settings, width, height))
        }
        if (sizeChanged || density != cachedDensity || !radii.contentEquals(cachedRadii)) {
            cachedDensity = density
            radii.copyInto(cachedRadii)
            updateGeometry(shader, width, height, density)
        }
        paint.alpha = (255f * intensity).roundToInt().coerceIn(0, 255)
        val save = canvas.save()
        canvas.translate(left, top)
        canvas.drawPath(path, paint)
        canvas.restoreToCount(save)
    }

    private fun applySettings(shader: RuntimeShader, settings: RimValues) = with(shader) {
        setFloatUniform(
            "sideOpacity",
            settings[RimOption.TOP_OPACITY] / 100f,
            settings[RimOption.BOTTOM_OPACITY] / 100f,
            settings[RimOption.SIDE_OPACITY] / 100f,
        )
        setFloatUniform(
            "cornerTaper",
            settings[RimOption.CORNER_WIDTH] / 100f,
            settings[RimOption.CORNER_OPACITY] / 100f,
            settings[RimOption.CORNER_TAPER] / 10f,
        )
        setFloatUniform("opacityYAxis", 0f, 1f)
        setFloatUniform("clipCount", 0f)
        setFloatUniform("clipEdges", EmptyClipEdges)
    }

    private fun updateGeometry(shader: RuntimeShader, width: Float, height: Float, density: Float) {
        val half = minOf(width, height) / 2f
        val inset = (insetDp * density).coerceAtMost((half - 0.5f).coerceAtLeast(0f))
        val edgeWidth = (edgeWidthDp * density).coerceAtMost(half - inset)
        val glowDepth =
            if (glowOpacity > 0f) (glowDepthDp * density).coerceAtMost(half - inset) else 0f
        val profileDepth = maxOf(edgeWidth, glowDepth)
        val radiusScale = minOf(
            1f,
            width / (cachedRadii[0] + cachedRadii[2]),
            width / (cachedRadii[4] + cachedRadii[6]),
            height / (cachedRadii[1] + cachedRadii[7]),
            height / (cachedRadii[3] + cachedRadii[5]),
        )
        shader.setFloatUniform(
            "cornerRadii",
            cachedRadii[0] * radiusScale,
            cachedRadii[2] * radiusScale,
            cachedRadii[4] * radiusScale,
            cachedRadii[6] * radiusScale,
        )
        shader.setFloatUniform("profile", inset, edgeWidth, glowDepth, glowOpacity)

        path.rewind()
        path.fillType = Path.FillType.EVEN_ODD
        path.addRect(0f, 0f, width, height, Path.Direction.CW)
        val transparentInset = inset + profileDepth + 1f
        if (transparentInset < half) {
            cachedRadii.forEachIndexed { index, radius ->
                contourRadii[index] = (radius * radiusScale - transparentInset).coerceAtLeast(0f)
            }
            path.addRoundRect(
                transparentInset,
                transparentInset,
                width - transparentInset,
                height - transparentInset,
                contourRadii,
                Path.Direction.CW,
            )
        }
    }

    private fun createShader(settings: RimValues, width: Float, height: Float): Shader {
        val end = settings[RimOption.END_COLOR]
        val midpoint = settings[RimOption.GRADIENT_MIDPOINT] / 100f
        val rotation = settings[RimOption.GRADIENT_DIRECTION]
        val color = when (colorMode) {
            RimOption.LINEAR -> {
                val angle = Math.toRadians(rotation.toDouble())
                val x = cos(angle).toFloat()
                val y = sin(angle).toFloat()
                val extent = (abs(width * x) + abs(height * y)) / 2f
                val cx = width / 2f
                val cy = height / 2f
                LinearGradient(
                    cx - x * extent, cy - y * extent, cx + x * extent, cy + y * extent,
                    intArrayOf(startColor, ColorUtils.blendARGB(startColor, end, 0.5f), end),
                    floatArrayOf(0f, midpoint, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            RimOption.SWEEP ->
                sweep(width, height, rotation, intArrayOf(startColor, end, startColor),
                    floatArrayOf(0f, midpoint, 1f))
            else -> null
        }
        val fill =
            color ?: LinearGradient(0f, 0f, 1f, 0f, startColor, startColor, Shader.TileMode.CLAMP)
        if (spread == 360) return fill
        val halfSpread = spread / 720f
        val arcStart = 0.5f - halfSpread
        val arcEnd = 0.5f + halfSpread
        val edgeFade = minOf(halfSpread / 2f, 10f / 360f, arcStart)
        val mask = sweep(
            width,
            height,
            settings[RimOption.DIRECTION] - 180,
            intArrayOf(0, 0, Color.WHITE, Color.WHITE, 0, 0),
            floatArrayOf(0f, arcStart, arcStart + edgeFade, arcEnd - edgeFade, arcEnd, 1f),
        )
        return ComposeShader(fill, mask, PorterDuff.Mode.DST_IN)
    }

    private fun sweep(
        width: Float,
        height: Float,
        rotation: Int,
        colors: IntArray,
        stops: FloatArray,
    ): SweepGradient =
        SweepGradient(0f, 0f, colors, stops).apply {
            sweepMatrix.setRotate(rotation.toFloat())
            sweepMatrix.postScale(width / 2f, height / 2f)
            sweepMatrix.postTranslate(width / 2f, height / 2f)
            setLocalMatrix(sweepMatrix)
        }

    private companion object {
        const val MAX_CLIP_EDGES = 32
        val EmptyClipEdges = FloatArray(MAX_CLIP_EDGES * 4)

        const val GLOW_SHADER = """
            uniform shader rimColor;
            uniform float2 tileSize;
            uniform float4 cornerRadii;
            uniform float4 profile;
            uniform float3 sideOpacity;
            uniform float2 opacityYAxis;
            uniform float3 cornerTaper;
            uniform float clipCount;
            uniform float4 clipEdges[$MAX_CLIP_EDGES];

            float highlight(float depth, float width, float peak, float falloff) {
                if (width <= 0.0) return 0.0;
                float t = depth / width;
                float rising = clamp(t / peak, 0.0, 1.0);
                float falling = clamp((1.0 - t) / (1.0 - peak), 0.0, 1.0);
                return rising * (2.0 - rising) * pow(falling, falloff);
            }

            half4 main(float2 point) {
                float2 centerPoint = point - tileSize * 0.5;
                float2 side = tileSize * 0.5 - abs(centerPoint);
                float depth = min(side.x, side.y);
                float faceBlend = smoothstep(-1.0, 1.0, side.x - side.y);
                float2 normal = float2(
                    sign(centerPoint.x) * (1.0 - faceBlend),
                    sign(centerPoint.y) * faceBlend
                );
                float curved = 0.0;

                for (int i = 0; i < 4; ++i) {
                    float radius = cornerRadii[i];
                    float2 outward = float2(
                        i == 0 || i == 3 ? -1.0 : 1.0,
                        i < 2 ? -1.0 : 1.0
                    );
                    float2 delta = centerPoint - outward * (tileSize * 0.5 - radius);
                    float2 quadrant = delta * outward;
                    if (radius > 0.0 && quadrant.x > 0.0 && quadrant.y > 0.0) {
                        float lengthToCenter = length(delta);
                        float arcDepth = radius - lengthToCenter;
                        if (arcDepth < depth) {
                            depth = arcDepth;
                            normal = delta / lengthToCenter;
                            curved = 1.0;
                        }
                    }
                }

                if (clipCount > 0.0) {
                    for (int i = 0; i < $MAX_CLIP_EDGES; ++i) {
                        if (float(i) < clipCount) {
                            float4 edge = clipEdges[i];
                            float2 segment = edge.zw - edge.xy;
                            float2 fromEdge = point - edge.xy;
                            float t = clamp(dot(fromEdge, segment) / dot(segment, segment), 0.0, 1.0);
                            float2 toEdge = segment * t - fromEdge;
                            float distance = length(toEdge);
                            if (distance < depth) {
                                depth = distance;
                                normal = toEdge / max(distance, 0.001);
                                curved = 1.0;
                            }
                        }
                    }
                }

                depth -= profile.x;
                float limit = max(profile.y, profile.z);
                if (depth <= 0.0 || depth >= limit) return half4(0.0);

                float corner = curved * pow(clamp(2.0 * abs(normal.x * normal.y), 0.0, 1.0), cornerTaper.z);
                float widthScale = mix(1.0, cornerTaper.x, corner);
                float edge = highlight(depth, profile.y * widthScale, 0.5, 0.8);
                float glow = highlight(depth, profile.z * widthScale, 0.08, 2.2) * profile.w;
                float luminance = 1.0 - (1.0 - edge) * (1.0 - glow);
                float vertical = dot(normal, opacityYAxis);
                float faceOpacity = vertical < 0.0 ? sideOpacity.x : sideOpacity.y;
                float opacity = mix(sideOpacity.z, faceOpacity, min(abs(vertical), 1.0));
                return rimColor.eval(point)
                    * half(luminance * opacity * mix(1.0, cornerTaper.y, corner));
            }
        """
    }
}
