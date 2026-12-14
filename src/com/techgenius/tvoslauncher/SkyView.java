package com.techgenius.tvoslauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.Calendar;
import java.util.Random;

/**
 * "Живое небо": the first TIGGO 9 home page. A sky that follows the real sun (or the chosen
 * Day / Dawn / Night theme): gradient, sun with glow and horizon fire, moon with its phase and
 * craters, twinkling stars, the Milky Way, occasional shooting stars, layered clouds that drift
 * with the wind, rain, snow, hail that bounces off the ground, branching lightning, a rainbow,
 * three mountain ridges with snow caps, a line of fluffy trees that sway in the gusts and wear
 * snow in winter, leaves tumbling across the sky when the wind blows, birds that fly and perch on
 * the trees, a small cabin with chimney smoke and a lit window on the right ridge, fireflies and
 * city lights by night, and a calm water line at the bottom.
 * Animation runs at about 25-30 fps only while the page is on screen.
 */
final class SkyView extends View {
    /** Weather kinds the sky can show. */
    static final int CLEAR = 0, CLOUDS = 1, OVERCAST = 2, FOG = 3, RAIN = 4, SNOW = 5, STORM = 6,
            HAIL = 7, WIND = 8;

    /** Motion levels: calm, normal, lively. */
    static final int MOTION_CALM = 0, MOTION_NORMAL = 1, MOTION_LIVELY = 2;

    /** Seasons: the scene changes its trees, leaves and flowers with the calendar or a choice. */
    static final int SEASON_AUTO = -1, SEASON_WINTER = 0, SEASON_SPRING = 1, SEASON_SUMMER = 2,
            SEASON_AUTUMN = 3;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint star = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint drop = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spark = new Paint(Paint.ANTI_ALIAS_FLAG);

    {
        // bitmaps (moon, clouds, drops) are scaled every frame; smooth filtering is what
        // keeps the moon from looking like a pixelated disc on high-density screens
        paint.setFilterBitmap(true);
        paint.setDither(true);
        drop.setFilterBitmap(true);
        drop.setDither(true);
    }
    private final Path[] ridges = new Path[3];
    private final Path[] crests = new Path[3];
    private final float[][] ridgeY = new float[3][];
    private final float[] ridgeTop = new float[3];
    private final float[] ridgeAmp = new float[3];
    private final LinearGradient[] ridgeShaders = new LinearGradient[3];
    private final Shader[] snowShaders = new Shader[3];
    private int ridgeSig, snowSig;

    // the great rock massif that enters from the left behind the three hills
    private Path greatMountain, greatCliff, greatSnow;
    private float[] greatCrestX = new float[0];
    private float[] greatCrestY = new float[0];
    private Path[] greatRock = new Path[0];
    private Shader greatShader, greatCliffShader, greatSnowShader;
    private int greatSig;
    private float greatPeakX, greatPeakY;
    private final Path tmpPath = new Path();
    private final RectF rainbowRect = new RectF();
    private final RectF moonRect = new RectF();
    private final RectF termRect = new RectF();
    private final Path moonClip = new Path();
    private final Matrix dropMatrix = new Matrix();
    private final Random rnd = new Random(9);

    // stars and the Milky Way
    private float[] starXY = new float[0];
    private float[] starPhase = new float[0];
    private float[] mwXY = new float[0];

    // life in the scene
    private float[] flyXY = new float[0];
    private float[] flyPhase = new float[0];
    private float[] cityXY = new float[0];
    private float[] splashXY = new float[0];

    // precipitation
    private float[] px = new float[0];
    private float[] py = new float[0];
    private float[] pv = new float[0];
    private float[] pointBuf = new float[0];

    // hail: pellets fall fast, bounce off the shore and leave a tiny ring
    private float[] hailX = new float[0];
    private float[] hailY = new float[0];
    private float[] hailVX = new float[0];
    private float[] hailVY = new float[0];
    private float[] hailR = new float[0];
    private float[] hailZ = new float[0];
    private float[] hailAge = new float[0];
    private int[] hailHits = new int[0];
    private float groundY;

    // wind-blown leaves
    private float[] leafX = new float[0];
    private float[] leafY = new float[0];
    private float[] leafDX = new float[0];
    private float[] leafPhase = new float[0];
    private float[] leafSpin = new float[0];
    private float[] leafRot = new float[0];
    private float[] leafSize = new float[0];
    private int[] leafArt = new int[0];
    private Bitmap[] leafSprite = new Bitmap[0];
    private final Matrix leafMatrix = new Matrix();

    // trees on the shore: oak, birch, poplar, maple, spruce, fir and umbrella pine
    private static final int TREE_ARTS = 7;
    private Bitmap[] treeSprite = new Bitmap[0];
    private Bitmap[] treeSpriteSnow = new Bitmap[0];
    private float[] treeX = new float[0];
    private float[] treeY = new float[0];
    private float[] treeS = new float[0];
    private float[] treePhase = new float[0];
    private float[] treeA = new float[0];
    private int[] treeArt = new int[0];
    private final Matrix treeMatrix = new Matrix();
    private android.graphics.ColorFilter flashTint;
    private final android.graphics.ColorFilter[] seasonTints = new android.graphics.ColorFilter[4 * 5 * 16];
    private int seasonPref = SEASON_AUTO;
    private int season = SEASON_SUMMER;
    private long lastSeasonCheck;

    // the whole picture is raised above the dock: the area beneath it is calm deep water
    private float sceneLift;
    private int sceneLiftRequest;
    // absolute top of the dock bar: precipitation lands right on it instead of on the water above
    private int dockTopPx;

    // low bushes and undergrowth between the far tree line and the tall shore row
    private static final int SHRUB_ARTS = 3;
    private Bitmap[] shrubSprite = new Bitmap[0];
    private Bitmap[] shrubSpriteSnow = new Bitmap[0];
    private float[] shrubX = new float[0];
    private float[] shrubY = new float[0];
    private float[] shrubS = new float[0];
    private float[] shrubA = new float[0];
    private float[] shrubPhase = new float[0];
    private int[] shrubArt = new int[0];
    private final Matrix shrubMatrix = new Matrix();

    // spring tulips on the bank and summer grass tufts along the shore
    private float[] tulipX = new float[0];
    private float[] tulipY = new float[0];
    private float[] tulipS = new float[0];
    private float[] tulipPhase = new float[0];
    private int[] tulipColor = new int[0];

    // a tiny cabin on the right ridge: chimney smoke and a window that lights up at night
    private Bitmap smokeSprite;
    private final Matrix smokeMatrix = new Matrix();
    private float cabinX, cabinBaseY, cabinS;
    // the front roofline in scene coordinates, so far rain can visibly strike it
    private float cabinRoofLeft, cabinRoofRight, cabinRoofTop, cabinRoofEaveY;
    private Shader cabinGlow;
    private int cabinSig;

    // the brown earth bank between the tree line and the dock
    private Shader bankShader;
    private int bankSig;
    private int bankRim;
    private final Path bankPath = new Path();

    // clouds
    private float[] cloudX = new float[0];
    private float[] cloudY = new float[0];
    private float[] cloudS = new float[0];
    private float[] cloudV = new float[0];
    private int[] cloudL = new int[0];
    private Bitmap cloudSprite;
    private Bitmap moonSprite;
    private Bitmap dropSprite;
    private Bitmap shadowSprite;

    private int kind = CLEAR;
    /** -1 auto, otherwise a forced weather kind for the test panel. */
    private int testKind = -1;
    private int lastCode;
    private boolean lastKnown;
    /** -1 follows the real sun, otherwise {@link TiggoTheme#THEME_DAY}, DAWN or NIGHT. */
    private int forced = -1;
    private boolean animate = true;
    private boolean running;
    private int motion = MOTION_NORMAL;
    private int wind = 8;
    private int temp = 15;
    private boolean forceShoot;
    private float shootVis = 1f;
    private boolean forceFlash;
    private long lastFrame;
    private long lastSky;
    private float flash;
    private long nextFlash;
    private long boltAt = -100000;
    private Path bolt;
    private Path boltBranch;
    private Shader boltGlow;
    private float boltGroundX, boltGroundY;

    // computed sky state
    private float dayness;   // 0 night .. 1 full day
    private float warmth;    // 0 .. 1 sunrise / sunset glow
    private float sunX, sunY, moonX, moonY;
    private boolean sunUp;
    private double moonPhase;  // 0 new .. 0.5 full .. 1 new
    private int top, mid, bottom;
    private float bodyR;
    private float horizonY;
    private LinearGradient skyShader;
    private int shaderFor;
    private Shader bodyGlow, haze, shade, sunHaze, lakeShader, fogShader, milkyShader;
    private float lakeTop = -1f;
    private android.graphics.ColorFilter cloudTint;
    private android.graphics.ColorFilter smokeTint;
    private final RectF dst = new RectF();

    // shooting stars
    private long nextShoot;
    private long shootStart = -1;
    private float shootX, shootY, shootDX, shootDY;
    private long shootDur = 800;

    // birds
    private long nextBirds;
    private long birdsStart = -1;
    private float birdsY;
    private int birdsN;
    private boolean birdsRight = true;
    private float birdsSlope;
    private long birdsDur = 7000;
    // a few birds rest on the crowns and now and then fly off / land
    private int[] perchTree = new int[0];
    private float[] perchPX = new float[0];
    private float[] perchPY = new float[0];
    private float[] perchPhase = new float[0];
    private final Path birdPath = new Path();
    private final RectF birdRect = new RectF();
    private final float[] tmpPt = new float[2];

    SkyView(Context c) {
        super(c);
        drop.setStrokeCap(Paint.Cap.ROUND);
        star.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStyle(Paint.Style.STROKE);
    }

    // ------------------------------------------------------------------ public

    /** The weather currently painted by the sky, so overlays (the dock) can match it. */
    int weatherKind() {
        return kind;
    }

    /** The season actually shown now (AUTO already resolved), so the dock can keep snow in winter. */
    int seasonKind() {
        return season;
    }

    /** Sets the sky from an Open-Meteo / WMO weather code. */
    void setWeatherCode(int code, boolean known) {
        lastCode = code;
        lastKnown = known;
        if (testKind >= 0) {
            applyKind(testKind);
            return;
        }
        int k;
        if (!known) k = CLOUDS;
        else if (code >= 96) k = HAIL;
        else if (code >= 95) k = STORM;
        else if ((code >= 71 && code <= 77) || code == 85 || code == 86) k = SNOW;
        else if (code >= 51) k = RAIN;
        else if (code >= 45) k = FOG;
        else if (code == 3) k = OVERCAST;
        else if (code >= 1) k = CLOUDS;
        else k = CLEAR;
        applyKind(k);
    }

    /**
     * Test panel override: -1 shows the real weather again, 0..8 forces one of the
     * {@link #CLEAR} .. {@link #WIND} kinds regardless of the forecast.
     */
    void setTestWeather(int k) {
        int t = k >= CLEAR && k <= WIND ? k : -1;
        if (t == testKind) return;
        testKind = t;
        if (t >= 0) {
            applyKind(t);
        } else {
            lastSky = 0;
            setWeatherCode(lastCode, lastKnown);
        }
    }

    private void applyKind(int k) {
        if (k == kind) return;
        kind = k;
        seedParticles();
        seedClouds();
        bodyGlow = null;
        lastSky = 0;
        bolt = null;
        nextFlash = 0;
        invalidate();
    }

    /** Test panel: a meteor right now, even during the day. */
    void meteorNow() {
        forceShoot = true;
        shootStart = -1;
        nextShoot = 1;
        invalidate();
    }

    /** Test panel: a lightning strike right now, even without a thunderstorm. */
    void lightningNow() {
        forceFlash = true;
        nextFlash = 0;
        invalidate();
    }

    /** Wind (km/h) drives the clouds and the slant of the rain; temperature allows snow caps. */
    void setWeatherDetails(int windKmh, int tempC) {
        int w = Math.max(0, Math.min(200, windKmh));
        int t = Math.max(-60, Math.min(60, tempC));
        if (w != wind || t != temp) {
            wind = w;
            temp = t;
            snowSig = 0;
            invalidate();
        }
    }

    void setForcedTheme(int theme) {
        int f = theme == TiggoTheme.THEME_DAY || theme == TiggoTheme.THEME_DAWN || theme == TiggoTheme.THEME_NIGHT
                ? theme : -1;
        if (f != forced) {
            forced = f;
            lastSky = 0;
            invalidate();
        }
    }

    void setAnimated(boolean on) {
        animate = on;
        if (!on) running = false;
        invalidate();
    }

    /** Seasons: AUTO follows the month, otherwise the chosen one is shown all year. */
    void setSeason(int pref) {
        seasonPref = (pref >= SEASON_WINTER && pref <= SEASON_AUTUMN) ? pref : SEASON_AUTO;
        updateSeason(false);
    }

    /** Raises the whole landscape above the dock, so the bottom bar never hides the view. */
    void setSceneLift(int px) {
        sceneLiftRequest = Math.max(0, px);
        applySceneLift();
    }

    /** The dock bar's top edge in pixels: snow, hail and rain land on the bar, not behind it. */
    void setDockTop(int px) {
        int v = Math.max(0, px);
        if (v != dockTopPx) {
            dockTopPx = v;
            invalidate();
        }
    }

    /** The line precipitation stops at, right at the top edge of the dock when it is known. */
    private float precipFloor(int h) {
        if (dockTopPx > 0) return dockTopPx;
        return Math.max(h * 0.45f, (groundY > 0 ? groundY : h * 0.875f) - sceneLift);
    }

    private void applySceneLift() {
        int h = getHeight();
        if (h <= 0) return;
        float v = Math.min(h * 0.5f, sceneLiftRequest);
        if (Math.abs(v - sceneLift) > 0.5f) {
            sceneLift = v;
            lakeShader = null;
            invalidate();
        }
    }

    private void updateSeason(boolean force) {
        int s;
        if (seasonPref != SEASON_AUTO) {
            s = seasonPref;
        } else {
            int month = Calendar.getInstance().get(Calendar.MONTH);  // 0 = January
            s = (month == 11 || month <= 1) ? SEASON_WINTER
                    : (month <= 4 ? SEASON_SPRING : (month <= 7 ? SEASON_SUMMER : SEASON_AUTUMN));
        }
        if (s != season || force) {
            season = s;
            seedLeaves();
            invalidate();
        }
    }

    /** 0 calm, 1 normal, 2 lively: speed, particles and how much life the scene shows. */
    void setMotion(int level) {
        int m = Math.max(MOTION_CALM, Math.min(MOTION_LIVELY, level));
        if (m == motion) return;
        motion = m;
        seedParticles();
        seedClouds();
        invalidate();
    }

    /** Called by the home: true while this page is visible and the home is in front. */
    void setRunning(boolean on) {
        boolean r = on && animate;
        if (r == running) return;
        running = r;
        lastFrame = 0;
        if (r) postInvalidateOnAnimation();
    }

    /** 0 night .. 1 day: the home uses it to pick text shadows. */
    float dayness() {
        return dayness;
    }

