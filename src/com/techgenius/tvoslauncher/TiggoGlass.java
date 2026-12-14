package com.techgenius.tvoslauncher;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Method;

/**
 * iOS-style "Liquid Glass" surface for the TIGGO 9 screens.
 *
 * The home screen renders its background (wallpaper, clock, foreground cut-out, tint) into a small,
 * heavily blurred and saturated bitmap ({@link #capture}). Every glass surface then draws the part
 * of that bitmap that lies behind it, adds a light tint, a soft sheen at the top and a rim that
 * catches the light, exactly like frosted glass in iOS. Everything is a few rounded-rect draws, so
 * the GPU renders it cheaply; no live blur runs per frame.
 */
final class TiggoGlass extends Drawable {
    /** Blurred picture of the home background, mapped onto the whole window. */
    static Bitmap backdrop;
    /** Even softer and darker copy for full-screen layers (menus, all apps, control center). */
    static Bitmap heavy;
    /** Downscaled but sharp copy behind the glass: the lens bends real detail, not the blur. */
    static Bitmap sharp;
    /**
     * True while a dimmed layer covers the wallpaper (Control Center, all apps, settings). The
     * lens then samples the heavily blurred backdrop instead of the sharp screen capture: the
     * refraction stays visible on every surface, but no stale "print" of the previous screen is
     * glued to the cards while a list scrolls.
     */
    static boolean softLens;
    static int winW = 1;
    static int winH = 1;
    static int originX;
    static int originY;

    private final float r;
    private final int tint;
    private final boolean useHeavy;
    private final boolean liquid;
    private float rimWidth;
    private float rimStrength = 1f;
    private boolean sheen = true;
    private final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Matrix mtx = new Matrix();
    private final int[] loc = new int[2];
    private final Paint band = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix mtx2 = new Matrix();
    private float bandW;
    private Bitmap shaderFor;
    private BitmapShader shader;
    private Bitmap shaderFor2;
    private BitmapShader shader2;
    private int styleCache = -1;

    // AGSL liquid-lens (Android 13+). Adapted from Car-Sky-launcher GlassLayout (MIT).
    private Object agslShader;      // android.graphics.RuntimeShader
    private final Paint agslPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap agslFor;
    private int agslW;
    private int agslH;
    private static Method agslSetInput;
    private static Method agslSetFloat2;
    private static Method agslSetFloat1;
    private static boolean agslChecked;

    /** Cached glass finish of the host (crystal / liquid / clear / matte / magnifying). */
    private int styleNow() {
        if (styleCache < 0) styleCache = TiggoTheme.styleOf(this);
        return styleCache;
    }

    TiggoGlass(float radius, int tint, float density) {
        this(radius, tint, density, false);
    }

    TiggoGlass(float radius, int tint, float density, boolean heavyBackdrop) {
        this(radius, tint, density, heavyBackdrop, false);
    }

