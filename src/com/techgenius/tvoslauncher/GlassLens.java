package com.techgenius.tvoslauncher;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;

import java.lang.reflect.Method;

/**
 * The "lens" part of Liquid Glass, shared by every glass surface.
 *
 * <p>On Android 13+ this drives a {@code RuntimeShader} (AGSL) that samples a <em>sharp</em> copy
 * of the picture behind the pane and bends it near the rim, with soft chromatic fringing and a
 * specular edge — the real iOS 26 refraction. On older versions the same look is approximated with
 * three concentric bands of the sharp backdrop, each magnified more towards the edge; that runs on
 * the plain Canvas pipeline of any device.
 */
final class GlassLens {
    private GlassLens() {
    }

    // ------------------------------------------------------------------ AGSL (API 33+)

    private static Object shader;
    private static Method setInput, setFloat2, setFloat1;
    private static boolean checked;
    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Matrix m = new Matrix();

    /**
     * Draws the glass body through the AGSL lens. Returns {@code false} on old Android or if the
     * shader is unavailable, so callers can use {@link #edge} instead.
     *
     * @param src       sharp backdrop bitmap
     * @param map       bitmap -> local drawable coordinates
     * @param box       pane bounds in local coordinates
     * @param strength  0..1 refraction amount
     */
    static boolean agsl(Canvas c, Bitmap src, Matrix map, RectF box, float radius,
                        float strength, float chromaAmt, float tintMix) {
        strength = Math.min(1.6f, strength);
        if (Build.VERSION.SDK_INT < 33 || src == null || src.isRecycled() || strength <= 0f) return false;
        try {
            ensure();
            if (shader == null || setInput == null) return false;
            float w = box.width();
            float h = box.height();
            if (w < 2f || h < 2f) return false;
            float rad = Math.min(radius, Math.min(w, h) / 2f);
            m.set(map);
            m.postTranslate(-box.left, -box.top);
            BitmapShader bs = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            bs.setLocalMatrix(m);
            setInput.invoke(shader, "bg", bs);
            setFloat2.invoke(shader, "size", new float[]{w, h});
            setFloat1.invoke(shader, "radius", rad);
            setFloat1.invoke(shader, "lens", 1.2f * strength);
            setFloat1.invoke(shader, "chroma", chromaAmt);
            setFloat1.invoke(shader, "tintMix", tintMix);
            paint.setShader((Shader) shader);
            int save = c.save();
            c.translate(box.left, box.top);
            c.drawRoundRect(0, 0, w, h, rad, rad, paint);
            c.restoreToCount(save);
            return true;
        } catch (Throwable t) {
            shader = null;  // permanently fall back in this process
            return false;
        }
    }

    private static void ensure() throws Exception {
        if (shader != null) return;
        if (!checked) {
            checked = true;
            try {
                Class<?> cls = Class.forName("android.graphics.RuntimeShader");
                setInput = cls.getMethod("setInputShader", String.class, Shader.class);
                setFloat2 = cls.getMethod("setFloatUniform", String.class, float[].class);
                setFloat1 = cls.getMethod("setFloatUniform", String.class, float.class);
            } catch (Throwable t) {
                setInput = null;
            }
        }
        if (setInput == null) return;
        Class<?> cls = Class.forName("android.graphics.RuntimeShader");
        shader = cls.getConstructor(String.class).newInstance(AGSL);
    }

    // ------------------------------------------------------------------ raster edge (all versions)

    private static final Paint bandPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint chromaPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final RectF ring = new RectF();
    private static final Path clip = new Path();
    private static BitmapShader cached;
    private static Bitmap cachedFor;
    private static float clipL, clipT, clipR, clipB, clipRad;

