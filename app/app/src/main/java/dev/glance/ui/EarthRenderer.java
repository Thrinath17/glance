package dev.glance.ui;

import android.graphics.*;
import java.util.Calendar;
import java.util.Random;
import java.util.TimeZone;

/**
 * Live Earth: renders a sunlit globe over a starfield into one opaque 1280×800 bitmap.
 * Imagery: NASA Blue Marble (day), Black Marble (night lights) and cloud cover, public domain.
 * Lighting uses the real subsolar point for the current time, so the terminator moves through the day.
 * Runs off the UI thread (~0.3 s on the A33); the result is a static texture, free to composite.
 */
public final class EarthRenderer {
    private int[] day, night; private byte[] clouds; private int tw, th, cw, ch;
    private int[] starsLand, starsPort;
    private boolean ready;

    /** The point of the Earth facing the viewer (placement on screen depends on orientation, see render). */
    public double viewLat = 10, viewLon = -90;   // replaced by setHome() from the feed's location

    /** Textures live in the app's external files dir (pushed once by scripts/frame.sh), keeping the APK tiny. */
    public boolean load(java.io.File dir) {
        try {
            Bitmap d = decode(new java.io.File(dir, "day.jpg")), n = decode(new java.io.File(dir, "night.jpg")), c = decode(new java.io.File(dir, "clouds.jpg"));
            tw = d.getWidth(); th = d.getHeight();
            day = new int[tw * th]; d.getPixels(day, 0, tw, 0, 0, tw, th); d.recycle();
            night = new int[tw * th];
            if (n.getWidth() != tw) { Bitmap s = Bitmap.createScaledBitmap(n, tw, th, true); n.recycle(); n = s; }
            n.getPixels(night, 0, tw, 0, 0, tw, th); n.recycle();
            cw = c.getWidth(); ch = c.getHeight();
            int[] tmp = new int[cw * ch]; c.getPixels(tmp, 0, cw, 0, 0, cw, ch); c.recycle();
            clouds = new byte[cw * ch]; for (int i = 0; i < tmp.length; i++) clouds[i] = (byte) ((tmp[i] >> 16) & 0xFF);
            starsLand = starfield(1280, 800); starsPort = starfield(800, 1280);
            ready = true;
        } catch (Throwable t) { ready = false; }
        return ready;
    }
    public boolean ready() { return ready; }

    private static Bitmap decode(java.io.File f) {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
        if (b == null) throw new IllegalStateException("missing " + f);
        return b;
    }
    /** Centre the view so the home location sits in the visible part of the globe. */
    public void setHome(double lat, double lon) { viewLat = Math.max(-60, Math.min(60, lat - 28)); viewLon = ((lon + 8 + 540) % 360) - 180; }

    /** Sparse, mostly faint stars with a few brighter ones; fixed seed so they never jump. */
    private static int[] starfield(int W, int H) {
        int[] px = new int[W * H];
        java.util.Arrays.fill(px, 0xFF000000);
        Random rnd = new Random(7);
        for (int i = 0; i < 900; i++) {
            int x = rnd.nextInt(W), y = rnd.nextInt(H);
            float b = (float) Math.pow(rnd.nextFloat(), 3.2);           // most stars faint
            int v = (int) (25 + 200 * b);
            int tint = rnd.nextInt(3);                                    // a touch of blue/warm variety
            int rr = Math.min(255, v + (tint == 2 ? 12 : 0)), gg = v, bb = Math.min(255, v + (tint == 1 ? 18 : 0));
            px[y * W + x] = 0xFF000000 | (rr << 16) | (gg << 8) | bb;
            if (b > .55f && x > 0 && y > 0 && x < W - 1 && y < H - 1) {   // soft cross on bright ones
                int s = 0xFF000000 | ((rr / 3) << 16) | ((gg / 3) << 8) | (bb / 3);
                px[y * W + x - 1] = s; px[y * W + x + 1] = s; px[(y - 1) * W + x] = s; px[(y + 1) * W + x] = s;
            }
        }
        return px;
    }

