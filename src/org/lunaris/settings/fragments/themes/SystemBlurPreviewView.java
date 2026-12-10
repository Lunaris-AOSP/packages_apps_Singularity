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

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mStagePath = new Path();
    private final Path mSurfacePath = new Path();
    private final RectF mStageRect = new RectF();
    private final RectF mDialogRect = new RectF();

    private final RenderNode mBackdropNode = new RenderNode("SystemBlurPreviewBackdrop");
    private final RenderNode mBlurredNode = new RenderNode("SystemBlurPreviewBlurred");

    private final AxBlurRimPainter mDialogRimPainter = new AxBlurRimPainter();

    private AxBlurCustomization.State mState;
    private float mBlurRadiusPx;
    private boolean mLightBackdrop;
    private int mRecordedWidth = -1;
    private int mRecordedHeight = -1;
    private boolean mRecordedLight;
    private float mBlurEffectRadius = -1f;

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

        final boolean hw = canvas.isHardwareAccelerated();
        if (hw) {
            ensureBackdropNodes(w, h);
            canvas.drawRenderNode(mBackdropNode);
        } else {
            drawBackdropContent(canvas, w, h);
        }

        final float inset = 20f * d;
        mDialogRect.set(inset, inset, w - inset, h - inset);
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

    private void ensureBackdropNodes(int w, int h) {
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
        if (mBlurEffectRadius != mBlurRadiusPx || !mBlurredNode.hasDisplayList()) {
            mBlurredNode.setPosition(0, 0, w, h);
            if (mBlurRadiusPx > 0.5f) {
                mBlurredNode.setRenderEffect(RenderEffect.createBlurEffect(
                        mBlurRadiusPx, mBlurRadiusPx, Shader.TileMode.CLAMP));
            } else {
                mBlurredNode.setRenderEffect(null);
            }
            final RecordingCanvas rc = mBlurredNode.beginRecording(w, h);
            try {
                rc.drawRenderNode(mBackdropNode);
            } finally {
                mBlurredNode.endRecording();
            }
            mBlurEffectRadius = mBlurRadiusPx;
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