    /**
     * Three concentric bands of the sharp backdrop, magnified more towards the rim, plus a red/blue
     * fringe on the outermost one. Cheap enough to run every frame and visible on every Android.
     */
    static void edge(Canvas c, Bitmap src, Matrix map, RectF box, float radius, float density, float strength) {
        strength = Math.min(1.6f, strength);
        if (src == null || src.isRecycled() || strength <= 0f) return;
        float w = box.width(), h = box.height();
        if (w < 3f || h < 3f) return;
        if (src != cachedFor) {
            cached = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            cachedFor = src;
        }
        if (clipL != box.left || clipT != box.top || clipR != box.right || clipB != box.bottom
                || clipRad != radius) {
            clipL = box.left;
            clipT = box.top;
            clipR = box.right;
            clipB = box.bottom;
            clipRad = radius;
            clip.reset();
            clip.addRoundRect(box, radius, radius, Path.Direction.CW);
        }

        float bw = Math.min(30f * density, Math.min(w, h) * 0.17f);
        bw *= Math.min(1.7f, 0.6f + 0.8f * strength);
        float step = bw / 3f;
        int save = c.save();
        c.clipPath(clip);
        bandPaint.setShader(cached);
        bandPaint.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 3; i++) {
            float zoom = 1.09f + (2 - i) * 0.075f * Math.min(1.4f, strength);
            m.set(map);
            m.postScale(zoom, zoom, box.centerX(), box.centerY());
            cached.setLocalMatrix(m);
            float in = step * i + step * 0.5f;
            ring.set(box.left + in, box.top + in, box.right - in, box.bottom - in);
            float rr = Math.max(0f, radius - in);
            bandPaint.setStrokeWidth(step);
            bandPaint.setAlpha((int) Math.min(255, (200 - i * 50) * Math.min(1f, 0.55f + strength)));
            c.drawRoundRect(ring, rr, rr, bandPaint);
            if (i == 0) {
                // chromatic fringe: the bent light splits into a warm and a cool edge
                chromaPaint.setShader(cached);
                chromaPaint.setStyle(Paint.Style.STROKE);
                chromaPaint.setStrokeWidth(step);
                float d = Math.max(0.6f, density * 0.8f);
                m.postTranslate(d, 0);
                cached.setLocalMatrix(m);
                chromaPaint.setColorFilter(new PorterDuffColorFilter(0xFFFF4040, PorterDuff.Mode.MULTIPLY));
                chromaPaint.setAlpha((int) (70 * Math.min(1f, strength)));
                c.drawRoundRect(ring, rr, rr, chromaPaint);
                m.postTranslate(-2f * d, 0);
                cached.setLocalMatrix(m);
                chromaPaint.setColorFilter(new PorterDuffColorFilter(0xFF4080FF, PorterDuff.Mode.MULTIPLY));
                c.drawRoundRect(ring, rr, rr, chromaPaint);
                chromaPaint.setColorFilter(null);
            }
        }
        c.restoreToCount(save);
        bandPaint.setStyle(Paint.Style.FILL);
        bandPaint.setAlpha(255);
        bandPaint.setShader(null);
    }

    // AGSL lens: edge refraction + soft chromatic aberration + rim light. (from Car-Sky, MIT)
    private static final String AGSL = ""
            + "uniform shader bg;\n"
            + "uniform float2 size;\n"
            + "uniform float radius;\n"
            + "uniform float lens;\n"
            + "uniform float chroma;\n"
            + "uniform float tintMix;\n"
            + "half3 tap(float2 p, float2 d, float k) {\n"
            + "  float2 q = p - d * k;\n"
            + "  return half3(bg.eval(q + float2(2,0)).rgb + bg.eval(q - float2(2,0)).rgb +\n"
            + "               bg.eval(q + float2(0,2)).rgb + bg.eval(q - float2(0,2)).rgb) * 0.25;\n"
            + "}\n"
            + "half4 main(float2 p) {\n"
            + "  float2 c = size * 0.5;\n"
            + "  float2 q = abs(p - c) - (c - radius);\n"
            + "  float sd = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;\n"
            + "  float ins = -sd;\n"
            + "  if (ins < -1.0) return half4(0.0);\n"
            + "  float2 sgn = float2(p.x < c.x ? -1.0 : 1.0, p.y < c.y ? -1.0 : 1.0);\n"
            + "  float2 qq = max(q, 0.0);\n"
            + "  float2 n = length(qq) > 0.001 ? normalize(qq) * sgn : (q.x > q.y ? float2(sgn.x,0.0) : float2(0.0,sgn.y));\n"
            + "  float b = min(46.0, min(size.x, size.y) / 2.2);\n"
            + "  float t = clamp(1.0 - ins / b, 0.0, 1.0); t = t * t;\n"
            + "  float2 d = n * (b * 2.6 * lens * t);\n"
            + "  half r = tap(p, d, 1.00).r;\n"
            + "  half g = tap(p, d, 1.0 + 0.16 * chroma).g;\n"
            + "  half bl = tap(p, d, 1.0 + 0.32 * chroma).b;\n"
            + "  half3 col = half3(r,g,bl);\n"
            + "  half l = dot(col, half3(0.299,0.587,0.114));\n"
            + "  col = mix(half3(l), col, 1.18);\n"
            + "  col = mix(col, half3(1.0), half(tintMix));\n"
            + "  float ndl = dot(n, normalize(float2(-0.7,-0.7)));\n"
            + "  float rim = clamp(1.0 - ins / 2.4, 0.0, 1.0);\n"
            + "  float spec = rim * (0.30 + 0.70 * pow(clamp(-ndl,0.0,1.0), 1.5)) * 0.55;\n"
            + "  col += half3(spec);\n"
            + "  float a = clamp(ins + 0.5, 0.0, 1.0);\n"
            + "  return half4(clamp(col,0.0,1.0) * a, a);\n"
            + "}\n";
}