    /** Subsolar point (lat, lon in radians) for a UTC time. Accurate to well under a degree. */
    static double[] subsolar(long utcMs) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC")); c.setTimeInMillis(utcMs);
        int n = c.get(Calendar.DAY_OF_YEAR);
        double hours = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60.0 + c.get(Calendar.SECOND) / 3600.0;
        double g = 2 * Math.PI / 365.0 * (n - 1 + (hours - 12) / 24);
        double decl = 0.006918 - 0.399912 * Math.cos(g) + 0.070257 * Math.sin(g) - 0.006758 * Math.cos(2 * g)
                + 0.000907 * Math.sin(2 * g) - 0.002697 * Math.cos(3 * g) + 0.00148 * Math.sin(3 * g);
        double eqt = 229.18 * (0.000075 + 0.001868 * Math.cos(g) - 0.032077 * Math.sin(g) - 0.014615 * Math.cos(2 * g) - 0.040849 * Math.sin(2 * g)); // minutes
        double lon = -15 * (hours - 12 + eqt / 60);
        return new double[]{decl, Math.toRadians(((lon + 540) % 360) - 180)};
    }

    /** Render for a 1280×800 (landscape) or 800×1280 (portrait) screen. Landscape: the globe rises lower
     *  right behind the widgets. Portrait: a wide cap rising from the bottom. Home location in view. */
    public Bitmap render(long utcMs, boolean landscape, Bitmap reuse) {
        final int W = landscape ? 1280 : 800, H = landscape ? 800 : 1280;
        final float cx = landscape ? 1000 : 470, cy = landscape ? 870 : 1400, r = landscape ? 660 : 780;
        int[] out = (landscape ? starsLand : starsPort).clone();
        double[] ss = subsolar(utcMs);
        double sx = Math.cos(ss[0]) * Math.cos(ss[1]), sy = Math.cos(ss[0]) * Math.sin(ss[1]), sz = Math.sin(ss[0]);
        double p0 = Math.toRadians(viewLat), l0 = Math.toRadians(viewLon);
        // camera basis in world space: forward f (towards viewer), east e, north n
        double fx = Math.cos(p0) * Math.cos(l0), fy = Math.cos(p0) * Math.sin(l0), fz = Math.sin(p0);
        double ex = -Math.sin(l0), ey = Math.cos(l0), ez = 0;
        double nx = -Math.sin(p0) * Math.cos(l0), ny = -Math.sin(p0) * Math.sin(l0), nz = Math.cos(p0);
        // half-vector for ocean glint (orthographic view direction = f)
        double hx = sx + fx, hy = sy + fy, hz = sz + fz, hl = Math.sqrt(hx * hx + hy * hy + hz * hz); hx /= hl; hy /= hl; hz /= hl;
        float glow = 1.045f;
        int x0 = Math.max(0, (int) (cx - r * glow)), x1 = Math.min(W - 1, (int) (cx + r * glow));
        int y0 = Math.max(0, (int) (cy - r * glow)), y1 = Math.min(H - 1, (int) (cy + r * glow));
        double twoPi = 2 * Math.PI;
        for (int y = y0; y <= y1; y++) {
            double dy = (cy - y) / r;
            for (int x = x0; x <= x1; x++) {
                double dx = (x - cx) / r, d2 = dx * dx + dy * dy;
                int idx = y * W + x;
                if (d2 > 1) {
                    // atmosphere halo just outside the limb, lit on the sun side
                    double d = Math.sqrt(d2);
                    if (d > glow) continue;
                    double ux = dx / d, uy = dy / d;
                    double wx = ex * ux + nx * uy, wy = ey * ux + ny * uy, wz = ez * ux + nz * uy;
                    double lit = smooth(-0.25, 0.35, wx * sx + wy * sy + wz * sz);
                    double a = Math.pow(1 - (d - 1) / (glow - 1), 2.2) * (0.08 + 0.55 * lit);
                    out[idx] = blend(out[idx], 0.38, 0.62, 1.0, a);
                    continue;
                }
                double z = Math.sqrt(1 - d2);
                double px = ex * dx + nx * dy + fx * z, py = ey * dx + ny * dy + fy * z, pz = ez * dx + nz * dy + fz * z;
                double lat = Math.asin(pz), lon = Math.atan2(py, px);
                double u = (lon + Math.PI) / twoPi, v = 0.5 - lat / Math.PI;
                int tx = (int) (u * tw), ty = (int) (v * th); if (tx >= tw) tx = tw - 1; if (ty >= th) ty = th - 1; if (ty < 0) ty = 0;
                int dc = day[ty * tw + tx], nc = night[ty * tw + tx];
                int cxi = (int) (u * cw), cyi = (int) (v * ch); if (cxi >= cw) cxi = cw - 1; if (cyi >= ch) cyi = ch - 1;
                double cl = (clouds[cyi * cw + cxi] & 0xFF) / 255.0; cl = Math.max(0, (cl - 0.12) / 0.88);
                double mu = px * sx + py * sy + pz * sz;
                double dayk = smooth(-0.08, 0.16, mu);                    // soft terminator with twilight
                double diff = 0.08 + 0.92 * Math.pow(Math.max(0, mu), 0.75);
                double dr = ((dc >> 16) & 255) / 255.0, dg = ((dc >> 8) & 255) / 255.0, db = (dc & 255) / 255.0;
                boolean ocean = db > dr + 0.04 && db > dg - 0.02;
                double R = dr * diff, G = dg * diff, B = db * diff;
                if (ocean && mu > 0) {                                       // sun glint on water
                    double s = Math.pow(Math.max(0, px * hx + py * hy + pz * hz), 70) * 0.55 * (1 - cl);
                    R += s; G += s; B += s * 0.95;
                }
                double cDay = cl * 0.92;
                R = R * (1 - cDay) + diff * 1.0 * cDay; G = G * (1 - cDay) + diff * 1.0 * cDay; B = B * (1 - cDay) + diff * 1.02 * cDay;
                // night side: city lights (dimmed under clouds) and faint earthshine
                double nl = (1 - dayk) * (1 - cl * 0.75);
                double nr = ((nc >> 16) & 255) / 255.0, ng = ((nc >> 8) & 255) / 255.0, nb = (nc & 255) / 255.0;
                double lights = Math.max(nr, Math.max(ng, nb)); lights = lights * lights * 1.25;
                R = R * dayk + nl * (lights * 1.00 + 0.012); G = G * dayk + nl * (lights * 0.72 + 0.016); B = B * dayk + nl * (lights * 0.38 + 0.03);
                // atmosphere: blue scattering toward the limb, stronger on the lit side
                double fres = Math.pow(1 - z, 3.0), atm = fres * (0.12 + 0.75 * smooth(-0.2, 0.4, mu));
                R = R * (1 - atm) + 0.36 * atm; G = G * (1 - atm) + 0.60 * atm; B = B * (1 - atm) + 1.0 * atm;
                // keep the planet a calm backdrop under text
                R *= 0.86; G *= 0.86; B *= 0.88;
                // anti-alias the limb
                double edge = (1 - Math.sqrt(d2)) * r; double cov = edge < 1.5 ? Math.max(0, edge / 1.5) : 1;
                int col = rgb(R, G, B);
                if (cov < 1) {   // blend the limb into the halo (not the black sky), so no dark seam
                    double d = Math.sqrt(d2), ux = dx / d, uy = dy / d;
                    double wx = ex * ux + nx * uy, wy = ey * ux + ny * uy, wz = ez * ux + nz * uy;
                    double lit = smooth(-0.25, 0.35, wx * sx + wy * sy + wz * sz);
                    out[idx] = mix(blend(out[idx], 0.38, 0.62, 1.0, 0.08 + 0.55 * lit), col, cov);
                } else out[idx] = col;
            }
        }
        Bitmap b = reuse != null && !reuse.isRecycled() && reuse.getWidth() == W ? reuse : Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        b.setPixels(out, 0, W, 0, 0, W, H);
        return b;
    }

    private static double smooth(double a, double b, double x) { double t = Math.max(0, Math.min(1, (x - a) / (b - a))); return t * t * (3 - 2 * t); }
    private static int rgb(double r, double g, double b) {
        int R = (int) (Math.min(1, Math.max(0, r)) * 255 + .5), G = (int) (Math.min(1, Math.max(0, g)) * 255 + .5), B = (int) (Math.min(1, Math.max(0, b)) * 255 + .5);
        return 0xFF000000 | (R << 16) | (G << 8) | B;
    }
    private static int blend(int base, double r, double g, double b, double a) {
        double br = ((base >> 16) & 255) / 255.0, bg = ((base >> 8) & 255) / 255.0, bb = (base & 255) / 255.0;
        return rgb(br + (r - br) * a, bg + (g - bg) * a, bb + (b - bb) * a);
    }
    private static int mix(int a, int b, double t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }
}
