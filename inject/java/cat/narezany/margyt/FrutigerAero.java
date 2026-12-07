package cat.narezany.margyt;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Procedural Frutiger Aero visual style for LotusTok.
 *
 * Renders authentic early-2000s glossy glass panels, curved upper specular
 * highlights, aqua caustic rim glows, double glass bevels, spherical glass orbs
 * for toggles, and a soft sky/aurora bokeh backdrop — entirely on Android's
 * {@link Canvas} with zero PNG assets or resource-table edits.
 *
 * Adapts to both light and dark themes and harmonises with {@link Accent#colour()}.
 */
public final class FrutigerAero {

    private FrutigerAero() {}

    public static final String KEY = "frutiger_aero";

    /** Signature Frutiger Aero sky-aqua accent and aurora highlights. */
    public static final int SKY_ACCENT = 0xFF00A8E8;
    public static final int AQUA_GLOW = 0xFF5CE1FF;
    public static final int LIME_AURORA = 0xFF7AE582;

    private static volatile Boolean enabled;

    private static final class Scratch {
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path gloss = new Path();
        final RectF oval = new RectF();
        final RectF inset = new RectF();

        Scratch() {
            fill.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
        }
    }

    private static final ThreadLocal<Scratch> SCRATCH = new ThreadLocal<Scratch>() {
        @Override
        protected Scratch initialValue() {
            return new Scratch();
        }
    };

    // -------------------------------------------------------------- state

    public static boolean isEnabled() {
        if (Version.LITE) return false;
        Boolean cached = enabled;
        if (cached != null) return cached.booleanValue();
        SharedPreferences prefs = prefs();
        boolean value = prefs != null && prefs.getBoolean(KEY, false);
        enabled = Boolean.valueOf(value);
        return value;
    }

    public static void setEnabled(boolean on) {
        if (Version.LITE) on = false;
        enabled = Boolean.valueOf(on);
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(KEY, on).apply();
    }

    /** Clears the cached toggle so tests or reloads re-read SharedPreferences. */
    static void forget() {
        enabled = null;
    }

    /**
     * One-tap Frutiger Aero preset: enables the style, switches to the
     * sky-aqua accent, and turns on the Frutiger Aero glass navigation bar.
     */
    public static void applyPreset() {
        if (Version.LITE) return;
        setEnabled(true);
        Accent.set(SKY_ACCENT);
        NavBar.setEnabled(true);
        NavBar.setStyle(NavBar.AERO);
    }

    private static SharedPreferences prefs() {
        Context context = Margy.context();
        if (context == null) return null;
        try {
            return context.getSharedPreferences(Margy.PREFS, Context.MODE_PRIVATE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // -------------------------------------------------------------- colour

    public static boolean isDark(int colour) {
        int luma = (Color.red(colour) * 299 + Color.green(colour) * 587 + Color.blue(colour) * 114) / 1000;
        return luma < 140;
    }

    public static int withAlpha(int colour, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return (colour & 0x00FFFFFF) | (clamped << 24);
    }

    public static int blend(int from, int to, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        int a = Math.round(Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t);
        int r = Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        int g = Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        int b = Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.argb(a, r, g, b);
    }

    /** Harmonises the active accent toward Frutiger Aero's luminous aqua range. */
    public static int aeroTint(int accent) {
        int opaque = accent | 0xFF000000;
        return blend(opaque, AQUA_GLOW, 0.35f);
    }

    // -------------------------------------------------------------- glass

    /**
     * Draws a full Frutiger Aero glossy glass surface inside {@code clipPath}.
     * Used when no underlying surface has been filled yet (e.g., fallback navbar
     * or standalone Aero capsules).
     */
    public static void drawGlassPanel(Canvas canvas, Path clipPath, RectF bounds,
            int baseColour, int accent, boolean dark, float strength) {
        if (canvas == null || clipPath == null || bounds == null || bounds.isEmpty()) return;
        float s = Math.max(0f, Math.min(1f, strength));
        if (s <= 0.01f) return;

        Scratch sc = SCRATCH.get();
        int tint = aeroTint(accent);
        int topTone = dark
                ? blend(baseColour | 0xFF000000, tint, 0.24f)
                : blend(0xFFFFFFFF, tint, 0.16f);
        int midTone = dark
                ? blend(baseColour | 0xFF000000, 0xFF061A2B, 0.42f)
                : blend(baseColour | 0xFF000000, 0xFFE3F5FF, 0.45f);
        int botTone = dark
                ? blend(midTone, tint, 0.32f)
                : blend(midTone, tint, 0.22f);

        int baseAlpha = Math.round((dark ? 204 : 218) * s);
        sc.fill.setShader(new LinearGradient(
                bounds.left, bounds.top, bounds.left, bounds.bottom,
                new int[] {
                        withAlpha(topTone, baseAlpha),
                        withAlpha(midTone, Math.min(255, baseAlpha + 18)),
                        withAlpha(botTone, baseAlpha)
                },
                new float[] {0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawPath(clipPath, sc.fill);
        sc.fill.setShader(null);

        drawGlassOverlay(canvas, clipPath, bounds, accent, dark, s);
    }

    /**
     * Convenience overload for {@link Expressive.Tile} so tiles need not depend
     * directly on {@link Accent} or {@link Paint#getColor()}.
     */
    public static void drawTileGlassOverlay(Canvas canvas, Path clipPath, RectF bounds, int baseColour) {
        drawGlassOverlay(canvas, clipPath, bounds, Accent.colour(), isDark(baseColour), 0.85f);
    }

    /**
     * Layers Frutiger Aero's signature curved upper specular gloss, lower aqua
     * caustic rim glow, and double glass bevel on top of an already-drawn
     * surface (such as {@link Expressive.Tile}, {@link Md3}, or {@link LiveGlass}).
     */
    public static void drawGlassOverlay(Canvas canvas, Path clipPath, RectF bounds,
            int accent, boolean dark, float strength) {
        if (canvas == null || clipPath == null || bounds == null || bounds.isEmpty()) return;
        float s = Math.max(0f, Math.min(1f, strength));
        if (s <= 0.01f) return;

        float w = bounds.width();
        float h = bounds.height();
        if (w < 4f || h < 4f) return;

        Scratch sc = SCRATCH.get();
        int tint = aeroTint(accent);
        float strokeUnit = Math.max(1f, Math.min(2.2f, Math.min(w, h) * 0.025f));

        int save = canvas.save();
        try {
            canvas.clipPath(clipPath);

            // 1. Subtle vertical glass depth tint so flat M3 cards gain luminous body.
            int topWash = withAlpha(dark ? blend(0xFFFFFFFF, tint, 0.45f) : 0xFFFFFFFF,
                    Math.round((dark ? 28 : 54) * s));
            int midWash = withAlpha(tint, Math.round((dark ? 10 : 12) * s));
            int botWash = withAlpha(tint, Math.round((dark ? 36 : 28) * s));
            sc.fill.setShader(new LinearGradient(
                    bounds.left, bounds.top, bounds.left, bounds.bottom,
                    new int[] {topWash, midWash, botWash},
                    new float[] {0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, sc.fill);

            // 2. Signature Frutiger Aero curved upper specular gloss (domed highlight).
            float glossBottom = bounds.top + h * 0.52f;
            float arcDepth = Math.min(h * 0.20f, 14f);
            sc.gloss.rewind();
            sc.gloss.moveTo(bounds.left - w * 0.08f, bounds.top);
            sc.gloss.lineTo(bounds.right + w * 0.08f, bounds.top);
            sc.gloss.lineTo(bounds.right + w * 0.08f, glossBottom - arcDepth);
            sc.gloss.quadTo(bounds.centerX(), glossBottom + arcDepth,
                    bounds.left - w * 0.08f, glossBottom - arcDepth);
            sc.gloss.close();

            int glossTop = withAlpha(0xFFFFFFFF, Math.round((dark ? 82 : 148) * s));
            int glossMid = withAlpha(0xFFFFFFFF, Math.round((dark ? 24 : 52) * s));
            int glossEnd = withAlpha(0xFFFFFFFF, Math.round((dark ? 4 : 10) * s));
            sc.fill.setShader(new LinearGradient(
                    bounds.left, bounds.top, bounds.left, glossBottom + arcDepth,
                    new int[] {glossTop, glossMid, glossEnd},
                    new float[] {0f, 0.62f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawPath(sc.gloss, sc.fill);

            // 3. Soft lower caustic glow bouncing light back up from the bottom edge.
            float glowRadius = Math.max(w * 0.55f, h * 0.85f);
            sc.fill.setShader(new RadialGradient(
                    bounds.centerX(), bounds.bottom + h * 0.15f, glowRadius,
                    new int[] {
                            withAlpha(tint, Math.round((dark ? 62 : 48) * s)),
                            withAlpha(tint, 0)
                    },
                    new float[] {0f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(bounds.left, bounds.top + h * 0.45f, bounds.right, bounds.bottom, sc.fill);
            sc.fill.setShader(null);

            // 4. Inner luminous glass rim along the clipped silhouette.
            sc.stroke.setStrokeWidth(strokeUnit * 1.4f);
            sc.stroke.setShader(new LinearGradient(
                    bounds.left, bounds.top, bounds.left, bounds.bottom,
                    new int[] {
                            withAlpha(0xFFFFFFFF, Math.round((dark ? 112 : 185) * s)),
                            withAlpha(tint, Math.round((dark ? 54 : 68) * s)),
                            withAlpha(0xFFFFFFFF, Math.round((dark ? 78 : 130) * s))
                    },
                    new float[] {0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawPath(clipPath, sc.stroke);
            sc.stroke.setShader(null);
        } finally {
            canvas.restoreToCount(save);
        }

        // 5. Crisp outer glass bevel edge.
        sc.stroke.setStrokeWidth(strokeUnit * 0.8f);
        sc.stroke.setColor(withAlpha(dark ? blend(tint, 0xFFFFFFFF, 0.45f) : blend(tint, 0xFF0A4F78, 0.35f),
                Math.round((dark ? 88 : 96) * s)));
        canvas.drawPath(clipPath, sc.stroke);
    }

    /**
     * Draws a glossy spherical Frutiger Aero orb (used for {@link M3Switch}
     * active indicator and glowing aqua droplets).
     */
    public static void drawGlassOrb(Canvas canvas, float cx, float cy, float radius,
            int accent, float progress) {
        if (canvas == null || radius <= 1f || progress <= 0.01f) return;
        float p = Math.max(0f, Math.min(1f, progress));
        Scratch sc = SCRATCH.get();

        int core = blend(accent | 0xFF000000, 0xFFFFFFFF, 0.42f);
        int mid = accent | 0xFF000000;
        int rim = blend(mid, 0xFF042A44, 0.48f);

        // Spherical body gradient offset slightly upper-left for 3D glass depth.
        sc.fill.setShader(new RadialGradient(
                cx - radius * 0.24f, cy - radius * 0.28f, radius * 1.32f,
                new int[] {
                        withAlpha(core, Math.round(255 * p)),
                        withAlpha(mid, Math.round(255 * p)),
                        withAlpha(rim, Math.round(255 * p))
                },
                new float[] {0f, 0.58f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, sc.fill);

        // Upper curved specular crescent highlight.
        sc.oval.set(cx - radius * 0.66f, cy - radius * 0.82f,
                cx + radius * 0.66f, cy - radius * 0.04f);
        sc.fill.setShader(new LinearGradient(
                cx, sc.oval.top, cx, sc.oval.bottom,
                new int[] {
                        withAlpha(0xFFFFFFFF, Math.round(215 * p)),
                        withAlpha(0xFFFFFFFF, Math.round(18 * p))
                },
                null, Shader.TileMode.CLAMP));
        canvas.drawOval(sc.oval, sc.fill);

        // Lower reflected caustic crescent.
        sc.oval.set(cx - radius * 0.52f, cy + radius * 0.30f,
                cx + radius * 0.52f, cy + radius * 0.80f);
        sc.fill.setShader(new RadialGradient(
                cx, cy + radius * 0.65f, radius * 0.58f,
                new int[] {
                        withAlpha(AQUA_GLOW, Math.round(150 * p)),
                        withAlpha(AQUA_GLOW, 0)
                },
                null, Shader.TileMode.CLAMP));
        canvas.drawOval(sc.oval, sc.fill);
        sc.fill.setShader(null);

        // Crisp specular outer rim.
        sc.stroke.setStrokeWidth(Math.max(1f, radius * 0.09f));
        sc.stroke.setColor(withAlpha(0xFFFFFFFF, Math.round(155 * p)));
        canvas.drawCircle(cx, cy, radius - sc.stroke.getStrokeWidth() * 0.5f, sc.stroke);
    }

    // -------------------------------------------------------------- backdrop

    /**
     * Soft Frutiger Aero sky/aurora backdrop drawable with subtle translucent
     * bokeh orbs and a diagonal light ribbon for {@link SettingsActivity}.
     */
    public static Drawable backdropDrawable(int pageColour, int accent, boolean dark) {
        return new Backdrop(pageColour, accent, dark);
    }

    private static final class Backdrop extends Drawable {
        private final int pageColour;
        private final int accent;
        private final boolean dark;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path ribbon = new Path();

        Backdrop(int pageColour, int accent, boolean dark) {
            this.pageColour = pageColour | 0xFF000000;
            this.accent = accent | 0xFF000000;
            this.dark = dark;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) return;
            float w = bounds.width();
            float h = bounds.height();
            int tint = aeroTint(accent);

            int top = dark
                    ? blend(pageColour, blend(tint, 0xFF093654, 0.55f), 0.42f)
                    : blend(pageColour, 0xFFCDEFFF, 0.58f);
            int mid = dark
                    ? blend(pageColour, 0xFF082032, 0.28f)
                    : blend(pageColour, 0xFFEAF8FF, 0.50f);
            int bot = dark
                    ? blend(pageColour, blend(LIME_AURORA, 0xFF062624, 0.72f), 0.30f)
                    : blend(pageColour, 0xFFDCF6EC, 0.48f);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0f, 0f, 0f, h,
                    new int[] {top, mid, bot},
                    new float[] {0f, 0.56f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, paint);

            // Soft diagonal aurora light ribbon across the upper third.
            ribbon.rewind();
            ribbon.moveTo(0f, h * 0.16f);
            ribbon.cubicTo(w * 0.30f, h * 0.04f, w * 0.68f, h * 0.24f, w, h * 0.09f);
            ribbon.lineTo(w, h * 0.26f);
            ribbon.cubicTo(w * 0.64f, h * 0.36f, w * 0.32f, h * 0.18f, 0f, h * 0.30f);
            ribbon.close();
            paint.setShader(new LinearGradient(0f, h * 0.04f, w, h * 0.34f,
                    new int[] {
                            withAlpha(tint, dark ? 34 : 54),
                            withAlpha(LIME_AURORA, dark ? 22 : 42),
                            withAlpha(0xFFFFFFFF, dark ? 14 : 62)
                    },
                    new float[] {0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawPath(ribbon, paint);

            // Soft translucent Frutiger Aero bokeh orbs.
            drawBokeh(canvas, w * 0.84f, h * 0.14f, w * 0.28f, tint, dark ? 36 : 58);
            drawBokeh(canvas, w * 0.16f, h * 0.42f, w * 0.22f, LIME_AURORA, dark ? 24 : 44);
            drawBokeh(canvas, w * 0.78f, h * 0.74f, w * 0.32f, AQUA_GLOW, dark ? 28 : 48);
            drawBokeh(canvas, w * 0.26f, h * 0.88f, w * 0.18f, 0xFFFFFFFF, dark ? 16 : 52);
            paint.setShader(null);
        }

        private void drawBokeh(Canvas canvas, float cx, float cy, float r, int colour, int alpha) {
            paint.setShader(new RadialGradient(cx, cy, Math.max(1f, r),
                    new int[] {withAlpha(colour, alpha), withAlpha(colour, 0)},
                    new float[] {0f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
