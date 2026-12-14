package com.techgenius.tvoslauncher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * iOS 26 "Liquid Glass" surface for the TIGGO 9 settings (port of the web mockup).
 *
 * <p>The {@link TiggoGlass} base samples the blurred home wallpaper behind the pane, tints it,
 * adds a soft top light and a bright refracting rim. On top this drawable adds the two details
 * from the CSS {@code .liquid} class that made the mockup read as real glass:
 * a diagonal specular streak that runs across the pane, and a radial sheen at the top edge.
 * Everything is a handful of rounded-rect draws, so scrolling stays cheap.
 */
final class LiquidGlass extends Drawable {
    private final float radius;
    private final TiggoGlass base;

    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lift = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path clip = new Path();
    private final Matrix shaderMatrix = new Matrix();
    private int styleCache = -1;

    LiquidGlass(float radius, int tint, float density) {
        this(radius, tint, density, true);
    }

    LiquidGlass(float radius, int tint, float density, boolean heavyBackdrop) {
        this.radius = radius;
        this.base = new TiggoGlass(radius, tint, density, heavyBackdrop, true);
        this.base.rim(1f);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(Math.max(1f, density));
        lift.setColor(0x10FFFFFF);
    }

    @Override protected void onBoundsChange(Rect b) {
        box.set(b);
        base.setBounds(b);
        float w = Math.max(1f, box.width());
        float h = Math.max(1f, box.height());

        // Radial light pooling at the top centre, squashed to the upper 56% of the pane.
        float r = Math.max(1f, w * 0.62f);
        RadialGradient glow = new RadialGradient(box.centerX(), box.top, r,
                0x4DFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
        shaderMatrix.reset();
        shaderMatrix.setScale(1f, Math.max(0.2f, h * 0.56f / r), box.centerX(), box.top);
        glow.setLocalMatrix(shaderMatrix);
        sheen.setShader(glow);

        // A crisp specular line along the top edge: the CSS inset 0 1px 0 white highlight.
        edge.setShader(new LinearGradient(0, box.top, 0, box.top + Math.min(h * 0.32f, radius * 2.4f),
                new int[]{0xD9FFFFFF, 0x38FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));
    }

    @Override public void draw(Canvas c) {
        if (box.isEmpty()) return;
        if (styleCache < 0) styleCache = TiggoTheme.styleOf(this);
        int st = styleCache;
        base.setCallback(getCallback());
        base.draw(c);

        int save = c.save();
        clip.reset();
        clip.addRoundRect(box, radius, radius, Path.Direction.CW);
        c.clipPath(clip);
        lift.setAlpha(st == TiggoTheme.STYLE_MATTE ? 26 : (st == TiggoTheme.STYLE_CLEAR ? 12 : 16));
        sheen.setAlpha(st == TiggoTheme.STYLE_MATTE ? 70 : (st == TiggoTheme.STYLE_CLEAR ? 120 : 255));
        c.drawRect(box, lift);
        c.drawRect(box, sheen);
        c.restoreToCount(save);

        // the top rim is drawn after the clip so the line stays crisp and one pixel wide
        edge.setAlpha(st == TiggoTheme.STYLE_MATTE ? 120 : 255);
        float in = Math.max(0.5f, edge.getStrokeWidth() * 0.5f);
        c.drawRoundRect(box.left + in, box.top + in, box.right - in, box.bottom - in,
                Math.max(0f, radius - in), Math.max(0f, radius - in), edge);
    }

    @Override public void getOutline(Outline outline) {
        outline.setRoundRect(getBounds(), radius);
        outline.setAlpha(0.4f);
    }

    @Override public void setAlpha(int alpha) {
    }

    @Override public void setColorFilter(ColorFilter cf) {
    }

    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