    /**
     * {@code liquid}: iOS 26 Liquid Glass. The picture behind is magnified a little like a lens and
     * much more along a band at the edge (the refraction), and the rim catches the light at the top
     * left and the bottom right.
     */
    TiggoGlass(float radius, int tint, float density, boolean heavyBackdrop, boolean liquid) {
        this.liquid = liquid;
        this.r = radius;
        this.tint = tint;
        this.useHeavy = heavyBackdrop;
        this.rimWidth = Math.max(1f, 1.2f * density);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(rimWidth);
        if (liquid) {
            band.setStyle(Paint.Style.STROKE);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1f, 0.8f * density));
        }
    }

    /** 0..1: how strongly the rim catches the light. */
    TiggoGlass rim(float strength) {
        rimStrength = strength;
        onBoundsChange(getBounds());
        return this;
    }

    TiggoGlass noSheen() {
        sheen = false;
        return this;
    }

    private int rimA(int a) {
        return (Math.round(a * rimStrength) << 24) | 0xFFFFFF;
    }

    @Override protected void onBoundsChange(Rect b) {
        box.set(b);
        float h = Math.max(1f, box.height());
        glow.setShader(new LinearGradient(0, box.top, 0, box.top + Math.min(h, r * 3f + h * 0.25f),
                0x24FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        if (liquid) {
            bandW = 0f;  // no inner band or second line: they read as a second bar inside the pane
            // bright top left and bottom right, faint in between
            rim.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom,
                    new int[]{rimA(0xF2), rimA(0x55), rimA(0x12), rimA(0x55), rimA(0xD8)},
                    new float[]{0f, 0.26f, 0.5f, 0.74f, 1f}, Shader.TileMode.CLAMP));
            edge.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom,
                    new int[]{0x70FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x40FFFFFF},
                    new float[]{0f, 0.35f, 0.65f, 1f}, Shader.TileMode.CLAMP));
            return;
        }
        rim.setShader(new LinearGradient(box.left, box.top, box.right * 0.35f + box.left * 0.65f, box.bottom,
                new int[]{rimA(0xB0), rimA(0x38), rimA(0x12), rimA(0x30)},
                new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP));
    }

    private View hostView() {
        Callback cb = getCallback();
        for (int i = 0; i < 4 && cb instanceof Drawable; i++) cb = ((Drawable) cb).getCallback();
        return cb instanceof View ? (View) cb : null;
    }

    @Override public void draw(Canvas c) {
        if (box.isEmpty()) return;
        int st = styleNow();
        boolean frosted = st == TiggoTheme.STYLE_MATTE;
        Bitmap b = (useHeavy || frosted || softLens) && heavy != null ? heavy : backdrop;
        View v = hostView();
        boolean glassy = b != null && !b.isRecycled() && v != null;
        float lens = 1f;
        switch (st) {
            case TiggoTheme.STYLE_MAGNIFY: lens = 1.17f; break;
            case TiggoTheme.STYLE_LIQUID: lens = 1.07f; break;
            case TiggoTheme.STYLE_CRYSTAL: lens = 1.035f; break;
            case TiggoTheme.STYLE_CLEAR: lens = 1.01f; break;
            default: lens = 1f; break;
        }
        if (glassy) {
            v.getLocationInWindow(loc);
            Bitmap lensSrc = softLens && heavy != null
                    ? heavy
                    : (sharp != null && !sharp.isRecycled() ? sharp : b);
            mtx.setScale(winW / (float) lensSrc.getWidth(), winH / (float) lensSrc.getHeight());
            mtx.postTranslate(originX - loc[0], originY - loc[1]);
            if (liquid || lens > 1.001f) mtx.postScale(lens, lens, box.centerX(), box.centerY());
            float strength = lensStrength(st) * Math.max(0f, TiggoTheme.lensScale);
            if (softLens) strength *= 0.55f;
            boolean agsl = GlassLens.agsl(c, lensSrc, mtx, box, r, strength,
                    chromaFor(st) * (softLens ? 0.35f : 1f), tintMixFor(st));
            if (!agsl) {
                if (b != shaderFor) {
                    shader = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    body.setShader(shader);
                    shaderFor = b;
                }
                Matrix mb = new Matrix();
                mb.setScale(winW / (float) b.getWidth(), winH / (float) b.getHeight());
                mb.postTranslate(originX - loc[0], originY - loc[1]);
                if (liquid || lens > 1.001f) mb.postScale(lens, lens, box.centerX(), box.centerY());
                shader.setLocalMatrix(mb);
                c.drawRoundRect(box, r, r, body);
                GlassLens.edge(c, lensSrc, mtx, box, r, rimWidth / 1.2f, strength);
            }
            int fa = Math.round(Color.alpha(tint) * fillMul(st));
            fill.setColor((Math.min(255, fa) << 24) | (tint & 0xFFFFFF));
        } else {
            // no picture to blur yet: an opaque-enough frosted fill
            int a = Math.max(Color.alpha(tint), 0xB4);
            fill.setColor((a << 24) | (tint & 0xFFFFFF));
        }
        c.drawRoundRect(box, r, r, fill);
        if (sheen && st != TiggoTheme.STYLE_MATTE) {
            glow.setAlpha(sheenA(st));
            c.drawRoundRect(box, r, r, glow);
        }
        rim.setAlpha(styleRimA(st));
        float in = rimWidth / 2f;
        c.drawRoundRect(box.left + in, box.top + in, box.right - in, box.bottom - in, r - in, r - in, rim);
        rim.setAlpha(255);
        if (liquid && bandW > 0f) {
            // a thin second line on the inner edge of the band: the thickness of the glass
            float rr = Math.max(0f, r - bandW);
            if (box.width() > bandW * 2f && box.height() > bandW * 2f) {
                edge.setAlpha(st == TiggoTheme.STYLE_CLEAR ? 120 : 255);
                c.drawRoundRect(box.left + bandW, box.top + bandW, box.right - bandW, box.bottom - bandW, rr, rr, edge);
            }
        }
    }

    /** How much white frost the AGSL lens mixes in on top of our own tint. */
    private static float tintMixFor(int st) {
        switch (st) {
            case TiggoTheme.STYLE_CLEAR: return 0.03f;
            case TiggoTheme.STYLE_MATTE: return 0.10f;
            case TiggoTheme.STYLE_MAGNIFY: return 0.05f;
            case TiggoTheme.STYLE_CRYSTAL: return 0.06f;
            default: return 0.05f;
        }
    }

    /** 0..1 refraction strength for each finish (matte stays flat). */
    private static float lensStrength(int st) {
        switch (st) {
            case TiggoTheme.STYLE_MAGNIFY: return 1f;
            case TiggoTheme.STYLE_LIQUID: return 0.85f;
            case TiggoTheme.STYLE_CRYSTAL: return 0.6f;
            case TiggoTheme.STYLE_CLEAR: return 0.42f;
            default: return 0f; // matte stays flat
        }
    }

    /** Chromatic fringing per finish. */
    private static float chromaFor(int st) {
        switch (st) {
            case TiggoTheme.STYLE_MAGNIFY: return 1f;
            case TiggoTheme.STYLE_LIQUID: return 0.85f;
            case TiggoTheme.STYLE_CRYSTAL: return 0.6f;
            case TiggoTheme.STYLE_CLEAR: return 0.35f;
            default: return 0.12f;
        }
    }

    /** How strongly the tint fills the pane for each finish. */
    private static float fillMul(int st) {
        switch (st) {
            case TiggoTheme.STYLE_CLEAR: return 0.42f;
            case TiggoTheme.STYLE_MATTE: return 1.45f;
            case TiggoTheme.STYLE_MAGNIFY: return 1.08f;
            case TiggoTheme.STYLE_CRYSTAL: return 0.82f;
            default: return 1f;
        }
    }

    /** Brightness of the top light lift. */
    private static int sheenA(int st) {
        switch (st) {
            case TiggoTheme.STYLE_CLEAR: return 110;
            case TiggoTheme.STYLE_MAGNIFY: return 205;
            case TiggoTheme.STYLE_CRYSTAL: return 245;
            default: return 255;
        }
    }

    /** Opacity of the refracting rim. */
    private static int styleRimA(int st) {
        switch (st) {
            case TiggoTheme.STYLE_CLEAR: return 165;
            case TiggoTheme.STYLE_MATTE: return 150;
            case TiggoTheme.STYLE_MAGNIFY: return 255;
            case TiggoTheme.STYLE_CRYSTAL: return 240;
            default: return 220;
        }
    }

    /** The edge band: the same backdrop, magnified much more, as a stroked rounded rectangle. */
    private void drawBand(Canvas c, Bitmap b) {
        if (shader2 == null || b != shaderFor2) {
            shader2 = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            band.setShader(shader2);
            shaderFor2 = b;
        }
        mtx2.setScale(winW / (float) b.getWidth(), winH / (float) b.getHeight());
        mtx2.postTranslate(originX - loc[0], originY - loc[1]);
        mtx2.postScale(1.2f, 1.2f, box.centerX(), box.centerY());
        shader2.setLocalMatrix(mtx2);
        band.setStrokeWidth(bandW);
        float h = bandW / 2f;
        float rr = Math.max(0f, r - h);
        c.drawRoundRect(box.left + h, box.top + h, box.right - h, box.bottom - h, rr, rr, band);
    }

    @Override public void getOutline(Outline outline) {
        Rect b = getBounds();
        outline.setRoundRect(b, r);
        outline.setAlpha(0.35f);
    }

    @Override public void setAlpha(int a) {
    }

    @Override public void setColorFilter(ColorFilter cf) {
    }

    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    // ------------------------------------------------------------------ backdrop

    /**
     * Renders the first {@code count} children of {@code home} (its background layers) into the
     * shared blurred backdrop. Cheap: about 1/7 of the screen, box-blurred in a few passes.
     */
    static void capture(ViewGroup home, int count) {
        capture(home, count, null);
    }

    /** Same as {@link #capture(ViewGroup, int)}, and also paints {@code extra} where it sits on screen. */
    static void capture(ViewGroup home, int count, View extra) {
        try {
            int w = home.getWidth();
            int h = home.getHeight();
            if (w < 16 || h < 16) return;
            int sw = Math.max(16, w / 4);
            int sh = Math.max(9, h / 4);
            Bitmap small = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(small);
            c.drawColor(0xFF0B1226);
            c.scale(sw / (float) w, sh / (float) h);
            for (int i = 0; i < Math.min(count, home.getChildCount()); i++) {
                View child = home.getChildAt(i);
                if (child.getVisibility() != View.VISIBLE || child.getWidth() == 0) continue;
                int save = child.getAlpha() < 1f
                        ? c.saveLayerAlpha(0, 0, w, h, Math.round(child.getAlpha() * 255))
                        : c.save();
                c.translate(child.getLeft(), child.getTop());
                c.concat(child.getMatrix());
                child.draw(c);
                c.restoreToCount(save);
            }
            if (extra != null && extra.getWidth() > 0 && extra.isShown()) {
                int[] a = new int[2];
                int[] b = new int[2];
                home.getLocationInWindow(a);
                extra.getLocationInWindow(b);
                int save = c.save();
                c.translate(b[0] - a[0], b[1] - a[1]);
                extra.draw(c);
                c.restoreToCount(save);
            }
            int bw = Math.max(16, w / 7);
            int bh = Math.max(9, h / 7);
            Bitmap blurred = Ui.glassBackdrop(small, bw, bh);
            Bitmap soft = blurred != null ? Ui.blur(blurred, bw / 2, bh / 2, 3, 3) : null;
            if (blurred == null) {
                small.recycle();
                return;
            }
            if (soft != null) {
                // darken a little: menus and big panels need contrast for white text
                Canvas sc = new Canvas(soft);
                sc.drawColor(0x55000000);
            }
            int[] at = new int[2];
            home.getLocationInWindow(at);
            originX = at[0];
            originY = at[1];
            winW = w;
            winH = h;
            backdrop = blurred;  // old bitmaps are left to the GC: something may still draw them
            heavy = soft;
            // keep the unblurred downscale (quarter screen) for the lens: real edges to bend
            sharp = small;
        } catch (Throwable ignored) {
            // keep the previous backdrop
        }
    }

    /** Redraws every view under {@code v} so glass surfaces pick up a new backdrop. */
    static void invalidateTree(View v) {
        v.invalidate();
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) invalidateTree(g.getChildAt(i));
        }
    }

    /** Full-screen blurred copy of the backdrop for overlays (Control Center, menus). */
    static Drawable fullScreenBlur(android.content.res.Resources res, int dim) {
        Bitmap b = heavy != null ? heavy : backdrop;
        if (b == null) return new android.graphics.drawable.ColorDrawable(dim | 0xE0000000);
        android.graphics.drawable.BitmapDrawable bd = new android.graphics.drawable.BitmapDrawable(res, b);
        bd.setFilterBitmap(true);
        return new android.graphics.drawable.LayerDrawable(new Drawable[]{
                bd, new android.graphics.drawable.ColorDrawable(dim)});
    }
}
