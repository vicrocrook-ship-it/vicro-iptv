package com.vicro.iptv;

import android.content.Context;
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
import android.view.View;

/**
 * Identidad visual propia de Vicro TV 2.2 — «Entretenimiento sin límites».
 *
 * Logotipo vectorial dibujado por código (sin imágenes): una «V» gruesa con
 * degradado ámbar→naranja y un triángulo de reproducción blanco integrado en
 * su centro, sobre una baldosa azul noche con brillo superior. La misma
 * geometría se usa en splash, login, cabecera y (vía script PIL) en los
 * iconos launcher, para que la marca sea coherente en todas partes.
 * Diseño original de Vicro TV; no reproduce la identidad de ninguna otra app.
 */
public final class Brand {
    private Brand() {}

    // Paleta de marca (coherente con MainActivity).
    static final int AMBER   = 0xFFFFC400; // ámbar luminoso
    static final int ORANGE  = 0xFFFF8A00; // naranja principal
    static final int EMBER   = 0xFFFF6A00; // naranja profundo
    static final int NIGHT   = 0xFF070B16; // fondo cine
    static final int NIGHT_2 = 0xFF10182B; // panel
    static final int NIGHT_3 = 0xFF16203A; // panel claro
    static final int CREAM   = 0xFFFFF7E8; // blanco cálido del play

