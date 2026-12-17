package dev.glance.ui;

import android.graphics.*;

/** Hand-drawn vector icons on a 24-unit grid, stroked like SF Symbols "regular". */
public final class Icons {
    private Icons() {}
    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path PATH = new Path();
    private static final RectF R = new RectF();

    /** Draw icon `name` centred in a size×size box at (x,y) with colour c. */
    public static void draw(Canvas cv, String name, float x, float y, float size, int c) {
        cv.save();
        cv.translate(x, y);
        float s = size / 24f;
        cv.scale(s, s);
        P.reset(); P.setAntiAlias(true); P.setColor(c);
        P.setStyle(Paint.Style.STROKE); P.setStrokeWidth(1.8f); P.setStrokeCap(Paint.Cap.ROUND); P.setStrokeJoin(Paint.Join.ROUND);
        PATH.reset();
        switch (name) {
            case "sunsmall":
                cv.drawCircle(12, 12, 3.5f, P);
                for (int i = 0; i < 8; i++) { double a = i * Math.PI / 4; cv.drawLine((float) (12 + Math.cos(a) * 6), (float) (12 + Math.sin(a) * 6), (float) (12 + Math.cos(a) * 7.5), (float) (12 + Math.sin(a) * 7.5), P); }
                break;
            case "rotlock":   // padlock inside a circular arrow (orientation lock)
                R.set(3, 3, 21, 21); cv.drawArc(R, 300, 290, false, P);
                PATH.moveTo(17.2f, 3.6f); PATH.lineTo(19.6f, 5.8f); PATH.lineTo(16.6f, 6.8f); cv.drawPath(PATH, P); PATH.reset();
                R.set(9.2f, 11.2f, 14.8f, 16.2f); cv.drawRoundRect(R, 1, 1, P);
                R.set(10.2f, 8.2f, 13.8f, 13.2f); cv.drawArc(R, 180, 180, false, P);
                break;
            case "sun":
                cv.drawCircle(12, 12, 4.5f, P);
                for (int i = 0; i < 8; i++) { double a = i * Math.PI / 4; cv.drawLine((float) (12 + Math.cos(a) * 7.5), (float) (12 + Math.sin(a) * 7.5), (float) (12 + Math.cos(a) * 10), (float) (12 + Math.sin(a) * 10), P); }
                break;
            case "heart":
                PATH.moveTo(12, 20); PATH.cubicTo(4, 14.5f, 2.5f, 10.5f, 4.2f, 7.4f); PATH.cubicTo(6, 4.3f, 10, 4.3f, 12, 7.6f);
                PATH.cubicTo(14, 4.3f, 18, 4.3f, 19.8f, 7.4f); PATH.cubicTo(21.5f, 10.5f, 20, 14.5f, 12, 20); PATH.close();
                P.setStyle(Paint.Style.FILL); cv.drawPath(PATH, P); P.setStyle(Paint.Style.STROKE); break;
            case "news":
                R.set(3, 4.5f, 18, 19.5f); cv.drawRoundRect(R, 2, 2, P); PATH.moveTo(18, 9); PATH.lineTo(21, 9); PATH.lineTo(21, 17.5f); PATH.cubicTo(21, 20.2f, 18, 20.2f, 18, 17.5f); cv.drawPath(PATH, P);
                cv.drawLine(6.2f, 8.5f, 14.8f, 8.5f, P); cv.drawLine(6.2f, 12.2f, 14.8f, 12.2f, P); cv.drawLine(6.2f, 15.8f, 11.5f, 15.8f, P); break;
            case "clock": cv.drawCircle(12, 12, 9, P); cv.drawLine(12, 12, 12, 7, P); cv.drawLine(12, 12, 15.5f, 14, P); break;
            case "plus": cv.drawLine(12, 5, 12, 19, P); cv.drawLine(5, 12, 19, 12, P); break;
            case "minus": cv.drawLine(5, 12, 19, 12, P); break;
            case "moon":
                PATH.moveTo(19.5f, 14.5f); PATH.cubicTo(18f, 15.4f, 16.2f, 16f, 14.5f, 16f); PATH.cubicTo(10f, 16f, 7f, 12.6f, 7.5f, 8.2f);
                PATH.cubicTo(7.7f, 6.6f, 8.4f, 5.2f, 9.5f, 4f); PATH.cubicTo(5.7f, 4.9f, 3f, 8.3f, 3.3f, 12.3f); PATH.cubicTo(3.6f, 16.8f, 7.4f, 20.3f, 11.9f, 20.3f);
                PATH.cubicTo(15.4f, 20.3f, 18.4f, 18f, 19.5f, 14.5f); PATH.close(); cv.drawPath(PATH, P); break;
            case "cloud": cloud(cv, 0); break;
            case "partly":
                cv.drawCircle(9, 8.5f, 3.6f, P);
                cv.drawLine(9, 2, 9, 3, P); cv.drawLine(2.5f, 8.5f, 3.5f, 8.5f, P); cv.drawLine(4.4f, 3.9f, 5.1f, 4.6f, P); cv.drawLine(13.6f, 3.9f, 12.9f, 4.6f, P);
                cloud(cv, 2.5f); break;
            case "fog":
                cv.drawLine(4, 9, 20, 9, P); cv.drawLine(3, 13, 17, 13, P); cv.drawLine(6, 17, 21, 17, P); break;
            case "rain": cloud(cv, -2.5f); for (int i = 0; i < 3; i++) cv.drawLine(8 + i * 4, 18, 7 + i * 4, 21, P); break;
            case "snow": cloud(cv, -2.5f); for (int i = 0; i < 3; i++) cv.drawPoint(8 + i * 4, 19.5f, dot()); break;
            case "storm": cloud(cv, -2.5f); PATH.moveTo(12.5f, 15); PATH.lineTo(10.5f, 18.5f); PATH.lineTo(13.5f, 18.5f); PATH.lineTo(11.5f, 22); cv.drawPath(PATH, P); break;
            case "play": fill(); PATH.moveTo(8, 5.5f); PATH.lineTo(19, 12); PATH.lineTo(8, 18.5f); PATH.close(); round(cv); break;
            case "pause": fill(); R.set(6.5f, 5.5f, 10.2f, 18.5f); cv.drawRoundRect(R, 1.2f, 1.2f, P); R.set(13.8f, 5.5f, 17.5f, 18.5f); cv.drawRoundRect(R, 1.2f, 1.2f, P); break;
            case "next": fill(); PATH.moveTo(5, 6); PATH.lineTo(13.5f, 12); PATH.lineTo(5, 18); PATH.close(); PATH.moveTo(12, 6); PATH.lineTo(20.5f, 12); PATH.lineTo(12, 18); PATH.close(); round(cv); break;
            case "prev": fill(); PATH.moveTo(19, 6); PATH.lineTo(10.5f, 12); PATH.lineTo(19, 18); PATH.close(); PATH.moveTo(12, 6); PATH.lineTo(3.5f, 12); PATH.lineTo(12, 18); PATH.close(); round(cv); break;
            case "music":
                cv.drawLine(9, 17.5f, 9, 5.5f, P); cv.drawLine(9, 5.5f, 19, 3.5f, P); cv.drawLine(19, 3.5f, 19, 15.5f, P);
                fill(); cv.drawCircle(6.5f, 17.5f, 2.6f, P); cv.drawCircle(16.5f, 15.5f, 2.6f, P); break;
            case "tv":
                R.set(2.5f, 5, 21.5f, 17.5f); cv.drawRoundRect(R, 2.5f, 2.5f, P); cv.drawLine(8, 21, 16, 21, P); break;
            case "power":
                R.set(5, 5, 19, 19); cv.drawArc(R, -60, 300, false, P); cv.drawLine(12, 3, 12, 11, P); break;
            case "photo":
                R.set(3, 4.5f, 21, 19.5f); cv.drawRoundRect(R, 3, 3, P); cv.drawCircle(8.5f, 9.5f, 1.8f, P);
                PATH.moveTo(3.5f, 17); PATH.lineTo(9, 12.5f); PATH.lineTo(13, 16); PATH.lineTo(16, 13.5f); PATH.lineTo(20.5f, 17.5f); cv.drawPath(PATH, P); break;
            case "home":
                PATH.moveTo(3.5f, 11); PATH.lineTo(12, 3.8f); PATH.lineTo(20.5f, 11); cv.drawPath(PATH, P);
                PATH.reset(); PATH.moveTo(5.5f, 9.5f); PATH.lineTo(5.5f, 20); PATH.lineTo(18.5f, 20); PATH.lineTo(18.5f, 9.5f); cv.drawPath(PATH, P); break;
            case "check": P.setStrokeWidth(2.4f); PATH.moveTo(5, 12.5f); PATH.lineTo(10, 17.5f); PATH.lineTo(19.5f, 7); cv.drawPath(PATH, P); break;
            case "close": cv.drawLine(6, 6, 18, 18, P); cv.drawLine(18, 6, 6, 18, P); break;
            case "volup": speaker(cv); cv.drawLine(16.5f, 12, 21.5f, 12, P); cv.drawLine(19, 9.5f, 19, 14.5f, P); break;
            case "voldown": speaker(cv); cv.drawLine(16.5f, 12, 21.5f, 12, P); break;
            case "mute": speaker(cv); cv.drawLine(16.5f, 9.5f, 21.5f, 14.5f, P); cv.drawLine(21.5f, 9.5f, 16.5f, 14.5f, P); break;
            case "calendar":
                R.set(3.5f, 5, 20.5f, 20); cv.drawRoundRect(R, 3, 3, P); cv.drawLine(3.5f, 9.5f, 20.5f, 9.5f, P); cv.drawLine(8, 3, 8, 6.5f, P); cv.drawLine(16, 3, 16, 6.5f, P); break;
            case "dumbbell":
                P.setStrokeWidth(2f); cv.drawLine(7, 12, 17, 12, P);
                R.set(4, 7.5f, 7, 16.5f); cv.drawRoundRect(R, 1.2f, 1.2f, P); R.set(17, 7.5f, 20, 16.5f); cv.drawRoundRect(R, 1.2f, 1.2f, P);
                cv.drawLine(2.5f, 10, 2.5f, 14, P); cv.drawLine(21.5f, 10, 21.5f, 14, P); break;
            case "list":
                for (int i = 0; i < 3; i++) { cv.drawLine(9, 6.5f + i * 5.5f, 20.5f, 6.5f + i * 5.5f, P); cv.drawPoint(4.5f, 6.5f + i * 5.5f, dot()); } break;
            case "flame":
                PATH.moveTo(12, 3); PATH.cubicTo(13, 7, 18, 9, 18, 14.5f); PATH.cubicTo(18, 18, 15.3f, 21, 12, 21); PATH.cubicTo(8.7f, 21, 6, 18, 6, 14.5f);
                PATH.cubicTo(6, 11.5f, 8, 9.8f, 9, 8.5f); PATH.cubicTo(9.3f, 10.5f, 10, 11.5f, 11, 12); PATH.cubicTo(11.6f, 9, 11.3f, 5.5f, 12, 3); PATH.close(); cv.drawPath(PATH, P); break;
            case "up": chev(cv, 0); break;
            case "down": chev(cv, 180); break;
            case "left": chev(cv, -90); break;
            case "right": chev(cv, 90); break;
            case "back": PATH.moveTo(10, 6); PATH.lineTo(4, 12); PATH.lineTo(10, 18); cv.drawPath(PATH, P); PATH.reset(); PATH.moveTo(4.5f, 12); PATH.lineTo(14, 12); PATH.cubicTo(17.5f, 12, 20, 14.5f, 20, 18); cv.drawPath(PATH, P); break;
            case "input": R.set(3, 5, 21, 19); cv.drawRoundRect(R, 2.5f, 2.5f, P); PATH.moveTo(9, 12); PATH.lineTo(15, 12); PATH.moveTo(12.5f, 9.5f); PATH.lineTo(15, 12); PATH.lineTo(12.5f, 14.5f); cv.drawPath(PATH, P); break;
            case "dot": fill(); cv.drawCircle(12, 12, 4, P); break;
            case "shuffle":
                PATH.moveTo(3, 7); PATH.lineTo(7, 7); PATH.cubicTo(11, 7, 13, 17, 17, 17); PATH.lineTo(20.5f, 17);
                PATH.moveTo(3, 17); PATH.lineTo(7, 17); PATH.cubicTo(9, 17, 10.5f, 14.5f, 11.6f, 12.4f);
                PATH.moveTo(13.4f, 9.6f); PATH.cubicTo(14.5f, 8, 15.5f, 7, 17, 7); PATH.lineTo(20.5f, 7);
                PATH.moveTo(18, 4.5f); PATH.lineTo(20.8f, 7); PATH.lineTo(18, 9.5f); PATH.moveTo(18, 14.5f); PATH.lineTo(20.8f, 17); PATH.lineTo(18, 19.5f);
                cv.drawPath(PATH, P); break;
            case "map":
                PATH.moveTo(3, 6.5f); PATH.lineTo(9, 4); PATH.lineTo(15, 6.5f); PATH.lineTo(21, 4); PATH.lineTo(21, 17.5f); PATH.lineTo(15, 20); PATH.lineTo(9, 17.5f); PATH.lineTo(3, 20); PATH.close();
                PATH.moveTo(9, 4); PATH.lineTo(9, 17.5f); PATH.moveTo(15, 6.5f); PATH.lineTo(15, 20); cv.drawPath(PATH, P); break;
            case "sunrise": case "sunset": {
                // half sun on the horizon, small arrow up (rise) or down (set)
                R.set(6, 9.5f, 18, 21.5f); cv.drawArc(R, 180, 180, false, P);   // (allocation-free)
                cv.drawLine(2.5f, 15.5f, 21.5f, 15.5f, P);
                cv.drawLine(3.8f, 11.2f, 5.0f, 12.2f, P); cv.drawLine(20.2f, 11.2f, 19.0f, 12.2f, P);
                boolean up = "sunrise".equals(name);
                cv.drawLine(12, 2.5f, 12, 8, P);
                PATH.moveTo(9.6f, up ? 4.9f : 5.6f); PATH.lineTo(12, up ? 2.5f : 8); PATH.lineTo(14.4f, up ? 4.9f : 5.6f); cv.drawPath(PATH, P);
                cv.drawLine(7, 19, 17, 19, P);
                break;
            }
            case "wifi":
                R.set(3, 6, 21, 24); cv.drawArc(R, 225, 90, false, P); R.set(7, 10, 17, 20); cv.drawArc(R, 225, 90, false, P); fill(); cv.drawCircle(12, 18, 1.4f, P); break;
            default: cv.drawCircle(12, 12, 8, P);
        }
        cv.restore();
    }

