package com.vicro.iptv;

import static org.junit.Assert.*;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import androidx.recyclerview.widget.RecyclerView;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.robolectric.Shadows.shadowOf;
import java.util.concurrent.TimeUnit;

/**
 * Reproducción automatizada del fallo "primer póster de cada categoría":
 * tres categorías, en cada una se despacha un toque táctil real
 * (DOWN+UP) sobre el centro de la posición 0 y de la posición 1 de la
 * grilla real (setupPosterGrid + PosterAdapter + bindPosterCard) y se
 * comprueba que openItem abre la ficha (overlay) en ambos casos.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PosterGridTapTest {

    private Models.Item item(String cat, int n) {
        Models.Item it = new Models.Item();
        it.id = cat + "-" + n;
        it.name = "Película " + cat + " " + n;
        it.type = "movie";
        it.categoryId = cat;
        it.ext = "mp4";
        it.icon = "";
        return it;
    }

    private void tapCenter(View parent, View child) {
        float x = child.getLeft() + child.getWidth() / 2f;
        float y = child.getTop() + child.getHeight() / 2f;
        long t = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
        MotionEvent up = MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, x, y, 0);
        parent.dispatchTouchEvent(down);
        parent.dispatchTouchEvent(up);
        // View.performClick se postea si el pressed-state dura <64ms;
        // en Robolectric hay que avanzar el looper principal.
        shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS);
        down.recycle(); up.recycle();
    }

    @Test
    public void firstAndSecondPosterOpenInThreeCategories() {
      try { runScenario(); } catch (Throwable t) {
        // Visible como anotación en Actions (sin acceso a logs completos).
        System.out.println("::error title=PosterGridTapTest::" +
            String.valueOf(t).replace("\n"," | "));
        if (t instanceof AssertionError) throw (AssertionError) t;
        throw new AssertionError(t);
      }
    }
    private void runScenario() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).create().start().resume().visible().get();
        assertNotNull(a.store);
        String[] cats = {"catA", "catB", "catC"};
        for (String cat : cats) {
            List<Models.Item> items = new ArrayList<>();
            for (int i = 0; i < 9; i++) items.add(item(cat, i));
            // Datos válidos del primer elemento (id/tipo/nombre/categoría).
            assertFalse(items.get(0).id.isEmpty());
            assertEquals("movie", items.get(0).type);
            assertFalse(items.get(0).name.isEmpty());
            assertEquals(cat, items.get(0).categoryId);

            RecyclerView gv = new RecyclerView(a);
            a.setupPosterGrid(gv);
            // Adjunta a la ventana: sin attach, View.post() del click queda
            // en cola y nunca se ejecuta (falso negativo de la prueba).
            a.rootFrame.addView(gv, new android.widget.FrameLayout.LayoutParams(1080, 1600));
            gv.setAdapter(a.new PosterAdapter(items, false));
            int w = 1080, h = 1600;
            gv.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                       View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            gv.layout(0, 0, w, h);
            assertTrue("grilla sin hijos en " + cat, gv.getChildCount() >= 2);

            View c0 = gv.getChildAt(0), c1 = gv.getChildAt(1);
            String diag = " children=" + gv.getChildCount()
                + " c0=[" + c0.getLeft() + "," + c0.getTop() + "," + c0.getRight() + "," + c0.getBottom()
                + " click=" + c0.isClickable() + " focus=" + c0.isFocusable() + " hasClick=" + c0.hasOnClickListeners() + "]"
                + " c1=[" + c1.getLeft() + "," + c1.getTop() + "," + c1.getRight() + "," + c1.getBottom()
                + " click=" + c1.isClickable() + " hasClick=" + c1.hasOnClickListeners() + "]";
            // Comparación primero: posición 1.
            tapCenter(gv, c1);
            boolean pos1 = a.rootFrame.findViewWithTag("overlay") != null;
            if (pos1) a.closeOverlay();
            // Posición 0: primer toque debe abrir la ficha.
            tapCenter(gv, c0);
            boolean pos0 = a.rootFrame.findViewWithTag("overlay") != null;
            if (pos0) a.closeOverlay();
            a.rootFrame.removeView(gv);
            assertTrue("pos1=" + pos1 + " pos0=" + pos0 + " en " + cat + diag, pos1 && pos0);
        }
    }
}
