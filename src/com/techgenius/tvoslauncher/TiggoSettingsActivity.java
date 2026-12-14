package com.techgenius.tvoslauncher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Touch-first settings of the TIGGO 9 launcher: a glass sidebar whose blue highlight slides between
 * sections, and a "Personalization" section (wallpaper, themes, clock / weather / widget styles).
 */
public class TiggoSettingsActivity extends Activity {
    private static final int REQ_WALL = 9601;
    private static final int REQ_VIDEO = 9602;
    private static final String[] SECTIONS = {
            "Главная", "Wi-Fi", "Bluetooth", "Экран и яркость", "Звук",
            "Персонализация", "Приложения", "Система", "О лаунчере"};
    private static final int[] SECTION_COLORS = {
            0xFF30D158, 0xFF0A84FF, 0xFF0A84FF, 0xFF0A84FF, 0xFFFF375F,
            0xFF5E5CE6, 0xFFBF5AF2, 0xFF8E8E93, 0xFF8E8E93};
    private static final String[] WALL_PRESETS = {};
    private static final String[] WALL_CAPTIONS = {
            "Фото 1", "Фото 2", "Фото 3", "Фото 4", "Фото 5",
            "Аврора", "Полночь", "Закат", "Океан", "Графит"};

    private interface IntPick {
        boolean on(int index);
    }

    private SharedPreferences prefs;
    private Root rootView;
    private FrameLayout contentHost;
    private TextView titleView;
    private View highlight;
    private final List<TextView> sideLabels = new ArrayList<>();
    private final List<Runnable> backStack = new ArrayList<>();
    private Runnable currentPage;
    private int section = 5;
    private int W;
    private int H;
    private float k = 1f;
    private int rowH;
    private int padTop;
    private String themeSig;

    private final class Root extends FrameLayout {
        Root(Context c) {
            super(c);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            if (w > 0 && h > 0 && (w != W || h != H)) {
                final int nw = w;
                final int nh = h;
                post(() -> {
                    W = nw;
                    H = nh;
                    build();
                });
            }
        }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        TiggoText.init(this);
        Ui.font(this, "regular");
        prefs = TiggoTheme.prefs(this);
        TiggoTheme.loadLens(this);
        rootView = new Root(this);
        rootView.setBackgroundColor(0xFF0A1022);
        setContentView(rootView);
    }

    // ------------------------------------------------------------------ helpers

    private int m(float v) {
        return Math.round(v * k);
    }