    // ------------------------------------------------------------------ geometry

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        buildRidges(w, h);
        seedScene(w, h);
        seedParticles();
        seedClouds();
        cloudSprite = makeCloud(Math.max(64, Math.round(h * 0.42f)));
        if (moonSprite == null) moonSprite = makeMoon(768);
        if (dropSprite == null) dropSprite = makeDrop();
        if (shadowSprite == null) shadowSprite = makeShadow(192, 96);
        if (leafSprite.length == 0) {
            leafSprite = new Bitmap[]{
                    makeLeaf(64, 0xFFC9852F), makeLeaf(64, 0xFFE0A93C),
                    makeLeaf(64, 0xFF8FA83B), makeLeaf(64, 0xFFB4572C)};
        }
        if (treeSprite.length == 0) {
            // resolution follows the screen: 1080p gets sharp sprites, 4K gets more pixels
            int treePx = Math.max(384, Math.min(640, Math.round(h * 0.36f)));
            int pinePx = Math.max(512, Math.min(768, Math.round(h * 0.46f)));
            treeSprite = new Bitmap[TREE_ARTS];
            treeSpriteSnow = new Bitmap[TREE_ARTS];
            // broadleaf species: oak, birch, poplar, maple
            for (int i = 0; i < 4; i++) {
                treeSprite[i] = makeTree(treePx, i, false);
                treeSpriteSnow[i] = makeTree(treePx, i, true);
            }
            // conifers: spruce, fir and a tall umbrella pine
            for (int i = 4; i < TREE_ARTS; i++) {
                treeSprite[i] = makePine(pinePx, i, false);
                treeSpriteSnow[i] = makePine(pinePx, i, true);
            }
        }
        if (shrubSprite.length == 0) {
            int shrubPx = Math.max(128, Math.min(240, Math.round(h * 0.12f)));
            shrubSprite = new Bitmap[SHRUB_ARTS];
            shrubSpriteSnow = new Bitmap[SHRUB_ARTS];
            for (int i = 0; i < SHRUB_ARTS; i++) {
                shrubSprite[i] = makeShrub(shrubPx, i, false);
                shrubSpriteSnow[i] = makeShrub(shrubPx, i, true);
            }
        }
        if (smokeSprite == null) smokeSprite = makePuff(64);
        if (flashTint == null) {
            flashTint = new android.graphics.PorterDuffColorFilter(0xFFDCE9FF,
                    android.graphics.PorterDuff.Mode.SRC_ATOP);
        }
        groundY = h * 0.875f;
        if (seasonPref == SEASON_AUTO) {
            int month = Calendar.getInstance().get(Calendar.MONTH);
            season = (month == 11 || month <= 1) ? SEASON_WINTER
                    : (month <= 4 ? SEASON_SPRING : (month <= 7 ? SEASON_SUMMER : SEASON_AUTUMN));
        }
        seedLeaves();
        seedHail();
        seedTrees(w, h);
        seedShrubs(w, h);
        seedTulips(w, h);
        seedPerches(w, h);
        seedCabin(w, h);
        skyShader = null;
        bodyGlow = null;
        milkyShader = null;
        fogShader = null;
        snowSig = 0;
        ridgeSig = 0;
        lakeShader = null;
        applySceneLift();
    }

    private void buildRidges(int w, int h) {
        // a little taller than before: the three ridges now reach further into the sky
        float[][] spec = {{0.665f, 0.118f, 5}, {0.742f, 0.090f, 7}, {0.828f, 0.074f, 9}};
        for (int i = 0; i < 3; i++) {
            float base = h * spec[i][0];
            float amp = h * spec[i][1];
            int peaks = (int) spec[i][2];
            float[] ys = ridgeLine(base, amp, 17 + i * 41, peaks);
            ridgeY[i] = ys;
            int n = ys.length - 1;
            Path crest = new Path();
            crest.moveTo(0, ys[0]);
            for (int k = 0; k < n; k++) {
                float x0 = w * k / (float) n;
                float x1 = w * (k + 1) / (float) n;
                float y0 = ys[k], y1 = ys[k + 1];
                float ym = k > 0 ? ys[k - 1] : y0;
                float yp = k + 2 <= n ? ys[k + 2] : y1;
                float dx = (x1 - x0) / 3f;
                crest.cubicTo(x0 + dx, y0 + (y1 - ym) / 6f,
                        x1 - dx, y1 - (yp - y0) / 6f, x1, y1);
            }
            Path p = new Path(crest);
            p.lineTo(w, h);
            p.lineTo(0, h);
            p.close();
            ridges[i] = p;
            crests[i] = crest;
            float top = base;
            for (float y : ys) if (y < top) top = y;
            ridgeTop[i] = top;
            ridgeAmp[i] = amp;
        }
        ridgeSig = 0;
        snowSig = 0;
    }

    /**
     * A dramatic rock massif on the left: it enters from beyond the screen edge, rises to a sharp
     * snow-capped summit and drops through a striated cliff before disappearing behind the hills.
     * The geometry is built once; only the palette shaders are refreshed when the light changes.
     */
    private void buildGreatMountain(int w, int h) {
        greatPeakX = w * 0.115f;
        greatPeakY = h * 0.223f;
        // the crest polyline is kept as arrays: the far precipitation uses it to land on the massif
        float[][] crestPts = {
                {-0.030f, 0.305f}, {0.020f, 0.340f}, {0.055f, 0.305f}, {0.078f, 0.305f},
                {0.108f, 0.228f}, {0.128f, 0.238f}, {0.158f, 0.288f}, {0.186f, 0.270f},
                {0.214f, 0.335f}, {0.252f, 0.352f}, {0.286f, 0.397f}, {0.336f, 0.438f},
                {0.392f, 0.492f}, {0.456f, 0.548f}, {0.528f, 0.615f}, {0.610f, 0.690f},
                {0.690f, 0.760f}, {0.720f, 1.000f}};
        greatCrestX = new float[crestPts.length];
        greatCrestY = new float[crestPts.length];
        Path m = new Path();
        for (int i = 0; i < crestPts.length; i++) {
            greatCrestX[i] = w * crestPts[i][0];
            greatCrestY[i] = h * crestPts[i][1];
            if (i == 0) m.moveTo(greatCrestX[i], greatCrestY[i]);
            else m.lineTo(greatCrestX[i], greatCrestY[i]);
        }
        m.lineTo(-w * 0.03f, h);
        m.close();
        greatMountain = m;

        // the snow cap follows the crest and then melts in a soft, ragged line
        Path s = new Path();
        s.moveTo(-w * 0.03f, h * 0.305f);
        s.lineTo(w * 0.020f, h * 0.340f);
        s.lineTo(w * 0.055f, h * 0.305f);
        s.lineTo(w * 0.078f, h * 0.305f);
        s.lineTo(w * 0.108f, h * 0.228f);
        s.lineTo(w * 0.128f, h * 0.238f);
        s.lineTo(w * 0.158f, h * 0.288f);
        s.lineTo(w * 0.186f, h * 0.270f);
        s.lineTo(w * 0.214f, h * 0.335f);
        s.lineTo(w * 0.252f, h * 0.352f);
        s.lineTo(w * 0.288f, h * 0.397f);
        s.cubicTo(w * 0.262f, h * 0.414f, w * 0.238f, h * 0.392f, w * 0.214f, h * 0.412f);
        s.cubicTo(w * 0.188f, h * 0.382f, w * 0.166f, h * 0.366f, w * 0.146f, h * 0.398f);
        s.cubicTo(w * 0.122f, h * 0.366f, w * 0.096f, h * 0.386f, w * 0.078f, h * 0.352f);
        s.cubicTo(w * 0.048f, h * 0.362f, w * 0.020f, h * 0.352f, -w * 0.03f, h * 0.352f);
        s.close();
        greatSnow = s;

        // the shadowed cliff face under the summit, split by near-vertical cracks
        Path c = new Path();
        c.moveTo(w * 0.010f, h * 0.352f);
        c.lineTo(w * 0.078f, h * 0.305f);
        c.lineTo(w * 0.108f, h * 0.228f);
        c.lineTo(w * 0.128f, h * 0.238f);
        c.lineTo(w * 0.158f, h * 0.288f);
        c.lineTo(w * 0.178f, h * 0.390f);
        c.lineTo(w * 0.160f, h * 0.505f);
        c.lineTo(w * 0.126f, h * 0.590f);
        c.lineTo(w * 0.086f, h * 0.558f);
        c.lineTo(w * 0.052f, h * 0.470f);
        c.lineTo(w * 0.022f, h * 0.408f);
        c.close();
        greatCliff = c;

        // long rock seams and snow gullies, seeded once
        Random r = new Random(4241);
        greatRock = new Path[10];
        for (int i = 0; i < greatRock.length; i++) {
            float u = (i + 0.35f) / greatRock.length;
            float x0 = w * (0.02f + 0.56f * u) + (r.nextFloat() - 0.5f) * w * 0.024f;
            float y0 = h * (0.335f + 0.20f * u) + h * 0.018f * r.nextFloat();
            float x1 = x0 + w * (0.010f + 0.036f * u) * (r.nextBoolean() ? 1f : -1f);
            float y1 = h * (0.510f + 0.205f * u) + h * 0.024f * r.nextFloat();
            Path p = new Path();
            p.moveTo(x0, y0);
            p.cubicTo(x0 + w * 0.012f, y0 + (y1 - y0) * 0.34f,
                    x1 - w * 0.010f, y0 + (y1 - y0) * 0.70f, x1, y1);
            greatRock[i] = p;
        }
        greatSig = 0;
        greatShader = null;
        greatCliffShader = null;
        greatSnowShader = null;
    }

    /**
     * A smooth mountain profile: broad random undulation plus a few soft Gaussian peaks.
     * The result is a Catmull-Rom friendly height table, never a jagged polyline.
     */
    private static float[] ridgeLine(float base, float amp, long seed, int peaks) {
        int n = 128;
        Random r = new Random(seed);
        double p1 = r.nextDouble() * 6.283185;
        double p2 = r.nextDouble() * 6.283185;
        double p3 = r.nextDouble() * 6.283185;
        float[] hh = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n;
            float v = 0.38f
                    + 0.20f * (float) Math.sin(u * Math.PI * 2 * 1.35 + p1)
                    + 0.11f * (float) Math.sin(u * Math.PI * 2 * 3.10 + p2)
                    + 0.055f * (float) Math.sin(u * Math.PI * 2 * 7.30 + p3);
            hh[i] = v;
        }
        for (int k = 0; k < peaks; k++) {
            float cx = (k + 0.25f + 0.5f * r.nextFloat()) / peaks;
            float width = 0.045f + 0.075f * r.nextFloat();
            float height = 0.35f + 0.65f * r.nextFloat();
            for (int i = 0; i <= n; i++) {
                float u = i / (float) n;
                float d = (u - cx) / width;
                hh[i] += height * (float) Math.exp(-0.5f * d * d);
            }
        }
        float[] sm = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float a = hh[Math.max(0, i - 1)], b = hh[i], c = hh[Math.min(n, i + 1)];
            sm[i] = (a + 2f * b + c) * 0.25f;
        }
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (float v : sm) {
            if (v < min) min = v;
            if (v > max) max = v;
        }
        float span = Math.max(0.0001f, max - min);
        float[] out = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float v = (sm[i] - min) / span;
            v = (float) Math.pow(v, 1.15f);
            out[i] = base - amp * (0.10f + 0.90f * v);
        }
        return out;
    }

    /** Stars, Milky Way, fireflies, city lights and rain ripples. */
    private void seedScene(int w, int h) {
        int n = 60;
        starXY = new float[n * 2];
        starPhase = new float[n];
        Random r = new Random(5);
        for (int i = 0; i < n; i++) {
            starXY[i * 2] = r.nextFloat() * w;
            starXY[i * 2 + 1] = (float) Math.pow(r.nextFloat(), 1.4) * h * 0.66f;
            starPhase[i] = r.nextFloat() * 6.283f;
        }

        // a soft diagonal band of faint stars: the Milky Way
        int m = 56;
        mwXY = new float[m * 2];
        double dx = 1.0, dy = -0.42;
        double len = Math.hypot(dx, dy);
        double nx = -dy / len, ny = dx / len;
        for (int i = 0; i < m; i++) {
            double along = r.nextDouble() * len;
            double off = (r.nextDouble() - 0.5) * h * 0.30;
            float x = (float) (-w * 0.12 + dx / len * along + nx * off);
            float y = (float) (h * 0.64 + dy / len * along + ny * off);
            mwXY[i * 2] = x;
            mwXY[i * 2 + 1] = Math.max(h * 0.02f, Math.min(h * 0.62f, y));
        }

        int f = 12;
        flyXY = new float[f * 2];
        flyPhase = new float[f];
        for (int i = 0; i < f; i++) {
            flyXY[i * 2] = w * (0.04f + 0.92f * r.nextFloat());
            flyXY[i * 2 + 1] = h * (0.70f + 0.15f * r.nextFloat());
            flyPhase[i] = r.nextFloat() * 6.283f;
        }

        int c = 20;
        cityXY = new float[c * 3];
        for (int i = 0; i < c; i++) {
            cityXY[i * 3] = w * (0.03f + 0.94f * r.nextFloat());
            cityXY[i * 3 + 1] = h * (0.683f + 0.012f * r.nextFloat());
            cityXY[i * 3 + 2] = r.nextFloat() * 6.283f;
        }

        int s = 16;
        splashXY = new float[s * 3];
        for (int i = 0; i < s; i++) {
            splashXY[i * 3] = w * (0.03f + 0.94f * r.nextFloat());
            splashXY[i * 3 + 1] = r.nextFloat();
            splashXY[i * 3 + 2] = r.nextFloat() * 6.283f;
        }
    }

    private void seedParticles() {
        int w = Math.max(1, getWidth());
        int h = Math.max(1, getHeight());
        float f = motion == MOTION_CALM ? 0.65f : (motion == MOTION_LIVELY ? 1.35f : 1f);
        int base = kind == RAIN ? 125 : (kind == STORM ? 150 : (kind == SNOW ? 92 : 0));
        int n = Math.round(base * f);
        px = new float[n];
        py = new float[n];
        pv = new float[n];
        for (int i = 0; i < n; i++) {
            px[i] = rnd.nextFloat() * w * 1.2f;
            py[i] = rnd.nextFloat() * h;
            pv[i] = 0.6f + rnd.nextFloat() * 0.8f;
        }
        pointBuf = new float[n * 2];
        seedHail();
        seedLeaves();
    }

    /** Hailstones: fast, wind-driven, three small bounces each before they are recycled. */
    private void seedHail() {
        int w = Math.max(1, getWidth());
        int h = Math.max(1, getHeight());
        float f = motion == MOTION_CALM ? 0.7f : (motion == MOTION_LIVELY ? 1.25f : 1f);
        int base = kind == HAIL ? 88 : (kind == STORM ? 34 : 0);
        int n = Math.round(base * f);
        hailX = new float[n];
        hailY = new float[n];
        hailVX = new float[n];
        hailVY = new float[n];
        hailR = new float[n];
        hailZ = new float[n];
        hailAge = new float[n];
        hailHits = new int[n];
        shakeHail();
    }

    private void shakeHail() {
        int w = Math.max(1, getWidth());
        int h = Math.max(1, getHeight());
        for (int i = 0; i < hailX.length; i++) resetHail(i, w, h, true);
    }

    private void resetHail(int i, int w, int h, boolean anywhere) {
        float z = rnd.nextFloat();                  // 0 = far, 1 = right in front of the screen
        hailZ[i] = z;
        hailX[i] = rnd.nextFloat() * w * 1.15f - w * 0.075f;
        hailY[i] = anywhere ? -rnd.nextFloat() * h : -h * (0.02f + 0.20f * rnd.nextFloat());
        // wild, uneven fall: every stone has its own speed, angle and size
        hailVY[i] = h * (1.25f + 1.45f * rnd.nextFloat()) * (0.62f + 0.90f * z);
        hailVX[i] = (rnd.nextFloat() - 0.5f) * h * 0.30f;
        float rScale = kind == HAIL ? 0.78f : 0.45f;   // storm pellets stay small, not bright balls
        hailR[i] = h * (0.0009f + 0.0042f * z * z) * rScale;
        hailAge[i] = 10f;
        hailHits[i] = 0;
    }

    /** Leaves keep drifting: they are seeded once and recycled as they leave the screen. */
    private void seedLeaves() {
        int w = Math.max(1, getWidth());
        int h = Math.max(1, getHeight());
        int base;
        if (kind == WIND) base = 30;
        else if (kind == STORM || kind == HAIL) base = 7;
        else if (kind == CLEAR || kind == CLOUDS || kind == OVERCAST) base = 3;
        else base = 0;
        // autumn: a few golden leaves always whisper down, even in calm clear weather
        if (season == SEASON_AUTUMN && base > 0 && base < 7) base = 7;
        if (motion == MOTION_CALM) base = Math.round(base * 0.6f);
        else if (motion == MOTION_LIVELY) base = Math.round(base * 1.5f);
        leafX = new float[base];
        leafY = new float[base];
        leafDX = new float[base];
        leafPhase = new float[base];
        leafSpin = new float[base];
        leafRot = new float[base];
        leafSize = new float[base];
        leafArt = new int[base];
        for (int i = 0; i < base; i++) {
            leafX[i] = rnd.nextFloat() * w * 1.2f - w * 0.1f;
            leafY[i] = h * (0.05f + 0.80f * rnd.nextFloat());
            leafDX[i] = rnd.nextBoolean() ? 1f : -1f;
            leafPhase[i] = rnd.nextFloat() * 6.283f;
            leafSpin[i] = 0.5f + 1.5f * rnd.nextFloat();
            leafRot[i] = rnd.nextFloat() * 360f;
            leafSize[i] = h * (0.010f + 0.009f * rnd.nextFloat());
            // autumn drops gold and rust, spring and summer mostly keep fresh green
            if (season == SEASON_AUTUMN) {
                int[] aut = {0, 1, 0, 1, 3};
                leafArt[i] = aut[rnd.nextInt(aut.length)];
            } else if (season == SEASON_SPRING) {
                int[] spr = {2, 2, 0};
                leafArt[i] = spr[rnd.nextInt(spr.length)];
            } else if (season == SEASON_SUMMER) {
                int[] sum = {2, 2, 2, 0};
                leafArt[i] = sum[rnd.nextInt(sum.length)];
            } else {
                leafArt[i] = rnd.nextInt(4);
            }
        }
    }

    /**
     * Three rows of trees on the shore: a small misted line far back, a middle row and the tall
     * near row. Each row mixes broadleaves and conifers, so the tree line never repeats.
     */
    private void seedTrees(int w, int h) {
        int distant = 7, far = 9, near = 6;
        int n = distant + far + near;
        int farStart = distant;
        int frontStart = distant + far;
        treeX = new float[n];
        treeY = new float[n];
        treeS = new float[n];
        treePhase = new float[n];
        treeA = new float[n];
        treeArt = new int[n];
        Random r = new Random(77);
        for (int i = 0; i < n; i++) {
            boolean front = i >= frontStart;
            boolean back = i < farStart;
            int rowStart = front ? frontStart : (back ? 0 : farStart);
            int rowCount = front ? near : (back ? distant : far);
            float slot = (i - rowStart + 0.5f) / rowCount;
            float jitter = (r.nextFloat() - 0.5f) * (front ? 0.10f : 0.07f);
            treeX[i] = w * (0.02f + 0.96f * (slot + jitter));
            treeY[i] = h * (front ? 0.869f : (back ? 0.855f : 0.862f));
            treeS[i] = front ? 0.95f + 0.30f * r.nextFloat()
                    : (back ? 0.30f + 0.16f * r.nextFloat() : 0.42f + 0.22f * r.nextFloat());
            treePhase[i] = r.nextFloat() * 6.283f;
            treeA[i] = front ? 255 : (back ? 148 : 205);
        }
        // the close row shows every species: oak, umbrella pine, birch, maple, poplar, spruce
        int[] nearArt = {0, 6, 1, 3, 2, 4};
        for (int i = 0; i < n; i++) {
            boolean front = i >= frontStart;
            if (front) {
                treeArt[i] = nearArt[i - frontStart];
            } else if (i >= farStart) {
                int k = i - farStart;
                if (k == 3) treeArt[i] = 6;                 // one parasol pine in the middle row
                else if (k == 6) treeArt[i] = 5;
                else if (k == 1 || k == 7) treeArt[i] = 4;
                else treeArt[i] = r.nextInt(4);
            } else {
                treeArt[i] = (i % 4 == 2) ? (r.nextBoolean() ? 4 : 5) : r.nextInt(4);
            }
            if (treeArt[i] == 5) treeS[i] *= 1.16f;
            else if (treeArt[i] == 4) treeS[i] *= 1.12f;
            else if (treeArt[i] == 6) treeS[i] *= 1.02f;
        }
        // leave a small clearing on the right shoulder for the cabin: the nearest front tree
        // and the far tree that would hide it slide a little further right
        for (int i = farStart; i < frontStart; i++) {
            if (treeX[i] > w * 0.66f && treeX[i] < w * 0.78f) treeX[i] = w * 0.675f;
            if (treeX[i] > w * 0.78f && treeX[i] < w * 0.92f) treeX[i] = w * 0.970f;
        }
        for (int i = frontStart; i < n; i++) {
            if (treeX[i] > w * 0.66f && treeX[i] < w * 0.78f) treeX[i] = w * 0.675f;
            if (treeX[i] > w * 0.78f && treeX[i] < w * 0.92f) treeX[i] = w * 0.970f;
        }
        for (int i = 0; i < farStart; i++) {
            if (treeX[i] > w * 0.76f && treeX[i] < w * 0.87f) treeX[i] = w * 0.920f;
        }
    }

    /** Low undergrowth between the distant tree line and the tall shore row. */
    private void seedShrubs(int w, int h) {
        int n = 15;
        shrubX = new float[n];
        shrubY = new float[n];
        shrubS = new float[n];
        shrubA = new float[n];
        shrubPhase = new float[n];
        shrubArt = new int[n];
        Random r = new Random(613);
        for (int i = 0; i < n; i++) {
            float slot = (i + 0.5f) / n;
            float jitter = (r.nextFloat() - 0.5f) * 0.055f;
            shrubX[i] = w * (0.03f + 0.94f * (slot + jitter));
            shrubY[i] = h * (0.857f + 0.004f * r.nextFloat());
            shrubS[i] = 0.30f + 0.23f * r.nextFloat();
            shrubA[i] = 150 + r.nextInt(70);
            shrubPhase[i] = r.nextFloat() * 6.283f;
            shrubArt[i] = r.nextInt(SHRUB_ARTS);
        }
        // keep the cabin clearing readable: bushes step aside to either side of it
        for (int i = 0; i < n; i++) {
            if (shrubX[i] > w * 0.75f && shrubX[i] < w * 0.90f) {
                shrubX[i] = w * (i % 2 == 0 ? 0.735f : 0.925f);
            }
        }
    }

    /** A scatter of small tulips and daisies on the spring bank, in no particular rows. */
    private void seedTulips(int w, int h) {
        int n = 44;
        tulipX = new float[n];
        tulipY = new float[n];
        tulipS = new float[n];
        tulipPhase = new float[n];
        tulipColor = new int[n];
        Random r = new Random(3517);
        for (int i = 0; i < n; i++) {
            tulipX[i] = w * (0.025f + 0.95f * r.nextFloat());
            tulipY[i] = h * (0.8615f + 0.0115f * r.nextFloat());
            tulipS[i] = 0.52f + 0.38f * r.nextFloat();
            tulipPhase[i] = r.nextFloat() * 6.283f;
            tulipColor[i] = r.nextInt(6);
        }
        // keep the cabin shoulder and its little path free of flowers
        for (int i = 0; i < n; i++) {
            if (tulipX[i] > w * 0.73f && tulipX[i] < w * 0.84f) {
                tulipX[i] = tulipX[i] < w * 0.785f ? w * 0.718f : w * 0.852f;
            }
        }
    }

    /** Four perches on the front crowns; each bird sits, flies off and later lands again. */
    private void seedPerches(int w, int h) {
        int n = treeX.length;
        if (n == 0) {
            perchTree = new int[0];
            return;
        }
        int[] pick = {n - 5, n - 3, 4, n - 6};
        perchTree = new int[pick.length];
        perchPX = new float[pick.length];
        perchPY = new float[pick.length];
        perchPhase = new float[pick.length];
        Random r = new Random(151);
        for (int i = 0; i < pick.length; i++) {
            perchTree[i] = Math.min(n - 1, pick[i] % n);
            perchPX[i] = 0.43f + 0.14f * r.nextFloat();
            perchPY[i] = 0.20f + 0.15f * r.nextFloat();
            perchPhase[i] = r.nextFloat() * 31f;
        }
    }

    /**
     * The cabin stands on the near bank, in the clearing on the right of the front tree row, so the
     * porch and canopy stay visible instead of hiding behind the crowns.
     */
    private void seedCabin(int w, int h) {
        cabinX = w * 0.795f;
        cabinBaseY = h * 0.708f;
        cabinS = h * 0.118f;
        cabinGlow = null;
        cabinSig = 0;
    }

    /** Scene-space y of the hut roof at {@code x} (used by the distant precipitation). */
    private float cabinRoofScreenY(float x) {
        float mid = (cabinRoofLeft + cabinRoofRight) * 0.5f;
        float half = Math.max(1f, (cabinRoofRight - cabinRoofLeft) * 0.5f);
        float d = Math.min(1f, Math.abs(x - mid) / half);
        return cabinRoofTop + d * (cabinRoofEaveY - cabinRoofTop);
    }

    /** A soft round puff: used for the chimney smoke. */
    private static Bitmap makePuff(int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(size * 0.5f, size * 0.5f, size * 0.5f,
                new int[]{0xB8FFFFFF, 0x5EFFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(size * 0.5f, size * 0.5f, size * 0.5f, p);
        return b;
    }

    /** A soft autumn leaf sprite: pointed tip, rounded body, a few veins. */
    private static Bitmap makeLeaf(int size, int color) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float s = size;
        Path leaf = new Path();
        leaf.moveTo(s * 0.50f, s * 0.04f);
        leaf.cubicTo(s * 0.86f, s * 0.16f, s * 0.94f, s * 0.55f, s * 0.50f, s * 0.96f);
        leaf.cubicTo(s * 0.06f, s * 0.55f, s * 0.14f, s * 0.16f, s * 0.50f, s * 0.04f);
        leaf.close();
        int dark = mix(color, 0xFF2A1A0C, 0.42f);
        int light = mix(color, 0xFFFFE2A8, 0.35f);
        p.setShader(new LinearGradient(s * 0.2f, 0, s * 0.8f, s, light, dark, Shader.TileMode.CLAMP));
        c.drawPath(leaf, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.8f, s * 0.018f));
        p.setColor(0x55FFF2CC);
        Path vein = new Path();
        vein.moveTo(s * 0.50f, s * 0.07f);
        vein.lineTo(s * 0.50f, s * 0.93f);
        for (int i = 1; i <= 3; i++) {
            float y = s * (0.20f + i * 0.16f);
            vein.moveTo(s * 0.50f, y);
            vein.lineTo(s * (0.50f - 0.18f - i * 0.02f), y + s * 0.10f);
            vein.moveTo(s * 0.50f, y);
            vein.lineTo(s * (0.50f + 0.18f + i * 0.02f), y + s * 0.10f);
        }
        c.drawPath(vein, p);
        return b;
    }
    /**
     * A broadleaf tree baked once into a sprite: root flare, tapered bark, visible limbs and three
     * layers of small leaf clusters. Four species share the renderer but differ in silhouette,
     * bark and foliage palette, so the shoreline reads as a real mixed forest.
     */
    private static Bitmap makeTree(int hgt, int variant, boolean snow) {
        float widthF = variant == 1 ? 0.84f : (variant == 2 ? 0.72f : 0.98f);
        int innerW = Math.max(2, Math.round(hgt * widthF));
        int padX = Math.max(2, Math.round(innerW * 0.11f));
        Bitmap b = Bitmap.createBitmap(innerW + 2 * padX, hgt, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.translate(padX, 0);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random r = new Random(311 + variant * 97);
        int w = innerW;
        float cx = w * 0.5f;
        float baseY = hgt * 0.998f;

        int barkLit, barkMid, barkDark;
        int leafDeep, leafMid, leafLit, leafWarm;
        float crownCY, crownRX, crownRY, blobR;
        int blobs;
        float trunkW;
        float trunkTop;
        switch (variant) {
            case 1:  // birch: chalk-white bark, airy light crown
                barkLit = 0xFFEDEAE0; barkMid = 0xFFC9C7BC; barkDark = 0xFF8A887C;
                leafDeep = 0xFF25451F; leafMid = 0xFF4E7A30; leafLit = 0xFF8FB14C; leafWarm = 0xFFBCC75E;
                crownCY = 0.29f; crownRX = 0.30f; crownRY = 0.33f; blobR = 0.058f; blobs = 82;
                trunkW = w * 0.025f; trunkTop = hgt * 0.30f;
                break;
            case 2:  // poplar: tall narrow column, straight grey trunk
                barkLit = 0xFFB9B6A8; barkMid = 0xFF8C887A; barkDark = 0xFF57544A;
                leafDeep = 0xFF1B3A21; leafMid = 0xFF376128; leafLit = 0xFF6E9940; leafWarm = 0xFFA2B655;
                crownCY = 0.28f; crownRX = 0.25f; crownRY = 0.35f; blobR = 0.066f; blobs = 70;
                trunkW = w * 0.030f; trunkTop = hgt * 0.26f;
                break;
            case 3:  // maple: broad lobed crown with warm autumn-green tips
                barkLit = 0xFF9A7A55; barkMid = 0xFF6B5138; barkDark = 0xFF3A291B;
                leafDeep = 0xFF21351A; leafMid = 0xFF486A27; leafLit = 0xFF7FA13B; leafWarm = 0xFFC0A23C;
                crownCY = 0.33f; crownRX = 0.39f; crownRY = 0.29f; blobR = 0.074f; blobs = 76;
                trunkW = w * 0.042f; trunkTop = hgt * 0.36f;
                break;
            default: // oak: massive low crown, thick rugged trunk
                barkLit = 0xFF8A6A46; barkMid = 0xFF59412A; barkDark = 0xFF2C1D12;
                leafDeep = 0xFF17341B; leafMid = 0xFF2E5725; leafLit = 0xFF5F8A36; leafWarm = 0xFF8CA746;
                crownCY = 0.35f; crownRX = 0.42f; crownRY = 0.31f; blobR = 0.082f; blobs = 74;
                trunkW = w * 0.055f; trunkTop = hgt * 0.40f;
                break;
        }

        // ground shadow so the tree is anchored, not floating
        p.setShader(new RadialGradient(cx, baseY - hgt * 0.004f, w * 0.30f,
                new int[]{0x66000000, 0x22000000, 0x00000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawOval(cx - w * 0.30f, baseY - hgt * 0.030f, cx + w * 0.30f, baseY + hgt * 0.010f, p);
        p.setShader(null);

        // roots: two low flares make the trunk sit in the ground
        Path roots = new Path();
        roots.moveTo(cx - trunkW * 2.6f, baseY);
        roots.quadTo(cx - trunkW * 1.2f, baseY - hgt * 0.045f, cx - trunkW * 0.6f, baseY - hgt * 0.11f);
        roots.lineTo(cx + trunkW * 0.6f, baseY - hgt * 0.11f);
        roots.quadTo(cx + trunkW * 1.2f, baseY - hgt * 0.045f, cx + trunkW * 2.6f, baseY);
        roots.close();
        p.setShader(new LinearGradient(cx - trunkW * 2f, 0, cx + trunkW * 2f, 0,
                new int[]{barkLit, barkMid, barkDark}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(roots, p);
        p.setShader(null);

        // trunk, slightly leaning and tapering to the crown
        float lean = (r.nextFloat() - 0.5f) * w * 0.035f;
        Path trunk = new Path();
        trunk.moveTo(cx - trunkW * 2.0f, baseY - hgt * 0.02f);
        trunk.cubicTo(cx - trunkW * 1.25f + lean, hgt * 0.78f,
                cx - trunkW * 0.85f + lean, hgt * 0.55f, cx - trunkW * 0.42f + lean, trunkTop);
        trunk.lineTo(cx + trunkW * 0.42f + lean, trunkTop);
        trunk.cubicTo(cx + trunkW * 0.85f + lean, hgt * 0.55f,
                cx + trunkW * 1.25f + lean, hgt * 0.78f, cx + trunkW * 2.0f, baseY - hgt * 0.02f);
        trunk.close();
        p.setShader(new LinearGradient(cx - trunkW * 1.6f + lean, 0, cx + trunkW * 1.6f + lean, 0,
                new int[]{barkLit, barkMid, barkDark}, new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(trunk, p);
        p.setShader(null);

        // bark: vertical grain, knots and, for birch, dark lenticel dashes
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 22; i++) {
            float yy = hgt * (0.40f + 0.58f * r.nextFloat());
            float kk = (yy - trunkTop) / Math.max(1f, baseY - trunkTop);
            float hw = trunkW * (0.55f + 1.15f * clamp01(kk));
            float xx = cx + lean * clamp01(kk) + (r.nextFloat() - 0.5f) * hw * 1.3f;
            p.setColor(variant == 1 ? 0x55251F18 : 0x66120C07);
            p.setStrokeWidth(Math.max(1f, trunkW * (variant == 1 ? 0.10f : 0.14f) * (0.4f + r.nextFloat())));
            c.drawLine(xx, yy, xx + (r.nextFloat() - 0.5f) * trunkW * 0.22f,
                    yy + hgt * (0.02f + 0.05f * r.nextFloat()), p);
        }
        if (variant == 1) {
            for (int i = 0; i < 12; i++) {
                float yy = hgt * (0.42f + 0.55f * r.nextFloat());
                float hw = trunkW * (0.6f + 0.9f
                        * clamp01((yy - trunkTop) / Math.max(1f, baseY - trunkTop)));
                float xx = cx + (r.nextFloat() - 0.5f) * hw;
                p.setColor(0xCC201B15);
                p.setStrokeWidth(Math.max(1f, trunkW * 0.18f));
                c.drawLine(xx - trunkW * 0.3f, yy,
                        xx + trunkW * (0.16f + 0.24f * r.nextFloat()), yy, p);
            }
        } else {
            for (int i = 0; i < 3; i++) {
                float yy = hgt * (0.52f + 0.26f * r.nextFloat());
                float xx = cx + lean * 0.4f + (r.nextFloat() - 0.5f) * trunkW;
                p.setStyle(Paint.Style.FILL);
                p.setColor(mix(barkDark, 0xFF000000, 0.25f));
                c.drawOval(xx - trunkW * 0.16f, yy - trunkW * 0.10f,
                        xx + trunkW * 0.16f, yy + trunkW * 0.12f, p);
                p.setStyle(Paint.Style.STROKE);
            }
        }
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.BUTT);

        // limbs: a real skeleton behind the leaves, tapering towards the tips
        int limbs = 7;
        for (int i = 0; i < limbs; i++) {
            float u = (i + 0.4f) / limbs;
            float y0 = hgt * (0.42f + 0.42f * u);
            float dir = (i % 2 == 0 ? 1f : -1f);
            float reach = w * (0.16f + 0.20f * (1f - u)) * (0.75f + 0.45f * r.nextFloat());
            float tipX = cx + dir * reach;
            float tipY = y0 - hgt * (0.07f + 0.10f * (1f - u)) * (0.7f + 0.5f * r.nextFloat());
            Path limb = new Path();
            limb.moveTo(cx + lean * 0.3f - trunkW * 0.5f, y0 + hgt * 0.012f);
            limb.quadTo(cx + dir * reach * 0.45f, y0 - hgt * 0.010f, tipX, tipY);
            limb.lineTo(tipX + dir * trunkW * 0.25f, tipY + hgt * 0.012f);
            limb.quadTo(cx + dir * reach * 0.45f, y0 + hgt * 0.024f,
                    cx + lean * 0.3f + trunkW * 0.5f, y0 + hgt * 0.030f);
            limb.close();
            p.setColor(mix(barkMid, 0xFF171008, 0.35f));
            p.setAlpha(235);
            c.drawPath(limb, p);
            p.setAlpha(255);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, trunkW * 0.20f));
            p.setColor(mix(barkMid, 0xFF20160D, 0.25f));
            for (int j = 0; j < 3; j++) {
                c.drawLine(tipX, tipY,
                        tipX + dir * w * (0.03f + 0.05f * r.nextFloat()),
                        tipY - hgt * (0.02f + 0.05f * r.nextFloat()), p);
            }
            p.setStyle(Paint.Style.FILL);
        }

        // crown: clusters are seeded once, then drawn as shaded, middle and sunlit passes
        float[] bx = new float[blobs];
        float[] by = new float[blobs];
        float[] br = new float[blobs];
        float[] up = new float[blobs];
        for (int i = 0; i < blobs; i++) {
            float ang = r.nextFloat() * 6.283185f;
            float dist = 0.15f + 0.85f * (float) Math.sqrt(r.nextFloat());
            float ex = crownRX * w * (0.72f + 0.28f * (float) Math.cos(ang * 3f + variant));
            float ey = crownRY * hgt;
            bx[i] = cx + (float) Math.cos(ang) * dist * ex;
            by[i] = crownCY * hgt + (float) Math.sin(ang) * dist * ey;
            br[i] = blobR * Math.min(w, hgt) * (0.55f + 0.80f * r.nextFloat());
            // keep every cluster inside the sprite: the top blobs used to run past y=0 and
            // were cut flat by the bitmap edge, which read as lopped-off tree crowns
            by[i] = Math.max(by[i], br[i] * 1.18f);
            up[i] = clamp01(0.72f - (by[i] - (crownCY * hgt - ey)) / (2f * ey)
                    + 0.28f * r.nextFloat());
        }

        for (int i = 0; i < blobs; i++) {
            int core = mix(leafDeep, leafMid, 0.25f + 0.45f * up[i]);
            drawCluster(c, p, bx[i] + br[i] * 0.18f, by[i] + br[i] * 0.22f, br[i] * 1.10f,
                    core, mix(core, 0xFF050A05, 0.35f), r);
        }
        for (int i = 0; i < blobs; i++) {
            int core = mix(leafDeep, leafMid, 0.35f + 0.55f * up[i]);
            int lit = mix(leafMid, leafLit, 0.30f + 0.60f * up[i]);
            drawCluster(c, p, bx[i], by[i], br[i], core, lit, r);
        }
        for (int i = 0; i < blobs; i++) {
            if (r.nextFloat() > 0.62f + 0.20f * up[i]) continue;
            int lit = mix(leafLit, leafWarm, 0.20f + 0.50f * (1f - up[i]));
            drawCluster(c, p, bx[i] - br[i] * 0.16f, by[i] - br[i] * 0.20f, br[i] * 0.70f,
                    mix(leafMid, leafLit, 0.55f), lit, r);
        }

        // tiny leaf dabs break the smooth outline of the canopy
        p.setShader(null);
        for (int i = 0; i < 260; i++) {
            float ang = r.nextFloat() * 6.283185f;
            float dist = 0.55f + 0.55f * r.nextFloat();
            float xx = cx + (float) Math.cos(ang) * dist * crownRX * w;
            float yy = crownCY * hgt + (float) Math.sin(ang) * dist * crownRY * hgt;
            float rr = Math.max(0.8f, blobR * Math.min(w, hgt) * (0.10f + 0.12f * r.nextFloat()));
            p.setColor(mix(leafLit, leafWarm, r.nextFloat() * 0.7f));
            p.setAlpha(90 + r.nextInt(90));
            c.drawCircle(xx, yy, rr, p);
        }
        p.setAlpha(255);

        if (snow) {
            // crisp snow on the outer clusters, kept as separate clumps like the spruce version
            for (int i = 0; i < blobs; i++) {
                if (r.nextFloat() > 0.80f) continue;
                float sr = br[i] * (0.72f + 0.16f * r.nextFloat());
                float sx = bx[i] - sr * 0.10f;
                float sy = by[i] - sr * 0.62f;
                p.setColor(0xC8A8C0D6);
                c.drawOval(sx - sr * 0.98f, sy - sr * 0.34f + sr * 0.18f,
                        sx + sr * 0.98f, sy + sr * 0.60f + sr * 0.18f, p);
                p.setColor(0xFFF8FCFF);
                c.drawOval(sx - sr * 0.92f, sy - sr * 0.52f,
                        sx + sr * 0.92f, sy + sr * 0.50f, p);
                p.setColor(0xFFFFFFFF);
                c.drawOval(sx - sr * 0.58f, sy - sr * 0.44f,
                        sx + sr * 0.10f, sy + sr * 0.02f, p);
            }
            p.setColor(0xFFF0F7FE);
            for (int i = 0; i < 5; i++) {
                float y0 = hgt * (0.48f + 0.10f * i);
                float bw = w * (0.10f - 0.012f * i);
                float bx0 = cx + (i % 2 == 0 ? 1 : -1) * w * 0.14f;
                c.drawOval(bx0 - bw * 0.5f, y0 - bw * 0.18f,
                        bx0 + bw * 0.5f, y0 + bw * 0.16f, p);
            }
            p.setColor(0xFFEAF3FB);
            c.drawOval(cx - w * 0.17f, baseY - hgt * 0.016f,
                    cx + w * 0.17f, baseY + hgt * 0.004f, p);
            p.setColor(0xFFF9FCFF);
            c.drawOval(cx - w * 0.13f, baseY - hgt * 0.021f,
                    cx + w * 0.13f, baseY - hgt * 0.001f, p);
        }
        p.setShader(null);
        return b;
    }

    /** One soft leaf cluster made of a few overlapping lobes, lit from the top-left. */
    private static void drawCluster(Canvas c, Paint p, float x, float y, float r,
                                    int core, int lit, Random rnd) {
        int lobes = 3 + rnd.nextInt(3);
        for (int j = 0; j < lobes; j++) {
            float ox = (rnd.nextFloat() - 0.5f) * r * 0.95f;
            float oy = (rnd.nextFloat() - 0.5f) * r * 0.85f;
            float rr = r * (0.52f + 0.38f * rnd.nextFloat());
            p.setShader(new RadialGradient(x + ox - rr * 0.28f, y + oy - rr * 0.32f, rr,
                    new int[]{(0xE0 << 24) | (lit & 0xFFFFFF),
                            (0xC8 << 24) | (core & 0xFFFFFF),
                            0x0010180C},
                    new float[]{0f, 0.58f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(x + ox, y + oy, rr, p);
        }
        p.setShader(null);
    }

    /**
     * A low, dense bush for the distant shore: several woody stems, a dome of shaded leaf clusters
     * and a scatter of individual leaves. Baked once, so the undergrowth is free per frame.
     */
    private static Bitmap makeShrub(int hgt, int variant, boolean snow) {
        float widthF = variant == 1 ? 1.42f : (variant == 2 ? 1.18f : 1.30f);
        int innerW = Math.max(2, Math.round(hgt * widthF));
        int padX = Math.round(innerW * 0.09f);
        int bw = innerW + 2 * padX;
        Bitmap b = Bitmap.createBitmap(bw, hgt, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.translate(padX, 0);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random r = new Random(9001 + variant * 131);
        float cx = innerW * 0.5f;
        float baseY = hgt * 0.994f;

        int deep, mid, lit, warm;
        switch (variant) {
            case 1:
                deep = 0xFF1C3320; mid = 0xFF3F5D2C; lit = 0xFF7C9A43; warm = 0xFFB1B75A;
                break;
            case 2:
                deep = 0xFF183022; mid = 0xFF34552F; lit = 0xFF6A8F3D; warm = 0xFF9EAA4C;
                break;
            default:
                deep = 0xFF152B19; mid = 0xFF2E4D23; lit = 0xFF628635; warm = 0xFF96A648;
                break;
        }

        // a soft shadow anchors the bush to the bank
        p.setShader(new android.graphics.RadialGradient(cx, baseY - hgt * 0.02f, innerW * 0.42f,
                new int[]{0x55000000, 0x1C000000, 0x00000000}, new float[]{0f, 0.6f, 1f},
                Shader.TileMode.CLAMP));
        c.drawOval(cx - innerW * 0.42f, baseY - hgt * 0.065f,
                cx + innerW * 0.42f, baseY + hgt * 0.006f, p);
        p.setShader(null);

        // woody stems, visible through the leaves
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 7; i++) {
            float x0 = cx + (r.nextFloat() - 0.5f) * innerW * 0.24f;
            float x1 = cx + (r.nextFloat() - 0.5f) * innerW * 0.72f;
            float y1 = baseY - hgt * (0.26f + 0.22f * r.nextFloat());
            p.setStrokeWidth(Math.max(1f, hgt * (0.010f + 0.008f * r.nextFloat())));
            p.setColor(mix(0xFF4A3824, 0xFF241A10, r.nextFloat() * 0.7f));
            Path stem = new Path();
            stem.moveTo(x0, baseY);
            stem.quadTo(x0 + (x1 - x0) * 0.35f, baseY - hgt * 0.16f, x1, y1);
            c.drawPath(stem, p);
        }
        p.setStyle(Paint.Style.FILL);

        // dome of leaf clusters: shadow pass, body, then a warm sunlit crown
        int blobs = 30 + variant * 6;
        float rx = innerW * 0.445f;
        float ry = hgt * 0.34f;
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < blobs; i++) {
                float a = (float) Math.PI * (0.04f + 0.92f * ((i + 0.5f) / blobs));
                float d = 0.30f + 0.70f * (float) Math.sqrt((i * 0.618034f) % 1f);
                float bx = cx + (float) Math.cos(a) * d * rx;
                float by = baseY - hgt * 0.075f - (float) Math.sin(a) * d * ry;
                float rr = hgt * (0.095f + 0.065f * r.nextFloat()) * (1f - 0.18f * d);
                if (pass == 0) {
                    drawCluster(c, p, bx + rr * 0.14f, by + rr * 0.20f, rr * 1.12f,
                            mix(deep, 0xFF050A05, 0.40f), mix(deep, mid, 0.45f), r);
                } else if (pass == 1) {
                    drawCluster(c, p, bx, by, rr, deep, mix(mid, lit, 0.45f), r);
                } else if (r.nextFloat() < 0.60f) {
                    drawCluster(c, p, bx - rr * 0.12f, by - rr * 0.16f, rr * 0.74f,
                            mix(deep, mid, 0.55f), mix(lit, warm, 0.35f + 0.35f * r.nextFloat()), r);
                }
            }
        }

        // individual leaves soften the silhouette and add texture
        for (int i = 0; i < 190; i++) {
            float a = (float) Math.PI * (0.05f + 0.90f * r.nextFloat());
            float d = 0.32f + 0.72f * (float) Math.sqrt(r.nextFloat());
            float xx = cx + (float) Math.cos(a) * d * rx;
            float yy = baseY - hgt * 0.075f - (float) Math.sin(a) * d * ry;
            float rr = Math.max(0.7f, hgt * (0.005f + 0.009f * r.nextFloat()));
            p.setColor(mix(lit, warm, r.nextFloat() * 0.75f));
            p.setAlpha(90 + r.nextInt(95));
            c.drawCircle(xx, yy, rr, p);
        }
        p.setAlpha(255);

        if (snow) {
            for (int i = 0; i < 14; i++) {
                float a = (float) Math.PI * (0.12f + 0.76f * r.nextFloat());
                float d = 0.25f + 0.55f * r.nextFloat();
                float sx = cx + (float) Math.cos(a) * d * rx;
                float sy = baseY - hgt * 0.075f - (float) Math.sin(a) * d * ry;
                float sr = hgt * (0.035f + 0.035f * r.nextFloat());
                p.setColor(0xD8E8F2FA);
                c.drawOval(sx - sr, sy - sr * 0.38f, sx + sr, sy + sr * 0.36f, p);
                p.setColor(0xFFF9FDFF);
                c.drawOval(sx - sr * 0.72f, sy - sr * 0.46f, sx + sr * 0.66f, sy + sr * 0.08f, p);
            }
        }
        p.setShader(null);
        return b;
    }

    /**
     * A tall spruce rendered once at full detail: a tapered trunk, overlapping drooping boughs and
     * hundreds of individual needles. Like the broad trees it is baked into a sprite, so all this
     * detail costs nothing per frame.
     */
    private static Bitmap makePine(int hgt, int variant, boolean snow) {
        if (variant == 6) return makeUmbrellaPine(hgt, snow);
        boolean fir = variant == 5;
        int w = Math.round(hgt * (fir ? 0.88f : 0.72f));
        Bitmap b = Bitmap.createBitmap(w, hgt, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint nd = new Paint(Paint.ANTI_ALIAS_FLAG);
        nd.setStyle(Paint.Style.STROKE);
        nd.setStrokeCap(Paint.Cap.ROUND);
        Random r = new Random(1201 + variant * 313);
        float cx = w * 0.5f;
        float baseY = hgt * 0.997f;
        float topY = hgt * 0.018f;

        // trunk, visible again through the lowest boughs
        Path trunk = new Path();
        trunk.moveTo(cx - w * 0.030f, baseY);
        trunk.cubicTo(cx - w * 0.020f, hgt * 0.62f,
                cx - w * 0.009f, hgt * 0.30f, cx - w * 0.006f, topY);
        trunk.lineTo(cx + w * 0.006f, topY);
        trunk.cubicTo(cx + w * 0.009f, hgt * 0.30f,
                cx + w * 0.020f, hgt * 0.62f, cx + w * 0.030f, baseY);
        trunk.close();
        p.setShader(new LinearGradient(cx - w * 0.035f, 0, cx + w * 0.035f, 0,
                new int[]{0xFF6A5038, 0xFF35261A, 0xFF120D08},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(trunk, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.8f, w * 0.004f));
        p.setColor(0x88140E08);
        for (int i = 0; i < 7; i++) {
            float y = hgt * (0.55f + 0.06f * i);
            float x = cx + (r.nextFloat() - 0.5f) * w * 0.030f;
            c.drawLine(x, y, x + (r.nextFloat() - 0.5f) * w * 0.016f,
                    y + hgt * 0.035f, p);
        }
        p.setStyle(Paint.Style.FILL);

        int tiers = fir ? 20 : 17;
        for (int ti = 0; ti < tiers; ti++) {
            float k = ti / (float) (tiers - 1);            // 0 bottom .. 1 top
            float y = baseY - hgt * (0.115f + 0.845f * k);
            float half = w * (0.010f + (fir ? 0.475f : 0.455f)
                    * (float) Math.pow(1f - k, fir ? 0.72f : 0.82f));
            float droop = hgt * (fir ? 0.007f + 0.009f * (1f - k)
                    : 0.012f + 0.016f * (1f - k));
            for (int s = -1; s <= 1; s += 2) {
                float tipX = cx + s * half;
                float tipY = y + droop;
                Path bough = new Path();
                bough.moveTo(cx, y - hgt * 0.014f);
                bough.quadTo(cx + s * half * 0.42f, y - hgt * 0.026f, tipX, tipY);
                bough.quadTo(cx + s * half * 0.48f, y + droop * 0.55f + hgt * 0.018f,
                        cx, y + hgt * 0.014f);
                bough.close();
                int deep = fir
                        ? mix(0xFF0B1B14, 0xFF17322A, k * 0.5f + r.nextFloat() * 0.25f)
                        : mix(0xFF0F2013, 0xFF1D3A1F, k * 0.5f + r.nextFloat() * 0.25f);
                int lit = fir
                        ? mix(0xFF254A38, 0xFF5C8B60,
                                0.25f + 0.65f * (1f - k) + r.nextFloat() * 0.12f)
                        : mix(0xFF2B522A, 0xFF6E9840,
                                0.25f + 0.65f * (1f - k) + r.nextFloat() * 0.12f);
                p.setShader(new LinearGradient(cx, y, tipX, tipY,
                        new int[]{mix(deep, lit, 0.16f), lit, mix(deep, 0xFF060C07, 0.30f)},
                        new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
                c.drawPath(bough, p);
                p.setShader(null);

                // needles: short strokes fanning outward and down along the bough
                int needles = 34 + (int) (26 * (1f - k));
                for (int j = 0; j < needles; j++) {
                    float u = 0.10f + 0.90f * r.nextFloat();
                    float bx0 = cx + s * half * u;
                    float by0 = y - hgt * 0.012f + (droop + hgt * 0.012f) * u
                            + (float) Math.sin(u * Math.PI) * hgt * 0.004f;
                    float len = hgt * (0.010f + 0.012f * (1f - k))
                            * (0.55f + 0.75f * r.nextFloat());
                    float ang = (float) Math.atan2(0.55f + 0.65f * r.nextFloat(),
                            s * (0.35f + 0.85f * r.nextFloat()));
                    nd.setColor(fir
                            ? mix(mix(0xFF0C1D15, 0xFF356B50, 0.25f + 0.6f * r.nextFloat()),
                                    lit, 0.18f)
                            : mix(mix(0xFF101F12, 0xFF3D6B2E, 0.25f + 0.6f * r.nextFloat()),
                                    lit, 0.18f));
                    nd.setAlpha(205 + r.nextInt(45));
                    nd.setStrokeWidth(Math.max(0.7f, w * 0.0026f));
                    c.drawLine(bx0, by0,
                            bx0 + (float) Math.cos(ang) * len,
                            by0 + (float) Math.sin(ang) * len, nd);
                }

                if (snow) {
                    // crisp snow band along the upper face of the bough, with a cool shadow
                    Path cap = new Path();
                    cap.moveTo(cx, y - hgt * 0.013f);
                    cap.quadTo(cx + s * half * 0.46f, y - hgt * 0.031f,
                            tipX, tipY - hgt * 0.003f);
                    cap.quadTo(cx + s * half * 0.50f, y - hgt * 0.006f,
                            cx, y + hgt * 0.001f);
                    cap.close();
                    p.setShader(null);
                    int sv = c.save();
                    c.translate(0, hgt * 0.0065f);
                    p.setColor(0xCCA7BFD6);
                    c.drawPath(cap, p);
                    c.restoreToCount(sv);
                    p.setColor(0xFFF8FCFF);
                    c.drawPath(cap, p);
                    // thick clumps sitting on the band: shaded underside, bright sunlit top
                    for (int j = 0; j < 5; j++) {
                        float u = 0.34f + 0.15f * j + r.nextFloat() * 0.04f;
                        float sx = cx + s * half * u;
                        float sy = y - hgt * 0.012f + (droop + hgt * 0.010f) * u;
                        float sr = hgt * (0.0055f + 0.0045f * (1f - k))
                                * (0.75f + 0.45f * r.nextFloat());
                        p.setColor(0xE0B7CCE0);
                        c.drawOval(sx - sr, sy - sr * 0.18f + sr * 0.22f,
                                sx + sr, sy + sr * 0.72f + sr * 0.22f, p);
                        p.setColor(0xFFFAFDFF);
                        c.drawOval(sx - sr, sy - sr * 0.55f, sx + sr, sy + sr * 0.55f, p);
                        p.setColor(0xFFFFFFFF);
                        c.drawOval(sx - sr * 0.52f, sy - sr * 0.52f,
                                sx + sr * 0.10f, sy + sr * 0.02f, p);
                    }
                }
            }
        }

        // a dense spire on top
        for (int i = 0; i < 22; i++) {
            float u = i / 21f;
            float y = hgt * (0.16f - 0.12f * u);
            float half = w * (0.030f * (1f - u) + 0.004f);
            for (int s = -1; s <= 1; s += 2) {
                nd.setColor(mix(0xFF24461F, 0xFF5F8C3C, 0.25f + r.nextFloat() * 0.65f));
                nd.setAlpha(230);
                nd.setStrokeWidth(Math.max(0.8f, w * 0.0030f));
                c.drawLine(cx, y, cx + s * half, y + hgt * 0.020f, nd);
            }
        }
        if (snow) {
            p.setShader(null);
            Path tipSnow = new Path();
            tipSnow.moveTo(cx - w * 0.016f, hgt * 0.042f);
            tipSnow.quadTo(cx, hgt * 0.006f, cx + w * 0.016f, hgt * 0.042f);
            tipSnow.quadTo(cx, hgt * 0.130f, cx - w * 0.016f, hgt * 0.042f);
            int sv = c.save();
            c.translate(0, hgt * 0.004f);
            p.setColor(0xD8AFC7DE);
            c.drawPath(tipSnow, p);
            c.restoreToCount(sv);
            p.setColor(0xFFFFFFFF);
            c.drawPath(tipSnow, p);
            // a small snow drift around the trunk
            p.setColor(0xFFEAF3FB);
            c.drawOval(cx - w * 0.17f, baseY - hgt * 0.014f,
                    cx + w * 0.17f, baseY + hgt * 0.003f, p);
            p.setColor(0xFFF9FCFF);
            c.drawOval(cx - w * 0.13f, baseY - hgt * 0.019f,
                    cx + w * 0.13f, baseY - hgt * 0.002f, p);
        }
        return b;
    }

    /**
     * An umbrella pine: a tall bare trunk that forks into spreading limbs carrying a flat, wide
     * crown of needle tufts. It is the classic Mediterranean silhouette and gives the tree line a
     * very different profile from the spruces and broadleaves.
     */
    private static Bitmap makeUmbrellaPine(int hgt, boolean snow) {
        int w = Math.round(hgt * 1.02f);
        Bitmap b = Bitmap.createBitmap(w, hgt, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint nd = new Paint(Paint.ANTI_ALIAS_FLAG);
        nd.setStyle(Paint.Style.STROKE);
        nd.setStrokeCap(Paint.Cap.ROUND);
        Random r = new Random(1907);
        float cx = w * 0.5f;
        float baseY = hgt * 0.997f;
        float forkY = hgt * 0.34f;
        float lean = (r.nextFloat() - 0.5f) * w * 0.05f;

        // ground shadow
        p.setShader(new RadialGradient(cx, baseY - hgt * 0.004f, w * 0.24f,
                new int[]{0x66000000, 0x22000000, 0x00000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawOval(cx - w * 0.24f, baseY - hgt * 0.028f,
                cx + w * 0.24f, baseY + hgt * 0.010f, p);
        p.setShader(null);

        // trunk: sturdy at the foot, tapering and leaning into the fork
        Path trunk = new Path();
        trunk.moveTo(cx - w * 0.030f, baseY);
        trunk.cubicTo(cx - w * 0.024f + lean, hgt * 0.72f,
                cx - w * 0.016f + lean, hgt * 0.52f, cx - w * 0.011f + lean, forkY);
        trunk.lineTo(cx + w * 0.011f + lean, forkY);
        trunk.cubicTo(cx + w * 0.016f + lean, hgt * 0.52f,
                cx + w * 0.024f + lean, hgt * 0.72f, cx + w * 0.030f, baseY);
        trunk.close();
        p.setShader(new LinearGradient(cx - w * 0.03f, 0, cx + w * 0.03f, 0,
                new int[]{0xFF9A7A55, 0xFF5C4128, 0xFF23170D},
                new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(trunk, p);
        p.setShader(null);

        // bark: long vertical cracks and a couple of knots
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, w * 0.0035f));
        p.setColor(0x7726170B);
        for (int i = 0; i < 16; i++) {
            float u = r.nextFloat();
            float y0 = forkY + (baseY - forkY) * u;
            float xx = cx + lean * (1f - u) + (r.nextFloat() - 0.5f) * w * 0.026f;
            c.drawLine(xx, y0, xx + (r.nextFloat() - 0.5f) * w * 0.008f,
                    y0 + hgt * (0.03f + 0.06f * r.nextFloat()), p);
        }
        p.setStyle(Paint.Style.FILL);

        // limbs: three to five arms fanning out of the fork, each ending in a flat crown pad
        int arms = 5;
        for (int i = 0; i < arms; i++) {
            float dir = i / (float) (arms - 1) - 0.5f;      // -0.5 .. 0.5
            float tipX = cx + lean + dir * w * 0.86f;
            float tipY = forkY - hgt * (0.075f + 0.16f * (0.5f - Math.abs(dir)));
            float ctrlX = cx + lean + dir * w * 0.30f;
            float ctrlY = forkY - hgt * (0.10f + 0.10f * (0.5f - Math.abs(dir)));
            Path arm = new Path();
            arm.moveTo(cx + lean - w * 0.011f, forkY - hgt * 0.005f);
            arm.quadTo(ctrlX, ctrlY, tipX, tipY);
            arm.lineTo(tipX + dir * w * 0.012f, tipY + hgt * 0.014f);
            arm.quadTo(ctrlX, ctrlY + hgt * 0.020f,
                    cx + lean + w * 0.011f, forkY + hgt * 0.012f);
            arm.close();
            p.setShader(new LinearGradient(cx + lean, forkY, tipX, tipY,
                    new int[]{0xFF6B4B2E, 0xFF412B19, 0xFF1B1108},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawPath(arm, p);
            p.setShader(null);
        }

        // the crown: a broad, shallow dome of tufts, flat on top like a parasol
        int tufts = 120;
        float crownCY = hgt * 0.205f;
        float crownRX = w * 0.47f;
        float crownRY = hgt * 0.085f;
        float[] tx = new float[tufts], ty = new float[tufts], tr = new float[tufts];
        for (int i = 0; i < tufts; i++) {
            float ang = r.nextFloat() * 6.283185f;
            float dist = (float) Math.sqrt(r.nextFloat());
            tx[i] = cx + lean + (float) Math.cos(ang) * dist * crownRX;
            // flatten the underside, keep a soft rounded top
            ty[i] = crownCY + (float) Math.sin(ang) * dist * crownRY * (Math.sin(ang) < 0 ? 0.62f : 1f);
            tr[i] = Math.min(w, hgt) * (0.030f + 0.030f * r.nextFloat());
        }
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < tufts; i++) {
                if (pass > 0 && r.nextFloat() > (pass == 1 ? 0.78f : 0.42f)) continue;
                float rr = tr[i] * (pass == 0 ? 1.12f : (pass == 1 ? 0.92f : 0.62f));
                float yy = ty[i] - tr[i] * (pass == 0 ? 0f : (pass == 1 ? 0.20f : 0.42f));
                int deep = mix(0xFF12281A, 0xFF22422A, r.nextFloat());
                int lit = mix(0xFF3C6B36, 0xFF7FA44C, 0.35f + 0.55f * r.nextFloat());
                p.setShader(new RadialGradient(tx[i] - rr * 0.25f, yy - rr * 0.30f, rr,
                        new int[]{(0xDC << 24) | (lit & 0xFFFFFF),
                                (0xB8 << 24) | (mix(deep, lit, 0.55f) & 0xFFFFFF),
                                0x0010180C},
                        new float[]{0f, 0.58f, 1f}, Shader.TileMode.CLAMP));
                c.drawCircle(tx[i], yy, rr, p);
            }
        }
        p.setShader(null);

        // needles radiating from each tuft, giving the crown its fine, airy edge
        for (int i = 0; i < tufts; i++) {
            if (r.nextFloat() > 0.55f) continue;
            int n = 6 + r.nextInt(5);
            for (int j = 0; j < n; j++) {
                float ang = r.nextFloat() * 6.283185f;
                float len = tr[i] * (0.65f + 0.95f * r.nextFloat());
                nd.setColor(mix(0xFF2A4C2C, 0xFF8BAE55, r.nextFloat()));
                nd.setAlpha(150 + r.nextInt(80));
                nd.setStrokeWidth(Math.max(0.7f, w * 0.0022f));
                float x0 = tx[i];
                float y0 = ty[i] - tr[i] * 0.20f;
                c.drawLine(x0, y0,
                        x0 + (float) Math.cos(ang) * len,
                        y0 + (float) Math.sin(ang) * len * 0.55f, nd);
            }
        }

        if (snow) {
            // snow settles on the flat top of the parasol in a few broad caps
            for (int i = 0; i < tufts; i += 3) {
                if (r.nextFloat() > 0.70f) continue;
                float sr = tr[i] * (0.82f + 0.18f * r.nextFloat());
                float sx = tx[i] - sr * 0.08f;
                float sy = ty[i] - sr * 0.56f;
                p.setColor(0xC8A8C0D6);
                c.drawOval(sx - sr * 0.96f, sy - sr * 0.30f + sr * 0.18f,
                        sx + sr * 0.96f, sy + sr * 0.58f + sr * 0.18f, p);
                p.setColor(0xFFF8FCFF);
                c.drawOval(sx - sr * 0.90f, sy - sr * 0.50f,
                        sx + sr * 0.90f, sy + sr * 0.50f, p);
                p.setColor(0xFFFFFFFF);
                c.drawOval(sx - sr * 0.54f, sy - sr * 0.42f,
                        sx + sr * 0.10f, sy + sr * 0.02f, p);
            }
            p.setColor(0xFFEAF3FB);
            c.drawOval(cx - w * 0.15f, baseY - hgt * 0.014f,
                    cx + w * 0.15f, baseY + hgt * 0.004f, p);
            p.setColor(0xFFF9FCFF);
            c.drawOval(cx - w * 0.11f, baseY - hgt * 0.019f,
                    cx + w * 0.11f, baseY - hgt * 0.001f, p);
        }
        p.setShader(null);
        return b;
    }

    private void seedClouds() {
        int w = Math.max(1, getWidth());
        int h = Math.max(1, getHeight());
        int base = kind == CLEAR ? 3 : (kind == WIND ? 6 : (kind == CLOUDS ? 6 : (kind == FOG ? 5 : 9)));
        if (motion == MOTION_CALM) base = Math.max(2, Math.round(base * 0.7f));
        else if (motion == MOTION_LIVELY) base = Math.round(base * 1.25f);
        int n = base;
        cloudX = new float[n];
        cloudY = new float[n];
        cloudS = new float[n];
        cloudV = new float[n];
        cloudL = new int[n];
        Random r = new Random(23 + kind * 7 + motion * 13);
        float k = w / 1280f;
        for (int i = 0; i < n; i++) {
            int layer = i % 3;
            cloudL[i] = layer;
            if (layer == 0) {           // far, small and slow
                cloudS[i] = 0.50f + 0.25f * r.nextFloat();
                cloudY[i] = h * (0.035f + 0.155f * r.nextFloat());
                cloudV[i] = (4f + 3f * r.nextFloat()) * k;
            } else if (layer == 1) {    // middle
                cloudS[i] = 0.80f + 0.30f * r.nextFloat();
                cloudY[i] = h * (0.085f + 0.185f * r.nextFloat());
                cloudV[i] = (7f + 4f * r.nextFloat()) * k;
            } else {                    // near, large and fast
                cloudS[i] = 1.10f + 0.35f * r.nextFloat();
                cloudY[i] = h * (0.155f + 0.205f * r.nextFloat());
                cloudV[i] = (11f + 6f * r.nextFloat()) * k;
            }
            cloudX[i] = r.nextFloat() * w * 1.3f - w * 0.15f;
        }
    }

    /** One soft cloud puff drawn from a few radial gradients. */
    private static Bitmap makeCloud(int size) {
        int w = size * 2;
        Bitmap b = Bitmap.createBitmap(w, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float[][] blobs = {{0.28f, 0.64f, 0.26f}, {0.46f, 0.46f, 0.33f}, {0.66f, 0.56f, 0.30f},
                {0.82f, 0.66f, 0.22f}, {0.38f, 0.72f, 0.23f}, {0.58f, 0.74f, 0.24f},
                {0.54f, 0.58f, 0.32f}};
        for (float[] bl : blobs) {
            float cx = bl[0] * w;
            float cy = bl[1] * size;
            float r = bl[2] * size;
            p.setShader(new RadialGradient(cx, cy, r, new int[]{0xD0FFFFFF, 0x70FFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, p);
        }
        return b;
    }

    /** A high-resolution procedural moon: maria, rim-lit craters, regolith grain and a dark limb. */
    private static Bitmap makeMoon(int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float cx = size * 0.5f, cy = size * 0.5f, r = size * 0.47f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(cx - r * 0.16f, cy - r * 0.20f, r * 1.30f,
                new int[]{0xFFFFFEF9, 0xFFFBF7EC, 0xFFE7E2D5, 0xFFC6C1B4},
                new float[]{0f, 0.46f, 0.80f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, p);
        p.setShader(null);

        // broad albedo mottling: brighter highlands and a few darker plains under the maria
        Random alb = new Random(9);
        for (int k = 0; k < 34; k++) {
            float ang = alb.nextFloat() * 6.283185f;
            float dist = (float) Math.sqrt(alb.nextFloat()) * r * 0.90f;
            float mx = cx + (float) Math.cos(ang) * dist;
            float my = cy + (float) Math.sin(ang) * dist;
            float mr = r * (0.07f + 0.22f * alb.nextFloat());
            boolean light = alb.nextBoolean();
            int col = light ? 0x16FFFFFF : 0x1208090C;
            p.setShader(new RadialGradient(mx, my, mr,
                    new int[]{col, 0x00000000}, null, Shader.TileMode.CLAMP));
            c.drawCircle(mx, my, mr, p);
        }
        p.setShader(null);

        float[][] maria = {
                {0.40f, 0.33f, 0.20f, 0.55f}, {0.30f, 0.46f, 0.15f, 0.42f},
                {0.48f, 0.50f, 0.16f, 0.44f}, {0.57f, 0.37f, 0.12f, 0.38f},
                {0.38f, 0.62f, 0.11f, 0.35f}, {0.62f, 0.57f, 0.10f, 0.30f},
                {0.25f, 0.58f, 0.09f, 0.28f}, {0.66f, 0.44f, 0.08f, 0.26f},
                {0.44f, 0.22f, 0.08f, 0.24f}, {0.55f, 0.66f, 0.07f, 0.22f}
        };
        for (float[] m : maria) {
            float mx = cx + (m[0] - 0.5f) * 2f * r;
            float my = cy + (m[1] - 0.5f) * 2f * r;
            float mr = m[2] * r;
            int a = Math.round(255 * Math.min(0.66f, m[3] * 1.18f));
            p.setShader(new RadialGradient(mx, my, mr,
                    new int[]{(a << 24) | 0x34363E, ((a * 2 / 3) << 24) | 0x34363E,
                            0x0034363E},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(mx, my, mr, p);
            p.setShader(null);
        }

        Random rr = new Random(42);
        for (int k = 0; k < 165; k++) {
            float ang = rr.nextFloat() * 6.283185f;
            float dist = (float) Math.sqrt(rr.nextFloat()) * r * 0.94f;
            float mx = cx + (float) Math.cos(ang) * dist;
            float my = cy + (float) Math.sin(ang) * dist;
            float cr = r * (0.0035f + 0.048f * rr.nextFloat() * rr.nextFloat());
            drawMoonCrater(c, p, mx, my, cr);
        }
        drawMoonCrater(c, p, cx - r * 0.12f, cy + r * 0.16f, r * 0.070f);
        drawMoonCrater(c, p, cx + r * 0.21f, cy + r * 0.31f, r * 0.055f);
        drawMoonCrater(c, p, cx - r * 0.31f, cy + r * 0.34f, r * 0.045f);
        drawMoonCrater(c, p, cx - r * 0.39f, cy - r * 0.10f, r * 0.040f);

        // Tycho and its bright ejecta rays
        float tx = cx + r * 0.18f, ty = cy + r * 0.42f;
        drawMoonCrater(c, p, tx, ty, r * 0.052f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.8f, size / 520f));
        p.setColor(0x12FFFFFF);
        for (int k = 0; k < 16; k++) {
            double ang = k * Math.PI * 2 / 16 + 0.2;
            float len = r * (0.10f + 0.24f * rr.nextFloat());
            c.drawLine(tx, ty, tx + (float) Math.cos(ang) * len,
                    ty + (float) Math.sin(ang) * len, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(tx, ty, r * 0.15f,
                new int[]{0x28FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        c.drawCircle(tx, ty, r * 0.15f, p);
        p.setShader(null);

        // Copernicus: a second ray crater in the Oceanus Procellarum
        float kx = cx - r * 0.20f, ky = cy + r * 0.12f;
        drawMoonCrater(c, p, kx, ky, r * 0.045f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.7f, size / 640f));
        p.setColor(0x10FFFFFF);
        for (int k = 0; k < 14; k++) {
            double ang = k * Math.PI * 2 / 14 - 0.35;
            float len = r * (0.06f + 0.17f * rr.nextFloat());
            c.drawLine(kx, ky, kx + (float) Math.cos(ang) * len,
                    ky + (float) Math.sin(ang) * len, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(kx, ky, r * 0.11f,
                new int[]{0x1CFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        c.drawCircle(kx, ky, r * 0.11f, p);
        p.setShader(null);

        // fine regolith grain
        for (int k = 0; k < 2600; k++) {
            float ang = rr.nextFloat() * 6.283185f;
            float dist = (float) Math.sqrt(rr.nextFloat()) * r * 0.98f;
            float x = cx + (float) Math.cos(ang) * dist;
            float y = cy + (float) Math.sin(ang) * dist;
            p.setColor(rr.nextBoolean() ? 0x0AFFFFFF : 0x0A000000);
            c.drawCircle(x, y, Math.max(0.55f, size / 800f), p);
        }

        // limb darkening makes the disc read as a sphere
        p.setShader(new RadialGradient(cx, cy, r,
                new int[]{0x00000000, 0x00000000, 0x1E000000, 0x56000000},
                new float[]{0f, 0.62f, 0.88f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, p);
        p.setShader(null);
        return b;
    }

    private static Bitmap makeShadow(int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(w * 0.5f, h * 0.5f, w * 0.5f,
                new int[]{0xFF000000, 0xB0000000, 0x00000000},
                new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
        c.drawOval(new RectF(0f, 0f, w, h), p);
        return b;
    }

    private static void drawMoonCrater(Canvas c, Paint p, float x, float y, float cr) {
        if (cr < 0.6f) return;
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(x, y, cr,
                new int[]{0x00000000, 0x0A000000, 0x32000000, 0x00000000},
                new float[]{0f, 0.40f, 0.86f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, cr, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.7f, cr * 0.10f));
        RectF rect = new RectF(x - cr, y - cr, x + cr, y + cr);
        p.setColor(0x38FFFFFF);
        c.drawArc(rect, 190f, 115f, false, p);
        p.setColor(0x30000000);
        c.drawArc(rect, 10f, 115f, false, p);
        if (cr > 12f) {
            // a faint central peak in the larger craters
            p.setStyle(Paint.Style.FILL);
            p.setShader(new RadialGradient(x, y, cr * 0.26f,
                    new int[]{0x22FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, cr * 0.26f, p);
            p.setShader(null);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** A soft teardrop sprite: pointed tail, rounded head, brighter towards the head. */
    private static Bitmap makeDrop() {
        int w = 36, h = 112;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float cx = w * 0.5f;
        Path p = new Path();
        p.moveTo(cx, 2f);
        p.cubicTo(cx + w * 0.30f, h * 0.28f, cx + w * 0.50f, h * 0.66f,
                cx + w * 0.30f, h * 0.88f);
        p.cubicTo(cx + w * 0.18f, h * 0.99f, cx - w * 0.18f, h * 0.99f,
                cx - w * 0.30f, h * 0.88f);
        p.cubicTo(cx - w * 0.50f, h * 0.66f, cx - w * 0.30f, h * 0.28f, cx, 2f);
        p.close();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0x00E8F2FF, 0x30E8F2FF, 0x9AE8F2FF, 0xF2F4FAFF},
                new float[]{0f, 0.30f, 0.70f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(p, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, w * 0.06f));
        paint.setColor(0x55FFFFFF);
        Path hl = new Path();
        hl.moveTo(cx - w * 0.10f, h * 0.22f);
        hl.cubicTo(cx - w * 0.18f, h * 0.45f, cx - w * 0.16f, h * 0.68f,
                cx - w * 0.04f, h * 0.86f);
        c.drawPath(hl, paint);
        return b;
    }

    // ------------------------------------------------------------------ sky state

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private void computeSky(int w, int h) {
        Calendar cal = Calendar.getInstance();
        double minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60.0;
        double rise = 6 * 60;
        double set = 18 * 60;
        try {
            double[] s = TiggoTheme.sunTimes(getContext(), cal);
            if (!Double.isNaN(s[0])) {
                rise = s[0];
                set = s[1];
                if (set <= rise) set += 24 * 60;
            } else if (s[1] > 0) {
                rise = 0;
                set = 24 * 60;
            } else {
                rise = 12 * 60;
                set = 12 * 60 + 1;
            }
        } catch (Throwable ignored) {
            // keep 6..18
        }
        if (forced == TiggoTheme.THEME_DAY) minute = (rise + set) / 2;
        else if (forced == TiggoTheme.THEME_DAWN) minute = rise + 25;
        else if (forced == TiggoTheme.THEME_NIGHT) minute = (set + 24 * 60 + rise) / 2;
        if (minute < rise - 12 * 60) minute += 24 * 60;

        double dayLen = Math.max(1, set - rise);
        double p = (minute - rise) / dayLen;           // 0..1 while the sun is up
        sunUp = p >= 0 && p <= 1;
        float alt = (float) Math.sin(Math.PI * clamp01((float) p));
        horizonY = h * 0.74f;
        float arc = h * 0.58f;
        bodyR = h * 0.055f;
        sunX = (float) (w * (0.06 + 0.88 * clamp01((float) p)));
        sunY = horizonY - arc * alt;

        // the moon runs across the night
        double nightLen = 24 * 60 - dayLen;
        double q = (minute - set) / nightLen;
        if (q < 0) q += 24 * 60 / nightLen;
        q = q % 1.0;
        moonX = (float) (w * (0.08 + 0.84 * q));
        moonY = (float) (horizonY - arc * 0.85 * Math.sin(Math.PI * q));

        // twilight: a little over an hour each side of sunrise and sunset
        double toEdge = Math.min(Math.abs(minute - rise), Math.abs(minute - set));
        float tw = (float) clamp01(1f - (float) toEdge / 70f);
        float d;
        if (sunUp) {
            d = 0.32f + 0.68f * (float) Math.pow(alt, 0.55);
        } else {
            float f = (float) clamp01(1f - (float) toEdge / 80f);
            d = 0.32f * f * f;
        }
        dayness = d;
        warmth = tw;
        moonPhase = moonPhase(cal);

        int[] night = {0xFF03071A, 0xFF0A1533, 0xFF16244A};
        int[] dawn = {0xFF2A2C6E, 0xFFC2567E, 0xFFFFAE6A};
        int[] day = {0xFF1766C9, 0xFF52A8F3, 0xFFC4E7FF};
        int[] c = new int[3];
        for (int i = 0; i < 3; i++) {
            int base = mix(night[i], day[i], d);
            c[i] = mix(base, dawn[i], tw * (sunUp ? 0.85f : 0.72f));
        }
        float grey = kind == OVERCAST || kind == RAIN ? 0.55f : (kind == STORM ? 0.7f
                : (kind == HAIL ? 0.76f : (kind == FOG ? 0.6f : (kind == SNOW ? 0.45f : 0f))));
        if (grey > 0) {
            for (int i = 0; i < 3; i++) {
                int lum = luminance(c[i]);
                c[i] = mix(c[i], Color.rgb(lum, lum, Math.min(255, lum + 8)), grey);
            }
        }
        top = c[0];
        mid = c[1];
        bottom = c[2];
        lakeShader = null;
        ridgeSig = 0;
    }

    private static double moonPhase(Calendar cal) {
        // days since a known new moon (2000-01-06 18:14 UTC), synodic month 29.53 days
        double days = (cal.getTimeInMillis() - 947182440000L) / 86400000.0;
        double ph = (days / 29.530588853) % 1.0;
        return ph < 0 ? ph + 1 : ph;
    }

    private static int luminance(int c) {
        return Math.round(Color.red(c) * 0.3f + Color.green(c) * 0.59f + Color.blue(c) * 0.11f);
    }

    static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    private float speed() {
        return motion == MOTION_CALM ? 0.55f : (motion == MOTION_LIVELY ? 1.4f : 1f);
    }

    /** Wind the scene actually feels: the "Ветер" scene blows hard even on a calm forecast. */
    private float windPower() {
        if (kind == WIND) return Math.max(wind, 56);
        if (kind == STORM) return Math.max(wind, 44);
        if (kind == HAIL) return Math.max(wind, 40);
        return wind;
    }

    /** True when the trees should carry snow (winter weather or a freezing forecast). */
    private boolean snowy() {
        return kind == SNOW || (temp <= 1 && kind != RAIN && kind != STORM && kind != HAIL);
    }

    private Bitmap treeBmp(int art) {
        return snowy() && treeSpriteSnow.length > 0 ? treeSpriteSnow[art] : treeSprite[art];
    }

    // ------------------------------------------------------------------ drawing

    @Override protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;
        long now = SystemClock.uptimeMillis();
        if (now - lastSky > 30000 || skyShader == null) {
            computeSky(w, h);
            lastSky = now;
            bodyGlow = null;
        }
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        float t = now / 1000f;
        // an hour is enough for the calendar season to roll over on a launcher left running
        if (now - lastSeasonCheck > 3600000) {
            lastSeasonCheck = now;
            updateSeason(false);
        }

        int sig = top ^ (mid * 31) ^ (bottom * 17) ^ h;
        if (skyShader == null || sig != shaderFor) {
            skyShader = new LinearGradient(0, 0, 0, h * 0.8f, new int[]{top, mid, bottom},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
            shaderFor = sig;
            bodyGlow = null;
        }
        if (bodyGlow == null) {
            buildShaders(w, h);
        }

        paint.setShader(skyShader);
        paint.setAlpha(255);
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        // a warm horizon glow on the side of the sun: dawn and sunset fire
        if (sunHaze != null) {
            float a = warmth * (sunUp ? 1f : 0.45f)
                    * (kind >= OVERCAST && kind != WIND ? 0.5f : 1f);
            if (a > 0.01f) {
                paint.setShader(sunHaze);
                paint.setAlpha(Math.round(255 * a));
                c.drawRect(0, 0, w, h, paint);
                paint.setShader(null);
                paint.setAlpha(255);
            }
        }

        drawMilkyWay(c, w, h, t);
        drawStars(c, h, t);
        if (sunUp) drawSun(c);
        else drawMoon(c, moonX, moonY, bodyR * 1.02f,
                kind >= OVERCAST && kind != WIND ? 0.55f : 1f);
        drawRainbow(c, w, h);
        drawClouds(c, w, h, dt);
        drawFog(c, w, h, t);
        drawBirds(c, w, h, now, t);
        drawShootingStar(c, w, h, now);
        drawLightning(c, w, h, now);
        // the landscape floats above the dock: the shore is raised, and the lake is poured
        // back in up to the very bottom edge, so the bar rests on the water, not on the trees
        int landSave = sceneLift > 0.5f ? c.save() : -1;
        if (landSave >= 0) c.translate(0f, -sceneLift);
        drawRidges(c, w, h);
        drawSnowCaps(c, w, h);
        drawBank(c, w, h);
        drawCabin(c, w, h, t);
        drawTrees(c, w, h, t);
        drawPerchedBirds(c, w, h, now, t);
        // the distant shower is drawn over the crowns, but dim and small, so it reads as depth
        // and its drops visibly stop on the near trees and on the hut roof
        drawPrecipitation(c, w, h, dt, t, true);
        drawFarImpacts(c, w, h, t);
        drawHaze(c, w, h);
        if (landSave >= 0) c.restoreToCount(landSave);

        drawWater(c, w, h, t);

        int lightSave = sceneLift > 0.5f ? c.save() : -1;
        if (lightSave >= 0) c.translate(0f, -sceneLift);
        drawCityLights(c, w, h, t);
        if (lightSave >= 0) c.restoreToCount(lightSave);

        drawFireflies(c, w, h, t);
        drawSplashes(c, h, t);
        drawGroundSplashes(c, w, h, t);
        drawPrecipitation(c, w, h, dt, t, false);
        drawLeaves(c, w, h, dt, t);

        paint.setShader(shade);
        c.drawRect(0, h * 0.7f, w, h, paint);
        paint.setShader(null);

        if (running && isShown()) {
            // precipitation and meteors need a smooth picture; slow clouds look the same at 12 fps
            boolean leavesVisible = leafX.length > 0
                    && (kind == WIND || kind == STORM || kind == HAIL || dayness >= 0.22f);
            boolean busy = px.length > 0 || hailX.length > 0 || leavesVisible
                    || flash > 0.01f || shootStart >= 0 || birdsStart >= 0
                    || smokeSprite != null;
            long frame = busy ? (motion == MOTION_LIVELY ? 33 : 40)
                    : (motion == MOTION_CALM ? 90 : 80);
            long wait = frame - (SystemClock.uptimeMillis() - now);
            if (wait > 4) postInvalidateDelayed(wait);
            else postInvalidateOnAnimation();
        }
    }

    private void buildShaders(int w, int h) {
        float a = kind >= OVERCAST && kind != WIND ? 0.35f : 1f;
        int core = mix(0xFFFFF4C8, 0xFFFFC27A, warmth);
        if (sunUp) {
            bodyGlow = new RadialGradient(sunX, sunY, bodyR * 5f,
                    new int[]{(Math.round(0x90 * a) << 24) | (core & 0xFFFFFF), 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
        } else {
            float r = bodyR * 1.02f;
            bodyGlow = new RadialGradient(moonX, moonY, r * 4.6f,
                    new int[]{(Math.round(0x66 * (kind >= OVERCAST && kind != WIND ? 0.5f : 1f)) << 24) | 0xE6ECFF, 0x00FFFFFF},
                    null, Shader.TileMode.CLAMP);
        }
        int hz = bottom & 0xFFFFFF;
        haze = new LinearGradient(0, h * 0.5f, 0, h * 0.85f,
                new int[]{hz, (0x40 << 24) | hz, 0x00000000}, new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP);
        shade = new LinearGradient(0, h * 0.7f, 0, h, 0x00000000, 0x66000000, Shader.TileMode.CLAMP);
        int glowCol = mix(0xFFFFD9A0, core, 0.4f);
        sunHaze = new RadialGradient(sunX, horizonY, Math.max(w * 0.62f, h * 0.58f),
                new int[]{(0x70 << 24) | (glowCol & 0xFFFFFF), 0x00000000}, null, Shader.TileMode.CLAMP);
        milkyShader = new LinearGradient(0, h * 0.06f, 0, h * 0.54f,
                new int[]{0x00C9D8FF, 0x38C9D8FF, 0x00C9D8FF}, null, Shader.TileMode.CLAMP);
        fogShader = new LinearGradient(0, -h * 0.09f, 0, h * 0.09f,
                new int[]{0x00FFFFFF, 0x55FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        lakeShader = null;
        int ct = mix(mix(0xFF465274, 0xFFFFFFFF, dayness), 0xFFFFC9A8, warmth * 0.6f);
        if (kind == OVERCAST || kind == RAIN || kind == STORM || kind == HAIL) {
            ct = mix(ct, 0xFF7B8394, 0.5f);
        }
        if (kind == SNOW) ct = mix(ct, 0xFFE8EEF7, 0.35f);
        cloudTint = new android.graphics.PorterDuffColorFilter(ct, android.graphics.PorterDuff.Mode.MULTIPLY);
        // smoke stays readable in every scene: light grey by day, cool grey by night
        int smokeCol = mix(0xFF8A93A4, 0xFFD3D8E0, dayness);
        smokeTint = new android.graphics.PorterDuffColorFilter(smokeCol,
                android.graphics.PorterDuff.Mode.MULTIPLY);
    }

    private void drawStars(Canvas c, int h, float t) {
        float starA = Math.max(0f, 1f - dayness * 2f)
                * (kind >= OVERCAST && kind != WIND ? 0.3f : 1f);
        if (starA <= 0.02f) return;
        int n = starPhase.length;
        for (int g = 0; g < 3; g++) {
            float a = starA * (g == 0 ? 0.55f : (g == 1 ? 0.8f : 1f))
                    * (0.88f + 0.12f * (float) Math.sin(t * (0.16f + g * 0.09f) + g * 2.1f));
            star.setAlpha(Math.round(255 * clamp01(a)));
            star.setStrokeWidth(Math.max(1.5f, h / 360f) * (g == 0 ? 0.8f : (g == 1 ? 1f : 1.4f)));
            star.setColor(g == 1 ? 0xFFFFE8C6 : Color.WHITE);
            int cnt = 0;
            for (int i = g; i < n; i += 3) {
                pointBuf = ensure(pointBuf, (cnt + 1) * 2);
                pointBuf[cnt * 2] = starXY[i * 2];
                pointBuf[cnt * 2 + 1] = starXY[i * 2 + 1];
                cnt++;
            }
            c.drawPoints(pointBuf, 0, cnt * 2, star);
        }
    }

    private void drawMilkyWay(Canvas c, int w, int h, float t) {
        float starA = Math.max(0f, 1f - dayness * 2f) * (kind >= OVERCAST ? 0.25f : 1f);
        float a = starA * 0.55f;
        if (a <= 0.02f) return;
        if (milkyShader != null) {
            paint.setShader(milkyShader);
            paint.setAlpha(Math.round(255 * a * 0.55f));
            c.save();
            c.rotate(-18f, w / 2f, h * 0.30f);
            c.drawRect(-w * 0.3f, h * 0.02f, w * 1.3f, h * 0.58f, paint);
            c.restore();
            paint.setShader(null);
        }
        star.setColor(0xFFD7E2FF);
        star.setAlpha(Math.round(190 * a));
        star.setStrokeWidth(Math.max(1.2f, h / 520f));
        c.drawPoints(mwXY, 0, mwXY.length, star);
    }

    private void drawSun(Canvas c) {
        float a = kind >= OVERCAST && kind != WIND ? 0.35f : 1f;
        int core = mix(0xFFFFF4C8, 0xFFFFC27A, warmth);
        if (bodyGlow != null) {
            glow.setAlpha(255);
            glow.setShader(bodyGlow);
            c.drawCircle(sunX, sunY, bodyR * 5f, glow);
        }
        paint.setColor(core);
        paint.setAlpha(Math.round(255 * a));
        c.drawCircle(sunX, sunY, bodyR, paint);
        paint.setAlpha(255);
    }

    private void drawMoon(Canvas c, float x, float y, float r, float alpha) {
        if (moonSprite == null) return;
        if (bodyGlow != null) {
            glow.setAlpha(255);
            glow.setShader(bodyGlow);
            c.drawCircle(x, y, r * 4.6f, glow);
        }
        // a thin atmospheric halo, so the disc sits in the air instead of on a sticker
        line.setStyle(Paint.Style.STROKE);
        line.setShader(null);
        line.setColor(0xFFC9DBFF);
        line.setStrokeWidth(Math.max(1f, r * 0.030f));
        line.setAlpha(Math.round(16f * alpha));
        c.drawCircle(x, y, r * 1.075f, line);

        moonRect.set(x - r, y - r, x + r, y + r);
        paint.setShader(null);
        paint.setColorFilter(null);
        // a faint earthshine disc, so the dark side is alive instead of a black hole
        paint.setAlpha(Math.round(255 * alpha * 0.10f));
        c.drawBitmap(moonSprite, null, moonRect, paint);

        double ph = moonPhase;
        float lit = (float) ((1 - Math.cos(2 * Math.PI * ph)) / 2);  // 0 new .. 1 full
        if (lit > 0.004f) {
            buildMoonClip(x, y, r, ph, lit);
            int save = c.save();
            c.clipPath(moonClip);
            paint.setAlpha(Math.round(255 * alpha));
            c.drawBitmap(moonSprite, null, moonRect, paint);
            // a crisp sunlit limb: this is what makes the disc pop against the night sky
            line.setStyle(Paint.Style.STROKE);
            line.setColor(0xFFF6F9FF);
            line.setStrokeWidth(Math.max(1f, r * 0.028f));
            line.setAlpha(Math.round(150 * alpha));
            c.drawCircle(x, y, r * 0.985f, line);
            line.setColor(0xFFE8F0FF);
            line.setStrokeWidth(Math.max(1f, r * 0.070f));
            line.setAlpha(Math.round(26 * alpha));
            c.drawCircle(x, y, r * 0.955f, line);
            c.restoreToCount(save);
        }
        line.setAlpha(255);
        line.setStyle(Paint.Style.STROKE);
        paint.setAlpha(255);
    }

    /** Clips a full moon sprite down to the real illuminated part of the current phase. */
    private void buildMoonClip(float x, float y, float r, double ph, float lit) {
        moonClip.reset();
        float a = (float) (r * Math.abs(Math.cos(2 * Math.PI * ph)));
        a = Math.max(r * 0.006f, Math.min(r, a));
        boolean waxing = ph < 0.5;
        // outer limb: right half for waxing, left half for waning
        moonClip.arcTo(moonRect, -90f, waxing ? 180f : -180f, true);
        termRect.set(x - a, y - r, x + a, y + r);
        // terminator: an ellipse from the bottom back to the top
        float sweep;
        if (waxing) sweep = lit < 0.5f ? -180f : 180f;
        else sweep = lit < 0.5f ? 180f : -180f;
        moonClip.arcTo(termRect, 90f, sweep, false);
        moonClip.close();
    }

    private void drawClouds(Canvas c, int w, int h, float dt) {
        if (cloudSprite == null) return;
        float windK = 1f + Math.min(2.6f, windPower() / 32f);
        float sp = speed();
        for (int i = 0; i < cloudX.length; i++) {
            cloudX[i] += cloudV[i] * windK * sp * dt;
            float cw = cloudSprite.getWidth() * cloudS[i];
            if (cloudX[i] > w + cw * 0.1f) cloudX[i] = -cw;
        }
        paint.setColorFilter(cloudTint);
        for (int layer = 0; layer < 3; layer++) {
            for (int i = 0; i < cloudX.length; i++) {
                if (cloudL[i] != layer) continue;
                float cw = cloudSprite.getWidth() * cloudS[i];
                float ch = cloudSprite.getHeight() * cloudS[i];
                dst.set(cloudX[i], cloudY[i], cloudX[i] + cw, cloudY[i] + ch);
                int a = layer == 0 ? 95 : (layer == 1 ? 155 : 215);
                if (kind == CLEAR) a = Math.round(a * 0.58f);
                else if (kind == WIND) a = Math.round(a * 0.82f);
                else if (kind == FOG) a = Math.min(200, a + 15);
                paint.setAlpha(a);
                c.drawBitmap(cloudSprite, null, dst, paint);
                // sun-lit edge on the nearest clouds
                if (layer == 2 && sunUp && (kind <= CLOUDS || kind == WIND) && dayness > 0.35f) {
                    paint.setColorFilter(null);
                    paint.setAlpha(Math.round(26 * (1f - warmth * 0.4f)));
                    dst.offset(-h * 0.004f, -h * 0.004f);
                    c.drawBitmap(cloudSprite, null, dst, paint);
                    paint.setColorFilter(cloudTint);
                }
            }
        }
        paint.setColorFilter(null);
        paint.setAlpha(255);
    }

    private void drawFog(Canvas c, int w, int h, float t) {
        if (kind != FOG || fogShader == null) return;
        paint.setShader(fogShader);
        for (int i = 0; i < 3; i++) {
            float y = h * (0.42f + i * 0.13f) + (float) Math.sin(t * 0.12f + i * 1.7f) * h * 0.012f;
            paint.setAlpha(60 + i * 12);
            c.save();
            c.translate(0, y);
            c.drawRect(0, -h * 0.10f, w, h * 0.10f, paint);
            c.restore();
        }
        paint.setShader(null);
        paint.setAlpha(255);
    }

    private void drawRainbow(Canvas c, int w, int h) {
        if (!sunUp || warmth < 0.15f || !(kind == RAIN || kind == STORM)) return;
        float a = warmth * (kind == STORM ? 0.45f : 0.7f);
        float cx = w - sunX;
        float cy = h * 1.18f;
        float r = h * 0.92f;
        int[] cols = {0xFFFF7A7A, 0xFFFFD166, 0xFF7ED957, 0xFF5DA9FF, 0xFFB17AFF};
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Math.max(2f, h * 0.012f));
        for (int i = 0; i < cols.length; i++) {
            float rr = r - i * line.getStrokeWidth() * 1.15f;
            if (rr <= 0) break;
            rainbowRect.set(cx - rr, cy - rr, cx + rr, cy + rr);
            line.setColor(cols[i]);
            line.setAlpha(Math.round(42 * a));
            c.drawArc(rainbowRect, 200f, 140f, false, line);
        }
    }

    private void drawBirds(Canvas c, int w, int h, long now, float t) {
        if (birdsStart < 0) {
            if (nextBirds == 0) nextBirds = now + 8000 + rnd.nextInt(12000);
            if (now >= nextBirds) {
                if (dayness > 0.30f && kind != FOG) {
                    birdsStart = now;
                    birdsN = 3;                 // a small flock: exactly three birds
                    birdsY = h * (0.10f + 0.16f * rnd.nextFloat());
                    birdsRight = rnd.nextBoolean();
                    birdsSlope = (0.05f + 0.11f * rnd.nextFloat()) * (rnd.nextBoolean() ? 1f : -1f);
                    birdsDur = 30000 + rnd.nextInt(18000);
                    nextBirds = 0;
                } else {
                    nextBirds = now + 16000 + rnd.nextInt(22000);
                    return;
                }
            } else {
                return;
            }
        }
        float prog = (now - birdsStart) / (float) birdsDur;
        if (prog >= 1f) {
            birdsStart = -1;
            nextBirds = now + 12000 + rnd.nextInt(22000);
            return;
        }
        float dirX = birdsRight ? 1f : -1f;
        float span = 1.4f * w;
        float x = (birdsRight ? -0.18f : 1.18f) * w + dirX * span * prog;
        float y = birdsY + dirX * birdsSlope * span * prog;
        float alpha = 215 * Math.min(1f, prog * 6f) * Math.min(1f, (1f - prog) * 6f);
        float step = 34f * (w / 1280f);
        for (int i = 0; i < birdsN; i++) {
            // a loose formation: each bird keeps its own heading, height and wing beat
            float dev = (i - birdsN * 0.5f) * 0.035f + (float) Math.sin(t * 0.34f + i * 2.3f) * 0.024f;
            float heading = (float) Math.atan2(dirX * birdsSlope, dirX) + dev * 0.35f;
            float lag = i * step * 0.85f;
            float vOff = ((i % 2 == 0) ? 1f : -1f) * (i * 0.09f) * step;
            float bx = x - dirX * lag + (float) Math.sin(t * 0.22f + i * 2.1f) * step * 0.16f;
            float by = y - dirX * birdsSlope * lag + vOff
                    + (float) Math.sin(t * 0.38f + i * 1.7f) * h * 0.0035f
                    + (float) Math.sin(t * 1.15f + i * 1.7f) * h * 0.0011f;
            // smaller bodies again; the compact wings keep the real bird silhouette
            float size = h * (0.0092f + 0.0008f * (i % 3));
            // slow, soft wing beats with long glides, not a constant fast flutter
            float beat = t * (2.05f + 0.10f * i) + i * 2.1f;
            float amp = 0.58f + 0.42f * (float) Math.sin(t * 0.21f + i * 0.9f);
            float flap = (float) Math.sin(beat) * amp;
            drawBird(c, bx, by, size, heading, flap, Math.round(alpha), false);
        }
    }

    /**
     * A real bird silhouette: oval body, head with beak and eye, fan tail and two broad curved
     * wings. In flight the wings sweep up and down around the shoulders; {@code perched} draws the
     * bird sitting upright with folded wings and its feet on the anchor point.
     */
    private void drawBird(Canvas c, float x, float y, float s, float heading, float flap,
            int alpha, boolean perched) {
        int col = mix(0xFF101722, 0xFF2F3A49, dayness);
        int far = mix(col, 0xFF9FB4CE, 0.22f);
        int belly = mix(col, 0xFFD3DEEA, 0.42f);
        int tailCol = mix(col, 0xFF05080C, 0.28f);
        int beak = mix(col, 0xFFD9A24A, 0.72f);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(alpha);
        int save = c.save();
        c.translate(x, y);
        if (perched) {
            // sit facing left or right, feet on the perch
            c.scale(heading >= 0 ? 1f : -1f, 1f);
            float wing = 0.34f + 0.10f * Math.max(0f, flap);
            // tail first, behind the body
            paint.setColor(tailCol);
            birdPath.reset();
            birdPath.moveTo(-0.18f * s, -0.30f * s);
            birdPath.lineTo(-0.58f * s, 0.06f * s);
            birdPath.lineTo(-0.30f * s, 0.06f * s);
            birdPath.close();
            c.drawPath(birdPath, paint);
            // body with a shaded underside, a lighter breast and a lit shoulder
            paint.setColor(mix(col, 0xFF04070B, 0.40f));
            c.drawOval(-0.32f * s, -0.96f * s, 0.30f * s, 0.13f * s, paint);
            paint.setColor(col);
            c.drawOval(-0.32f * s, -1.00f * s, 0.30f * s, 0.08f * s, paint);
            paint.setColor(belly);
            c.drawOval(-0.12f * s, -0.88f * s, 0.24f * s, -0.12f * s, paint);
            paint.setColor(mix(col, 0xFF8EA4BC, 0.30f));
            paint.setAlpha(Math.round(alpha * 0.6f));
            c.drawOval(-0.27f * s, -0.95f * s, 0.05f * s, -0.55f * s, paint);
            paint.setAlpha(alpha);
            // folded wing with a few feather tips
            paint.setColor(far);
            birdPath.reset();
            birdPath.moveTo(-0.02f * s, -0.84f * s);
            birdPath.quadTo(-0.44f * wing * s, -0.42f * s, -0.12f * s, -0.04f * s);
            birdPath.quadTo(0.24f * wing * s, -0.44f * s, -0.02f * s, -0.84f * s);
            c.drawPath(birdPath, paint);
            line.setStyle(Paint.Style.STROKE);
            line.setColor(mix(col, 0xFF9FB4CE, 0.30f));
            line.setStrokeWidth(Math.max(0.6f, s * 0.028f));
            line.setAlpha(Math.round(alpha * 0.45f));
            for (int i = 0; i < 3; i++) {
                float k = 0.34f + i * 0.17f;
                c.drawLine(-0.04f * s, -0.78f * s,
                        -0.36f * s * k, -0.42f * s + i * 0.10f * s, line);
            }
            // head, beak and eye
            paint.setColor(col);
            c.drawCircle(0.16f * s, -1.04f * s, 0.23f * s, paint);
            paint.setColor(mix(col, 0xFFDCE8F5, 0.30f));
            paint.setAlpha(Math.round(alpha * 0.7f));
            c.drawCircle(0.19f * s, -1.09f * s, 0.115f * s, paint);
            paint.setAlpha(alpha);
            paint.setColor(beak);
            birdPath.reset();
            birdPath.moveTo(0.34f * s, -1.09f * s);
            birdPath.lineTo(0.57f * s, -1.00f * s);
            birdPath.lineTo(0.34f * s, -0.95f * s);
            birdPath.close();
            c.drawPath(birdPath, paint);
            paint.setColor(0xFFE9F0FA);
            paint.setAlpha(Math.round(alpha * 0.8f));
            c.drawCircle(0.23f * s, -1.10f * s, Math.max(0.6f, s * 0.028f), paint);
            paint.setAlpha(alpha);
            // feet
            line.setStyle(Paint.Style.STROKE);
            line.setColor(mix(col, 0xFF8A7A62, 0.45f));
            line.setStrokeWidth(Math.max(0.9f, s * 0.050f));
            line.setAlpha(alpha);
            c.drawLine(-0.10f * s, 0.02f * s, -0.10f * s, 0.13f * s, line);
            c.drawLine(0.09f * s, 0.02f * s, 0.09f * s, 0.13f * s, line);
            c.restoreToCount(save);
            paint.setAlpha(255);
            return;
        }

        c.rotate((float) Math.toDegrees(heading));
        float up = clamp01(0.5f + 0.5f * flap);       // 0 wings down .. 1 wings up
        // compact wings: the body stays small and the wings no longer dominate the silhouette
        float span = s * (0.50f + 0.48f * up);
        float sweep = s * (0.09f - 0.14f * up);
        // a tiny body pitch on the stroke, so the bird rocks instead of gliding like a cut-out
        c.rotate((float) Math.toDegrees(flap * 0.045f));

        // the far wing sits behind the body: a touch smaller, cooler and lower-contrast
        drawWing(c, s * 0.94f, span * 0.93f, sweep * 0.90f, -1f, far);
        drawWingLight(c, s * 0.94f, span * 0.93f, sweep * 0.90f, -1f,
                mix(far, 0xFFE4EEF9, 0.34f), Math.round(alpha * 0.55f));
        paint.setAlpha(alpha);
        // fan tail, in two layers so the feathers read as a fan and not one flat slab
        paint.setColor(tailCol);
        birdPath.reset();
        birdPath.moveTo(-0.42f * s, -0.05f * s);
        birdPath.lineTo(-1.12f * s, -0.25f * s);
        birdPath.lineTo(-1.02f * s, -0.03f * s);
        birdPath.lineTo(-1.14f * s, 0.17f * s);
        birdPath.lineTo(-0.40f * s, 0.10f * s);
        birdPath.close();
        c.drawPath(birdPath, paint);
        paint.setColor(mix(tailCol, 0xFFB9C9DE, 0.24f));
        birdPath.reset();
        birdPath.moveTo(-0.44f * s, -0.075f * s);
        birdPath.lineTo(-1.10f * s, -0.25f * s);
        birdPath.lineTo(-0.98f * s, -0.12f * s);
        birdPath.lineTo(-0.42f * s, 0.005f * s);
        birdPath.close();
        c.drawPath(birdPath, paint);
        // tail feather separations
        line.setStyle(Paint.Style.STROKE);
        line.setColor(mix(tailCol, 0xFFB9C9DE, 0.28f));
        line.setStrokeWidth(Math.max(0.5f, s * 0.014f));
        line.setAlpha(Math.round(alpha * 0.30f));
        c.drawLine(-0.52f * s, -0.02f * s, -1.06f * s, -0.16f * s, line);
        c.drawLine(-0.52f * s, 0.03f * s, -1.07f * s, 0.10f * s, line);
        // streamlined body: dark underside, warm back, pale belly and a sunlit shoulder
        paint.setColor(mix(col, 0xFF04070B, 0.42f));
        c.drawOval(-0.58f * s, -0.13f * s, 0.48f * s, 0.22f * s, paint);
        paint.setColor(col);
        c.drawOval(-0.58f * s, -0.18f * s, 0.48f * s, 0.16f * s, paint);
        paint.setColor(belly);
        c.drawOval(-0.34f * s, -0.02f * s, 0.42f * s, 0.155f * s, paint);
        paint.setColor(mix(col, 0xFF8EA4BC, 0.30f));
        paint.setAlpha(Math.round(alpha * 0.6f));
        c.drawOval(-0.46f * s, -0.175f * s, 0.16f * s, -0.015f * s, paint);
        paint.setAlpha(alpha);
        // neck blends into the head instead of butting against it
        paint.setColor(mix(col, 0xFF5A6D82, 0.18f));
        c.drawOval(0.32f * s, -0.205f * s, 0.56f * s, 0.065f * s, paint);
        // head, crown light, beak, eye
        paint.setColor(col);
        c.drawCircle(0.52f * s, -0.05f * s, 0.19f * s, paint);
        paint.setColor(mix(col, 0xFFDCE8F5, 0.32f));
        paint.setAlpha(Math.round(alpha * 0.7f));
        c.drawCircle(0.55f * s, -0.095f * s, 0.10f * s, paint);
        paint.setAlpha(alpha);
        paint.setColor(beak);
        birdPath.reset();
        birdPath.moveTo(0.67f * s, -0.085f * s);
        birdPath.lineTo(0.92f * s, -0.03f * s);
        birdPath.lineTo(0.67f * s, 0.03f * s);
        birdPath.close();
        c.drawPath(birdPath, paint);
        paint.setColor(0xFFE9F0FA);
        paint.setAlpha(Math.round(alpha * 0.7f));
        c.drawCircle(0.57f * s, -0.105f * s, Math.max(0.6f, s * 0.025f), paint);
        paint.setAlpha(alpha);
        // the near wing sits in front of the body, with a lit leading edge
        drawWing(c, s, span, sweep, 1f, col);
        drawWingLight(c, s, span, sweep, 1f,
                mix(col, 0xFF8EA4BC, 0.45f), Math.round(alpha * 0.65f));
        paint.setAlpha(alpha);
        // primary feather separations give the wing its real, fingered edge
        line.setStyle(Paint.Style.STROKE);
        line.setColor(mix(col, 0xFFC9D8EA, 0.30f));
        line.setStrokeWidth(Math.max(0.5f, s * 0.016f));
        line.setAlpha(Math.round(alpha * 0.34f));
        for (int i = 0; i < 3; i++) {
            float k = 0.58f + i * 0.12f;
            c.drawLine(0.18f * s, 0.03f * s,
                    -0.24f * s + sweep * k, span * (0.84f - i * 0.06f), line);
        }
        c.restoreToCount(save);
        paint.setAlpha(255);
    }

    /**
     * One long curved wing with four fingered primary tips, used for both the far and near wing.
     * The leading edge bows forward, the trailing edge sweeps back, so the silhouette reads as a
     * real bird rather than a flat triangle.
     */
    private void drawWing(Canvas c, float s, float span, float sweep, float side, int color) {
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        birdPath.reset();
        birdPath.moveTo(0.36f * s, side * 0.02f * s);
        birdPath.cubicTo(0.34f * s, side * 0.30f * span,
                0.12f * s + sweep * 0.55f, side * 0.66f * span,
                -0.14f * s + sweep, side * span);
        birdPath.lineTo(-0.25f * s + sweep * 0.96f, side * span * 0.975f);
        birdPath.lineTo(-0.30f * s + sweep * 0.96f, side * span * 0.905f);
        birdPath.lineTo(-0.38f * s + sweep * 0.90f, side * span * 0.940f);
        birdPath.lineTo(-0.43f * s + sweep * 0.90f, side * span * 0.862f);
        birdPath.lineTo(-0.50f * s + sweep * 0.83f, side * span * 0.888f);
        birdPath.lineTo(-0.55f * s + sweep * 0.80f, side * span * 0.800f);
        birdPath.cubicTo(-0.40f * s, side * 0.52f * span,
                -0.16f * s, side * 0.22f * span,
                -0.10f * s, side * 0.03f * s);
        birdPath.close();
        c.drawPath(birdPath, paint);
    }

    /**
     * A soft light stroke along the leading edge of a wing, drawn after the fill. It gives the wing
     * a rounded, catching-the-sun look instead of the flat cardboard triangle.
     */
    private void drawWingLight(Canvas c, float s, float span, float sweep, float side,
            int color, int alpha) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(0.6f, s * 0.060f));
        paint.setColor(color);
        paint.setAlpha(alpha);
        birdPath.reset();
        birdPath.moveTo(0.35f * s, side * 0.03f * s);
        birdPath.cubicTo(0.33f * s, side * 0.30f * span,
                0.12f * s + sweep * 0.55f, side * 0.62f * span,
                -0.12f * s + sweep, side * span * 0.965f);
        c.drawPath(birdPath, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeCap(Paint.Cap.BUTT);
    }

    /**
     * A perched bird sits for a while, then launches toward the nearest edge and flies all the way
     * off the screen (it never blinks out in mid-air), stays away, and finally glides back in from
     * beyond the edge to land on its crown.
     */
    private void drawPerchedBirds(Canvas c, int w, int h, long now, float t) {
        int n = perchTree.length;
        if (n == 0 || dayness < 0.24f) return;
        int alphaBase = Math.round(225 * Math.min(1f, dayness * 1.5f));
        final float period = 52f;
        for (int i = 0; i < n; i++) {
            int ti = perchTree[i];
            if (ti >= treeX.length) continue;
            placeTree(ti, t, h);
            Bitmap bmp = treeBmp(treeArt[ti]);
            tmpPt[0] = perchPX[i] * bmp.getWidth();
            tmpPt[1] = perchPY[i] * bmp.getHeight();
            treeMatrix.mapPoints(tmpPt);
            float px = tmpPt[0], py = tmpPt[1];
            float dir = px < w * 0.5f ? -1f : 1f;
            float u = (t + perchPhase[i]) % period;
            if (u < 24f) {
                float bob = (float) Math.sin(t * 1.3f + i * 2.1f) * h * 0.0007f;
                float shuffle = (float) Math.max(0f,
                        Math.sin(t * 1.9f + i * 1.7f) - 0.94f) * 3f;
                drawBird(c, px, py + bob, h * 0.0092f, dir, shuffle, alphaBase, true);
            } else if (u < 37f) {
                // takeoff: a slow, powerful climb that keeps going past the screen edge
                float k = (u - 24f) / 13f;
                float e = k * k;
                float travel = dir > 0 ? w * 1.20f - px : px + w * 0.20f;
                float bx = px + dir * travel * e;
                float by = py - h * (0.06f * k + 0.28f * e)
                        - (float) Math.sin(k * Math.PI) * h * 0.012f;
                float heading = (float) Math.atan2(-0.55f - 0.80f * k, dir);
                drawBird(c, bx, by, h * 0.0112f, heading,
                        (float) Math.sin(t * 8f + i * 0.9f), alphaBase, false);
            } else if (u > 45f) {
                // return: enters from beyond the edge and flares onto the perch
                float k = (u - 45f) / (period - 45f);
                float e = k * k * (3f - 2f * k);
                float startX = dir > 0 ? w * 1.20f : -w * 0.20f;
                float startY = py - h * 0.30f;
                float bx = startX + (px - startX) * e;
                float by = startY + (py - startY) * e - (float) Math.sin(e * Math.PI) * h * 0.018f;
                float dx = px - startX;
                float dy = py - startY;
                float heading = (float) Math.atan2(dy * (1f - e) + 0.15f, dx);
                drawBird(c, bx, by, h * 0.0112f, heading,
                        (float) Math.sin(t * 8f + i * 0.9f), alphaBase, false);
            }
        }
    }

    private void drawShootingStar(Canvas c, int w, int h, long now) {
        float starA = Math.max(0f, 1f - dayness * 2f)
                * (kind >= OVERCAST && kind != WIND ? 0.3f : 1f);
        if (shootStart < 0) {
            if (nextShoot == 0) nextShoot = now + 4000 + rnd.nextInt(7000);
            if (now >= nextShoot) {
                if (forceShoot || (starA > 0.25f && (kind <= OVERCAST || kind == WIND))) {
                    shootStart = now;
                    shootVis = forceShoot ? 1f : starA;
                    forceShoot = false;
                    shootX = w * (0.35f + 0.55f * rnd.nextFloat());
                    shootY = h * (0.05f + 0.22f * rnd.nextFloat());
                    float ang = (float) (Math.PI * (0.62 + 0.22 * rnd.nextDouble()));
                    float dist = (0.18f + 0.16f * rnd.nextFloat()) * Math.max(w, h * 1.6f);
                    shootDX = (float) (Math.cos(ang) * dist);
                    shootDY = (float) (Math.sin(ang) * dist);
                    shootDur = 600 + rnd.nextInt(500);
                    nextShoot = 0;
                } else {
                    nextShoot = now + 6000 + rnd.nextInt(8000);
                    return;
                }
            } else {
                return;
            }
        }
        float p = (now - shootStart) / (float) shootDur;
        if (p >= 1f) {
            shootStart = -1;
            int gap = motion == MOTION_CALM ? 24000 : (motion == MOTION_LIVELY ? 6000 : 12000);
            nextShoot = now + gap + rnd.nextInt(gap);
            return;
        }
        // bright from the first frame, then it burns out while it falls
        float fade = Math.min(1f, p * 14f) * (float) Math.pow(1f - p, 0.62) * shootVis;
        if (fade < 0.02f) return;
        float headX = shootX + shootDX * p;
        float headY = shootY + shootDY * p;

        // a soft halo around the head
        line.setStyle(Paint.Style.FILL);
        line.setColor(0xFFE4EEFF);
        line.setAlpha(Math.round(46 * fade));
        c.drawCircle(headX, headY, Math.max(7f, h / 96f), line);
        line.setAlpha(Math.round(96 * fade));
        c.drawCircle(headX, headY, Math.max(4.5f, h / 170f), line);

        // the tail, split into segments so it fades away behind the head
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeWidth(Math.max(2.2f, h / 300f));
        line.setColor(0xFFFFFFFF);
        for (int i = 0; i < 6; i++) {
            float t0 = p - (i + 1) * 0.040f;
            float t1 = p - i * 0.040f;
            if (t0 < 0f) break;
            line.setAlpha(Math.round(235 * fade * (1f - i * 0.155f)));
            c.drawLine(shootX + shootDX * t0, shootY + shootDY * t0,
                    shootX + shootDX * t1, shootY + shootDY * t1, line);
        }

        // the head itself is a clean, bright point
        line.setStyle(Paint.Style.FILL);
        line.setAlpha(Math.round(255 * fade));
        c.drawCircle(headX, headY, Math.max(3f, h / 220f), line);
        line.setStyle(Paint.Style.STROKE);
    }

    private void drawLightning(Canvas c, int w, int h, long now) {
        if (forceFlash) {
            strike(w, h, now);
            forceFlash = false;
        } else if ((kind == STORM || kind == HAIL) && now >= nextFlash) {
            strike(w, h, now);
        } else if (now - boltAt > 1500) {
            flash = 0f;
            return;
        }
        float e = (now - boltAt) / 1000f;
        flash = flashEnv(e);
        if (flash <= 0.008f) {
            flash = 0f;
            return;
        }

        // the cloud deck blinks as a whole, then the channel burns through it
        paint.setShader(null);
        paint.setColor(0xFFDCE9FF);
        paint.setAlpha(Math.round(70 * flash));
        c.drawRect(0, 0, w, h, paint);
        paint.setAlpha(255);

        if (e < 0.33f && bolt != null) {
            float fl = flash * (0.74f + 0.26f * (float) Math.sin(e * 95f));
            if (fl < 0f) fl = 0f;
            float w0 = Math.max(2.2f, h / 300f);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setColor(0xFFB9D4FF);
            line.setStrokeWidth(w0 * 7f);
            line.setAlpha(Math.round(24 * fl));
            c.drawPath(bolt, line);
            line.setStrokeWidth(w0 * 2.8f);
            line.setAlpha(Math.round(78 * fl));
            c.drawPath(bolt, line);
            line.setColor(0xFFFFFFFF);
            line.setStrokeWidth(w0);
            line.setAlpha(Math.round(242 * fl));
            c.drawPath(bolt, line);
            if (boltBranch != null) {
                line.setColor(0xFFE6F0FF);
                line.setStrokeWidth(Math.max(1.1f, w0 * 0.55f));
                line.setAlpha(Math.round(150 * fl));
                c.drawPath(boltBranch, line);
            }
            line.setStrokeCap(Paint.Cap.BUTT);
            if (boltGlow != null) {
                glow.setShader(boltGlow);
                glow.setAlpha(Math.round(255 * Math.min(1f, fl * 1.35f)));
                c.drawCircle(boltGroundX, boltGroundY, h * 0.13f, glow);
                glow.setAlpha(255);
            }
        }
    }

    /** Three quick pulses: a hard first strike, a bright return stroke, then a faint afterglow. */
    private static float flashEnv(float e) {
        if (e < 0f) return 0f;
        float a = e < 0.045f ? e / 0.045f : (float) Math.exp(-(e - 0.045f) * 15f);
        float b = 0f;
        if (e > 0.10f) {
            float d = e - 0.10f;
            b = 0.78f * (d < 0.03f ? d / 0.03f : (float) Math.exp(-(d - 0.03f) * 12f));
        }
        float c2 = 0f;
        if (e > 0.24f) c2 = 0.36f * (float) Math.exp(-(e - 0.24f) * 8f);
        return Math.min(1f, a + b + c2);
    }

    private void strike(int w, int h, long now) {
        boltAt = now;
        int gap = motion == MOTION_CALM ? 9000 : (motion == MOTION_LIVELY ? 2400 : 3800);
        nextFlash = now + gap + rnd.nextInt(gap + 3000);
        makeBolt(w, h);
    }

    /** A jagged main channel with forked branches and a glow where it hits the shore. */
    private void makeBolt(int w, int h) {
        Path main = new Path();
        Path br = new Path();
        float gx = Math.max(h * 0.45f,
                (groundY > 0 ? groundY : h * 0.875f) - sceneLift);
        float x = w * (0.18f + 0.64f * rnd.nextFloat());
        float y = h * 0.02f;
        main.moveTo(x, y);
        int segs = 14;
        float stepY = (gx - y) / segs;
        float drift = 0f;
        for (int s = 1; s <= segs; s++) {
            y += stepY;
            drift = drift * 0.70f + (rnd.nextFloat() - 0.5f) * w * 0.060f;
            x += drift;
            main.lineTo(x, y);
            if ((s == 3 || s == 5 || s == 7 || s == 9) && rnd.nextFloat() < 0.85f) {
                float bx = x, by = y;
                int limbs = 2 + rnd.nextInt(3);
                for (int b = 0; b < limbs; b++) {
                    br.moveTo(bx, by);
                    bx += (rnd.nextFloat() - 0.5f) * w * 0.09f;
                    by += stepY * (0.35f + 0.55f * rnd.nextFloat());
                    br.lineTo(bx, by);
                }
            }
        }
        bolt = main;
        boltBranch = br;
        boltGroundX = x;
        boltGroundY = gx;
        boltGlow = new RadialGradient(x, gx, h * 0.13f,
                new int[]{0x8CE8F2FF, 0x4489A8FF, 0x00000000},
                new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP);
    }

    /** The distant rock massif: cold shadowed stone, a bright snow cap and fine vertical seams. */
    private void drawGreatMountain(Canvas c, int w, int h) {
        if (greatMountain == null) return;
        int sig = (Math.round(dayness * 255f) << 18) ^ (Math.round(warmth * 255f) << 10)
                ^ (kind << 6) ^ Math.min(31, temp) ^ h;
        if (sig != greatSig || greatShader == null) {
            greatSig = sig;
            int dayRock = 0xFF73869D, nightRock = 0xFF101827, dawnRock = 0xFF69496A;
            int rock = mix(mix(nightRock, dayRock, dayness), dawnRock, warmth * 0.55f);
            if (kind == FOG) rock = mix(rock, bottom, 0.32f);
            if (kind == SNOW) rock = mix(rock, 0xFFAFC0D2, 0.22f);
            int lit = mix(rock, 0xFFD9E4EF, 0.26f + 0.20f * dayness);
            int dark = mix(rock, 0xFF03060C, 0.52f);
            greatShader = new LinearGradient(0, greatPeakY, w * 0.34f, h * 0.86f,
                    new int[]{lit, rock, dark}, new float[]{0f, 0.54f, 1f}, Shader.TileMode.CLAMP);
            int cliffLit = mix(rock, 0xFFFFFFFF, 0.12f);
            int cliffDark = mix(rock, 0xFF02040A, 0.62f);
            greatCliffShader = new LinearGradient(w * 0.02f, h * 0.30f, w * 0.20f, h * 0.62f,
                    new int[]{cliffLit, rock, cliffDark}, new float[]{0f, 0.46f, 1f}, Shader.TileMode.CLAMP);
            int snowLit = mix(0xFFFFFFFF, 0xFFEAF3FB, 0.32f);
            int snowDark = mix(rock, 0xFFFFFFFF, 0.58f);
            greatSnowShader = new LinearGradient(0, greatPeakY, 0, h * 0.45f,
                    new int[]{snowLit, 0xFFF4F8FC, mix(snowDark, rock, 0.35f)},
                    new float[]{0f, 0.56f, 1f}, Shader.TileMode.CLAMP);
        }

        paint.setShader(greatShader);
        paint.setAlpha(255);
        c.drawPath(greatMountain, paint);
        paint.setShader(greatCliffShader);
        c.drawPath(greatCliff, paint);
        paint.setShader(greatSnowShader);
        paint.setAlpha(Math.round(238f * (0.52f + 0.48f * dayness)));
        c.drawPath(greatSnow, paint);
        paint.setAlpha(255);

        // fine rock seams and snow gullies give the massif its scale
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeWidth(Math.max(1f, h / 820f));
        int seam = mix(mix(0xFF0A101C, 0xFF45566B, dayness), 0xFF4B334B, warmth * 0.5f);
        line.setColor(seam);
        line.setAlpha(kind == FOG ? 64 : 92);
        for (int i = 0; i < greatRock.length; i++) c.drawPath(greatRock[i], line);
        line.setColor(0xFFFFFFFF);
        line.setAlpha(kind == FOG ? 20 : 34);
        line.setStrokeWidth(Math.max(0.8f, h / 1500f));
        for (int i = 0; i < greatRock.length; i++) c.drawPath(greatRock[i], line);

        // a sun-facing rim along the summit and the top of the cliff
        line.setStrokeWidth(Math.max(1.2f, h / 520f));
        line.setColor(mix(0xFFFFFFFF, 0xFFFFE2B8, warmth * 0.7f));
        line.setAlpha(Math.round(70f + 100f * dayness + 40f * warmth));
        c.drawPath(greatSnow, line);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.BUTT);
        paint.setShader(null);
        paint.setAlpha(255);
    }

    private void drawRidges(Canvas c, int w, int h) {
        int sig = (Math.round(dayness * 200f) << 20) ^ (Math.round(warmth * 200f) << 12)
                ^ (kind << 8) ^ temp ^ h;
        if (sig != ridgeSig || ridgeShaders[0] == null) {
            ridgeSig = sig;
            int[] dayR = {0xFF5B7FA8, 0xFF3F5F85, 0xFF26405F};
            int[] nightR = {0xFF141E40, 0xFF0D1630, 0xFF070C1C};
            int[] dawnR = {0xFF7A4A7E, 0xFF52305E, 0xFF2C1A3C};
            for (int i = 0; i < 3; i++) {
                int col = mix(mix(nightR[i], dayR[i], dayness), dawnR[i], warmth * 0.75f);
                if (kind == FOG) col = mix(col, bottom, 0.45f - i * 0.1f);
                if (kind == SNOW) col = mix(col, 0xFF9FB4C9, 0.25f);
                int light = mix(col, 0xFFFFFFFF, 0.10f + 0.05f * (1f - dayness));
                int dark = mix(col, 0xFF02040A, 0.34f);
                ridgeShaders[i] = new LinearGradient(0, ridgeTop[i], 0, h * 0.97f,
                        light, dark, Shader.TileMode.CLAMP);
            }
        }
        for (int i = 0; i < 3; i++) {
            if (ridges[i] == null) continue;
            paint.setShader(ridgeShaders[i]);
            paint.setAlpha(255);
            c.drawPath(ridges[i], paint);
        }
        paint.setShader(null);

        // a soft sun-facing rim on the crest makes the ridges read as real rock
        float rimA = 0.12f + dayness * 0.55f + warmth * 0.35f;
        if (rimA > 0.08f) {
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(Math.max(1.2f, h / 520f));
            line.setColor(mix(0xFFFFFFFF, 0xFFFFD9A0, warmth * 0.8f));
            line.setAlpha(Math.round(90 * Math.min(1f, rimA)));
            for (int i = 0; i < 3; i++) {
                if (crests[i] != null) c.drawPath(crests[i], line);
            }
        }
        // and the strike itself runs a cold highlight along every crest
        if (flash > 0.04f) {
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(Math.max(1.4f, h / 420f));
            line.setColor(0xFFEAF2FF);
            line.setAlpha(Math.round(160 * flash));
            for (int i = 0; i < 3; i++) {
                if (crests[i] != null) c.drawPath(crests[i], line);
            }
        }
        line.setStyle(Paint.Style.STROKE);
    }

    private void drawSnowCaps(Canvas c, int w, int h) {
        float cap = kind == SNOW ? 0.92f
                : (temp <= 1 && kind != RAIN && kind != STORM && kind != HAIL ? 0.55f : 0f);
        if (cap <= 0f) return;
        int sig = (Math.round(cap * 100f) << 8) ^ h;
        if (sig != snowSig || snowShaders[0] == null) {
            snowSig = sig;
            for (int i = 0; i < 3; i++) {
                float top = ridgeTop[i] - h * 0.004f;
                float bottomY = ridgeTop[i] + Math.max(h * 0.040f, ridgeAmp[i] * 0.95f);
                snowShaders[i] = new LinearGradient(0, top, 0, bottomY,
                        new int[]{0xF2FFFFFF, 0xD2FFFFFF, 0x00FFFFFF},
                        new float[]{0f, 0.34f, 1f}, Shader.TileMode.CLAMP);
            }
        }
        for (int i = 0; i < 3; i++) {
            if (ridges[i] == null) continue;
            paint.setShader(snowShaders[i]);
            paint.setAlpha(Math.round(255 * cap * (i == 0 ? 0.95f : (i == 1 ? 0.70f : 0.42f))));
            int save = c.save();
            c.clipPath(ridges[i]);
            c.drawRect(0, 0, w, h, paint);
            c.restoreToCount(save);
        }
        paint.setShader(null);
        paint.setAlpha(255);
    }

    /**
     * An old, front-facing timber hut on the second ridge: a sagging shingle roof, weathered logs,
     * a crooked plank door with a little stoop, two small windows and a stone chimney.
     * Drawn in strict front elevation so it reads clean and symmetrical from the sofa.
     */
    private void drawCabin(Canvas c, int w, int h, float t) {
        if (cabinS <= 0f) return;
        float s = cabinS;
        float cx = cabinX;
        float gy = cabinBaseY;
        float night = clamp01(1f - dayness * 2.2f);
        float day = clamp01(dayness);

        float bw = s * 1.16f;
        float wallH = s * 0.520f;
        float found = s * 0.055f;
        float wallBase = gy - found;
        float wallTop = wallBase - wallH;
        float eave = s * 0.105f;
        float roofH = s * 0.300f;
        float flx = cx - bw * 0.5f;
        float frx = cx + bw * 0.5f;
        float peakX = cx - s * 0.014f;              // a slightly sagging, off-centre ridge
        float peakY = wallTop - roofH;
        float eaveY = wallTop + s * 0.030f;
        float leftEaveX = flx - eave;
        float rightEaveX = frx + eave;

        // remember the roofline so the far precipitation can visibly stop on it
        cabinRoofLeft = leftEaveX;
        cabinRoofRight = rightEaveX;
        cabinRoofTop = peakY;
        cabinRoofEaveY = eaveY;

        int wood = mix(mix(0xFF6C5A46, 0xFF8D7659, day * 0.52f), 0xFF20242B, night * 0.76f);
        wood = mix(wood, bottom, 0.04f);
        int woodLit = mix(wood, 0xFFFFE7C4, 0.20f);
        int woodDark = mix(wood, 0xFF140D07, 0.42f);
        int oldWood = mix(wood, 0xFF51483D, 0.34f);
        int trim = mix(mix(0xFF4A3624, 0xFF6E5238, day * 0.48f), 0xFF14171C, night * 0.62f);
        int trimLit = mix(trim, 0xFFFFE9C9, 0.30f);
        int roof = mix(mix(0xFF4B3C30, 0xFF6C5744, day * 0.48f), 0xFF171A1F, night * 0.72f);
        int roofLit = mix(roof, 0xFFFFFFFF, 0.15f);
        int roofDark = mix(roof, 0xFF04030A, 0.44f);
        int stone = mix(mix(0xFF77736B, 0xFFAAA59B, day * 0.38f), 0xFF26282E, night * 0.54f);
        int stoneLit = mix(stone, 0xFFFFFFFF, 0.20f);
        int moss = mix(0xFF4F5E2E, 0xFF283117, night * 0.48f);
        int glassDay = mix(0xFFB6CFE4, 0xFFD7E8F8, day * 0.45f);
        int warm = 0xFFFFCF88;

        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
        line.setShader(null);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.BUTT);
        spark.setShader(null);
        glow.setShader(null);

        // ---- contact shadow, a small trodden yard and the path down the slope ----
        spark.setColor(0xFF000000);
        spark.setAlpha(58);
        dst.set(flx - s * 0.10f, gy - s * 0.020f, frx + s * 0.14f, gy + s * 0.048f);
        c.drawOval(dst, spark);
        spark.setAlpha(30);
        dst.set(flx + s * 0.16f, gy + s * 0.010f, frx + s * 0.28f, gy + s * 0.070f);
        c.drawOval(dst, spark);
        spark.setAlpha(255);

        float doorCx = cx + s * 0.085f;
        paint.setColor(mix(0xFF5B4630, 0xFF8A6A44, day * 0.8f));
        paint.setAlpha(205);
        tmpPath.reset();
        tmpPath.moveTo(doorCx - s * 0.155f, gy - s * 0.004f);
        tmpPath.lineTo(doorCx + s * 0.155f, gy - s * 0.004f);
        tmpPath.lineTo(doorCx + s * 0.235f, gy + s * 0.105f);
        tmpPath.lineTo(doorCx - s * 0.235f, gy + s * 0.105f);
        tmpPath.close();
        c.drawPath(tmpPath, paint);

        // ---- warm window light spilling around the hut at night ----
        float wx0 = flx + s * 0.090f;
        float wx1 = frx - s * 0.090f - s * 0.250f;
        float ww = s * 0.250f;
        float wh = s * 0.205f;
        float wy = wallTop + s * 0.150f;
        if (night > 0.03f) {
            float flick = 0.90f + 0.10f * (float) Math.sin(t * 3.0f)
                    * (float) Math.sin(t * 1.7f + 0.6f);
            int key = h * 41 + Math.round(s * 11f);
            if (cabinGlow == null || cabinSig != key) {
                cabinSig = key;
                cabinGlow = new RadialGradient(cx, wy + wh * 0.5f, s * 2.15f,
                        new int[]{0x6AFFD49A, 0x28FFB86E, 0x00000000},
                        new float[]{0f, 0.46f, 1f}, Shader.TileMode.CLAMP);
            }
            glow.setShader(cabinGlow);
            glow.setAlpha(Math.round(255 * night * flick));
            c.drawCircle(cx, wy + wh * 0.5f, s * 2.35f, glow);
            glow.setShader(null);
            glow.setAlpha(255);
        }

        // ---- stone foundation ----
        paint.setColor(stone);
        paint.setAlpha(246);
        c.drawRect(flx - s * 0.018f, wallBase - s * 0.012f, frx + s * 0.018f, gy, paint);
        line.setStrokeWidth(Math.max(0.5f, s * 0.005f));
        line.setColor(mix(stone, 0xFF1B1A17, 0.42f));
        line.setAlpha(110);
        for (int i = 1; i < 7; i++) {
            float x = flx + bw * i / 7f;
            c.drawLine(x, wallBase - s * 0.010f, x, gy, line);
        }
        c.drawLine(flx, gy - s * 0.026f, frx, gy - s * 0.026f, line);
        paint.setColor(stoneLit);
        paint.setAlpha(170);
        c.drawRect(flx - s * 0.018f, wallBase - s * 0.012f, frx + s * 0.018f,
                wallBase - s * 0.004f, paint);

        // ---- front log wall ----
        paint.setColor(wood);
        paint.setAlpha(250);
        c.drawRect(flx, wallTop, frx, wallBase, paint);
        // weathered vertical light and shade, so the wall is not one flat slab
        paint.setColor(woodLit);
        paint.setAlpha(34);
        c.drawRect(flx, wallTop, flx + bw * 0.30f, wallBase, paint);
        paint.setColor(woodDark);
        paint.setAlpha(30);
        c.drawRect(frx - bw * 0.22f, wallTop, frx, wallBase, paint);

        int logs = 7;
        for (int i = 1; i < logs; i++) {
            float y = wallTop + wallH * i / logs;
            line.setStrokeWidth(Math.max(0.6f, s * 0.010f));
            line.setColor(i % 2 == 0 ? woodDark : mix(woodDark, 0xFF000000, 0.18f));
            line.setAlpha(145);
            c.drawLine(flx + s * 0.012f, y, frx - s * 0.012f, y, line);
            line.setStrokeWidth(Math.max(0.5f, s * 0.006f));
            line.setColor(woodLit);
            line.setAlpha(70);
            c.drawLine(flx + s * 0.018f, y + s * 0.009f, frx - s * 0.018f, y + s * 0.009f, line);
        }
        // dark corner posts with protruding log ends
        paint.setColor(woodDark);
        paint.setAlpha(205);
        c.drawRect(flx, wallTop, flx + s * 0.040f, wallBase, paint);
        c.drawRect(frx - s * 0.040f, wallTop, frx, wallBase, paint);
        paint.setColor(mix(oldWood, 0xFFFFE4BA, 0.22f));
        paint.setAlpha(215);
        for (int i = 0; i <= logs; i++) {
            float y = wallTop + wallH * i / logs - s * 0.006f;
            c.drawRect(flx - s * 0.018f, y, flx + s * 0.002f, y + s * 0.018f, paint);
            c.drawRect(frx - s * 0.002f, y, frx + s * 0.018f, y + s * 0.018f, paint);
        }
        // old repairs: a pale patched board, water stains and a little moss at the foot
        paint.setColor(mix(oldWood, 0xFFFFF0D8, 0.18f));
        paint.setAlpha(120);
        c.drawRect(flx + bw * 0.58f, wallTop + wallH * 0.20f,
                flx + bw * 0.70f, wallTop + wallH * 0.72f, paint);
        line.setStrokeWidth(Math.max(0.5f, s * 0.005f));
        line.setColor(woodDark);
        line.setAlpha(75);
        for (int i = 0; i < 5; i++) {
            float x = flx + bw * (0.10f + 0.16f * (i % 4));
            float y = wallTop + wallH * (0.16f + 0.13f * i);
            c.drawLine(x, y, x + s * 0.012f, y + wallH * 0.20f, line);
        }
        paint.setColor(moss);
        paint.setAlpha(70);
        dst.set(flx + s * 0.010f, wallBase - s * 0.085f, flx + s * 0.32f, wallBase + s * 0.004f);
        c.drawOval(dst, paint);
        dst.set(flx + s * 0.46f, wallBase - s * 0.050f, flx + s * 0.72f, wallBase + s * 0.004f);
        c.drawOval(dst, paint);

        // ---- gable wall, then the overhanging shingle roof ----
        tmpPath.reset();
        tmpPath.moveTo(leftEaveX, eaveY);
        tmpPath.lineTo(peakX, peakY);
        tmpPath.lineTo(rightEaveX, eaveY);
        tmpPath.close();
        paint.setColor(mix(wood, 0xFF2A211A, 0.20f));
        paint.setAlpha(250);
        c.drawPath(tmpPath, paint);
        int gableSave = c.save();
        c.clipPath(tmpPath);
        line.setStrokeWidth(Math.max(0.6f, s * 0.010f));
        line.setColor(woodDark);
        line.setAlpha(120);
        for (int i = 1; i < 5; i++) {
            float y = peakY + (eaveY - peakY) * i / 5f;
            float half = (y - peakY) / Math.max(1f, eaveY - peakY) * (rightEaveX - cx);
            c.drawLine(cx - half, y, cx + half, y, line);
        }
        c.restoreToCount(gableSave);

        // eave fascia and the two wide bargeboards that frame the gable
        paint.setColor(trim);
        paint.setAlpha(248);
        c.drawRect(leftEaveX, eaveY, rightEaveX, eaveY + s * 0.034f, paint);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Math.max(1.4f, s * 0.050f));
        line.setColor(roofDark);
        line.setAlpha(250);
        tmpPath.reset();
        tmpPath.moveTo(leftEaveX, eaveY + s * 0.010f);
        tmpPath.lineTo(peakX, peakY);
        tmpPath.lineTo(rightEaveX, eaveY + s * 0.010f);
        c.drawPath(tmpPath, line);
        line.setStrokeWidth(Math.max(0.6f, s * 0.007f));
        line.setColor(roofLit);
        line.setAlpha(120);
        c.drawPath(tmpPath, line);
        // shingle ticks along both slopes
        line.setStrokeWidth(Math.max(0.5f, s * 0.008f));
        line.setColor(mix(roofDark, 0xFF000000, 0.20f));
        line.setAlpha(110);
        for (int side = 0; side < 2; side++) {
            float ex = side == 0 ? leftEaveX : rightEaveX;
            for (int i = 1; i <= 7; i++) {
                float f = i / 8f;
                float x = ex + (peakX - ex) * f;
                float y = eaveY + (peakY - eaveY) * f;
                float nx = x + (side == 0 ? -1f : 1f) * s * 0.020f;
                c.drawLine(x, y, nx, y + s * 0.042f, line);
            }
        }
        // mossy patches on the roof
        paint.setColor(moss);
        paint.setAlpha(62);
        dst.set(leftEaveX + s * 0.10f, eaveY - s * 0.060f, leftEaveX + s * 0.34f, eaveY + s * 0.004f);
        c.drawOval(dst, paint);
        dst.set(peakX - s * 0.16f, peakY + s * 0.060f, peakX + s * 0.10f, peakY + s * 0.140f);
        c.drawOval(dst, paint);

        // ---- attic window in the gable ----
        float ay = peakY + s * 0.128f;
        float ar = s * 0.058f;
        paint.setColor(trim);
        paint.setAlpha(248);
        c.drawCircle(peakX, ay, ar * 1.22f, paint);
        paint.setColor(night > 0.25f ? warm : glassDay);
        paint.setAlpha(night > 0.25f ? 242 : 220);
        c.drawCircle(peakX, ay, ar, paint);
        line.setStrokeWidth(Math.max(0.7f, s * 0.009f));
        line.setColor(trimLit);
        line.setAlpha(230);
        c.drawLine(peakX - ar, ay, peakX + ar, ay, line);
        c.drawLine(peakX, ay - ar, peakX, ay + ar, line);
        c.drawCircle(peakX, ay, ar, line);

        // ---- two small windows with muntins, sills and one crooked shutter ----
        for (int k = 0; k < 2; k++) {
            float x0 = k == 0 ? wx0 : wx1;
            float fr = s * 0.017f;
            paint.setColor(trim);
            paint.setAlpha(248);
            c.drawRect(x0 - fr, wy - fr, x0 + ww + fr, wy + wh + fr, paint);
            paint.setColor(night > 0.25f ? warm : glassDay);
            paint.setAlpha(night > 0.25f ? 245 : 230);
            c.drawRect(x0, wy, x0 + ww, wy + wh, paint);
            if (night > 0.20f) {
                paint.setColor(0xFFFFE7B8);
                paint.setAlpha(Math.round(105 * night));
                c.drawRect(x0 + fr, wy + fr, x0 + ww * 0.24f, wy + wh - fr, paint);
                c.drawRect(x0 + ww * 0.76f, wy + fr, x0 + ww - fr, wy + wh - fr, paint);
            } else {
                paint.setColor(0x38FFFFFF);
                paint.setAlpha(58);
                tmpPath.reset();
                tmpPath.moveTo(x0 + ww * 0.12f, wy + wh);
                tmpPath.lineTo(x0 + ww * 0.44f, wy);
                tmpPath.lineTo(x0 + ww * 0.62f, wy);
                tmpPath.lineTo(x0 + ww * 0.30f, wy + wh);
                tmpPath.close();
                c.drawPath(tmpPath, paint);
            }
            paint.setColor(trimLit);
            paint.setAlpha(235);
            float mull = Math.max(1f, s * 0.010f);
            c.drawRect(x0 + ww * 0.5f - mull * 0.5f, wy, x0 + ww * 0.5f + mull * 0.5f, wy + wh, paint);
            c.drawRect(x0, wy + wh * 0.46f - mull * 0.5f, x0 + ww, wy + wh * 0.46f + mull * 0.5f, paint);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(Math.max(0.8f, s * 0.009f));
            line.setColor(mix(trim, 0xFF000000, 0.32f));
            line.setAlpha(225);
            c.drawRect(x0, wy, x0 + ww, wy + wh, line);
            // stone sill and a little snow on it
            paint.setColor(stoneLit);
            paint.setAlpha(240);
            c.drawRect(x0 - s * 0.030f, wy + wh + fr, x0 + ww + s * 0.030f,
                    wy + wh + fr + s * 0.020f, paint);
            if (snowy()) {
                paint.setColor(0xF4FFFFFF);
                paint.setAlpha(238);
                c.drawRect(x0 - s * 0.032f, wy + wh + fr - s * 0.010f,
                        x0 + ww + s * 0.032f, wy + wh + fr + s * 0.006f, paint);
            }
        }
        // an old shutter hangs a little askew on the left window
        paint.setColor(mix(woodDark, 0xFF6E4A2C, 0.55f));
        paint.setAlpha(240);
        tmpPath.reset();
        tmpPath.moveTo(wx0 - s * 0.062f, wy + s * 0.010f);
        tmpPath.lineTo(wx0 - s * 0.014f, wy);
        tmpPath.lineTo(wx0 - s * 0.010f, wy + wh * 0.94f);
        tmpPath.lineTo(wx0 - s * 0.058f, wy + wh * 0.98f);
        tmpPath.close();
        c.drawPath(tmpPath, paint);
        line.setStrokeWidth(Math.max(0.5f, s * 0.006f));
        line.setColor(trimLit);
        line.setAlpha(105);
        for (int i = 1; i < 5; i++) {
            float y = wy + wh * i / 5f;
            c.drawLine(wx0 - s * 0.060f, y + s * 0.003f, wx0 - s * 0.012f, y, line);
        }

        // ---- crooked plank door with a small lit window and a ring handle ----
        float dw = s * 0.270f;
        float dh = s * 0.355f;
        float dx = doorCx - dw * 0.5f;
        float dyb = wallBase - s * 0.008f;
        float dyt = dyb - dh;
        paint.setColor(trim);
        paint.setAlpha(250);
        c.drawRect(dx - s * 0.022f, dyt - s * 0.022f, dx + dw + s * 0.022f, dyb + s * 0.010f, paint);
        paint.setColor(mix(0xFF5A3A20, 0xFF7C5230, day * 0.45f));
        paint.setAlpha(250);
        c.drawRect(dx, dyt, dx + dw, dyb, paint);
        // vertical planks
        line.setStrokeWidth(Math.max(0.5f, s * 0.006f));
        line.setColor(0xCC2A1709);
        line.setAlpha(150);
        for (int i = 1; i < 4; i++) {
            float x = dx + dw * i / 4f;
            c.drawLine(x, dyt + s * 0.006f, x, dyb - s * 0.004f, line);
        }
        // two old cross braces
        line.setStrokeWidth(Math.max(1f, s * 0.012f));
        line.setColor(mix(0xFF4A2C16, 0xFF000000, 0.20f));
        line.setAlpha(170);
        c.drawLine(dx + s * 0.020f, dyt + dh * 0.28f, dx + dw - s * 0.020f, dyt + dh * 0.52f, line);
        c.drawLine(dx + s * 0.020f, dyt + dh * 0.72f, dx + dw - s * 0.020f, dyt + dh * 0.48f, line);
        // little window in the upper half of the door
        float gw = dw * 0.46f, gh = dh * 0.22f;
        float gx = dx + (dw - gw) * 0.5f, gyy = dyt + dh * 0.13f;
        paint.setColor(night > 0.25f ? warm : glassDay);
        paint.setAlpha(night > 0.25f ? 245 : 205);
        c.drawRect(gx, gyy, gx + gw, gyy + gh, paint);
        line.setStrokeWidth(Math.max(0.7f, s * 0.008f));
        line.setColor(trimLit);
        line.setAlpha(235);
        c.drawRect(gx, gyy, gx + gw, gyy + gh, line);
        c.drawLine(gx + gw * 0.5f, gyy, gx + gw * 0.5f, gyy + gh, line);
        // handle and a warm spill at the threshold
        paint.setColor(0xFFD7B06A);
        paint.setAlpha(242);
        c.drawCircle(dx + dw * 0.80f, dyt + dh * 0.58f, Math.max(1f, s * 0.014f), paint);
        if (night > 0.05f) {
            paint.setColor(warm);
            paint.setAlpha(Math.round(46 * night));
            dst.set(dx - s * 0.05f, dyb - s * 0.005f, dx + dw + s * 0.06f, dyb + s * 0.060f);
            c.drawOval(dst, paint);
        }
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Math.max(0.8f, s * 0.010f));
        line.setColor(mix(trim, 0xFF000000, 0.32f));
        line.setAlpha(225);
        c.drawRect(dx, dyt, dx + dw, dyb, line);

        // ---- small front stoop: two posts, a shallow canopy and three steps ----
        float pw = s * 0.580f;
        float px0 = doorCx - pw * 0.5f;
        float px1 = doorCx + pw * 0.5f;
        float deckY = dyb + s * 0.022f;
        paint.setColor(mix(0xFF6B4A2D, 0xFF8E6440, day * 0.42f));
        paint.setAlpha(248);
        c.drawRect(px0, deckY, px1, deckY + s * 0.052f, paint);
        line.setStrokeWidth(Math.max(0.5f, s * 0.005f));
        line.setColor(0xAA2A1709);
        line.setAlpha(150);
        for (int i = 1; i < 6; i++) {
            float x = px0 + pw * i / 6f;
            c.drawLine(x, deckY, x, deckY + s * 0.050f, line);
        }
        // canopy: shallow shed roof above the door
        float cy0 = wallTop + s * 0.030f;
        float cy1 = wallTop + s * 0.078f;
        paint.setColor(roof);
        paint.setAlpha(250);
        tmpPath.reset();
        tmpPath.moveTo(doorCx - pw * 0.44f, cy0);
        tmpPath.lineTo(doorCx + pw * 0.44f, cy0);
        tmpPath.lineTo(px1 + s * 0.018f, cy1);
        tmpPath.lineTo(px0 - s * 0.018f, cy1);
        tmpPath.close();
        c.drawPath(tmpPath, paint);
        paint.setColor(roofDark);
        paint.setAlpha(245);
        c.drawRect(px0 - s * 0.018f, cy1, px1 + s * 0.018f, cy1 + s * 0.024f, paint);
        // two posts down to the deck, one a touch out of plumb
        float postTop = cy1 + s * 0.014f;
        float postBottom = deckY + s * 0.038f;
        paint.setColor(mix(trim, 0xFF000000, 0.12f));
        paint.setAlpha(246);
        c.drawRect(px0 + s * 0.004f, postTop, px0 + s * 0.028f, postBottom, paint);
        c.drawRect(px1 - s * 0.030f, postTop, px1 - s * 0.006f, postBottom - s * 0.006f, paint);
        line.setColor(trimLit);
        line.setStrokeWidth(Math.max(0.5f, s * 0.005f));
        line.setAlpha(130);
        c.drawLine(px0 + s * 0.008f, postTop + s * 0.008f, px0 + s * 0.008f, postBottom - s * 0.006f, line);
        c.drawLine(px1 - s * 0.026f, postTop + s * 0.008f, px1 - s * 0.026f, postBottom - s * 0.012f, line);
        // steps
        for (int i = 0; i < 3; i++) {
            float sw = s * (0.330f + 0.060f * i);
            float sx = doorCx - sw * 0.5f;
            float sy = deckY + s * (0.052f + 0.034f * i);
            paint.setColor(mix(0xFF6A492C, 0xFF8C613C, day * 0.40f));
            paint.setAlpha(247);
            c.drawRect(sx, sy, sx + sw, sy + s * 0.030f, paint);
            line.setColor(0xAA2A1709);
            line.setAlpha(155);
            c.drawLine(sx, sy + s * 0.030f, sx + sw, sy + s * 0.030f, line);
            paint.setColor(0x18FFFFFF);
            paint.setAlpha(70);
            c.drawRect(sx, sy, sx + sw, sy + s * 0.006f, paint);
        }
        if (snowy()) {
            paint.setColor(0xF3FFFFFF);
            paint.setAlpha(236);
            c.drawRect(px0 - s * 0.012f, cy1 - s * 0.012f, px1 + s * 0.012f, cy1 + s * 0.006f, paint);
            c.drawRect(px0, deckY - s * 0.006f, px1, deckY + s * 0.004f, paint);
        }

        // ---- stone chimney on the left slope ----
        float chx = flx + bw * 0.235f;
        float halfL = Math.max(1f, peakX - leftEaveX);
        float roofY = peakY + Math.min(1f, Math.abs(chx - peakX) / halfL) * (eaveY - peakY);
        float chw = s * 0.105f;
        float ctop = roofY - s * 0.185f;
        paint.setColor(mix(stone, 0xFF5B5751, 0.38f));
        paint.setAlpha(248);
        c.drawRect(chx - chw * 0.5f, ctop, chx + chw * 0.5f, roofY + s * 0.030f, paint);
        line.setStrokeWidth(Math.max(0.4f, s * 0.005f));
        line.setColor(mix(stone, 0xFF000000, 0.34f));
        line.setAlpha(100);
        for (int i = 1; i <= 3; i++) {
            float y = ctop + (roofY + s * 0.030f - ctop) * i / 4f;
            c.drawLine(chx - chw * 0.5f, y, chx + chw * 0.5f, y, line);
            c.drawLine(chx - chw * 0.2f, y - s * 0.018f, chx - chw * 0.2f, y, line);
            c.drawLine(chx + chw * 0.2f, y - s * 0.018f, chx + chw * 0.2f, y, line);
        }
        paint.setColor(stoneLit);
        paint.setAlpha(250);
        c.drawRect(chx - chw * 0.62f, ctop - s * 0.020f, chx + chw * 0.62f, ctop + s * 0.006f, paint);
        if (snowy()) {
            paint.setColor(0xF4FFFFFF);
            paint.setAlpha(240);
            c.drawRect(chx - chw * 0.66f, ctop - s * 0.028f, chx + chw * 0.66f, ctop - s * 0.008f, paint);
            // snow lying on both roof slopes
            tmpPath.reset();
            tmpPath.moveTo(leftEaveX + s * 0.004f, eaveY + s * 0.004f);
            tmpPath.lineTo(peakX, peakY - s * 0.008f);
            tmpPath.lineTo(rightEaveX - s * 0.004f, eaveY + s * 0.004f);
            tmpPath.lineTo(rightEaveX - s * 0.030f, eaveY + s * 0.030f);
            tmpPath.lineTo(peakX, peakY + s * 0.040f);
            tmpPath.lineTo(leftEaveX + s * 0.030f, eaveY + s * 0.030f);
            tmpPath.close();
            c.drawPath(tmpPath, paint);
            // icicles along the front eave
            paint.setColor(0xB8E8F4FF);
            for (int i = 0; i < 6; i++) {
                float ix = leftEaveX + (rightEaveX - leftEaveX) * (0.12f + i * 0.15f);
                float len = s * (0.026f + 0.014f * (i % 3));
                c.drawRect(ix, eaveY + s * 0.034f, ix + s * 0.009f, eaveY + s * 0.034f + len, paint);
            }
        }

        // a strike gives the old roof a cold rim
        if (flash > 0.05f) {
            line.setStyle(Paint.Style.STROKE);
            line.setColor(0xFFEAF2FF);
            line.setStrokeWidth(Math.max(1f, s * 0.022f));
            line.setAlpha(Math.round(150 * flash));
            tmpPath.reset();
            tmpPath.moveTo(leftEaveX, eaveY);
            tmpPath.lineTo(peakX, peakY);
            tmpPath.lineTo(rightEaveX, eaveY);
            c.drawPath(tmpPath, line);
        }

        drawSmoke(c, chx, ctop - s * 0.020f, t);
        paint.setAlpha(255);
        line.setAlpha(255);
        line.setStrokeCap(Paint.Cap.BUTT);
        line.setStyle(Paint.Style.STROKE);
    }


    private void drawSmoke(Canvas c, float sx, float sy, float t) {
        if (smokeSprite == null) return;
        float s = cabinS;
        int n = 12;
        drop.setShader(null);
        drop.setColorFilter(smokeTint != null ? smokeTint : cloudTint);
        drop.setFilterBitmap(true);
        for (int i = 0; i < n; i++) {
            float u = frac(t * 0.145f + i / (float) n);
            float rise = u * s * (2.95f - Math.min(1.0f, windPower() * 0.016f));
            float drift = u * u * s * (0.50f + windPower() * 0.050f)
                    + (float) Math.sin(t * 0.8f + i * 1.3f) * s * 0.10f * u;
            float size = s * (0.26f + 0.98f * u)
                    * (0.92f + 0.12f * (float) Math.sin(i * 2.7f + t * 0.6f));
            // fades towards the top but never fully disappears, so the plume is always visible
            float a = u < 0.12f ? u / 0.12f : 0.16f + 0.84f * (1f - u) * (1f - 0.35f * u);
            smokeMatrix.reset();
            smokeMatrix.setScale(size / smokeSprite.getWidth(), size / smokeSprite.getHeight());
            smokeMatrix.postTranslate(sx + drift - size * 0.5f, sy - rise - size * 0.5f);
            drop.setAlpha(Math.round(122 * a));
            c.drawBitmap(smokeSprite, smokeMatrix, drop);
        }
        drop.setColorFilter(null);
        drop.setAlpha(255);
    }

    private void drawShrubs(Canvas c, int w, int h, float t) {
        if (shrubSprite.length == 0 || shrubX.length == 0) return;
        drop.setShader(null);
        drop.setColorFilter(treeTint(season == SEASON_AUTUMN ? 1 : 4));
        for (int i = 0; i < shrubX.length; i++) {
            Bitmap bmp = snowy() && shrubSpriteSnow.length > 0
                    ? shrubSpriteSnow[shrubArt[i]] : shrubSprite[shrubArt[i]];
            float sc = shrubS[i] * (h * 0.30f) / bmp.getHeight();
            float tw = bmp.getWidth() * sc;
            float th = bmp.getHeight() * sc;
            float ang = 0.22f * (float) Math.sin(t * 0.62f + shrubPhase[i]);
            shrubMatrix.reset();
            shrubMatrix.setScale(sc, sc);
            shrubMatrix.postTranslate(shrubX[i] - tw * 0.5f, shrubY[i] - th);
            shrubMatrix.postRotate(ang, shrubX[i], shrubY[i]);
            int a = Math.round(shrubA[i]);
            if (season == SEASON_SUMMER) a = Math.min(255, a + 26);
            drop.setAlpha(a);
            c.drawBitmap(bmp, shrubMatrix, drop);
        }
        drop.setColorFilter(null);
        drop.setAlpha(255);
    }

    /** A brown earth bank from the tree line down to the dock: the shore reads as soil, not a blue strip. */
    private void drawBank(Canvas c, int w, int h) {
        float top = h * 0.820f;
        float bottom = h * 1.18f;
        int sig = (Math.round(dayness * 200f) << 14) ^ (season << 9)
                ^ (Math.round(warmth * 200f) << 2) ^ (kind << 18) ^ h;
        if (bankShader == null || bankSig != sig) {
            bankSig = sig;
            int dayTop = season == SEASON_WINTER ? 0xFF786E60
                    : (season == SEASON_AUTUMN ? 0xFF84603A : 0xFF7B6446);
            int dayMid = season == SEASON_WINTER ? 0xFF5E5750
                    : (season == SEASON_AUTUMN ? 0xFF63432A : 0xFF57432E);
            int dayLow = 0xFF33271B;
            int topCol = mix(0xFF23252C, dayTop, dayness);
            int midCol = mix(0xFF181A1F, dayMid, dayness);
            int lowCol = mix(0xFF0C0D10, dayLow, dayness);
            topCol = mix(topCol, 0xFF8A5530, warmth * 0.45f);
            midCol = mix(midCol, 0xFF5E3A22, warmth * 0.35f);
            if (season == SEASON_WINTER) {
                topCol = mix(topCol, 0xFFE8F2FF, 0.32f);
                midCol = mix(midCol, 0xFFBFCEDD, 0.20f);
            } else if (season == SEASON_SPRING) {
                topCol = mix(topCol, 0xFF4E6B33, 0.42f);
            } else if (season == SEASON_SUMMER) {
                topCol = mix(topCol, 0xFF54652F, 0.30f);
            }
            if (snowy()) {
                topCol = mix(topCol, 0xFFFFFFFF, 0.55f);
                midCol = mix(midCol, 0xFFE4EEF9, 0.34f);
            }
            bankShader = new LinearGradient(0, top, 0, h * 0.94f,
                    new int[]{topCol, midCol, lowCol}, new float[]{0f, 0.42f, 1f},
                    Shader.TileMode.CLAMP);
            bankRim = mix(topCol, 0xFFFFFFFF, 0.35f);
        }
        float y0 = top + h * (0.006f * (float) Math.sin(0.7f)
                + 0.0035f * (float) Math.cos(1.4f));
        bankPath.reset();
        bankPath.moveTo(-6f, bottom);
        bankPath.lineTo(-6f, y0);
        for (int i = 1; i <= 8; i++) {
            bankPath.lineTo(w * i / 8f, bankTopY(top, h, i));
        }
        bankPath.lineTo(w + 6f, bottom);
        bankPath.close();
        paint.setShader(bankShader);
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
        c.drawPath(bankPath, paint);
        paint.setShader(null);

        // a lighter rim along the top, so the bank meets the hills naturally
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Math.max(1f, h * 0.0018f));
        line.setColor(bankRim);
        line.setAlpha(120);
        float py0 = y0;
        for (int i = 1; i <= 8; i++) {
            float y = bankTopY(top, h, i);
            c.drawLine(w * (i - 1) / 8f, py0, w * i / 8f, y, line);
            py0 = y;
        }
        line.setAlpha(255);

        // scattered clods give the soil some texture without drawing stripes
        spark.setShader(null);
        for (int i = 0; i < 54; i++) {
            float x = w * frac(i * 0.618034f + 0.11f);
            float y = top + h * 0.085f * frac(i * 0.371f + 0.23f);
            float rx = h * (0.002f + 0.005f * frac(i * 0.53f + 0.07f));
            spark.setColor(i % 3 == 0 ? 0x30FFFFFF
                    : (i % 3 == 1 ? 0x28000000 : 0x26755232));
            dst.set(x - rx, y - rx * 0.32f, x + rx, y + rx * 0.32f);
            c.drawOval(dst, spark);
        }
        spark.setAlpha(255);

        drawShoreRocks(c, w, h);

        // tufts of grass along the top edge
        int grassCol = season == SEASON_AUTUMN ? 0xFF8A6A34
                : (season == SEASON_WINTER ? 0xFF7E8894 : 0xFF5E7A3C);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeWidth(Math.max(1f, h * 0.0015f));
        for (int i = 0; i < 56; i++) {
            float x = w * frac(i * 0.618034f + 0.05f);
            float y = top + h * (0.002f + 0.011f * frac(i * 0.271f + 0.13f));
            float hh = h * (0.006f + 0.009f * frac(i * 0.37f + 0.41f));
            line.setColor(grassCol);
            line.setAlpha(120 + (i % 4) * 22);
            c.drawLine(x, y, x + h * 0.0032f * (float) Math.sin(i * 1.7f), y - hh, line);
        }
        line.setStrokeCap(Paint.Cap.BUTT);
        line.setAlpha(255);

        if (snowy()) {
            line.setStrokeWidth(Math.max(1.2f, h * 0.004f));
            line.setColor(0xE8FBFFFF);
            line.setAlpha(230);
            float sy = y0 - h * 0.0025f;
            for (int i = 1; i <= 8; i++) {
                float y = bankTopY(top, h, i) - h * 0.0025f;
                c.drawLine(w * (i - 1) / 8f, sy, w * i / 8f, y, line);
                sy = y;
            }
            line.setAlpha(255);
        }
    }

    private static float bankTopY(float top, int h, int i) {
        return top + h * (0.006f * (float) Math.sin(i * 1.9f + 0.7f)
                + 0.0035f * (float) Math.cos(i * 2.7f + 1.4f));
    }

    /**
     * Weathered stones scattered along the near bank: shaded three-tone ovals with a contact
     * shadow, a sunlit shoulder and, in winter, a thin snow cap. They anchor the shoreline and
     * break up the flat soil band.
     */
    private void drawShoreRocks(Canvas c, int w, int h) {
        float top = h * 0.820f;
        float day = clamp01(dayness);
        int stone = mix(mix(0xFF262B31, 0xFF969DA6, day), bottom, 0.07f);
        int lit = mix(stone, 0xFFFFFFFF, 0.30f);
        int dark = mix(stone, 0xFF07090C, 0.50f);
        int mossCol = season == SEASON_AUTUMN ? 0xFF7C6A33
                : (season == SEASON_WINTER ? 0x00000000 : 0xFF5C7434);
        spark.setShader(null);
        for (int i = 0; i < 28; i++) {
            float x = w * frac(i * 0.618034f + 0.07f);
            float y = top + h * (0.008f + 0.052f * frac(i * 0.371f + 0.19f));
            float r = h * (0.0045f + 0.0115f * frac(i * 0.53f + 0.31f));
            if (i % 6 == 2) r *= 1.55f;
            if (i % 7 == 4) r *= 1.30f;
            float squash = 0.62f + 0.18f * frac(i * 0.29f + 0.4f);
            // contact shadow on the soil
            spark.setColor(0xFF000000);
            spark.setAlpha(58);
            c.drawOval(x - r * 1.12f, y + r * 0.06f, x + r * 1.12f, y + r * 0.58f, spark);
            // shaded underside
            spark.setColor(dark);
            spark.setAlpha(245);
            c.drawOval(x - r, y - r * squash * 0.55f, x + r, y + r * squash * 0.62f, spark);
            // main body
            spark.setColor(stone);
            spark.setAlpha(255);
            c.drawOval(x - r * 0.92f, y - r * squash * 0.78f,
                    x + r * 0.90f, y + r * squash * 0.30f, spark);
            // sunlit shoulder, towards the sun side
            float side = sunX < x ? -1f : 1f;
            spark.setColor(lit);
            spark.setAlpha(185);
            c.drawOval(x + side * r * 0.30f - r * 0.42f, y - r * squash * 0.70f,
                    x + side * r * 0.42f + r * 0.12f, y - r * squash * 0.06f, spark);
            // a little moss in the warm seasons
            if (mossCol != 0 && (i % 3 == 0)) {
                spark.setColor(mossCol);
                spark.setAlpha(90);
                c.drawOval(x - r * 0.55f, y + r * squash * 0.02f,
                        x + r * 0.30f, y + r * squash * 0.26f, spark);
            }
            if (snowy()) {
                spark.setColor(0xFFF2FAFF);
                spark.setAlpha(210);
                c.drawOval(x - r * 0.78f, y - r * squash * 0.86f,
                        x + r * 0.70f, y - r * squash * 0.30f, spark);
            }
        }
        spark.setAlpha(255);
    }


    private void drawContact(Canvas c, int w, int h) {
        if (shadowSprite == null) return;
        float light = sunUp ? 0.16f + 0.10f * dayness : 0.12f + 0.08f * (1f - dayness);
        drop.setShader(null);
        drop.setColorFilter(null);
        for (int i = 0; i < shrubX.length; i++) {
            float th = shrubS[i] * (h * 0.30f);
            float sw = th * 0.30f, sh = th * 0.055f;
            dst.set(shrubX[i] - sw * 0.5f, shrubY[i] - sh * 0.55f,
                    shrubX[i] + sw * 0.5f, shrubY[i] + sh * 0.45f);
            drop.setAlpha(Math.round(shrubA[i] * light * 0.7f));
            c.drawBitmap(shadowSprite, null, dst, drop);
        }
        for (int i = 0; i < treeX.length; i++) {
            float th = treeS[i] * (h * 0.30f);
            float sw = th * 0.20f, sh = th * 0.045f;
            dst.set(treeX[i] - sw * 0.5f, treeY[i] - sh * 0.55f,
                    treeX[i] + sw * 0.5f, treeY[i] + sh * 0.45f);
            drop.setAlpha(Math.round(treeA[i] * light));
            c.drawBitmap(shadowSprite, null, dst, drop);
        }
        drop.setAlpha(255);
    }

    private void drawTrees(Canvas c, int w, int h, float t) {
        if (treeSprite.length == 0 || treeX.length == 0) return;
        drawContact(c, w, h);
        drawShrubs(c, w, h, t);
        int n = treeX.length;
        drop.setShader(null);
        // broadleaves share one sprite set, so the season tint paints the crowns; conifers
        // keep their needles and only take the day/night light.
        for (int i = 0; i < n; i++) {
            placeTree(i, t, h);
            drop.setColorFilter(treeTint(treeArt[i] < 4 ? treeArt[i] : 4));
            drop.setAlpha(Math.round(treeA[i]));
            c.drawBitmap(treeBmp(treeArt[i]), treeMatrix, drop);
        }
        // a lightning strike lights the crowns from behind for a split second
        if (flash > 0.02f && flashTint != null) {
            drop.setColorFilter(flashTint);
            drop.setAlpha(Math.round(165 * Math.min(1f, flash)));
            for (int i = 0; i < n; i++) {
                placeTree(i, t, h);
                c.drawBitmap(treeBmp(treeArt[i]), treeMatrix, drop);
            }
        }
        drop.setColorFilter(null);
        drop.setAlpha(255);
        drawGrass(c, w, h, t);
        drawTulips(c, w, h, t);
        if (season == SEASON_SPRING) drawFruits(c, h, t);
    }

    /** Summer: a dense fringe of fresh grass along the bank. */
    private void drawGrass(Canvas c, int w, int h, float t) {
        if (season != SEASON_SUMMER) return;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeWidth(Math.max(1f, h * 0.0016f));
        for (int i = 0; i < 46; i++) {
            float x = w * (0.02f + 0.96f * frac(i * 0.618034f + 0.07f));
            float b = h * (0.869f + 0.003f * (float) Math.sin(i * 1.7f));
            float hh = h * (0.010f + 0.011f * frac(i * 0.371f));
            float sway = (float) Math.sin(t * 1.2f + i) * h * 0.0028f;
            line.setColor(i % 3 == 0 ? 0xFF6E9B3F : (i % 3 == 1 ? 0xFF4E7C2E : 0xFF83A94A));
            line.setAlpha(190);
            c.drawLine(x, b, x + sway, b - hh, line);
            c.drawLine(x, b, x - sway * 0.7f - h * 0.003f, b - hh * 0.7f, line);
        }
        line.setAlpha(255);
        line.setStyle(Paint.Style.FILL);
    }

    /** Spring: small ripe fruits clustered in the broadleaf crowns. */
    private void drawFruits(Canvas c, int h, float t) {
        int n = treeX.length;
        int[] cols = {0xFFE0524D, 0xFFF2A03D, 0xFFD9647E, 0xFFE8C24A, 0xFFC7453F};
        for (int i = 0; i < n; i++) {
            if (treeArt[i] >= 4 || treeA[i] < 160) continue;
            float th = treeS[i] * (h * 0.30f);
            float cx = treeX[i];
            float cy = treeY[i] - th * 0.63f;
            float rx = th * 0.21f;
            float ry = th * 0.16f;
            int count = 8 + (i * 3) % 5;
            for (int j = 0; j < count; j++) {
                float a = (float) (j * 2.399 + i * 1.7);
                float d = 0.18f + 0.78f * (float) Math.sqrt(frac(j * 0.618034f + i * 0.31f));
                float x = cx + (float) Math.cos(a) * rx * d
                        + (float) Math.sin(t * 0.7f + i + j) * h * 0.0011f;
                float y = cy + (float) Math.sin(a) * ry * d;
                float fr = h * (0.0021f + 0.0017f * frac(j * 0.37f + i * 0.19f));
                drop.setColorFilter(null);
                drop.setColor(cols[(i + j) % cols.length]);
                drop.setAlpha(Math.round(treeA[i]));
                c.drawCircle(x, y, fr, drop);
                // a tiny specular dot, so each berry reads as a glossy sphere
                spark.setColor(0xFFFFFFFF);
                spark.setAlpha(Math.round(treeA[i] * 0.45f));
                c.drawCircle(x - fr * 0.28f, y - fr * 0.30f, fr * 0.34f, spark);
            }
        }
        drop.setAlpha(255);
    }

    /** Spring: a loose scatter of tulips and small daisies on the near bank. */
    private void drawTulips(Canvas c, int w, int h, float t) {
        if (season != SEASON_SPRING || tulipX.length == 0) return;
        int[] cols = {0xFFE84C5B, 0xFFF2B33D, 0xFFE07AB4, 0xFFF4F1E6, 0xFFB04CE0, 0xFFEF8A54};
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < tulipX.length; i++) {
            float sway = (float) Math.sin(t * 1.05f + tulipPhase[i]) * h * 0.0013f;
            float x = tulipX[i];
            float baseY = tulipY[i];
            float hh = h * 0.019f * tulipS[i];
            float r = h * 0.0052f * tulipS[i];
            line.setColor(0xFF3E7A2E);
            line.setAlpha(215);
            line.setStrokeWidth(Math.max(1f, h * 0.0013f));
            c.drawLine(x, baseY, x + sway, baseY - hh, line);
            c.drawLine(x, baseY - hh * 0.45f, x - r * 1.5f, baseY - hh * 0.80f, line);
            if (i % 6 == 5) {
                // a tiny daisy: five white petals around a golden eye
                float cy = baseY - hh;
                float pr = r * 0.62f;
                paint.setShader(null);
                paint.setColor(0xFFF7F3E6);
                paint.setAlpha(228);
                for (int k = 0; k < 5; k++) {
                    double ang = k * Math.PI * 2 / 5 + i;
                    c.drawCircle(x + sway + (float) Math.cos(ang) * pr * 1.15f,
                            cy + (float) Math.sin(ang) * pr * 1.15f, pr, paint);
                }
                paint.setColor(0xFFE8B33C);
                c.drawCircle(x + sway, cy, pr * 0.9f, paint);
                continue;
            }
            // a three-petal cup, the classic tulip
            Path p = tmpPath;
            p.reset();
            float bx = x + sway;
            float ty = baseY - hh;
            p.moveTo(bx - r, ty + r * 0.25f);
            p.quadTo(bx - r * 1.05f, ty - r * 1.35f, bx - r * 0.30f, ty - r * 1.62f);
            p.quadTo(bx, ty - r * 0.72f, bx + r * 0.30f, ty - r * 1.62f);
            p.quadTo(bx + r * 1.05f, ty - r * 1.35f, bx + r, ty + r * 0.25f);
            p.quadTo(bx, ty + r * 0.82f, bx - r, ty + r * 0.25f);
            p.close();
            paint.setShader(null);
            paint.setColor(cols[tulipColor[i] % cols.length]);
            paint.setAlpha(238);
            c.drawPath(p, paint);
        }
        paint.setAlpha(255);
        line.setAlpha(255);
        line.setStyle(Paint.Style.FILL);
    }

    /**
     * A cached colour filter for foliage: it applies the day/night light and, when the season
     * calls for it, shifts the leaves towards spring green, summer lush green or autumn gold,
     * amber and rust. Conifer foliage passes 4 and keeps its own colour.
     */
    private android.graphics.ColorFilter treeTint(int variant) {
        int idx = Math.round(clamp01(dayness) * 15f);
        // 0..3 are the autumn crowns; 4 keeps the original colour (conifers, falling leaves)
        int v = (season == SEASON_AUTUMN && variant >= 0 && variant <= 3) ? variant : 4;
        int key = (season * 5 + v) * 16 + idx;
        android.graphics.ColorFilter f = seasonTints[key];
        if (f == null) {
            int col = mix(0xFF2B3450, 0xFFFFFFFF, idx / 15f);
            float dr = ((col >> 16) & 0xFF) / 255f;
            float dg = ((col >> 8) & 0xFF) / 255f;
            float db = (col & 0xFF) / 255f;
            float sr = 1f, sg = 1f, sb = 1f, or = 0f, og = 0f, ob = 0f;
            switch (season) {
                case SEASON_SPRING:
                    sr = 1.03f; sg = 1.16f; sb = 0.94f; or = 4f; og = 8f;
                    break;
                case SEASON_SUMMER:
                    sr = 0.97f; sg = 1.10f; sb = 0.90f; og = 4f;
                    break;
                case SEASON_AUTUMN:
                    if (v == 0) {          // gold
                        sr = 1.70f; sg = 1.22f; sb = 0.30f; or = 30f; og = 16f;
                    } else if (v == 1) {   // amber / orange
                        sr = 1.95f; sg = 0.92f; sb = 0.22f; or = 40f; og = 8f;
                    } else if (v == 2) {   // rust / red
                        sr = 1.85f; sg = 0.58f; sb = 0.26f; or = 32f; og = 4f;
                    } else if (v == 3) {   // bronze maple
                        sr = 1.55f; sg = 1.02f; sb = 0.32f; or = 22f; og = 8f;
                    }
                    break;
                default:
                    break;
            }
            android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
            cm.setScale(dr * sr, dg * sg, db * sb, 1f);
            if (or > 0f || og > 0f || ob > 0f) {
                // the translate column sits after each colour row in the 4x5 matrix
                float[] a = cm.getArray();
                a[4] = dr * or;
                a[9] = dg * og;
                a[14] = db * ob;
            }
            f = new android.graphics.ColorMatrixColorFilter(cm);
            seasonTints[key] = f;
        }
        return f;
    }

    /** Places one tree in the reused matrix, swaying around its base in the current gusts. */
    private void placeTree(int i, float t, int h) {
        Bitmap bmp = treeBmp(treeArt[i]);
        float sc = treeS[i] * (h * 0.30f) / bmp.getHeight();
        float windF = 1f + Math.min(2.4f, windPower() / 40f);
        float calm = motion == MOTION_CALM ? 0.7f : (motion == MOTION_LIVELY ? 1.15f : 1f);
        float baseAng = (0.30f + 0.85f * windF) * calm;
        float ang = baseAng * (float) Math.sin(t * (0.55f + 0.22f * (i % 3)) + treePhase[i]);
        ang += baseAng * 0.34f * (float) Math.sin(t * 2.6f + treePhase[i] * 1.7f);
        float breathe = 1f + 0.006f * (float) Math.sin(t * 1.9f + treePhase[i]);
        float tw = bmp.getWidth() * sc;
        float th = bmp.getHeight() * sc;
        treeMatrix.reset();
        treeMatrix.setScale(sc * breathe, sc);
        treeMatrix.postTranslate(treeX[i] - tw * 0.5f, treeY[i] - th);
        treeMatrix.postRotate(ang, treeX[i], treeY[i]);
    }

    private void drawLeaves(Canvas c, int w, int h, float dt, float t) {
        int n = leafX.length;
        if (n == 0) return;
        boolean hardWind = kind == WIND || kind == STORM || kind == HAIL;
        // the rare daytime leaves disappear after dusk; the wind scenes keep theirs
        if (!hardWind && dayness < 0.22f) return;
        float sp = speed();
        float gust = 0.45f + 0.30f * (float) Math.sin(t * 0.37f)
                + 0.18f * (float) Math.sin(t * 1.13f + 1.7f)
                + 0.07f * (float) Math.sin(t * 2.71f + 0.4f);
        float windF = Math.min(3.6f, 0.35f + windPower() / 25f);
        float nightFade = 0.55f + 0.45f * dayness;
        // a handful of leaves should whisper through a calm sky, not storm past it
        float rare = n <= 8 ? 0.68f : 1f;
        drop.setShader(null);
        drop.setColorFilter(treeTint(4));
        for (int i = 0; i < n; i++) {
            leafPhase[i] += dt * (1.1f + 0.9f * gust) * leafSpin[i];
            float flutter = (float) Math.sin(leafPhase[i]);
            float vx = leafDX[i] * (46f + 210f * windF * gust)
                    + flutter * 26f * leafDX[i]
                    + (float) Math.sin(leafPhase[i] * 0.63f + i) * 22f;
            float vy = leafDX[i] * (14f + 26f * gust) * (float) Math.cos(leafPhase[i] * 1.3f)
                    + 16f * (float) Math.sin(leafPhase[i] * 0.8f + i);
            leafX[i] += vx * dt * sp;
            leafY[i] += vy * dt * sp;
            leafRot[i] += leafSpin[i] * (150f + 320f * gust) * dt * leafDX[i];
            if (leafY[i] < -h * 0.05f) leafY[i] = h * 0.05f;
            else if (leafY[i] > h * 0.92f) leafY[i] = h * 0.92f;
            if (leafX[i] > w + 60f) {
                leafX[i] = -50f;
                leafY[i] = h * (0.05f + 0.80f * rnd.nextFloat());
            } else if (leafX[i] < -60f) {
                leafX[i] = w + 50f;
                leafY[i] = h * (0.05f + 0.80f * rnd.nextFloat());
            }
            float sz = leafSize[i] * rare;
            Bitmap bmp = leafSprite[leafArt[i]];
            leafMatrix.reset();
            leafMatrix.setScale(sz / bmp.getWidth(), sz / bmp.getHeight());
            leafMatrix.postRotate(leafRot[i]);
            leafMatrix.postTranslate(leafX[i], leafY[i]);
            drop.setAlpha(Math.round(235 * nightFade * (rare < 1f ? 0.82f : 1f)));
            c.drawBitmap(bmp, leafMatrix, drop);
        }
        drop.setColorFilter(null);
        drop.setAlpha(255);
    }

    /** Hailstones fall, bounce twice off the shore and leave a small icy ring behind. */
    private void drawHail(Canvas c, int w, int h, float dt, float t, boolean back) {
        int n = hailX.length;
        if (n == 0) return;
        float g = h * 2.6f;
        float sp = speed();
        float gust = 0.5f + 0.5f * (float) Math.sin(t * 0.41f + 0.8f);
        float drift = (10f + windPower() * 1.15f) * (0.7f + 0.5f * gust);
        float bar = back ? backPrecipFloor(h) : precipFloor(h);
        float vis = back ? 0.80f : 1f;
        for (int i = 0; i < n; i++) {
            if ((hailZ[i] < 0.5f) != back) continue;
            hailAge[i] += dt;
            hailVY[i] += g * dt;
            // every stone drifts on its own, so the shower never falls in neat rows
            float own = frac(i * 0.618f + 0.17f);
            float jitter = (float) Math.sin(t * (1.7f + 1.9f * own) + i * 2.3f);
            hailX[i] += (hailVX[i] + drift * (0.30f + 0.85f * own)
                    + jitter * h * 0.030f) * dt * sp;
            hailY[i] += hailVY[i] * dt * sp;
            float floor = bar - hailR[i];
            if (back) {
                // distant hail lands on mountains, the hut roof and tree crowns too
                float surf = backSurfaceAt(hailX[i], w, h, true);
                if (hailY[i] >= surf - hailR[i]) {
                    resetHail(i, w, h, false);
                    continue;
                }
            }
            if (hailY[i] >= floor) {
                if (!back && hailVY[i] > h * 0.30f && hailHits[i] < 2) {
                    hailHits[i]++;
                    hailY[i] = floor;
                    hailVY[i] = -hailVY[i] * (0.20f + 0.30f * own);
                    hailVX[i] = (rnd.nextFloat() - 0.5f) * h * (0.10f + 0.20f * own);
                    hailAge[i] = 0f;
                } else {
                    resetHail(i, w, h, false);
                    continue;
                }
            }
            if (hailX[i] > w + 40f) hailX[i] = -30f;
            else if (hailX[i] < -40f) hailX[i] = w + 30f;

            float r = hailR[i];
            if (back) r = Math.max(r, h * 0.0016f);  // keep the distant stones legible
            boolean icy = kind == HAIL;
            float near = clamp01((r / h - 0.0009f) / 0.0042f);
            float light = 0.5f + 0.5f * dayness;
            line.setStyle(Paint.Style.STROKE);
            line.setColor(0xFFDDEBFF);
            line.setStrokeWidth(Math.max(1f, r * (icy ? 0.65f : 0.50f)));
            line.setAlpha(Math.round((icy ? 54f : 24f) * light * vis));
            c.drawLine(hailX[i], hailY[i] - Math.min(h * 0.040f, hailVY[i] * (0.008f + 0.006f * near)),
                    hailX[i], hailY[i], line);
            // no halo at all: just a compact icy stone with one crisp highlight
            spark.setColor(icy ? 0xFFC4DCF5 : 0xFFB6CADF);
            spark.setAlpha(Math.round((icy ? 175f : 90f) * light * vis));
            c.drawCircle(hailX[i], hailY[i], r * (icy ? 1.22f : 0.95f), spark);
            spark.setColor(0xFFF7FBFF);
            spark.setAlpha(Math.round((icy ? 205f : 110f) * light * vis));
            c.drawCircle(hailX[i] - r * 0.22f, hailY[i] - r * 0.22f, r * (icy ? 0.62f : 0.45f), spark);
            if (!back && hailAge[i] < 0.22f) {
                float k = hailAge[i] / 0.22f;
                line.setColor(0xFFE3F0FF);
                line.setStrokeWidth(Math.max(1f, r * 0.55f));
                line.setAlpha(Math.round((icy ? 100f : 40f) * (1f - k)));
                c.drawCircle(hailX[i], bar, r * (1.5f + 4.0f * k), line);
            }
        }
        if (back && kind == HAIL) drawRoofSplashes(c, h, t);
    }

    private void drawHaze(Canvas c, int w, int h) {
        paint.setAlpha(255);
        paint.setShader(haze);
        c.drawRect(0, h * 0.5f, w, h * 0.85f, paint);
        paint.setShader(null);
        paint.setAlpha(255);
    }

    private void drawCityLights(Canvas c, int w, int h, float t) {
        float night = Math.max(0f, 1f - dayness * 2.2f);
        if (night < 0.25f || kind == FOG || kind == SNOW) return;
        int n = cityXY.length / 3;
        spark.setColor(0xFFFFC978);
        for (int i = 0; i < n; i++) {
            float x = cityXY[i * 3];
            float y = cityXY[i * 3 + 1];
            float ph = cityXY[i * 3 + 2];
            float a = night * (0.55f + 0.45f * (float) Math.sin(t * 0.9f + ph))
                    * (kind == STORM || kind == HAIL ? 0.55f : 1f);
            spark.setAlpha(Math.round(210 * a));
            c.drawCircle(x, y, Math.max(1f, h / 720f), spark);
            // a soft reflection in the water below
            spark.setAlpha(Math.round(45 * a));
            float len = h * (0.018f + 0.020f * Math.abs((float) Math.sin(t * 0.5f + ph)));
            c.drawRect(x - Math.max(1f, w / 900f), h * 0.885f,
                    x + Math.max(1f, w / 900f), h * 0.885f + len, spark);
        }
    }

    private void drawWater(Canvas c, int w, int h, float t) {
        float top = precipFloor(h);
        if (top > h - 4f) top = Math.max(0f, h * 0.875f - sceneLift);
        if (lakeShader == null || Math.abs(lakeTop - top) > 0.5f) {
            lakeTop = top;
            float day = clamp01(dayness);
            // a real blue lake: deep teal-blue at the surface, dark navy underneath (kept a touch
            // darker and less cyan than a postcard lake, so the glass UI above stays readable)
            int surfaceCol = mix(0xFF0A1E30, 0xFF256E96, day);
            surfaceCol = mix(surfaceCol, bottom, 0.16f);
            surfaceCol = mix(surfaceCol, 0xFF8FD6EC, warmth * 0.09f);
            int midCol = mix(0xFF061627, 0xFF10496B, day);
            int deepCol = mix(0xFF030B14, 0xFF061D2E, day);
            if (season == SEASON_WINTER) {
                surfaceCol = mix(surfaceCol, 0xFF2A5E7C, 0.35f);
                midCol = mix(midCol, 0xFF123A52, 0.30f);
            }
            if (kind == STORM || kind == HAIL || kind == RAIN) {
                surfaceCol = mix(surfaceCol, 0xFF274A5E, 0.28f);
                midCol = mix(midCol, 0xFF0F2E42, 0.24f);
            }
            lakeShader = new LinearGradient(0, top, 0, h,
                    new int[]{surfaceCol, midCol, deepCol}, new float[]{0f, 0.42f, 1f},
                    Shader.TileMode.CLAMP);
        }
        paint.setShader(lakeShader);
        paint.setAlpha(255);
        c.drawRect(0, top, w, h, paint);
        paint.setShader(null);
        float wetBottom = dockTopPx > 0 ? Math.min(h, dockTopPx) : h;
        if (wetBottom <= top + 2f) wetBottom = h;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        // long swell lines drifting across the lake
        line.setColor(mix(0xFFBFE6FF, 0xFFFFFFFF, 0.30f * clamp01(dayness)));
        for (int i = 0; i < 18; i++) {
            float y = top + (i + 0.6f) / 18f * (wetBottom - top);
            float wave = (float) Math.sin(t * 0.55f + i * 1.1f) * w * 0.03f;
            float x0 = w * (0.02f + 0.12f * frac(i * 0.37f + 0.1f)) + wave;
            float x1 = w * (0.52f + 0.46f * frac(i * 0.61f + 0.3f)) + wave;
            line.setStrokeWidth(Math.max(1f, h / 950f));
            line.setAlpha((int) Math.round(12 + 20 * Math.abs(Math.sin(t * 0.45f + i * 1.7f))));
            c.drawLine(x0, y, x1, y, line);
        }
        // short glittering ripples, densest near the surface
        for (int i = 0; i < 54; i++) {
            float y = top + (wetBottom - top) * frac(i * 0.371f + 0.08f);
            float depth = clamp01((y - top) / Math.max(1f, wetBottom - top));
            float x = w * frac(i * 0.618034f + 0.41f)
                    + (float) Math.sin(t * 0.9f + i * 1.3f) * w * 0.008f;
            float len = w * (0.004f + 0.016f * frac(i * 0.53f + 0.2f));
            line.setStrokeWidth(Math.max(0.8f, h / 1100f));
            line.setColor(0xFFD8F0FF);
            line.setAlpha(Math.round((8 + 22 * (float) Math.abs(Math.sin(t * 1.25f + i * 2.1f)))
                    * (0.45f + 0.55f * depth)));
            c.drawLine(x - len, y, x + len, y, line);
        }
        // a thin bright fringe where the water meets the dark strip under the bank
        line.setColor(0xFFCFEFFF);
        line.setStrokeWidth(Math.max(1f, h / 780f));
        for (int i = 0; i < 7; i++) {
            float y = top + h * (0.003f + 0.004f * i);
            float x0 = w * (0.03f + 0.16f * frac(i * 0.41f + 0.2f));
            float x1 = x0 + w * (0.10f + 0.14f * frac(i * 0.63f + 0.5f));
            line.setAlpha(22 + (i % 3) * 11);
            c.drawLine(x0, y, x1, y, line);
        }
        line.setStrokeCap(Paint.Cap.BUTT);
        // a broken column of light under the sun or moon, the way a real lake reflects it
        float bodyA = sunUp ? 0.34f * dayness : 0.52f * Math.max(0f, 1f - dayness);
        if (bodyA > 0.03f && wetBottom > top + 6f) {
            int col = sunUp ? 0xFFFFD9A0 : 0xFFDCE9FF;
            float bx = sunUp ? sunX : moonX;
            for (int i = 0; i < 9; i++) {
                float y = top + (i + 0.65f) / 9f * (wetBottom - top);
                float spread = w * (0.016f + 0.0065f * i);
                float xx = bx + (float) Math.sin(t * 0.8f + i * 1.7f) * w * 0.012f;
                float flick = 0.55f + 0.45f * (float) Math.sin(t * 1.1f + i * 2.3f);
                line.setColor(col);
                line.setAlpha(Math.round(255f * bodyA * flick * (1f - i / 12f)));
                line.setStrokeWidth(Math.max(1f, h / 820f));
                c.drawLine(xx - spread, y, xx + spread, y, line);
            }
        }
    }

    private void drawFireflies(Canvas c, int w, int h, float t) {
        float night = Math.max(0f, 1f - dayness * 2.2f);
        if (night < 0.35f || kind == RAIN || kind == STORM || kind == HAIL
                || kind == SNOW || kind == FOG) return;
        int n = flyPhase.length;
        spark.setColor(0xFFFFD780);
        for (int i = 0; i < n; i++) {
            float a = (float) Math.pow(Math.max(0f, Math.sin(t * 0.55f + flyPhase[i])), 3) * night;
            if (a < 0.03f) continue;
            float x = flyXY[i * 2] + (float) Math.sin(t * 0.23f + flyPhase[i] * 2f) * w * 0.008f;
            float y = flyXY[i * 2 + 1] + (float) Math.cos(t * 0.19f + flyPhase[i]) * h * 0.006f;
            spark.setAlpha(Math.round(38 * a));
            c.drawCircle(x, y, Math.max(4f, h / 150f), spark);
            spark.setAlpha(Math.round(210 * a));
            c.drawCircle(x, y, Math.max(1.2f, h / 700f), spark);
        }
    }

    private void drawSplashes(Canvas c, int h, float t) {
        if (!(kind == RAIN || kind == STORM || kind == HAIL)) return;
        int n = splashXY.length / 3;
        float bar = precipFloor(h);
        float light = 0.55f + 0.45f * dayness;
        float pace = kind == HAIL ? 1.05f : 0.72f;
        line.setStyle(Paint.Style.STROKE);
        line.setColor(0xFFE4F1FF);
        line.setStrokeWidth(Math.max(1.1f, h / 760f));
        spark.setShader(null);
        for (int i = 0; i < n; i++) {
            float ph = frac(t * pace + splashXY[i * 3 + 2]);
            float e = (float) Math.sqrt(ph);
            float base = h * (kind == HAIL ? 0.010f : 0.0075f)
                    * (0.55f + 0.9f * frac(i * 0.37f + 0.2f));
            float r = base * (0.35f + 2.2f * e);
            float a = (1f - ph) * (1f - ph) * light;
            // the round footprint of the drop on the water: a thin ring that grows and fades
            line.setAlpha(Math.round(135f * a));
            c.drawOval(splashXY[i * 3] - r, bar - r * 0.30f,
                    splashXY[i * 3] + r, bar + r * 0.30f, line);
            line.setAlpha(Math.round(60f * a));
            c.drawOval(splashXY[i * 3] - r * 0.58f, bar - r * 0.17f,
                    splashXY[i * 3] + r * 0.58f, bar + r * 0.17f, line);
            // a real crown of droplets rising out of the impact
            if (ph < 0.55f) {
                float q = ph / 0.55f;
                float rise = r * (1.05f * q - 0.55f * q * q);
                spark.setColor(0xFFF2FAFF);
                spark.setAlpha(Math.round(175f * (1f - q) * light));
                float dot = Math.max(0.7f, h * 0.0014f);
                for (int j = -2; j <= 2; j++) {
                    float dx = j * r * 0.42f * (0.35f + 0.9f * q);
                    float dy = -rise * (1f - 0.14f * Math.abs(j))
                            + Math.abs(j) * r * 0.10f * q;
                    c.drawCircle(splashXY[i * 3] + dx, bar + dy, dot, spark);
                }
                spark.setAlpha(Math.round(230f * (1f - q) * light));
                c.drawCircle(splashXY[i * 3], bar - rise * 0.35f, dot * 1.1f, spark);
            }
        }
    }

    /**
     * Rain and hail striking the near bank: round rings on the soil plus a small crown of drops.
     * The band lies between the top of the bank and the tree line, in screen space.
     */
    private void drawGroundSplashes(Canvas c, int w, int h, float t) {
        if (!(kind == RAIN || kind == STORM || kind == HAIL)) return;
        float gTop = h * 0.820f - sceneLift;
        float gBot = Math.min(precipFloor(h), h * 0.862f - sceneLift);
        if (gBot <= gTop + h * 0.004f) return;
        float light = 0.55f + 0.45f * dayness;
        int count = kind == HAIL ? 30 : 24;
        line.setStyle(Paint.Style.STROKE);
        line.setColor(0xFFEAF3FF);
        line.setStrokeWidth(Math.max(1f, h / 820f));
        spark.setShader(null);
        for (int i = 0; i < count; i++) {
            float x = w * frac(i * 0.618034f + 0.09f);
            float y = gTop + (gBot - gTop) * frac(i * 0.371f + 0.23f);
            float ph = frac(t * (0.75f + 0.30f * frac(i * 0.17f + 0.4f))
                    + frac(i * 0.711f + 0.13f));
            float e = (float) Math.sqrt(ph);
            float base = h * (0.0065f + 0.0075f * frac(i * 0.53f + 0.07f));
            float r = base * (0.30f + 1.9f * e);
            float a = (1f - ph) * (1f - ph) * light;
            // a wet round mark on the earth, then the splash ring around it
            spark.setColor(0xFF0A0D12);
            spark.setAlpha(Math.round(52f * a));
            c.drawOval(x - r * 0.55f, y - r * 0.16f, x + r * 0.55f, y + r * 0.20f, spark);
            line.setAlpha(Math.round(150f * a));
            c.drawOval(x - r, y - r * 0.36f, x + r, y + r * 0.36f, line);
            line.setAlpha(Math.round(70f * a));
            c.drawOval(x - r * 0.55f, y - r * 0.19f, x + r * 0.55f, y + r * 0.19f, line);
            if (ph < 0.5f) {
                float q = ph / 0.5f;
                float rise = r * (1.0f * q - 0.5f * q * q);
                spark.setColor(0xFFF4FAFF);
                spark.setAlpha(Math.round(160f * (1f - q) * light));
                float dot = Math.max(0.6f, h * 0.0013f);
                for (int j = -1; j <= 1; j++) {
                    c.drawCircle(x + j * r * 0.40f * q, y - rise, dot, spark);
                }
            }
        }
    }

    private void drawPrecipitation(Canvas c, int w, int h, float dt, float t, boolean back) {
        drawHail(c, w, h, dt, t, back);
        int n = px.length;
        if (n == 0) return;
        float sp = speed();
        float backFloor = backPrecipFloor(h);
        if (kind == SNOW) {
            drop.setShader(null);
            drop.setColor(Color.WHITE);
            float baseR = Math.max(1f, h * 0.0024f);
            float floor = back ? backFloor : precipFloor(h);
            for (int i = 0; i < n; i++) {
                if ((pv[i] < 1.0f) != back) continue;
                float d = pv[i];                         // 0.6 .. 1.4
                float near = clamp01((d - 0.6f) / 0.8f); // 0 = far, 1 = right in front of the glass
                py[i] += h * 0.10f * (0.60f + 0.70f * d) * sp * dt;
                // a barely-there sway: the flakes drift, they never swing side to side
                px[i] += ((float) Math.sin(t * 0.85f + i) * (1.0f + 2.1f * near)
                        + windPower() * (0.004f + 0.008f * near)) * dt;
                float rad = baseR * (0.55f + 2.4f * near * near);
                if (back) {
                    // distant snow settles on mountains, the hut roof and tree crowns
                    float surf = backSurfaceAt(px[i], w, h, true);
                    if (py[i] >= surf - rad) {
                        py[i] = -rad - rnd.nextFloat() * h * 0.05f;
                        px[i] = rnd.nextFloat() * w * 1.1f;
                        continue;
                    }
                }
                if (py[i] > floor - rad) {
                    // flakes settle on the dock edge, then a fresh one drifts in from the top
                    py[i] = -rad - rnd.nextFloat() * h * 0.05f;
                    px[i] = rnd.nextFloat() * w * 1.1f;
                }
                if (px[i] > w * 1.12f) px[i] = -w * 0.08f;
                float vis = back ? 0.82f : 1f;
                // no halo: a crisp flake with tiny arms on the near ones
                drop.setAlpha(Math.round((132f + 110f * near) * vis));
                c.drawCircle(px[i], py[i], rad, drop);
                if (near > 0.45f) {
                    line.setStyle(Paint.Style.STROKE);
                    line.setColor(Color.WHITE);
                    line.setStrokeWidth(Math.max(0.6f, rad * 0.30f));
                    line.setAlpha(Math.round((60f + 80f * near) * vis));
                    float arm = rad * 1.55f;
                    for (int k = 0; k < 3; k++) {
                        float a = k * 1.0471976f + i * 0.41f;
                        float dx = (float) Math.cos(a) * arm;
                        float dy = (float) Math.sin(a) * arm;
                        c.drawLine(px[i] - dx, py[i] - dy, px[i] + dx, py[i] + dy, line);
                    }
                }
            }
        } else {
            if (dropSprite == null) return;
            float slant = Math.min(0.55f, windPower() / 54f);
            float rot = -(float) Math.toDegrees(Math.atan(slant));
            float baseLen = h * 0.040f;
            float floor = back ? backFloor : precipFloor(h);
            drop.setShader(null);
            drop.setColorFilter(null);
            for (int i = 0; i < n; i++) {
                if ((pv[i] < 1.0f) != back) continue;
                float d = pv[i];                         // 0.6 .. 1.4
                float near = clamp01((d - 0.6f) / 0.8f); // 0 = far, 1 = close to the camera
                float fall = h * (0.55f + 0.95f * d) * sp * dt;
                py[i] += fall;
                px[i] += fall * slant * (0.65f + 0.75f * near);
                float len = baseLen * (0.45f + 1.70f * near) * (0.88f + 0.24f * frac(i * 0.37f));
                if (back) {
                    // distant rain lands on mountains, the hut roof and tree crowns
                    float surf = backSurfaceAt(px[i], w, h, true);
                    if (py[i] >= surf - len * 0.02f) {
                        py[i] = -len;
                        px[i] = rnd.nextFloat() * w * 1.3f - w * 0.12f;
                        continue;
                    }
                }
                if (py[i] > floor - len * 0.15f) {
                    py[i] = -len;
                    px[i] = rnd.nextFloat() * w * 1.3f - w * 0.12f;
                }
                float wid = len * (0.085f + 0.075f * near);
                dropMatrix.reset();
                dropMatrix.setScale(wid / dropSprite.getWidth(), len / dropSprite.getHeight());
                dropMatrix.postTranslate(-wid * 0.5f, 0f);
                dropMatrix.postRotate(rot);
                dropMatrix.postTranslate(px[i], py[i]);
                float vis = back ? 0.80f : 1f;
                drop.setAlpha(Math.round((90f + 130f * near) * vis));
                c.drawBitmap(dropSprite, dropMatrix, drop);
                // near streaks get a faint wet smear, which sells the depth of the downpour
                if (!back && near > 0.58f) {
                    dropMatrix.postScale(1.9f, 1.02f, px[i], py[i]);
                    drop.setAlpha(Math.round(18f + 24f * near));
                    c.drawBitmap(dropSprite, dropMatrix, drop);
                }
            }
            if (back && (kind == RAIN || kind == STORM)) drawRoofSplashes(c, h, t);
        }
    }

    /** The line where the distant precipitation stops: the base of the near tree row. */
    private float backPrecipFloor(int h) {
        return Math.max(h * 0.50f, h * 0.869f);
    }

    /**
     * Top of the nearest front-row canopy at {@code x}, or -1 over open ground. The distant shower
     * uses it so far drops visibly land on the tree crowns instead of passing through them.
     */
    private float canopyTopAt(float x, int h) {
        int n = treeX.length;
        if (n == 0) return -1f;
        float best = -1f;
        for (int i = 0; i < n; i++) {
            float th = treeS[i] * (h * 0.30f);
            float halfW = th * (treeArt[i] >= 4 ? 0.22f : 0.30f);
            if (Math.abs(x - treeX[i]) > halfW) continue;
            float top = treeY[i] - th * 0.90f;
            if (best < 0f || top < best) best = top;
        }
        return best;
    }

    /** The crest of the highest ridge at {@code x}, in scene space, or -1. */
    private float ridgeTopAt(float x, int w) {
        if (w <= 0 || ridgeY[0] == null) return -1f;
        float best = -1f;
        float u = clamp01(x / w);
        for (int r = 0; r < 3; r++) {
            float[] ys = ridgeY[r];
            if (ys == null || ys.length < 2) continue;
            int n = ys.length - 1;
            float pos = u * n;
            int k = Math.min(n - 1, (int) pos);
            float f = pos - k;
            float y = ys[k] + (ys[k + 1] - ys[k]) * f;
            if (best < 0f || y < best) best = y;
        }
        return best;
    }

    /** The crest of the great left massif at {@code x}, in scene space, or -1. */
    private float greatTopAt(float x, int w, int h) {
        int n = greatCrestX.length;
        if (n < 2 || x < greatCrestX[0] || x > greatCrestX[n - 1]) return -1f;
        for (int i = 0; i < n - 1; i++) {
            if (x < greatCrestX[i] || x > greatCrestX[i + 1]) continue;
            float dx = greatCrestX[i + 1] - greatCrestX[i];
            float f = dx <= 0.001f ? 0f : (x - greatCrestX[i]) / dx;
            return greatCrestY[i] + (greatCrestY[i + 1] - greatCrestY[i]) * f;
        }
        return -1f;
    }

    /**
     * The surface the distant shower lands on at {@code x}: the hut roof, a tree crown, a far
     * mountain crest, or the base of the near tree row. Half the far drops are allowed to ride in
     * front of the mountains, so the shower keeps its depth instead of stopping in one flat line.
     */
    private float backSurfaceAt(float x, int w, int h, boolean overMountains) {
        float surf = backPrecipFloor(h);
        float canopy = canopyTopAt(x, h);
        if (canopy > 0f) surf = Math.min(surf, canopy);
        if (x > cabinRoofLeft && x < cabinRoofRight) {
            surf = Math.min(surf, cabinRoofScreenY(x));
        }
        if (overMountains) {
            float ridge = ridgeTopAt(x, w);
            if (ridge > 0f) surf = Math.min(surf, ridge);
            float great = greatTopAt(x, w, h);
            if (great > 0f) surf = Math.min(surf, great);
        }
        return surf;
    }

    /**
     * Small impacts where the distant shower meets the far mountains, the tree crowns and the hut
     * roof: a droplet and a short-lived ring, dimmed by the haze so it stays in the distance.
     */
    private void drawFarImpacts(Canvas c, int w, int h, float t) {
        if (!(kind == RAIN || kind == STORM || kind == HAIL)) return;
        float light = 0.5f + 0.5f * dayness;
        spark.setShader(null);
        line.setStyle(Paint.Style.STROKE);
        line.setColor(0xFFE6F2FF);
        line.setStrokeWidth(Math.max(0.8f, h / 1000f));
        float dot = Math.max(0.6f, h * 0.0015f);
        // the crest of the great massif and the near ridge catch the far drops
        for (int i = 0; i < 16; i++) {
            float x = w * (0.012f + 0.047f * i);
            float y = greatTopAt(x, w, h);
            if (y < 0f) y = ridgeTopAt(x, w);
            if (y < 0f) continue;
            float ph = frac(t * 1.05f + i * 0.37f);
            float a = (1f - ph) * (1f - ph) * light;
            if (a < 0.05f) continue;
            line.setAlpha(Math.round(58f * a));
            float r = h * 0.0028f * (0.4f + ph);
            c.drawOval(x - r, y - r * 0.42f, x + r, y + r * 0.42f, line);
            spark.setColor(0xFFF0F8FF);
            spark.setAlpha(Math.round(110f * a));
            c.drawCircle(x, y - r * 0.4f, dot * (0.6f + ph * 0.5f), spark);
        }
        // front-row crowns: visible little splashes on the foliage
        int n = treeX.length;
        for (int i = Math.max(0, n - 8); i < n; i++) {
            float y = treeY[i] - treeS[i] * h * 0.30f * 0.90f;
            float ph = frac(t * 1.25f + i * 0.53f);
            float a = (1f - ph) * (1f - ph) * light;
            if (a < 0.05f) continue;
            float r = h * 0.0034f * (0.35f + ph);
            line.setAlpha(Math.round(74f * a));
            c.drawOval(treeX[i] - r, y - r * 0.5f, treeX[i] + r, y + r * 0.5f, line);
            if (ph < 0.5f) {
                float q = ph / 0.5f;
                spark.setColor(0xFFF4FAFF);
                spark.setAlpha(Math.round(120f * (1f - q) * light));
                c.drawCircle(treeX[i] - r * 0.6f, y - r * 0.9f * q, dot * 0.8f, spark);
                c.drawCircle(treeX[i] + r * 0.5f, y - r * 0.7f * q, dot * 0.7f, spark);
            }
        }
        spark.setAlpha(255);
        line.setAlpha(255);
    }

    /** Tiny bright flecks that pop where the far rain strikes the hut roof. */
    private void drawRoofSplashes(Canvas c, int h, float t) {
        if (cabinRoofRight <= cabinRoofLeft) return;
        spark.setShader(null);
        spark.setColor(0xFFDDEBFF);
        for (int i = 0; i < 9; i++) {
            float x = cabinRoofLeft + (cabinRoofRight - cabinRoofLeft) * frac(0.08f + i * 0.101f);
            float y = cabinRoofScreenY(x);
            float ph = frac(t * 1.7f + i * 0.37f);
            float a = (float) Math.pow(1f - ph, 3f);
            if (a < 0.05f) continue;
            spark.setAlpha(Math.round(120f * a));
            c.drawCircle(x, y - h * 0.002f, Math.max(0.8f, h * 0.0018f) * (0.7f + ph), spark);
        }
        spark.setAlpha(255);
    }


    private static float frac(float x) {
        return x - (float) Math.floor(x);
    }

    private static float[] ensure(float[] a, int n) {
        return a.length >= n ? a : java.util.Arrays.copyOf(a, Math.max(n, a.length * 2));
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        running = false;
    }
}
