/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.settings.fragments.themes;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RecordingCanvas;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.android.internal.graphics.drawable.AxBlurCustomization;
import com.android.internal.graphics.drawable.AxBlurRimPainter;
import com.android.settings.R;

public class SystemBlurPreviewView extends LinearLayout {
    private static final float STAGE_CORNER_DP = 20f;
    private static final float DIALOG_CORNER_DP = 24f;
    private static final String LIQUID_GLASS_PREVIEW_AGSL = ""
            + "uniform shader uContent;\n"
            + "uniform float4 uRect;\n"
            + "uniform float4 uCornerRadii;\n"
            + "uniform float uBevelWidth;\n"
            + "uniform float uRefraction;\n"
            + "uniform float uChromatic;\n"
            + "uniform float uEdgePow;\n"
            + "\n"
            + "half4 disperse(float2 at, float2 split) {\n"
            + "    half4 p0 = uContent.eval(at + split);\n"
            + "    half4 p1 = uContent.eval(at + split * 0.6667);\n"
            + "    half4 p2 = uContent.eval(at + split * 0.3333);\n"
            + "    half4 p3 = uContent.eval(at);\n"
            + "    half4 p4 = uContent.eval(at - split * 0.3333);\n"
            + "    half4 p5 = uContent.eval(at - split * 0.6667);\n"
            + "    half4 p6 = uContent.eval(at - split);\n"
            + "    return half4((p0.r + p1.r + p2.r) / 3.5 + p6.r / 7.0,\n"
            + "                 p1.g / 7.0 + (p2.g + p3.g + p4.g) / 3.5,\n"
            + "                 (p4.b + p5.b + p6.b) / 3.0,\n"
            + "                 (p0.a + p1.a + p2.a + p3.a + p4.a + p5.a + p6.a) / 7.0);\n"
            + "}\n"
            + "\n"
            + "half4 main(float2 xy) {\n"
            + "    float2 hs = (uRect.zw - uRect.xy) * 0.5;\n"
            + "    float2 c = xy - uRect.xy - hs;\n"
            + "    float minHalf = max(min(hs.x, hs.y), 0.0);\n"
            + "    float r = c.y < 0.0 ? (c.x < 0.0 ? uCornerRadii.x : uCornerRadii.y)\n"
            + "                        : (c.x < 0.0 ? uCornerRadii.w : uCornerRadii.z);\n"
            + "    r = clamp(r, 0.0, minHalf);\n"
            + "    float2 k = abs(c) - hs + r;\n"
            + "    float sd = length(max(k, 0.0)) + min(max(k.x, k.y), 0.0) - r;\n"
            + "    if (sd > 0.5) return uContent.eval(xy);\n"
            + "    float h = min(uBevelWidth, minHalf * 0.5);\n"
            + "    half4 color;\n"
            + "    if (h < 1.0 || -sd >= h) {\n"
            + "        color = uContent.eval(xy);\n"
            + "    } else {\n"
            + "        float x = clamp(1.0 + min(sd, 0.0) / h, 0.0, 1.0);\n"
            + "        float bend = 1.0 - pow(max(1.0 - pow(x, uEdgePow), 0.0), 1.0 / uEdgePow);\n"
            + "        float2 q = abs(c) - hs + min(r * 1.5, minHalf);\n"
            + "        float2 n = (q.x >= 0.0 || q.y >= 0.0)\n"
            + "            ? normalize(max(q, 0.0) + 0.0001)\n"
            + "            : (q.x >= q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));\n"
            + "        n *= float2(c.x < 0.0 ? -1.0 : 1.0, c.y < 0.0 ? -1.0 : 1.0);\n"
            + "        float2 dir = normalize(n + c / max(length(c), 0.001));\n"
            + "        float disp = min(bend * uRefraction * h / uBevelWidth, minHalf + min(sd, 0.0));\n"
            + "        float2 at = xy - dir * disp;\n"
            + "        float spread = bend * uChromatic * 0.3 * h;\n"
            + "        color = spread > 0.5 ? disperse(at, dir * spread) : uContent.eval(at);\n"
            + "    }\n"
            + "    half luma = dot(color.rgb, half3(0.2126, 0.7152, 0.0722));\n"
            + "    color.rgb = clamp(mix(half3(luma), color.rgb, half(1.5)), half3(0.0), half3(color.a));\n"
            + "    return color;\n"
            + "}\n";

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mStagePath = new Path();
    private final Path mSurfacePath = new Path();
    private final RectF mStageRect = new RectF();
    private final RectF mDialogRect = new RectF();

    private final RenderNode mBackdropNode = new RenderNode("SystemBlurPreviewBackdrop");
    private final RenderNode mBlurredNode = new RenderNode("SystemBlurPreviewBlurred");

    private final AxBlurRimPainter mDialogRimPainter = new AxBlurRimPainter();
    private RuntimeShader mLiquidShader;