    private static Paint dotP;
    private static Paint dot() { if (dotP == null) { dotP = new Paint(Paint.ANTI_ALIAS_FLAG); dotP.setStrokeCap(Paint.Cap.ROUND); dotP.setStrokeWidth(2.6f); } dotP.setColor(P.getColor()); return dotP; }
    private static void fill() { P.setStyle(Paint.Style.FILL); }
    private static void round(Canvas cv) { P.setStyle(Paint.Style.FILL_AND_STROKE); P.setStrokeWidth(1.6f); cv.drawPath(PATH, P); }
    private static final Path P2 = new Path();
    private static void cloud(Canvas cv, float dy) {
        Path p = P2; p.reset();
        p.moveTo(7, 18 + dy); p.cubicTo(4.2f, 18 + dy, 2.5f, 16 + dy, 2.5f, 13.6f + dy); p.cubicTo(2.5f, 11.2f, 4.4f, 9.4f + dy, 6.8f, 9.6f + dy);
        p.cubicTo(7.7f, 6.9f + dy, 10.1f, 5 + dy, 13, 5 + dy); p.cubicTo(16.4f, 5 + dy, 19, 7.6f + dy, 19.1f, 10.9f + dy);
        p.cubicTo(20.8f, 11.4f + dy, 21.8f, 12.9f + dy, 21.8f, 14.5f + dy); p.cubicTo(21.8f, 16.5f + dy, 20.2f, 18 + dy, 18.2f, 18 + dy); p.close();
        cv.drawPath(p, P);
    }
    private static void speaker(Canvas cv) {
        Path p = P2; p.reset(); p.moveTo(3, 9.5f); p.lineTo(6.5f, 9.5f); p.lineTo(11, 5.5f); p.lineTo(11, 18.5f); p.lineTo(6.5f, 14.5f); p.lineTo(3, 14.5f); p.close(); cv.drawPath(p, P);
    }
    private static void chev(Canvas cv, float deg) { cv.save(); cv.rotate(deg, 12, 12); Path p = P2; p.reset(); p.moveTo(6, 15); p.lineTo(12, 9); p.lineTo(18, 15); cv.drawPath(p, P); cv.restore(); }
}