    private FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private FrameLayout.LayoutParams pos(int w, int h, int left, int top) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h, Gravity.TOP | Gravity.START);
        p.leftMargin = left;
        p.topMargin = top;
        return p;
    }

    private FrameLayout.LayoutParams posEnd(int w, int h, int right, int top) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h, Gravity.TOP | Gravity.END);
        p.rightMargin = right;
        p.topMargin = top;
        return p;
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    /** iOS grouped-list glass: blurred wallpaper, a colour tint, a refracting rim and a light streak. */
    private android.graphics.drawable.Drawable glass(int radiusPx, int fill) {
        int a = Math.min(0x78, Math.max(0x30, Color.alpha(fill)));
        return new LiquidGlass(radiusPx, (a << 24) | (fill & 0x00FFFFFF),
                Math.max(1f, k * 1.6f), false);
    }

    /** iOS system colours for the rounded-square setting icons. */
    static final int IOS_BLUE = 0xFF0A84FF, IOS_GREEN = 0xFF30D158, IOS_RED = 0xFFFF375F,
            IOS_ORANGE = 0xFFFF9F0A, IOS_INDIGO = 0xFF5E5CE6, IOS_PURPLE = 0xFFBF5AF2,
            IOS_TEAL = 0xFF40C8E0, IOS_GRAY = 0xFF8E8E93, IOS_PINK = 0xFFFF2D55, IOS_YELLOW = 0xFFFFCC00;

    private static int iconColorFor(String title) {
        String t = title == null ? "" : title.toLowerCase(java.util.Locale.ROOT);
        String[][] map = {
                {"wi-fi", "wifi", "сеть", "network"}, {"bluetooth"},
                {"ярк", "экран", "display", "bright"}, {"звук", "громк", "sound", "volume"},
                {"обои", "wallpaper"}, {"икон", "icon"}, {"док", "dock"},
                {"музык", "music"}, {"навиг", "nav"}, {"час", "clock"}, {"погод", "weather"},
                {"виджет", "widget"}, {"градиент", "акцент", "цвет", "gradient", "accent", "colour", "color"},
                {"приложен", "apps", "app"}, {"окн", "window", "freeform"}, {"обнов", "update"},
                {"верси", "version", "о лаунч", "about"}, {"главн", "home"}};
        int[] colors = {IOS_BLUE, IOS_BLUE, IOS_BLUE, IOS_RED, IOS_TEAL, IOS_INDIGO, IOS_GRAY,
                IOS_PINK, IOS_GREEN, IOS_ORANGE, IOS_TEAL, IOS_INDIGO, IOS_PURPLE,
                IOS_PURPLE, IOS_INDIGO, IOS_GREEN, IOS_GRAY, IOS_GREEN};
        for (int i = 0; i < map.length; i++) for (String w : map[i]) if (t.contains(w)) return colors[i];
        return IOS_GRAY;
    }

    /** White glyph inside an iOS rounded square of the given colour. */
    private View iosIcon(Bitmap b, int color, int size) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{TiggoTheme.mix(color, 0xFFFFFFFF, 0.12f), color});
        g.setCornerRadius(size * 0.26f);
        f.setBackground(g);
        ImageView iv = icon(b);
        iv.setColorFilter(Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN);
        int pad = Math.round(size * 0.17f);
        iv.setPadding(pad, pad, pad, pad);
        f.addView(iv, match());
        return f;
    }

    /** iOS switch: green when on, a white knob that slides. */
    private View iosSwitch(boolean on) {
        FrameLayout sw = new FrameLayout(this);
        GradientDrawable track = new GradientDrawable();
        track.setCornerRadius(m(20));
        track.setColor(on ? IOS_GREEN : 0x5278788C);
        sw.setBackground(track);
        View knob = new View(this);
        GradientDrawable kg = new GradientDrawable();
        kg.setShape(GradientDrawable.OVAL);
        kg.setColor(Color.WHITE);
        knob.setBackground(kg);
        knob.setElevation(m(3));
        FrameLayout.LayoutParams kl = new FrameLayout.LayoutParams(m(34), m(34),
                Gravity.CENTER_VERTICAL | (on ? Gravity.END : Gravity.START));
        kl.leftMargin = m(3);
        kl.rightMargin = m(3);
        sw.addView(knob, kl);
        return sw;
    }

    private GradientDrawable mask(int radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(radiusPx);
        return g;
    }

    private RippleDrawable pressable(int radiusPx, int fill) {
        int tint = (fill == 0x33FFFFFF || fill == 0x44FFFFFF) ? 0x2EFFFFFF : fill;
        return new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF),
                new LiquidGlass(radiusPx, tint, Math.max(1f, k * 1.6f), false), mask(radiusPx));
    }

    private RippleDrawable rippleOnly(int radiusPx) {
        return new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), null, mask(radiusPx));
    }

    private int cardFill() {
        // the card tint follows the chosen glass finish, so the list matches the home panels
        return TiggoTheme.barFill(this);
    }

    private TextView text(String value, float size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(Color.WHITE);
        // the settings type is a touch larger overall, as asked
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * k * 1.14f);
        t.setTypeface(Ui.font(this, bold ? "semibold" : "regular"));
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    private ImageView icon(Bitmap b) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iv.setImageBitmap(b);
        return iv;
    }

    private Bitmap assetBitmap(String path) {
        try (InputStream in = getAssets().open(path)) {
            return BitmapFactory.decodeStream(in);
        } catch (Throwable t) {
            return null;
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int accent() {
        return TiggoTheme.accent(this);
    }

    // ------------------------------------------------------------------ frame

    private void build() {
        rootView.removeAllViews();
        sideLabels.clear();
        k = Math.max(0.2f, Math.min(W / 1672f, H / 941f));
        rowH = m(92);
        padTop = m(16);
        int[] grad = TiggoTheme.menuGrad(this);

        ImageView bg = new ImageView(this);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bg.setBackgroundColor(0xFF0A1022);
        rootView.addView(bg, match());
        View shade = new View(this);
        if (TiggoGlass.backdrop != null) {
            // the bright, saturated wallpaper: the glass panes must sample real colour, not a
            // near-black copy, or the whole menu reads as flat grey
            bg.setImageBitmap(TiggoGlass.backdrop);
            shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x2203060B, 0x3303060B, 0x8A03060B}));
        } else if (TiggoGlass.heavy != null) {
            bg.setImageBitmap(TiggoGlass.heavy);
            shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x44000000, 0x66000000, 0xA0000000}));
        } else {
            loadBackdrop(bg);
            shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{TiggoTheme.withAlpha(grad[0], 0xC8), TiggoTheme.withAlpha(grad[1], 0xEE)}));
        }
        rootView.addView(shade, match());

        buildHeader();
        buildSidebar();
        contentHost = new FrameLayout(this);
        int cw = Math.max(m(600), W - m(438) - m(46));
        int ch = Math.max(m(400), H - m(106) - m(32));
        rootView.addView(contentHost, pos(cw, ch, m(438), m(106)));
        if (currentPage != null) currentPage.run();
        else showSection(section);
        themeSig = TiggoTheme.signature(this);
    }

    /** Rebuilds the whole screen when the launcher theme/accent/menu has changed. */
    private boolean refreshStyleIfNeeded() {
        String sig = TiggoTheme.signature(this);
        if (themeSig == null) {
            themeSig = sig;
            return false;
        }
        if (sig.equals(themeSig)) return false;
        themeSig = sig;
        if (W > 0 && H > 0) {
            build();
            return true;
        }
        return false;
    }

    @Override protected void onResume() {
        super.onResume();
        TiggoGlass.softLens = true;  // refraction stays, but sourced from the soft blur (no print)
        refreshStyleIfNeeded();
    }

    @Override protected void onPause() {
        TiggoGlass.softLens = false;  // the home behind gets its sharp live glass back
        super.onPause();
    }

    private void loadBackdrop(final ImageView target) {
        final String sel = prefs.getString(TiggoTheme.K_WALL, "auto");
        new Thread(() -> {
            Bitmap small = null;
            try {
                Bitmap src = thumbFor(sel, 480, 270);
                if (src != null) small = Bitmap.createScaledBitmap(src, 64, 36, true);
            } catch (Throwable ignored) {
                // keep the plain background
            }
            final Bitmap result = small;
            runOnUiThread(() -> {
                if (result != null) target.setImageBitmap(result);
            });
        }).start();
    }

    private Bitmap thumbFor(String key, int w, int h) {
        try {
            String style = key;
            if (style.startsWith("photo:")) {
                return Scenes.loadAssetBitmap(this, "backgrounds/" + style.substring(6), w, h);
            }
            if (style.startsWith("tiggo:")) {
                Bitmap own = TiggoHome.loadOwnWallpaper(this, style.substring(6));
                return own == null ? null : Bitmap.createScaledBitmap(own, w, h, true);
            }
            return MainActivity.makeWallpaperBase(style);
        } catch (Throwable t) {
            return null;
        }
    }

    private void buildHeader() {
        FrameLayout back = new FrameLayout(this);
        back.setBackground(pressable(m(24), 0x33FFFFFF));
        back.addView(icon(TiggoIcons.back(m(42), Color.WHITE)), match());
        back.setOnClickListener(v -> goBack());
        rootView.addView(back, pos(m(88), m(70), m(54), m(22)));

        titleView = text("", 52, true);
        titleView.setTypeface(Ui.font(this, "display"));
        rootView.addView(titleView, pos(ViewGroup.LayoutParams.WRAP_CONTENT, m(70), m(166), m(20)));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.HORIZONTAL);
        right.setGravity(Gravity.CENTER_VERTICAL);
        TextClock time = new TextClock(this);
        time.setFormat24Hour("HH:mm");
        time.setFormat12Hour("HH:mm");
        time.setTextColor(Color.WHITE);
        time.setTextSize(TypedValue.COMPLEX_UNIT_PX, 30 * k);
        time.setTypeface(Ui.font(this, "regular"));
        time.setIncludeFontPadding(false);
        right.addView(time);
        View div = new View(this);
        div.setBackgroundColor(0x88FFFFFF);
        LinearLayout.LayoutParams dl = lp(Math.max(1, m(2)), m(30));
        dl.leftMargin = m(18);
        dl.rightMargin = m(18);
        right.addView(div, dl);
        right.addView(icon(Glyphs.get("wifi", m(38), Color.WHITE)), lp(m(46), m(46)));
        right.addView(icon(TiggoIcons.bluetooth(m(36), Color.WHITE)), lp(m(44), m(46)));
        TextView done = text(TiggoText.t("Готово"), 24, true);
        done.setGravity(Gravity.CENTER);
        done.setPadding(m(22), 0, m(22), 0);
        done.setBackground(pressable(m(22), 0x2EFFFFFF));
        done.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams dl2 = lp(ViewGroup.LayoutParams.WRAP_CONTENT, m(48));
        dl2.leftMargin = m(18);
        right.addView(done, dl2);
        rootView.addView(right, posEnd(ViewGroup.LayoutParams.WRAP_CONTENT, m(64), m(58), m(24)));
    }

    private Bitmap sectionIcon(int i, int px) {
        int light = 0xFFE8EEFF;
        switch (i) {
            case 0: return Glyphs.get("house", px, light);
            case 1: return Glyphs.get("wifi", px, light);
            case 2: return TiggoIcons.bluetooth(px, light);
            case 3: return TiggoIcons.sun(px, 0xFFFFB020);
            case 4: return TiggoIcons.volumeColored(px, light, 0xFF3C9BFF);
            case 5: return TiggoIcons.palette(px, Color.WHITE);
            case 6: return TiggoIcons.apps4(px, light);
            case 7: return TiggoIcons.infoCircle(px, light);
            default: return TiggoIcons.star(px, light);
        }
    }

    private void buildSidebar() {
        final int sideW = m(408);
        final int capsuleW = sideW - m(28);
        final int capsuleH = m(76);
        FrameLayout side = new FrameLayout(this);
        side.setBackground(glass(m(48), TiggoTheme.barFill(this)));
        side.setClipChildren(false);

        // Liquid-glass lens: the selected row is magnified a touch and the rim catches the light,
        // so moving the capsule feels like a smooth magnifying glass gliding over the list.
        highlight = new View(this);
        LiquidGlass lens = new LiquidGlass(m(27), TiggoTheme.withAlpha(accent(), 0x6E),
                Math.max(1f, k * 1.6f), false);
        highlight.setBackground(lens);
        // no elevation: the row labels must stay above the travelling lens
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(capsuleW, capsuleH);
        hlp.leftMargin = m(14);
        side.addView(highlight, hlp);
        highlight.setTranslationY(padTop + section * rowH + (rowH - capsuleH) / 2f);

        for (int i = 0; i < SECTIONS.length; i++) {
            final int idx = i;
            FrameLayout row = new FrameLayout(this);
            row.setBackground(rippleOnly(m(35)));
            FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(m(54), m(54), Gravity.START | Gravity.CENTER_VERTICAL);
            il.leftMargin = m(24);
            row.addView(iosIcon(sectionIcon(i, m(48)), SECTION_COLORS[i], m(54)), il);
            TextView label = text(TiggoText.t(SECTIONS[i]), 28, i == section);
            label.setMaxLines(2);
            FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.START | Gravity.CENTER_VERTICAL);
            ll.leftMargin = m(112);
            ll.rightMargin = m(14);
            row.addView(label, ll);
            sideLabels.add(label);
            row.setOnClickListener(v -> select(idx));
            FrameLayout.LayoutParams rl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowH);
            rl.topMargin = padTop + i * rowH;
            rl.leftMargin = m(14);
            rl.rightMargin = m(14);
            side.addView(row, rl);
        }
        rootView.addView(side, pos(sideW, padTop * 2 + SECTIONS.length * rowH, m(20), m(102)));
    }

    private void select(int idx) {
        if (idx == 0) {
            finish();
            return;
        }
        section = idx;
        backStack.clear();
        currentPage = null;
        for (int i = 0; i < sideLabels.size(); i++) {
            sideLabels.get(i).setTypeface(Ui.font(this, i == idx ? "semibold" : "regular"));
        }
        highlight.animate().cancel();
        highlight.animate().translationY(padTop + idx * rowH + (rowH - m(76)) / 2f)
                .setDuration(330)
                .setInterpolator(new android.view.animation.PathInterpolator(0.22f, 0.9f, 0.24f, 1f))
                .start();
        showSection(idx);
    }

    private void goBack() {
        if (!backStack.isEmpty()) {
            Runnable prev = backStack.remove(backStack.size() - 1);
            currentPage = prev;
            prev.run();
        } else {
            finish();
        }
    }

    @Override public void onBackPressed() {
        goBack();
    }

    @Override public void finish() {
        super.finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void openSub(Runnable sub) {
        backStack.add(currentPage);
        currentPage = sub;
        sub.run();
    }

    private void rerun() {
        refreshInPlace();
    }

    /**
     * Applies a look/theme/accent change without tearing the whole screen down: the travelling
     * capsule is recoloured in place and only the content pane is rebuilt, so the panel never
     * blinks shut and the sidebar capsule simply stays where it is.
     */
    private void refreshInPlace() {
        themeSig = TiggoTheme.signature(this);
        if (highlight != null) {
            LiquidGlass lens = new LiquidGlass(m(27), TiggoTheme.withAlpha(accent(), 0x6E),
                    Math.max(1f, k * 1.6f), false);
            highlight.setBackground(lens);
        }
        if (currentPage != null) currentPage.run();
    }

    private void showPage(String title, View content) {
        titleView.setText(title);
        contentHost.animate().cancel();
        contentHost.removeAllViews();
        ScrollView sv = new ScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        contentHost.addView(sv, match());
        // a quiet cross-fade with a hint of horizontal travel, so sections never snap in
        sv.setAlpha(0f);
        sv.setTranslationX(m(26));
        sv.animate().alpha(1f).translationX(0f).setDuration(240)
                .setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0.8f, 0.2f, 1f))
                .start();
        titleView.setAlpha(0f);
        titleView.animate().alpha(1f).setDuration(220).start();
    }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(0, 0, 0, m(40));
        return c;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(glass(m(32), cardFill()));
        c.setClipToOutline(true);
        c.setElevation(m(8));  // soft drop shadow under every card, iOS-style depth
        return c;
    }

    private void addCard(LinearLayout col, View card, float topMargin) {
        LinearLayout.LayoutParams l = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l.topMargin = m(topMargin);
        col.addView(card, l);
    }

    private View settingRow(Bitmap ic, String title, String value, View.OnClickListener click, boolean chevron) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(m(32), 0, m(28), 0);
        row.setMinimumHeight(m(104));
        row.setBackground(rippleOnly(m(28)));
        if (ic != null) row.addView(iosIcon(ic, iconColorFor(title), m(54)), lp(m(54), m(54)));
        TextView t = text(title, 29, false);
        LinearLayout.LayoutParams tl = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.weight = 1f;
        tl.leftMargin = ic != null ? m(28) : 0;
        row.addView(t, tl);
        boolean isOn = value != null && value.equals(TiggoText.t("Вкл"));
        boolean isOff = value != null && value.equals(TiggoText.t("Выкл"));
        if (isOn || isOff) {
            row.addView(iosSwitch(isOn), lp(m(84), m(42)));  // on / off reads as an iOS switch
        } else if (value != null) {
            TextView v = text(value, 27, false);
            v.setTextColor(0x99EBEBF5);
            row.addView(v, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if (chevron && !isOn && !isOff) {
            LinearLayout.LayoutParams cl = lp(m(32), m(32));
            cl.leftMargin = m(14);
            row.addView(icon(TiggoIcons.chevron(m(30), 0x66EBEBF5)), cl);
        }
        if (click != null) row.setOnClickListener(click);
        return row;
    }

    private View rowDivider() {
        View d = new View(this);
        d.setBackgroundColor(0x2EEBEBF5);
        LinearLayout.LayoutParams l = lp(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        l.leftMargin = m(114);
        l.rightMargin = m(26);
        d.setLayoutParams(l);
        return d;
    }

    private void openSystem(String action) {
        try {
            startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable t2) {
                toast(TiggoText.t("Настройки недоступны"));
            }
        }
    }

    /** Shows whether this launcher currently handles the home button. */
    private String homeRoleLabel() {
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null && getPackageName().equals(ri.activityInfo.packageName)) {
                return TiggoText.t("Этот лаунчер");
            }
        } catch (Throwable ignored) { }
        return TiggoText.t("Выбрать");
    }

    /** Opens the system "Default home app" picker (API 21+), falling back to app settings. */
    private void openHomeLauncherPicker() {
        try {
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable t2) {
                openSystem(Settings.ACTION_SETTINGS);
            }
        }
    }

    // ------------------------------------------------------------------ sections

    private void showSection(final int idx) {
        currentPage = () -> showSection(idx);
        switch (idx) {
            case 1: pageSimple("Wi-Fi", wifiState(), TiggoText.t("Открыть настройки Wi-Fi"), Settings.ACTION_WIFI_SETTINGS,
                    Glyphs.get("wifi", m(52), Color.WHITE)); break;
            case 2: pageSimple("Bluetooth", btState(), TiggoText.t("Открыть настройки Bluetooth"),
                    Settings.ACTION_BLUETOOTH_SETTINGS, TiggoIcons.bluetooth(m(52), Color.WHITE)); break;
            case 3: pageDisplay(); break;
            case 4: pageSound(); break;
            case 6: pageApps(); break;
            case 7: pageSystem(); break;
            case 8: pageAbout(); break;
            default: pagePersonalization(); break;
        }
    }

    @SuppressWarnings("deprecation")
    private String wifiState() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                for (Network n : cm.getAllNetworks()) {
                    NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                    if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                            && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return TiggoText.t("Подключено");
                }
            }
        } catch (Throwable ignored) {
            // unknown
        }
        return TiggoText.t("Нет подключения");
    }

    private String btState() {
        try {
            android.bluetooth.BluetoothAdapter a = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
            if (a != null) return a.isEnabled() ? TiggoText.t("Включён") : TiggoText.t("Выключен");
        } catch (Throwable ignored) {
            // permission missing
        }
        return TiggoText.t("Состояние неизвестно");
    }

    private void pageSimple(String title, String state, String button, final String action, Bitmap ic) {
        LinearLayout col = column();
        LinearLayout c = card();
        c.addView(settingRow(ic, title, state, null, false));
        c.addView(rowDivider());
        c.addView(settingRow(null, button, null, v -> openSystem(action), true));
        addCard(col, c, 0);
        showPage(title, col);
    }

    private View sliderRow(String title, int max, int current, final IntPick onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(m(30), m(18), m(30), m(18));
        row.addView(text(title, 28, false));
        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        sb.setProgress(current);
        sb.setProgressTintList(ColorStateList.valueOf(IOS_BLUE));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(0x5278788C));
        sb.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user) onChange.on(p);
            }

            @Override public void onStartTrackingTouch(SeekBar s) {
            }

            @Override public void onStopTrackingTouch(SeekBar s) {
            }
        });
        LinearLayout.LayoutParams sl = lp(ViewGroup.LayoutParams.MATCH_PARENT, m(64));
        sl.topMargin = m(10);
        row.addView(sb, sl);
        return row;
    }

    private void pageDisplay() {
        LinearLayout col = column();
        LinearLayout c = card();
        if (Settings.System.canWrite(this)) {
            int cur = 128;
            try {
                cur = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS);
            } catch (Throwable ignored) {
                // default
            }
            c.addView(sliderRow(TiggoText.t("Яркость экрана"), 255, cur, p -> {
                try {
                    Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                    Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, Math.max(5, p));
                } catch (Throwable ignored) {
                    // not allowed
                }
                return false;
            }));
        } else {
            c.addView(settingRow(TiggoIcons.sun(m(52), 0xFFFFB020), TiggoText.t("Разрешить изменение яркости"),
                    TiggoText.t("Нужно разрешение"), v -> {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Throwable t) {
                            openSystem(Settings.ACTION_DISPLAY_SETTINGS);
                        }
                    }, true));
        }
        c.addView(rowDivider());
        c.addView(settingRow(null, TiggoText.t("Настройки экрана Android"), null,
                v -> openSystem(Settings.ACTION_DISPLAY_SETTINGS), true));
        addCard(col, c, 0);
        showPage(TiggoText.t("Экран и яркость"), col);
    }

    private void pageSound() {
        final AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        LinearLayout col = column();
        LinearLayout c = card();
        if (am != null) {
            c.addView(sliderRow(TiggoText.t("Музыка, видео и навигация"), am.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                    am.getStreamVolume(AudioManager.STREAM_MUSIC), p -> {
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0);
                        return false;
                    }));
            c.addView(rowDivider());
            c.addView(sliderRow(TiggoText.t("Уведомления"), am.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION),
                    am.getStreamVolume(AudioManager.STREAM_NOTIFICATION), p -> {
                        try {
                            am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, p, 0);
                        } catch (Throwable ignored) {
                            // do-not-disturb policy
                        }
                        return false;
                    }));
            c.addView(rowDivider());
        }
        c.addView(settingRow(null, TiggoText.t("Настройки звука Android"), null,
                v -> openSystem(Settings.ACTION_SOUND_SETTINGS), true));
        addCard(col, c, 0);
        showPage(TiggoText.t("Звук"), col);
    }

    private void pageApps() {
        LinearLayout col = column();
        LinearLayout c = card();
        c.addView(settingRow(TiggoIcons.apps4(m(52), Color.WHITE), TiggoText.t("Показать или скрыть приложения"), null,
                v -> startActivity(new Intent(this, SettingsActivity.class)), true));
        c.addView(rowDivider());
        c.addView(settingRow(TiggoIcons.apps4(m(52), Color.WHITE), TiggoText.t("Управление приложениями Android"), null,
                v -> openSystem(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS), true));
        addCard(col, c, 0);
        showPage(TiggoText.t("Приложения"), col);
    }

    private void pageSystem() {
        LinearLayout col = column();
        LinearLayout c = card();
        c.addView(settingRow(TiggoIcons.infoCircle(m(52), Color.WHITE), TiggoText.t("Язык и погода лаунчера"), null,
                v -> startActivity(new Intent(this, SettingsActivity.class)), true));
        c.addView(rowDivider());
        c.addView(settingRow(TiggoIcons.clockFace(m(52), Color.WHITE), TiggoText.t("Дата и время"), null,
                v -> openSystem(Settings.ACTION_DATE_SETTINGS), true));
        c.addView(rowDivider());
        c.addView(settingRow(TiggoIcons.monitor(m(52), Color.WHITE), TiggoText.t("Лаунчер по умолчанию"),
                homeRoleLabel(), v -> openHomeLauncherPicker(), true));
        c.addView(rowDivider());
        c.addView(settingRow(TiggoIcons.monitor(m(52), Color.WHITE), TiggoText.t("Открывать приложения в окне"),
                prefs.getBoolean("tiggo9_window_mode", false) ? TiggoText.t("Вкл") : TiggoText.t("Выкл"), v -> {
                    prefs.edit().putBoolean("tiggo9_window_mode", !prefs.getBoolean("tiggo9_window_mode", false)).apply();
                    rerun();
                }, false));
        c.addView(rowDivider());
        c.addView(settingRow(null, TiggoText.t("Размер окна"), prefs.getInt("tiggo9_window_pct", 58) + "%",
                v -> openSub(this::pageWindowSize), true));
        c.addView(rowDivider());
        c.addView(settingRow(null, TiggoText.t("Включить окна свободной формы (Android)"), null,
                v -> openSub(this::pageFreeformHelp), true));
        c.addView(rowDivider());
        c.addView(settingRow(null, TiggoText.t("Все настройки Android"), null,
                v -> openSystem(Settings.ACTION_SETTINGS), true));
        addCard(col, c, 0);
        showPage(TiggoText.t("Система"), col);
    }

    private void pageAbout() {
        LinearLayout col = column();
        LinearLayout c = card();
        String version = "";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
            // unknown
        }
        c.addView(settingRow(TiggoIcons.star(m(52), Color.WHITE), "TIGGO 9 Launcher", "v" + version, null, false));
        c.addView(rowDivider());
        c.addView(settingRow(Glyphs.get("update", m(52), Color.WHITE), TiggoText.t("Обновления"),
                TiggoText.t("Проверить"), v -> AppUpdater.manualCheckAndPrompt(this, this::build), true));
        c.addView(rowDivider());
        c.addView(settingRow(TiggoIcons.dots9(m(52), Color.WHITE), TiggoText.t("Воспроизвести промо-ролик"), null, v -> {
            prefs.edit().putBoolean("tiggo9_play_promo", true).apply();
            finish();
        }, true));
        c.addView(rowDivider());
        c.addView(settingRow(null, TiggoText.t("Выбрать видео для ролика (MP4)"), null, v -> {
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("video/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            try {
                startActivityForResult(pick, REQ_VIDEO);
            } catch (Throwable t) {
                toast(TiggoText.t("Выбор видео недоступен на этом устройстве"));
            }
        }, true));
        c.addView(rowDivider());
        c.addView(settingRow(null, TiggoText.t("Сбросить оформление"), null, v -> {
            SharedPreferences.Editor ed = prefs.edit();
            ed.remove(TiggoTheme.K_THEME).remove(TiggoTheme.K_ACCENT).remove(TiggoTheme.K_MENU)
                    .remove(TiggoTheme.K_STYLE)
                    .remove(TiggoTheme.K_CLOCK).remove(TiggoTheme.K_CLOCK_SIZE).remove(TiggoTheme.K_WEATHER);
            for (String id : new String[]{"weather", "nav", "music"}) ed.remove(TiggoTheme.K_WIDGET_OFF + id);
            ed.apply();
            toast(TiggoText.t("Оформление сброшено"));
            build();
        }, false));
        addCard(col, c, 0);
        TextView hint = text(TiggoText.t("Долгое нажатие на логотип TIGGO 9 на главном экране запускает ролик."), 22, false);
        hint.setAlpha(0.7f);
        hint.setPadding(m(8), m(24), m(8), 0);
        col.addView(hint);
        showPage(TiggoText.t("О лаунчере"), col);
    }

    // ------------------------------------------------------------------ personalization

    private void pagePersonalization() {
        LinearLayout col = column();

        LinearLayout wall = new LinearLayout(this);
        wall.setOrientation(LinearLayout.HORIZONTAL);
        wall.setGravity(Gravity.CENTER_VERTICAL);
        wall.setPadding(m(18), m(16), m(26), m(16));
        wall.setBackground(pressable(m(34), cardFill()));
        ImageView thumb = new ImageView(this);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable tb = new GradientDrawable();
        tb.setColor(0x33FFFFFF);
        tb.setCornerRadius(m(22));
        thumb.setBackground(tb);
        thumb.setClipToOutline(true);
        wall.addView(thumb, lp(m(450), m(148)));
        loadThumb(thumb, prefs.getString(TiggoTheme.K_WALL, "auto"));
        LinearLayout tcol = new LinearLayout(this);
        tcol.setOrientation(LinearLayout.VERTICAL);
        tcol.setGravity(Gravity.CENTER_VERTICAL);
        tcol.addView(text(TiggoText.t("Обои"), 44, true));
        TextView sub = text(TiggoText.t("Выберите изображение для главного экрана"), 24, false);
        sub.setAlpha(0.85f);
        tcol.addView(sub);
        LinearLayout.LayoutParams tl = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.weight = 1f;
        tl.leftMargin = m(34);
        wall.addView(tcol, tl);
        FrameLayout chev = new FrameLayout(this);
        GradientDrawable cc = new GradientDrawable();
        cc.setShape(GradientDrawable.OVAL);
        cc.setColor(0x33FFFFFF);
        chev.setBackground(cc);
        chev.addView(icon(TiggoIcons.chevron(m(34), Color.WHITE)), match());
        wall.addView(chev, lp(m(56), m(56)));
        wall.setOnClickListener(v -> openSub(this::pageWallpapers));
        addCard(col, wall, 0);

        LinearLayout list = card();
        boolean glassOn = prefs.getBoolean(TiggoTheme.K_TILE_GLASS, true);
        list.addView(settingRow(TiggoIcons.apps4(m(52), 0xFF7FB2FF), TiggoText.t("Стиль иконок"),
                glassOn ? TiggoText.t("Стеклянный") : TiggoText.t("Оригинальные"), v -> {
                    prefs.edit().putBoolean(TiggoTheme.K_TILE_GLASS, !prefs.getBoolean(TiggoTheme.K_TILE_GLASS, true)).apply();
                    rerun();
                }, true));
        list.addView(rowDivider());
        list.addView(settingRow(TiggoIcons.apps4(m(52), Color.WHITE), TiggoText.t("Размер иконок"), Scenes.iconScaleLabel(this),
                v -> openSub(this::pageIconSize), true));
        list.addView(rowDivider());
        list.addView(settingRow(TiggoIcons.apps4(m(52), Color.WHITE), TiggoText.t("Размер дока"), Scenes.dockScaleLabel(this),
                v -> openSub(this::pageDockSize), true));
        list.addView(rowDivider());
        list.addView(settingRow(TiggoIcons.note(m(52), Color.WHITE), TiggoText.t("Музыкальное приложение"), widgetAppLabel("music"),
                v -> openSub(() -> pageWidgetApp("music", TiggoText.t("Музыкальное приложение"))), true));
        list.addView(rowDivider());
        list.addView(settingRow(TiggoIcons.navigation(m(52), Color.WHITE), TiggoText.t("Навигатор"), widgetAppLabel("nav"),
                v -> openSub(() -> pageWidgetApp("nav", TiggoText.t("Навигатор"))), true));
        list.addView(rowDivider());
        list.addView(settingRow(TiggoIcons.apps4(m(52), Color.WHITE), TiggoText.t("Пак иконок"), iconPackName(),
                v -> openSub(this::pageIconPack), true));
        list.addView(rowDivider());
        list.addView(settingRow(TiggoIcons.clockFace(m(52), Color.WHITE), TiggoText.t("Стиль часов"),
                TiggoText.t(TiggoTheme.CLOCK_NAMES[TiggoTheme.get(this, TiggoTheme.K_CLOCK, 1, 6)]),
                v -> openSub(() -> pageChoice(TiggoText.t("Стиль часов"), TiggoTheme.CLOCK_NAMES,
                        TiggoTheme.get(this, TiggoTheme.K_CLOCK, 1, 6), i -> {
                            TiggoTheme.put(this, TiggoTheme.K_CLOCK, i);
                            return false;
                        })), true));
        list.addView(rowDivider());
        final String[] clockSizeNames = new String[TiggoTheme.CLOCK_SIZES.length];
        int clockSizeAt = 5;
        for (int q = 0; q < clockSizeNames.length; q++) {
            clockSizeNames[q] = TiggoTheme.CLOCK_SIZES[q] + "%";
            if (TiggoTheme.CLOCK_SIZES[q] == TiggoTheme.clockSize(this)) clockSizeAt = q;
        }
        final int clockSizeSel = clockSizeAt;
        list.addView(settingRow(TiggoIcons.clockFace(m(52), Color.WHITE), TiggoText.t("Размер часов"),
                clockSizeNames[clockSizeSel],
                v -> openSub(() -> pageChoice(TiggoText.t("Размер часов"), clockSizeNames, clockSizeSel, i -> {
                    TiggoTheme.put(this, TiggoTheme.K_CLOCK_SIZE, TiggoTheme.CLOCK_SIZES[i]);
                    return false;
                })), true));
        list.addView(rowDivider());
        list.addView(settingRow(TiggoIcons.widgets(m(52), Color.WHITE), TiggoText.t("Виджеты главного экрана"),
                TiggoText.t("Изменить"), v -> {
                    TiggoTheme.prefs(this).edit().putBoolean("tiggo9_board_edit", true).apply();
                    finish();
                }, true));
        list.addView(rowDivider());
        final String[] onOff = {"Включено", "Выключено"};
        list.addView(settingRow(TiggoIcons.sun(m(52), Color.WHITE), TiggoText.t("Живое небо"),
                TiggoText.t(onOff[TiggoTheme.prefs(this).getBoolean("tiggo9_sky_on", true) ? 0 : 1]),
                v -> openSub(() -> pageChoice(TiggoText.t("Живое небо"), onOff,
                        TiggoTheme.prefs(this).getBoolean("tiggo9_sky_on", true) ? 0 : 1, i -> {
                            TiggoTheme.prefs(this).edit().putBoolean("tiggo9_sky_on", i == 0).apply();
                            return false;
                        })), true));
        list.addView(rowDivider());
        list.addView(settingRow(Glyphs.get("cloud", m(52), Color.WHITE), TiggoText.t("Анимация неба"),
                TiggoText.t(onOff[TiggoTheme.prefs(this).getBoolean("tiggo9_sky_anim", true) ? 0 : 1]),
                v -> openSub(() -> pageChoice(TiggoText.t("Анимация неба"), onOff,
                        TiggoTheme.prefs(this).getBoolean("tiggo9_sky_anim", true) ? 0 : 1, i -> {
                            TiggoTheme.prefs(this).edit().putBoolean("tiggo9_sky_anim", i == 0).apply();
                            return false;
                        })), true));
        list.addView(rowDivider());
        final String[] starts = {"Живое небо", "Виджеты", "Последний открытый"};
        list.addView(settingRow(TiggoIcons.apps4(m(52), Color.WHITE), TiggoText.t("Экран при запуске"),
                TiggoText.t(starts[Math.max(0, Math.min(2, TiggoTheme.prefs(this).getInt("tiggo9_start_page", 0)))]),
                v -> openSub(() -> pageChoice(TiggoText.t("Экран при запуске"), starts,
                        Math.max(0, Math.min(2, TiggoTheme.prefs(this).getInt("tiggo9_start_page", 0))), i -> {
                            TiggoTheme.prefs(this).edit().putInt("tiggo9_start_page", i).apply();
                            return false;
                        })), true));
        list.addView(rowDivider());
        list.addView(settingRow(TiggoIcons.widgets(m(52), Color.WHITE), TiggoText.t("Сбросить виджеты"),
                TiggoText.t("Как было"), v -> {
                    TiggoTheme.prefs(this).edit().remove("tiggo9_board").apply();
                    android.widget.Toast.makeText(this, TiggoText.t("Виджеты сброшены"), android.widget.Toast.LENGTH_SHORT).show();
                }, true));
        list.addView(rowDivider());
        list.addView(settingRow(Glyphs.get("scene", m(52), Color.WHITE), TiggoText.t("Стиль интерфейса"),
                TiggoText.t(TiggoTheme.STYLE_NAMES[TiggoTheme.style(this)]),
                v -> openSub(this::pageStyle), true));
        addCard(col, list, 22);
        showPage(TiggoText.t("Персонализация"), col);
    }

    /** iOS 26 / One UI 8 glass finishes: crystal, liquid, clear, matte and magnifying. */
    private void pageStyle() {
        LinearLayout col = column();
        final int cur = TiggoTheme.style(this);

        LinearLayout preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.HORIZONTAL);
        preview.setGravity(Gravity.CENTER_VERTICAL);
        preview.setPadding(m(26), m(22), m(26), m(22));
        preview.setBackground(glass(m(32), cardFill()));
        FrameLayout swatch = new FrameLayout(this);
        swatch.setBackground(styleSwatch(cur, m(28)));
        swatch.setElevation(m(6));
        swatch.addView(icon(Glyphs.get("controls", m(48), Color.WHITE)), match());
        preview.addView(swatch, lp(m(104), m(104)));

        LinearLayout pcol = new LinearLayout(this);
        pcol.setOrientation(LinearLayout.VERTICAL);
        TextView pname = text(TiggoText.t(TiggoTheme.STYLE_NAMES[cur]), 32, true);
        pcol.addView(pname);
        TextView phint = text(TiggoText.t(TiggoTheme.STYLE_HINTS[cur]), 22, false);
        phint.setTextColor(0x99EBEBF5);
        pcol.addView(phint);
        LinearLayout.LayoutParams pl = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        pl.weight = 1f;
        pl.leftMargin = m(26);
        preview.addView(pcol, pl);
        addCard(col, preview, 0);

        LinearLayout list = card();
        for (int i = 0; i < TiggoTheme.STYLE_NAMES.length; i++) {
            final int idx = i;
            if (i > 0) list.addView(rowDivider());
            list.addView(styleRow(idx, idx == cur));
        }
        addCard(col, list, 22);

        LinearLayout lens = card();
        lens.addView(sliderRow(TiggoText.t("Сила линзы · ") + TiggoTheme.lens(this) + "%", 200,
                TiggoTheme.lens(this), p -> {
                    TiggoTheme.setLens(this, p);
                    return true;
                }));
        addCard(col, lens, 22);
        showPage(TiggoText.t("Стиль интерфейса"), col);
    }

    private View styleRow(final int idx, boolean selected) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(m(30), m(10), m(28), m(10));
        row.setMinimumHeight(m(104));
        row.setBackground(rippleOnly(m(26)));
        row.setElevation(m(3));

        FrameLayout sw = new FrameLayout(this);
        sw.setBackground(styleSwatch(idx, m(20)));
        row.addView(sw, lp(m(68), m(68)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(TiggoText.t(TiggoTheme.STYLE_NAMES[idx]), 28, false);
        col.addView(name);
        TextView hint = text(TiggoText.t(TiggoTheme.STYLE_HINTS[idx]), 20, false);
        hint.setTextColor(0x8CEBEBF5);
        col.addView(hint);
        LinearLayout.LayoutParams cl = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.weight = 1f;
        cl.leftMargin = m(24);
        row.addView(col, cl);

        if (selected) {
            TextView check = text("✓", 26, true);
            check.setGravity(Gravity.CENTER);
            GradientDrawable cg = new GradientDrawable();
            cg.setShape(GradientDrawable.OVAL);
            cg.setColor(accent());
            check.setBackground(cg);
            row.addView(check, lp(m(44), m(44)));
        }
        row.setOnClickListener(v -> {
            TiggoTheme.put(this, TiggoTheme.K_STYLE, idx);
            goBack();
            refreshInPlace();
        });
        return row;
    }

    /** A small physical-looking sample of each finish for the picker. */
    private Drawable styleSwatch(int idx, int radius) {
        int c1, c2, rim;
        switch (idx) {
            case TiggoTheme.STYLE_LIQUID:
                c1 = 0xD99CC8FF; c2 = 0x6680B6FF; rim = 0xE6FFFFFF; break;
            case TiggoTheme.STYLE_CLEAR:
                c1 = 0x2EFFFFFF; c2 = 0x12FFFFFF; rim = 0x80FFFFFF; break;
            case TiggoTheme.STYLE_MATTE:
                c1 = 0xF2E4EAF3; c2 = 0xE6C6CFDD; rim = 0x99FFFFFF; break;
            case TiggoTheme.STYLE_MAGNIFY:
                c1 = 0xE6CFE2FA; c2 = 0x99A8C6E8; rim = 0xFFFFFFFF; break;
            default:  // crystal
                c1 = 0xE6F2F7FF; c2 = 0x99D8E6FA; rim = 0xCCFFFFFF; break;
        }
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        g.setCornerRadius(radius);
        g.setStroke(Math.max(1, m(2)), rim);
        return g;
    }

    /** "Восход 07:48 · Закат 16:21" for the saved weather location. */
    private String sunLabel() {
        double[] sun = TiggoTheme.sunTimes(this, java.util.Calendar.getInstance());
        if (Double.isNaN(sun[0])) return sun[1] > 0 ? TiggoText.t("Полярный день") : TiggoText.t("Полярная ночь");
        return TiggoText.t("Восход ") + hm(sun[0]) + TiggoText.t(" · Закат ") + hm(sun[1]);
    }

    private static String hm(double minutes) {
        int m = (int) Math.round(minutes) % (24 * 60);
        return String.format(java.util.Locale.US, "%02d:%02d", m / 60, m % 60);
    }

    private String visibleWidgetsLabel() {
        int n = 0;
        for (String id : new String[]{"weather", "nav", "music"}) if (TiggoTheme.widgetVisible(this, id)) n++;
        return n == 3 ? TiggoText.t("Показать все") : TiggoText.t("Показано: ") + n;
    }

    private String iconPackName() {
        String saved = prefs.getString(TiggoTheme.K_ICON_PACK, IconPacks.AUTO);
        if (IconPacks.AUTO.equals(saved)) return TiggoText.t("Авто");
        if (IconPacks.NONE.equals(saved)) return TiggoText.t("Системные");
        for (IconPacks.Pack p : IconPacks.installed(this)) if (p.pkg.equals(saved)) return p.label;
        return TiggoText.t("Авто");
    }

    private void pageChoice(String title, String[] options, int current, IntPick pick) {
        LinearLayout col = column();
        LinearLayout c = card();
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            if (i > 0) c.addView(rowDivider());
            c.addView(settingRow(null, TiggoText.t(options[i]), i == current ? "✓" : null, v -> {
                boolean rebuild = pick.on(idx);
                goBack();
                if (rebuild) refreshInPlace();
            }, false));
        }
        addCard(col, c, 0);
        showPage(title, col);
    }

    private void pagePercent(String title, final int[] steps, int current, final boolean dock) {
        String[] labels = new String[steps.length];
        int cur = 0;
        for (int i = 0; i < steps.length; i++) {
            int diff = steps[i] - 100;
            labels[i] = diff == 0 ? TiggoText.t("100% (По умолчанию)") : (diff > 0 ? steps[i] + "% (+" + diff + "%)"
                    : steps[i] + "% (" + diff + "%)");
            if (steps[i] == current) cur = i;
        }
        pageChoice(title, labels, cur, i -> {
            if (dock) Scenes.setDockScalePercent(this, steps[i]);
            else Scenes.setIconScalePercent(this, steps[i]);
            return false;
        });
    }

    private void pageIconSize() {
        pagePercent(TiggoText.t("Размер иконок"), new int[]{60, 70, 80, 90, 100, 110, 120, 130, 140, 150, 160},
                Scenes.getIconScalePercent(this), false);
    }

    private void pageDockSize() {
        pagePercent(TiggoText.t("Размер дока"), new int[]{50, 60, 70, 80, 90, 100, 110, 120, 130, 140, 150},
                Scenes.getDockScalePercent(this), true);
    }

    private String widgetAppLabel(String id) {
        String pkg = prefs.getString("tiggo9_wapp_pkg_" + id, null);
        if (pkg == null) return TiggoText.t("Авто");
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Throwable t) {
            return TiggoText.t("Авто");
        }
    }

    private Bitmap bitmapOf(Drawable d, int px) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        d.setBounds(0, 0, px, px);
        d.draw(c);
        return b;
    }

    /** Choose which app the music widget controls (or the navigation capsule opens). */
    private void pageWidgetApp(final String id, String title) {
        LinearLayout col = column();
        LinearLayout c = card();
        final String current = prefs.getString("tiggo9_wapp_pkg_" + id, null);
        c.addView(settingRow(null, TiggoText.t("Автоматически"), current == null ? "✓" : null, v -> {
            prefs.edit().remove("tiggo9_wapp_pkg_" + id).remove("tiggo9_wapp_" + id).apply();
            goBack();
        }, false));
        PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        java.util.Collections.sort(apps, (a, b) -> a.loadLabel(pm).toString()
                .compareToIgnoreCase(b.loadLabel(pm).toString()));
        for (ResolveInfo ri : apps) {
            final String pkg = ri.activityInfo.packageName;
            c.addView(rowDivider());
            Bitmap ic;
            try {
                ic = bitmapOf(ri.loadIcon(pm), m(52));
            } catch (Throwable t) {
                ic = null;
            }
            c.addView(settingRow(ic, ri.loadLabel(pm).toString(), pkg.equals(current) ? "✓" : null, v -> {
                prefs.edit().putString("tiggo9_wapp_pkg_" + id, pkg).remove("tiggo9_wapp_" + id).apply();
                toast(TiggoText.t("Источник: ") + widgetAppLabel(id));
                goBack();
            }, false));
        }
        addCard(col, c, 0);
        showPage(title, col);
    }

    private void pageWindowSize() {
        final int[] steps = {45, 50, 58, 65, 72, 80};
        String[] labels = new String[steps.length];
        int cur = 2;
        int saved = prefs.getInt("tiggo9_window_pct", 58);
        for (int i = 0; i < steps.length; i++) {
            labels[i] = steps[i] + TiggoText.t("% ширины экрана") + (steps[i] == 58 ? TiggoText.t(" (По умолчанию)") : "");
            if (steps[i] == saved) cur = i;
        }
        pageChoice(TiggoText.t("Размер окна"), labels, cur, i -> {
            prefs.edit().putInt("tiggo9_window_pct", steps[i]).apply();
            return false;
        });
    }

    private void pageFreeformHelp() {
        LinearLayout col = column();
        LinearLayout c = card();
        c.addView(settingRow(null, TiggoText.t("Открыть параметры разработчика"), null,
                v -> openSystem(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), true));
        addCard(col, c, 0);
        TextView hint = text(TiggoText.t("Чтобы приложения открывались в окне, которое можно двигать пальцем, в параметрах разработчика включите «Окна свободной формы» и «Изменение размера в многооконном режиме», затем перезагрузите магнитолу. Либо по ADB: settings put global enable_freeform_support 1 и settings put global force_resizable_activities 1."), 24, false);
        hint.setAlpha(0.8f);
        hint.setGravity(Gravity.TOP);
        hint.setPadding(m(8), m(26), m(8), 0);
        col.addView(hint);
        showPage(TiggoText.t("Оконный режим"), col);
    }

    private void pageIconPack() {
        LinearLayout col = column();
        LinearLayout c = card();
        String saved = prefs.getString(TiggoTheme.K_ICON_PACK, IconPacks.AUTO);
        List<String> keys = new ArrayList<>();
        List<String> names = new ArrayList<>();
        keys.add(IconPacks.AUTO);
        names.add(TiggoText.t("Авто (Fluid, если установлен)"));
        keys.add(IconPacks.NONE);
        names.add(TiggoText.t("Системные иконки"));
        for (IconPacks.Pack p : IconPacks.installed(this)) {
            keys.add(p.pkg);
            names.add(p.label);
        }
        for (int i = 0; i < keys.size(); i++) {
            final String key = keys.get(i);
            if (i > 0) c.addView(rowDivider());
            c.addView(settingRow(null, names.get(i), key.equals(saved) ? "✓" : null, v -> {
                prefs.edit().putString(TiggoTheme.K_ICON_PACK, key).apply();
                goBack();
            }, false));
        }
        addCard(col, c, 0);
        showPage(TiggoText.t("Пак иконок"), col);
    }

    private void pageWidgets() {
        LinearLayout col = column();
        LinearLayout c = card();
        String[] ids = {"weather", "nav", "music"};
        String[] names = {TiggoText.t("Погода"), TiggoText.t("Навигация"), TiggoText.t("Музыка")};
        for (int i = 0; i < ids.length; i++) {
            final String id = ids[i];
            if (i > 0) c.addView(rowDivider());
            c.addView(settingRow(null, names[i], TiggoTheme.widgetVisible(this, id) ? TiggoText.t("Вкл") : TiggoText.t("Выкл"), v -> {
                prefs.edit().putBoolean(TiggoTheme.K_WIDGET_OFF + id, TiggoTheme.widgetVisible(this, id)).apply();
                rerun();
            }, false));
        }
        addCard(col, c, 0);
        TextView hint = text(TiggoText.t("Порядок и размер виджетов меняются удержанием виджета на главном экране."), 22, false);
        hint.setAlpha(0.7f);
        hint.setPadding(m(8), m(22), m(8), 0);
        col.addView(hint);
        showPage(TiggoText.t("Виджеты"), col);
    }

    // ---- wallpapers

    private void loadThumb(final ImageView target, final String key) {
        new Thread(() -> {
            final Bitmap b = thumbFor(key, 480, 270);
            runOnUiThread(() -> {
                if (b != null) target.setImageBitmap(b);
            });
        }).start();
    }

    private void pageWallpapers() {
        LinearLayout col = column();
        final String current = prefs.getString(TiggoTheme.K_WALL, "auto");
        final List<String> keys = new ArrayList<>();
        final List<String> captions = new ArrayList<>();
        for (int i = 0; i < WALL_PRESETS.length; i++) {
            keys.add(WALL_PRESETS[i]);
            captions.add(TiggoText.t(WALL_CAPTIONS[i]));
        }
        for (int i = 0; i < MainActivity.WALL_KEYS.length; i++) {
            keys.add(MainActivity.WALL_KEYS[i]);
            int ci = WALL_PRESETS.length + i;
            captions.add(ci < WALL_CAPTIONS.length ? TiggoText.t(WALL_CAPTIONS[ci]) : "");
        }
        if (current.startsWith("tiggo:")) {
            keys.add(0, current);
            captions.add(0, TiggoText.t("Своё фото"));
        }
        final List<ImageView> thumbs = new ArrayList<>();
        int perRow = 3;
        // gallery tile + all wallpapers
        List<View> cells = new ArrayList<>();
        FrameLayout gallery = new FrameLayout(this);
        gallery.setBackground(pressable(m(26), cardFill()));
        TextView plus = text("+", 80, false);
        plus.setGravity(Gravity.CENTER);
        gallery.addView(plus, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        TextView gl = text(TiggoText.t("Из галереи"), 24, true);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        glp.bottomMargin = m(16);
        gallery.addView(gl, glp);
        gallery.setOnClickListener(v -> {
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            try {
                startActivityForResult(pick, REQ_WALL);
            } catch (Throwable t) {
                toast(TiggoText.t("Выбор фото недоступен на этом устройстве"));
            }
        });
        cells.add(gallery);
        for (int i = 0; i < keys.size(); i++) {
            final String key = keys.get(i);
            FrameLayout f = new FrameLayout(this);
            boolean sel = key.equals(current);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GradientDrawable fr = new GradientDrawable();
            fr.setColor(0x33FFFFFF);
            fr.setCornerRadius(m(26));
            fr.setStroke(sel ? Math.max(2, m(5)) : Math.max(1, m(2)), sel ? accent() : 0x66FFFFFF);
            iv.setBackground(fr);
            iv.setClipToOutline(true);
            f.addView(iv, match());
            thumbs.add(iv);
            TextView cap = text(captions.get(i), 24, true);
            cap.setShadowLayer(m(6), 0, m(2), 0xAA000000);
            FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
            cl.leftMargin = m(18);
            cl.bottomMargin = m(14);
            f.addView(cap, cl);
            f.setOnClickListener(v -> {
                prefs.edit().putString(TiggoTheme.K_WALL, key).apply();
                toast(TiggoText.t("Обои изменены"));
                goBack();
            });
            cells.add(f);
        }
        LinearLayout row = null;
        for (int i = 0; i < cells.size(); i++) {
            if (i % perRow == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rl = lp(ViewGroup.LayoutParams.MATCH_PARENT, m(210));
                rl.bottomMargin = m(18);
                col.addView(row, rl);
            }
            LinearLayout.LayoutParams cp = lp(0, ViewGroup.LayoutParams.MATCH_PARENT);
            cp.weight = 1f;
            if (i % perRow != 0) cp.leftMargin = m(18);
            row.addView(cells.get(i), cp);
        }
        for (int i = cells.size() % perRow; i != 0 && i < perRow; i++) {
            View filler = new View(this);
            LinearLayout.LayoutParams fp = lp(0, ViewGroup.LayoutParams.MATCH_PARENT);
            fp.weight = 1f;
            fp.leftMargin = m(18);
            row.addView(filler, fp);
        }
        showPage(TiggoText.t("Обои"), col);
        final List<String> loadKeys = keys;
        new Thread(() -> {
            for (int i = 0; i < loadKeys.size(); i++) {
                final Bitmap b = thumbFor(loadKeys.get(i), 480, 270);
                final ImageView target = thumbs.get(i);
                runOnUiThread(() -> {
                    if (b != null) target.setImageBitmap(b);
                });
            }
        }).start();
    }

    // ------------------------------------------------------------------ results

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        if (req == REQ_WALL) {
            new Thread(() -> {
                try {
                    final String name = TiggoHome.importWallpaperFile(this, uri);
                    runOnUiThread(() -> {
                        prefs.edit().putString(TiggoTheme.K_WALL, "tiggo:" + name).apply();
                        toast(TiggoText.t("Обои изменены"));
                        goBack();
                    });
                } catch (Throwable t) {
                    runOnUiThread(() -> toast(TiggoText.t("Не удалось открыть изображение")));
                }
            }).start();
        } else if (req == REQ_VIDEO) {
            new Thread(() -> {
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(new File(getFilesDir(), "tiggo9_promo_user.mp4"))) {
                    byte[] buf = new byte[65536];
                    int n;
                    while (in != null && (n = in.read(buf)) > 0) out.write(buf, 0, n);
                    runOnUiThread(() -> toast(TiggoText.t("Ролик сохранён: удерживайте логотип на главном экране")));
                } catch (Throwable t) {
                    runOnUiThread(() -> toast(TiggoText.t("Не удалось сохранить видео")));
                }
            }).start();
        }
    }
}