    private AxBlurCustomization.State mState;
    private float mBlurRadiusPx;
    private boolean mLightBackdrop;
    private int mRecordedWidth = -1;
    private int mRecordedHeight = -1;
    private boolean mRecordedLight;
    private float mBlurEffectRadius = -1f;
    private boolean mEffectLiquidGlass;
    private float mEffectRefraction = -1f;
    private float mEffectBevelWidth = -1f;
    private float mEffectChroma = -1f;
    private float mEffectEdgePow = -1f;

    public SystemBlurPreviewView(Context context) {
        this(context, null);
    }

    public SystemBlurPreviewView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public SystemBlurPreviewView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);
        mState = AxBlurCustomization.getInstance(context).getState();
    }

    public void setPreviewState(AxBlurCustomization.State state, float effectiveBlurRadiusPx) {
        mState = state;
        updateTextColor();
        final float clamped = Float.isFinite(effectiveBlurRadiusPx)
                ? Math.max(0f, effectiveBlurRadiusPx) : 0f;
        if (mBlurRadiusPx != clamped) {
            mBlurRadiusPx = clamped;
            mBlurEffectRadius = -1f;
        }
        invalidate();
    }

    public void setLightBackdrop(boolean light) {
        if (mLightBackdrop == light) return;
        mLightBackdrop = light;
        updateTextColor();
        mRecordedWidth = -1;
        invalidate();
    }

    private void updateTextColor() {
        final int color = isSurfaceLight() ? 0xFF16181F : Color.WHITE;
        ((TextView) findViewById(R.id.system_blur_preview_title)).setTextColor(color);
        ((TextView) findViewById(R.id.system_blur_preview_header_summary)).setTextColor(color);
    }

    @Override
    protected void onDetachedFromWindow() {
        mBackdropNode.discardDisplayList();
        mBlurredNode.discardDisplayList();
        mRecordedWidth = -1;
        mRecordedHeight = -1;
        mBlurEffectRadius = -1f;
        mEffectLiquidGlass = false;
        mEffectRefraction = -1f;
        mEffectBevelWidth = -1f;
        mEffectChroma = -1f;
        mEffectEdgePow = -1f;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) return;

        final float d = getResources().getDisplayMetrics().density;
        final float stageCorner = STAGE_CORNER_DP * d;
        mStageRect.set(0f, 0f, w, h);
        mStagePath.rewind();
        mStagePath.addRoundRect(mStageRect, stageCorner, stageCorner, Path.Direction.CW);

        final int stageSave = canvas.save();
        canvas.clipPath(mStagePath);

        final float inset = 20f * d;
        mDialogRect.set(inset, inset, w - inset, h - inset);

        final boolean hw = canvas.isHardwareAccelerated();
        if (hw) {
            ensureBackdropNodes(w, h, d);
            canvas.drawRenderNode(mBackdropNode);
        } else {
            drawBackdropContent(canvas, w, h);
        }

        drawGlassSurface(canvas, hw, mDialogRect, DIALOG_CORNER_DP * d, resolveSurfaceTint(),
                mState != null ? mState.rim : AxBlurCustomization.Rim.NONE, mDialogRimPainter, d);

        canvas.restoreToCount(stageSave);

        // Subtle outer border for the preview stage itself
        mPaint.reset();
        mPaint.setAntiAlias(true);
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(d);
        mPaint.setColor(mLightBackdrop ? 0x24000000 : 0x26FFFFFF);
        canvas.drawRoundRect(mStageRect, stageCorner, stageCorner, mPaint);
    }

    private void ensureBackdropNodes(int w, int h, float d) {
        if (mRecordedWidth != w || mRecordedHeight != h || mRecordedLight != mLightBackdrop
                || !mBackdropNode.hasDisplayList()) {
            mBackdropNode.setPosition(0, 0, w, h);
            final RecordingCanvas rc = mBackdropNode.beginRecording(w, h);
            try {
                drawBackdropContent(rc, w, h);
            } finally {
                mBackdropNode.endRecording();
            }
            mRecordedWidth = w;
            mRecordedHeight = h;
            mRecordedLight = mLightBackdrop;
            mBlurEffectRadius = -1f;
        }
        final AxBlurCustomization.Rim rim = mState != null
                ? mState.rim : AxBlurCustomization.Rim.NONE;
        final boolean liquid = rim.isLiquidGlass();
        final float refraction = rim.resolveLiquidRefractionPx(d);
        final float bevel = rim.resolveLiquidBevelWidthPx(d);
        final float chroma = rim.resolveLiquidChroma();
        final float edgePow = rim.resolveLiquidEdgePower();
        if (mBlurEffectRadius != mBlurRadiusPx
                || mEffectLiquidGlass != liquid
                || mEffectRefraction != refraction
                || mEffectBevelWidth != bevel
                || mEffectChroma != chroma
                || mEffectEdgePow != edgePow
                || !mBlurredNode.hasDisplayList()) {
            mBlurredNode.setPosition(0, 0, w, h);
            final RenderEffect blurEffect = mBlurRadiusPx > 0.5f
                    ? RenderEffect.createBlurEffect(
                            mBlurRadiusPx, mBlurRadiusPx, Shader.TileMode.CLAMP)
                    : null;
            RenderEffect finalEffect = blurEffect;
            if (liquid && refraction > 0f && bevel > 0f) {
                if (mLiquidShader == null) {
                    try {
                        mLiquidShader = new RuntimeShader(LIQUID_GLASS_PREVIEW_AGSL);
                    } catch (RuntimeException ignored) {
                        mLiquidShader = null;
                    }
                }
                if (mLiquidShader != null) {
                    final float corner = DIALOG_CORNER_DP * d;
                    mLiquidShader.setFloatUniform("uRect",
                            mDialogRect.left, mDialogRect.top,
                            mDialogRect.right, mDialogRect.bottom);
                    mLiquidShader.setFloatUniform("uCornerRadii", corner, corner, corner, corner);
                    mLiquidShader.setFloatUniform("uBevelWidth", bevel);
                    mLiquidShader.setFloatUniform("uRefraction", refraction);
                    mLiquidShader.setFloatUniform("uChromatic", chroma);
                    mLiquidShader.setFloatUniform("uEdgePow", edgePow);
                    final RenderEffect liquidEffect = RenderEffect.createRuntimeShaderEffect(
                            mLiquidShader, "uContent");
                    finalEffect = blurEffect != null
                            ? RenderEffect.createChainEffect(liquidEffect, blurEffect)
                            : liquidEffect;
                }
            }
            mBlurredNode.setRenderEffect(finalEffect);
            final RecordingCanvas rc = mBlurredNode.beginRecording(w, h);
            try {
                rc.drawRenderNode(mBackdropNode);
            } finally {
                mBlurredNode.endRecording();
            }
            mBlurEffectRadius = mBlurRadiusPx;
            mEffectLiquidGlass = liquid;
            mEffectRefraction = refraction;
            mEffectBevelWidth = bevel;
            mEffectChroma = chroma;
            mEffectEdgePow = edgePow;
        }
    }

    private void drawBackdropContent(Canvas canvas, int w, int h) {
        mPaint.reset();
        mPaint.setAntiAlias(true);
        mPaint.setStyle(Paint.Style.FILL);
        final int[] baseColors = mLightBackdrop
                ? new int[]{0xFFD7E6FF, 0xFFF1E3FA, 0xFFD2F2EC}
                : new int[]{0xFF0C1220, 0xFF1A1633, 0xFF0E1D28};
        mPaint.setShader(new LinearGradient(0f, 0f, w, h, baseColors, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, mPaint);

        // The edges of the wallpaper bands show how much detail the blur removes.
        mPaint.setShader(null);
        mPaint.setColor(mLightBackdrop ? 0xFFADC7DD : 0xFF344C68);
        canvas.drawOval(-0.40f * w, 0.28f * h, 1.14f * w, 1.72f * h, mPaint);
        mPaint.setColor(mLightBackdrop ? 0xFF83BAB1 : 0xFF427873);
        canvas.drawOval(0.30f * w, 0.54f * h, 1.74f * w, 1.68f * h, mPaint);
    }

    private void drawGlassSurface(
            Canvas canvas,
            boolean hw,
            RectF rect,
            float cornerRadius,
            int tintColor,
            AxBlurCustomization.Rim rim,
            AxBlurRimPainter rimPainter,
            float density) {
        if (rect.isEmpty()) return;
        mSurfacePath.rewind();
        mSurfacePath.addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW);

        final int save = canvas.save();
        canvas.clipPath(mSurfacePath);
        if (hw) {
            canvas.drawRenderNode(mBlurredNode);
        }
        mPaint.reset();
        mPaint.setAntiAlias(true);
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(tintColor);
        canvas.drawRect(rect, mPaint);
        canvas.restoreToCount(save);

        if (rim != null && rim.enabled) {
            rimPainter.draw(
                    canvas,
                    rim,
                    density,
                    rect.left,
                    rect.top,
                    rect.right,
                    rect.bottom,
                    cornerRadius,
                    null,
                    255);
        }
    }

    private int resolveSurfaceTint() {
        if (mState != null && mState.tintEnabled) {
            return mState.resolveTint(getContext(), 0);
        }
        return mLightBackdrop ? 0x8AF4F6FA : 0x8A1E222B;
    }

    private boolean isSurfaceLight() {
        final int tint = resolveSurfaceTint();
        final float alpha = Color.alpha(tint) / 255f;
        final double tintLuma = (0.299 * Color.red(tint)
                + 0.587 * Color.green(tint)
                + 0.114 * Color.blue(tint)) / 255.0;
        return alpha * tintLuma + (1f - alpha) * (mLightBackdrop ? 0.82 : 0.24) > 0.52;
    }
}