    /**
     * Dibuja el logotipo dentro de {@code box} (cuadrado). Si {@code tile} es
     * true pinta la baldosa redondeada oscura con borde y brillo; si es false
     * solo la «V» con el play (útil sobre fondos ya oscuros).
     * Geometría en un lienzo lógico de 100×100, escalable a cualquier tamaño.
     */
    static void drawLogo(Canvas canvas, RectF box, boolean tile) {
        float s = Math.min(box.width(), box.height()) / 100f;
        float ox = box.left + (box.width()  - 100f * s) / 2f;
        float oy = box.top  + (box.height() - 100f * s) / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        if (tile) {
            RectF r = new RectF(ox + 2f * s, oy + 2f * s, ox + 98f * s, oy + 98f * s);
            float rad = 24f * s;
            // Baldosa azul noche con degradado vertical.
            p.setShader(new LinearGradient(0, r.top, 0, r.bottom,
                    new int[]{NIGHT_3, NIGHT_2, NIGHT},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(r, rad, rad, p);
            p.setShader(null);
            // Resplandor cálido tras la V (luz de sala de cine).
            p.setShader(new RadialGradient(ox + 50f * s, oy + 52f * s, 46f * s,
                    new int[]{0x3DFF8A00, 0x00FF8A00}, null, Shader.TileMode.CLAMP));
            canvas.save();
            Path clip = new Path();
            clip.addRoundRect(r, rad, rad, Path.Direction.CW);
            canvas.clipPath(clip);
            canvas.drawRect(r, p);
            // Brillo diagonal suave en la mitad superior.
            p.setShader(new LinearGradient(r.left, r.top, r.right, r.top + r.height() * 0.62f,
                    new int[]{0x1AFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            Path gloss = new Path();
            gloss.moveTo(r.left, r.top);
            gloss.lineTo(r.right, r.top);
            gloss.lineTo(r.right, r.top + r.height() * 0.34f);
            gloss.lineTo(r.left, r.top + r.height() * 0.58f);
            gloss.close();
            canvas.drawPath(gloss, p);
            canvas.restore();
            p.setShader(null);
            // Borde fino ámbar translúcido.
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, 1.2f * s));
            p.setColor(0x40FFB300);
            canvas.drawRoundRect(r, rad, rad, p);
            p.setStyle(Paint.Style.FILL);
        }

        // «V» gruesa: dos brazos que bajan a una punta central.
        Path v = new Path();
        v.moveTo(ox + 18f * s, oy + 22f * s);
        v.lineTo(ox + 34f * s, oy + 22f * s);
        v.lineTo(ox + 50f * s, oy + 58f * s);
        v.lineTo(ox + 66f * s, oy + 22f * s);
        v.lineTo(ox + 82f * s, oy + 22f * s);
        v.lineTo(ox + 50f * s, oy + 80f * s);
        v.close();
        // Sombra cálida desplazada (profundidad sin coste de blur).
        p.setColor(0x40000000);
        canvas.save();
        canvas.translate(0, 2.2f * s);
        canvas.drawPath(v, p);
        canvas.restore();
        // Degradado ámbar → naranja → brasa en diagonal.
        p.setShader(new LinearGradient(ox + 18f * s, oy + 22f * s, ox + 82f * s, oy + 80f * s,
                new int[]{AMBER, ORANGE, EMBER},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawPath(v, p);
        p.setShader(null);
        // Luz en el borde superior de los brazos.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, 1.2f * s));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0x33FFF3D6);
        canvas.drawLine(ox + 19.5f * s, oy + 23f * s, ox + 32.5f * s, oy + 23f * s, p);
        canvas.drawLine(ox + 67.5f * s, oy + 23f * s, ox + 80.5f * s, oy + 23f * s, p);
        p.setStyle(Paint.Style.FILL);

        // Play integrado: triángulo blanco cálido de esquinas redondeadas,
        // centrado sobre la V; sobresale sobre el fondo y se lee a 48 px.
        Path play = roundedTriangle(
                ox + 43f * s, oy + 39f * s,
                ox + 43f * s, oy + 61f * s,
                ox + 63f * s, oy + 50f * s,
                4.5f * s);
        p.setColor(0x38000000);
        canvas.save();
        canvas.translate(0, 1.6f * s);
        canvas.drawPath(play, p);
        canvas.restore();
        p.setShader(new LinearGradient(0, oy + 39f * s, 0, oy + 61f * s,
                CREAM, 0xFFFFE3B3, Shader.TileMode.CLAMP));
        canvas.drawPath(play, p);
        p.setShader(null);
    }

    /** Triángulo con las tres esquinas redondeadas (radio r). */
    private static Path roundedTriangle(float x1, float y1, float x2, float y2,
                                        float x3, float y3, float r) {
        Path path = new Path();
        // Puntos a distancia r de cada vértice sobre sus dos lados.
        float[] a = along(x1, y1, x2, y2, r), b = along(x2, y2, x1, y1, r);
        float[] c = along(x2, y2, x3, y3, r), d = along(x3, y3, x2, y2, r);
        float[] e = along(x3, y3, x1, y1, r), f = along(x1, y1, x3, y3, r);
        path.moveTo(a[0], a[1]);
        path.lineTo(b[0], b[1]);
        path.quadTo(x2, y2, c[0], c[1]);
        path.lineTo(d[0], d[1]);
        path.quadTo(x3, y3, e[0], e[1]);
        path.lineTo(f[0], f[1]);
        path.quadTo(x1, y1, a[0], a[1]);
        path.close();
        return path;
    }

    private static float[] along(float x1, float y1, float x2, float y2, float dist) {
        double dx = x2 - x1, dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        if (len == 0) return new float[]{x1, y1};
        return new float[]{(float) (x1 + dx / len * dist), (float) (y1 + dy / len * dist)};
    }

    /** Vista del logotipo, cuadrada, para splash / login / cabecera. */
    public static class LogoView extends View {
        private final boolean tile;

        public LogoView(Context context) { this(context, true); }

        public LogoView(Context context, boolean tile) {
            super(context);
            this.tile = tile;
            setContentDescription("Logotipo de Vicro TV");
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int w = MeasureSpec.getSize(widthSpec);
            int h = MeasureSpec.getSize(heightSpec);
            int size = (w > 0 && h > 0) ? Math.min(w, h) : Math.max(w, h);
            setMeasuredDimension(size, size);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            drawLogo(canvas, new RectF(0, 0, getWidth(), getHeight()), tile);
        }
    }

    /** Drawable reutilizable para ImageView, sin depender de recursos raster externos. */
    public static class LogoDrawable extends Drawable {
        private final boolean tile;
        public LogoDrawable(boolean tile) { this.tile = tile; }
        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            drawLogo(canvas, new RectF(b), tile);
        }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return 256; }
        @Override public int getIntrinsicHeight() { return 256; }
    }

    /**
     * Fondo «sala de cine»: azul noche con resplandor ámbar superior, haces
     * diagonales muy tenues, motas de luz deterministas y viñeta. Se pinta
     * una sola vez por tamaño (sin animación ni coste por frame).
     */
    public static class CinemaDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float w = b.width(), h = b.height();

            // Base: degradado vertical de sala oscura.
            paint.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                    new int[]{0xFF0B1226, 0xFF070B16, 0xFF04060E},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(b, paint);

            // Resplandor ámbar tras el logotipo (foco de proyector).
            float glowR = Math.max(w, h) * 0.72f;
            paint.setShader(new RadialGradient(
                    b.left + w * 0.5f, b.top + h * 0.20f, glowR,
                    new int[]{0x24FF8A00, 0x0FFF8A00, 0x00FF8A00},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(b, paint);

            // Resplandor frío inferior para dar profundidad.
            paint.setShader(new RadialGradient(
                    b.left + w * 0.5f, b.bottom, glowR,
                    new int[]{0x1A2E4A8A, 0x002E4A8A}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(b, paint);
            paint.setShader(null);

            // Haces diagonales tenues desde arriba (luz de pantalla).
            paint.setColor(0x08FFB300);
            Path beam = new Path();
            beam.moveTo(b.left + w * 0.08f, b.top);
            beam.lineTo(b.left + w * 0.34f, b.top);
            beam.lineTo(b.left + w * 0.72f, b.bottom);
            beam.lineTo(b.left + w * 0.30f, b.bottom);
            beam.close();
            canvas.drawPath(beam, paint);
            paint.setColor(0x05FFB300);
            beam.reset();
            beam.moveTo(b.left + w * 0.66f, b.top);
            beam.lineTo(b.left + w * 0.84f, b.top);
            beam.lineTo(b.right, b.bottom);
            beam.lineTo(b.left + w * 0.78f, b.bottom);
            beam.close();
            canvas.drawPath(beam, paint);

            // Motas de luz (polvo en el haz): posiciones fijas pseudoaleatorias.
            long seed = 0x56494352L; // "VICR"
            float unit = Math.max(1f, w / 360f);
            for (int i = 0; i < 90; i++) {
                seed = seed * 6364136223846793005L + 1442695040888963407L;
                float x = b.left + ((seed >>> 33) % 1000) / 1000f * w;
                seed = seed * 6364136223846793005L + 1442695040888963407L;
                float y = b.top + ((seed >>> 33) % 1000) / 1000f * h;
                seed = seed * 6364136223846793005L + 1442695040888963407L;
                int alpha = 14 + (int) ((seed >>> 33) % 40);
                float radius = (0.7f + ((seed >>> 40) % 10) / 10f * 1.1f) * unit;
                paint.setColor(Color.argb(alpha, 255, 214, 150));
                canvas.drawCircle(x, y, radius, paint);
            }

            // Viñeta: oscurece los bordes como una pantalla de cine.
            paint.setShader(new RadialGradient(
                    b.left + w * 0.5f, b.top + h * 0.46f, Math.max(w, h) * 0.78f,
                    new int[]{0x00000000, 0x59000000},
                    new float[]{0.62f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(b, paint);
            paint.setShader(null);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
