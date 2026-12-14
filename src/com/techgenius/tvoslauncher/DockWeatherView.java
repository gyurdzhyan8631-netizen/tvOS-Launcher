package com.techgenius.tvoslauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/**
 * Weather that sits on the dock glass.
 *
 * <p>It draws only what the glass itself does: a snow cap with resting flakes, clinging rain
 * beads, and the short splash / shard bursts where precipitation strikes the bar. Nothing is
 * animated falling across the bar face, so the glass never looks slower than the sky above it.
 *
 * <p>The view is a little taller than the dock and is laid over it with a negative top margin, so
 * snow can pile above the glass edge. Touch events are not consumed.
 */
final class DockWeatherView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path snowPath = new Path();
    private final Path clipPath = new Path();
    private final RectF box = new RectF();
    private final Random rnd = new Random(31);

    private int kind = SkyView.CLEAR;
    private boolean animated = true;
    private boolean winter;
    private boolean running;
    private boolean attached;
    /** Only the sky page owns the weather; the widget board shows a clean dock. */
    private boolean pageActive = true;

    private final float unit;
    private final float over;      // how far the view rises above the dock edge
    private final float radius;    // dock corner radius
    private float w, h;

    // --- snow cap (fixed silhouette + gentle accumulation) ---
    private final float[] mound = new float[9];
    private final float[] acc = new float[9];      // accumulated extra height (0..1)
    private final float[] flakeX = new float[16];
    private final float[] flakeY = new float[16];
    private final float[] flakeR = new float[16];
    private final float[] flakeP = new float[16];

    // clinging rain beads
    private static final int BEADS = 7;
    private final float[] bx = new float[BEADS];
    private final float[] by = new float[BEADS];
    private final float[] br = new float[BEADS];

    // rain impacts at the glass edge (short splashes)
    private static final int RAIN_HITS = 10;
    private final float[] rhx = new float[RAIN_HITS];
    private final float[] rhy = new float[RAIN_HITS];
    private final float[] rhv = new float[RAIN_HITS];
    private final float[] rhr = new float[RAIN_HITS];
    private final float[] rhl = new float[RAIN_HITS]; // life 1..0
    private final float[] rhvx = new float[RAIN_HITS];

    // --- hail shards ---
    private static final int SHARDS = 36;
    private final float[] shx = new float[SHARDS];
    private final float[] shy = new float[SHARDS];
    private final float[] shvx = new float[SHARDS];
    private final float[] shvy = new float[SHARDS];
    private final float[] shl = new float[SHARDS]; // life 1..0
    private final float[] shr = new float[SHARDS];

    private float rainTimer;
    private float hailTimer;
    private float snowTimer;

    private long lastMs;
    private float time;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            long now = SystemClock.uptimeMillis();
            float dts = Math.min(0.05f, Math.max(0f, (now - lastMs) / 1000f));
            lastMs = now;
            time += dts;
            step(dts);
            invalidate();
            postOnAnimation(this);
        }
    };

    DockWeatherView(Context c, float unitPx, float overPx, float cornerRadiusPx) {
        super(c);
        unit = Math.max(0.6f, unitPx);
        over = Math.max(1f, overPx);
        radius = Math.max(0f, cornerRadiusPx);
        setClickable(false);
        setFocusable(false);
        setLongClickable(false);
        p.setDither(true);
        seedSnow();
        buildBeads();
        seedShardsDead();
    }

    /** Called by the home whenever the sky kind, the season or the animation preference changes. */
    void setKind(int k, boolean anim, boolean winterSeason) {
        boolean changed = k != kind || winterSeason != winter;
        boolean wetChanged = isWet(k) != isWet(kind);
        kind = k;
        animated = anim;
        winter = winterSeason;
        if (changed) {
            rainTimer = 0f;
            hailTimer = 0f;
            snowTimer = 0f;
        }
        if (wetChanged) seedShardsDead();
        updateRunning();
        invalidate();
    }

    private static boolean isWet(int k) {
        return k == SkyView.RAIN || k == SkyView.STORM || k == SkyView.HAIL;
    }

    /** Snow falls: the glass carries a soft cap of snow. Driven by the live weather, not the season. */
    private boolean isSnowy() {
        return kind == SkyView.SNOW;
    }

    private void updateRunning() {
        boolean want = attached && pageActive && animated && (isSnowy() || isWet(kind));
        if (want && !running) {
            running = true;
            lastMs = SystemClock.uptimeMillis();
            postOnAnimation(tick);
        } else if (!want) {
            running = false;
        }
    }

    /** Hides the dock weather as soon as the sky page is swiped away. */
    void setPageActive(boolean active) {
        if (pageActive == active) return;
        pageActive = active;
        animate().cancel();
        animate().alpha(active ? 1f : 0f).setDuration(active ? 200 : 150).start();
        updateRunning();
        if (!active) invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        updateRunning();
    }

    @Override protected void onDetachedFromWindow() {
        attached = false;
        running = false;
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override protected void onSizeChanged(int nw, int nh, int ow, int oh) {
        super.onSizeChanged(nw, nh, ow, oh);
        w = nw;
        h = nh;
        buildClip();
        buildBeads();
    }

    private void buildClip() {
        clipPath.reset();
        box.set(0, over, w, h);
        clipPath.addRoundRect(box, radius, radius, Path.Direction.CW);
    }

    private void seedSnow() {
        for (int i = 0; i < mound.length; i++) {
            mound[i] = rnd.nextFloat();
            acc[i] = 0.12f + rnd.nextFloat() * 0.18f;
        }
        for (int i = 0; i < flakeX.length; i++) {
            flakeX[i] = 0.06f + 0.88f * rnd.nextFloat();
            flakeY[i] = 0.25f + 0.75f * rnd.nextFloat();
            flakeR[i] = 0.6f + 1.7f * rnd.nextFloat();
            flakeP[i] = rnd.nextFloat() * 6.28f;
        }
    }

    private void buildBeads() {
        for (int i = 0; i < BEADS; i++) {
            bx[i] = 0.10f + 0.80f * ((i * 0.137f + 0.071f) % 1f);
            by[i] = 0.08f + 0.84f * ((i * 0.291f + 0.173f) % 1f);
            br[i] = 0.6f + 1.3f * ((i * 0.53f + 0.21f) % 1f);
        }
    }

    private void seedShardsDead() {
        for (int i = 0; i < SHARDS; i++) shl[i] = 0f;
        for (int i = 0; i < RAIN_HITS; i++) rhl[i] = 0f;
    }

    private void spawnHailBurst(float x, float y, float power) {
        int count = 4 + rnd.nextInt(3);
        for (int n = 0; n < count; n++) {
            int i = shardSlot();
            shx[i] = x + (rnd.nextFloat() - 0.5f) * unit * 2f;
            shy[i] = y - rnd.nextFloat() * unit * 2f;
            float ang = (float) (-Math.PI * (0.15f + 0.7f * rnd.nextFloat()));
            float sp = unit * (18f + 36f * rnd.nextFloat()) * (0.7f + 0.4f * power);
            shvx[i] = (float) Math.cos(ang) * sp * (rnd.nextBoolean() ? 1f : -1f);
            shvy[i] = (float) Math.sin(ang) * sp - unit * (8f + 14f * rnd.nextFloat());
            shl[i] = 1f;
            shr[i] = unit * (0.8f + 1.5f * rnd.nextFloat());
        }
    }

    private int shardSlot() {
        int best = 0;
        float bestLife = shl[0];
        for (int i = 1; i < SHARDS; i++) {
            if (shl[i] <= 0f) return i;
            if (shl[i] < bestLife) { bestLife = shl[i]; best = i; }
        }
        return best;
    }

    private void spawnRainSplash(float x) {
        int count = 2 + rnd.nextInt(2);
        for (int n = 0; n < count; n++) {
            int i = -1;
            for (int j = 0; j < RAIN_HITS; j++) { if (rhl[j] <= 0f) { i = j; break; } }
            if (i < 0) i = rnd.nextInt(RAIN_HITS);
            rhx[i] = x + (rnd.nextFloat() - 0.5f) * unit * 3f;
            rhy[i] = over + unit * (0.4f + rnd.nextFloat() * 1.4f);
            rhr[i] = unit * (0.7f + 1.1f * rnd.nextFloat());
            rhvx[i] = (rnd.nextFloat() - 0.5f) * unit * (16f + 22f * rnd.nextFloat());
            rhv[i] = -unit * (20f + 30f * rnd.nextFloat());
            rhl[i] = 1f;
        }
    }

    private void step(float dts) {
        if (isSnowy()) stepSnow(dts); else snowTimer = 0f;
        if (isWet(kind)) {
            stepRain(dts);
            if (kind == SkyView.HAIL) stepHail(dts);
            else { hailTimer = 0f; stepShardsOnly(dts); }
            stepSplashes(dts);
        } else {
            rainTimer = 0f;
            stepShardsOnly(dts);
            stepSplashes(dts);
        }
    }

    /** Snow settles a little at a time; no flake is drawn crossing the glass. */
    private void stepSnow(float dts) {
        if (w <= 0f) return;
        snowTimer -= dts;
        if (snowTimer <= 0f) {
            snowTimer = 0.10f + rnd.nextFloat() * 0.12f;
            int mi = rnd.nextInt(acc.length);
            acc[mi] = Math.min(0.55f, acc[mi] + 0.008f);
            if (mi > 0) acc[mi - 1] = Math.min(0.55f, acc[mi - 1] + 0.003f);
            if (mi < acc.length - 1) acc[mi + 1] = Math.min(0.55f, acc[mi + 1] + 0.003f);
        }
        for (int i = 0; i < acc.length; i++) {
            if (acc[i] > 0.18f) acc[i] -= dts * 0.006f;
        }
    }

    private void stepRain(float dts) {
        if (w <= 0f) return;
        rainTimer -= dts;
        if (rainTimer > 0f) return;
        int period = kind == SkyView.STORM ? 45 : (kind == SkyView.HAIL ? 90 : 70);
        rainTimer = (period + rnd.nextInt(period / 2 + 1)) / 1000f;
        float left = radius * 0.30f;
        float right = w - radius * 0.30f;
        spawnRainSplash(left + Math.max(1f, right - left) * rnd.nextFloat());
    }

    private void stepHail(float dts) {
        if (w <= 0f) return;
        hailTimer -= dts;
        if (hailTimer <= 0f) {
            hailTimer = 0.20f + rnd.nextFloat() * 0.22f;
            float left = radius * 0.28f;
            float right = w - radius * 0.28f;
            float x = left + Math.max(1f, right - left) * rnd.nextFloat();
            spawnHailBurst(x, over + unit * 1.6f, 0.7f + rnd.nextFloat() * 0.7f);
        }
        stepShardsOnly(dts);
    }

    private void stepShardsOnly(float dts) {
        float gravity = (h - over) * 0.55f;
        for (int i = 0; i < SHARDS; i++) {
            if (shl[i] <= 0f) continue;
            shvy[i] += gravity * dts;
            shx[i] += shvx[i] * dts;
            shy[i] += shvy[i] * dts;
            shl[i] -= dts * 1.8f;
            if (shy[i] > over + (h - over) * 0.35f) shl[i] -= dts * 2.2f;
        }
    }

    private void stepSplashes(float dts) {
        float gravity = (h - over) * 0.85f;
        for (int i = 0; i < RAIN_HITS; i++) {
            if (rhl[i] <= 0f) continue;
            rhv[i] += gravity * dts;
            rhx[i] += rhvx[i] * dts;
            rhy[i] += rhv[i] * dts;
            rhl[i] -= dts * 2.6f;
            if (rhy[i] > over + unit * 9f) rhl[i] -= dts * 2.4f;
        }
    }

    @Override protected void onDraw(Canvas c) {
        if (w <= 0f || h <= 0f) return;
        if (isSnowy()) drawSnow(c);
        else if (isWet(kind)) drawRain(c);
        drawSplashes(c);
        drawShards(c);
    }

    // ------------------------------------------------------------------ snow

    private void drawSnow(Canvas c) {
        float left = radius * 0.42f;
        float right = w - radius * 0.42f;
        if (right <= left) return;
        float base = unit * 8.5f;
        int n = mound.length - 2;
        float step = (right - left) / n;

        snowPath.reset();
        float bottom = over + base * 0.42f;
        snowPath.moveTo(left, bottom);
        snowPath.lineTo(right, bottom);
        snowPath.lineTo(right, over + base * 0.06f);
        for (int i = n - 1; i >= 0; i--) {
            float x1 = left + step * (i + 1);
            float xm = left + step * (i + 0.5f);
            float m = Math.min(1.4f, mound[i % mound.length] + acc[i % acc.length]);
            float tall = base * (0.75f + 0.85f * m);
            snowPath.cubicTo(x1 - step * 0.22f, over - tall * 0.18f,
                    xm + step * 0.22f, over - tall,
                    xm, over - tall * 0.82f);
            snowPath.cubicTo(xm - step * 0.22f, over - tall,
                    left + step * i + step * 0.22f, over - tall * 0.18f,
                    left + step * i, over + base * 0.06f);
        }
        snowPath.close();

        // shadow
        c.save();
        c.translate(0, unit * 1.8f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x330A1626);
        c.drawPath(snowPath, p);
        c.restore();

        p.setColor(0xF2F6FBFF);
        c.drawPath(snowPath, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, unit * 0.8f));
        p.setColor(0x99FFFFFF);
        c.drawPath(snowPath, p);

        // resting flakes
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < flakeX.length; i++) {
            float fx = left + (right - left) * flakeX[i];
            float fy = over + base * 0.42f + (h - over - base * 0.42f) * flakeY[i] * 0.30f;
            float r = unit * (0.7f + flakeR[i] * 0.55f);
            int a = 140 + Math.round(80 * (0.5f + 0.5f * (float) Math.sin(time * 1.6f + flakeP[i])));
            p.setColor((Math.min(255, a) << 24) | 0xEAF5FF);
            c.drawCircle(fx, fy, r, p);
        }

        // soft highlight on cap top
        for (int i = 0; i < 5; i++) {
            float fx = left + (right - left) * (0.12f + 0.19f * i);
            float fy = over - unit * (1.4f + 1.8f * (i % 3));
            float r = unit * 0.9f;
            float tw = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(time * 2.2f + i * 1.7f));
            p.setColor(((int) (180 * tw) << 24) | 0xFFFFFF);
            c.drawCircle(fx, fy, r, p);
        }
    }

    // ------------------------------------------------------------------ rain

    private void drawRain(Canvas c) {
        c.save();
        if (clipPath.isEmpty()) buildClip();
        c.clipPath(clipPath);

        // water film at the glass edge
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x14CFEAFF);
        c.drawRect(0, over, w, over + unit * 7f, p);

        // clinging beads
        for (int i = 0; i < BEADS; i++) {
            float x = bx[i] * w;
            float y = over + (h - over) * by[i];
            float r = unit * br[i];
            bead(c, x, y, r, 0.55f);
        }
        c.restore();
    }

    private void bead(Canvas c, float x, float y, float r, float alpha) {
        p.setStyle(Paint.Style.FILL);
        p.setColor((Math.round(72 * alpha) << 24) | 0xD8F0FF);
        box.set(x - r, y - r * 1.15f, x + r, y + r * 0.9f);
        c.drawOval(box, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.6f, unit * 0.45f));
        p.setColor((Math.round(64 * alpha) << 24) | 0xFFFFFF);
        c.drawOval(box, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor((Math.round(190 * alpha) << 24) | 0xFFFFFF);
        c.drawCircle(x - r * 0.28f, y - r * 0.42f, Math.max(0.5f, r * 0.24f), p);
    }

    // ------------------------------------------------------------------ impacts

    private void drawShards(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < SHARDS; i++) {
            float life = shl[i];
            if (life <= 0f) continue;
            float a = Math.max(0f, Math.min(1f, life));
            p.setColor(((int) (220 * a) << 24) | 0xEAF6FF);
            c.drawCircle(shx[i], shy[i], shr[i] * (0.7f + 0.3f * a), p);
            // tiny streak
            p.setColor(((int) (120 * a) << 24) | 0xFFFFFF);
            c.drawLine(shx[i], shy[i], shx[i] - shvx[i] * 0.012f, shy[i] - shvy[i] * 0.012f, p);
        }
    }

    private void drawSplashes(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < RAIN_HITS; i++) {
            float life = rhl[i];
            if (life <= 0f) continue;
            float a = Math.max(0f, Math.min(1f, life));
            // droplet
            p.setColor(((int) (170 * a) << 24) | 0xD8F1FF);
            c.drawCircle(rhx[i], rhy[i], rhr[i], p);
            p.setColor(((int) (210 * a) << 24) | 0xFFFFFF);
            c.drawCircle(rhx[i] - rhr[i] * 0.25f, rhy[i] - rhr[i] * 0.25f, Math.max(0.4f, rhr[i] * 0.28f), p);
            // small ring on impact near the surface
            if (a > 0.55f) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(0.6f, unit * 0.45f));
                p.setColor(((int) (90 * (a - 0.55f) / 0.45f) << 24) | 0xCFEAFF);
                float ring = rhr[i] * (2.2f + (1f - a) * 3.2f);
                c.drawOval(rhx[i] - ring, over + unit * 0.2f - ring * 0.25f,
                        rhx[i] + ring, over + unit * 0.2f + ring * 0.25f, p);
                p.setStyle(Paint.Style.FILL);
            }
        }
    }
}
