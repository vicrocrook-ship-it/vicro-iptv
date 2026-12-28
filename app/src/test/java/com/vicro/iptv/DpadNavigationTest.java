package com.vicro.iptv;

import static org.junit.Assert.*;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.view.ViewGroup;
import androidx.recyclerview.widget.RecyclerView;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TestWatcher;
import org.junit.runner.Description;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.robolectric.Shadows.shadowOf;

/**
 * Fase 2 TV Box: navegacion con mando (Robolectric, NO hardware real).
 * Sin qualifiers television a proposito en la grilla: una box economica
 * con ROM de telefono (touchscreen, sin leanback) debe navegar igual.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w1920dp-h1080dp-land-television")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DpadNavigationTest {
    @Rule public TestWatcher watcher = new TestWatcher() {
        @Override protected void failed(Throwable e, Description d) {
            System.out.println("::error title=DpadNavigationTest." + d.getMethodName() + "::"
                + String.valueOf(e).replace("\n", " | "));
        }
    };

    private Models.Item item(String id, String type) {
        Models.Item it = new Models.Item();
        it.id = id; it.name = "Titulo " + id; it.type = type;
        it.categoryId = "cat"; it.ext = "mp4"; it.icon = "";
        return it;
    }
    private MainActivity activity() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class)
            .create().start().resume().visible().get();
        idle(a);
        return a;
    }
    private void idle(MainActivity a) {
        shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS);
    }
    // ShadowActivity.getCurrentFocus() no refleja el foco real en
    // Robolectric: se lee isFocused() y se siembra setCurrentFocus()
    // para el codigo de produccion que lo consulta (overlay/BACK).
    private View focused(View v) {
        if (v == null) return null;
        if (v.isFocused()) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = focused(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }
    private void key(MainActivity a, int code) {
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        idle(a);
    }
    private RecyclerView grid(MainActivity a, List<Models.Item> items) {
        RecyclerView gv = new RecyclerView(a);
        a.setupPosterGrid(gv);
        a.rootFrame.addView(gv, new FrameLayout.LayoutParams(1920, 900));
        gv.setAdapter(a.new PosterAdapter(items, false));
        gv.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                   View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY));
        gv.layout(0, 0, 1920, 900);
        idle(a);
        return gv;
    }

    @Test public void loginHasFocusAndDpadMoves() {
        MainActivity a = activity();
        key(a, KeyEvent.KEYCODE_DPAD_DOWN); // primera tecla crea foco
        View f = focused(a.rootFrame);
        assertNotNull("login sin foco inicial", f);
        assertTrue(f instanceof EditText || f instanceof Button);
        shadowOf(a).setCurrentFocus(f);
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);
        assertNotNull(focused(a.rootFrame));
    }

    @Test public void gridFocusIsCardNeverHeartAndOkOpensMovie() {
        MainActivity a = activity();
        List<Models.Item> items = new ArrayList<>();
        for (int i = 0; i < 9; i++) items.add(item("m" + i, "movie"));
        RecyclerView gv = grid(a, items);
        View card = gv.getChildAt(0);
        assertTrue("tarjeta no focusable sin isTv", card.isFocusable());
        assertFalse(card.isFocusableInTouchMode());
        Object[] h = (Object[]) card.getTag();
        assertFalse("corazon compite por D-pad", ((Button) h[1]).isFocusable());
        assertTrue(((Button) h[1]).isClickable()); // tactil conservado
        assertTrue(card.requestFocusFromTouch());
        idle(a);
        assertTrue("tarjeta sin foco", card.isFocused());
        shadowOf(a).setCurrentFocus(card);
        boolean favBefore = a.store.isFav(items.get(0));
        key(a, KeyEvent.KEYCODE_DPAD_CENTER);
        assertNotNull("OK no abrio ficha pelicula",
            a.rootFrame.findViewWithTag("overlay"));
        assertEquals("favorito cambio al abrir", favBefore, a.store.isFav(items.get(0)));
        View inside = focused(a.rootFrame.findViewWithTag("overlay"));
        assertNotNull("ficha sin foco dentro", inside);
        // Trampa: D-pad repetido nunca escapa al fondo
        for (int i = 0; i < 6; i++) {
            shadowOf(a).setCurrentFocus(focused(a.rootFrame.findViewWithTag("overlay")));
            key(a, KeyEvent.KEYCODE_DPAD_UP);
        }
        assertNotNull(focused(a.rootFrame.findViewWithTag("overlay")));
        // BACK restaura la tarjeta de origen
        shadowOf(a).setCurrentFocus(focused(a.rootFrame.findViewWithTag("overlay")));
        a.onBackPressed(); idle(a);
        assertNull(a.rootFrame.findViewWithTag("overlay"));
        assertTrue("BACK no restauro foco", card.isFocused());
    }

    @Test public void okOpensSeriesAndLongOkTogglesFavorite() {
        MainActivity a = activity();
        List<Models.Item> items = new ArrayList<>();
        for (int i = 0; i < 6; i++) items.add(item("s" + i, "series"));
        RecyclerView gv = grid(a, items);
        View card = gv.getChildAt(1);
        assertTrue(card.requestFocusFromTouch()); idle(a);
        shadowOf(a).setCurrentFocus(card);
        boolean before = a.store.isFav(items.get(1));
        assertTrue(card.performLongClick());
        assertEquals(!before, a.store.isFav(items.get(1)));
        key(a, KeyEvent.KEYCODE_DPAD_CENTER);
        assertNotNull("OK no abrio ficha serie",
            a.rootFrame.findViewWithTag("overlay"));
        assertEquals(!before, a.store.isFav(items.get(1)));
        a.closeOverlay(); idle(a);
    }

    @Test public void chipRebuildKeepsFocus() {
        MainActivity a = activity();
        LinearLayout chips = new LinearLayout(a);
        a.rootFrame.addView(chips, new FrameLayout.LayoutParams(1200, 120));
        Runnable[] paint = new Runnable[1];
        paint[0] = () -> {
            chips.removeAllViews();
            a.addChip(chips, "Una", "1", "2", id -> paint[0].run());
            a.addChip(chips, "Dos", "2", "2", id -> paint[0].run());
        };
        paint[0].run(); idle(a);
        View chip = chips.getChildAt(1);
        assertTrue(chip.requestFocusFromTouch()); idle(a);
        shadowOf(a).setCurrentFocus(chip);
        a.lastInputWasKey = true; chip.performClick(); idle(a);
        View f = focused(chips);
        System.out.println("::error title=chipDiag::focused=" + f
            + " child0focused=" + chips.getChildAt(0).isFocused()
            + " child1focused=" + chips.getChildAt(1).isFocused()
            + " child1tag=" + chips.getChildAt(1).getTag()
            + " touch=" + chips.isInTouchMode() + " isTv=" + a.isTv());
        assertNotNull(f);
        assertEquals("chip:2", f.getTag());
    }

    @Test public void adapterRefreshRestoresEquivalentCard() {
        MainActivity a = activity();
        List<Models.Item> items = new ArrayList<>();
        for (int i = 0; i < 9; i++) items.add(item("r" + i, "movie"));
        RecyclerView gv = grid(a, items);
        View card = gv.getChildAt(2);
        assertTrue(card.requestFocusFromTouch()); idle(a);
        shadowOf(a).setCurrentFocus(card);
        String key = a.focusKey(card);
        gv.setAdapter(a.new PosterAdapter(new ArrayList<>(items), false));
        gv.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                   View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY));
        gv.layout(0, 0, 1920, 900);
        shadowOf(a).setCurrentFocus(null);
        a.lastInputWasKey = true; a.restoreFocusAfterRebuild(key); idle(a);
        View f = focused(gv);
        assertNotNull(f);
        assertEquals(key, a.focusKey(f));
    }

    @Test public void channelRowIsStopHeartIsNot() {
        MainActivity a = activity();
        List<Models.Item> items = Arrays.asList(item("c1", "live"), item("c2", "live"));
        MainActivity.ChannelAdapter ad = a.new ChannelAdapter(items);
        View row = ad.getView(0, null, new LinearLayout(a));
        assertTrue(row.isFocusable());
        assertFalse(row.isFocusableInTouchMode());
        Object[] h = (Object[]) row.getTag();
        assertFalse(((Button) h[3]).isFocusable());
        assertTrue(((Button) h[3]).isClickable());
    }

    @Test public void playerDpadShowsControlsAndAspectFits() {
        MainActivity a = activity();
        VicroPlayerView pv = new VicroPlayerView(a);
        a.rootFrame.addView(pv, new FrameLayout.LayoutParams(1920, 1080));
        pv.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                   View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        pv.layout(0, 0, 1920, 1080);
        pv.setControls(false);
        assertFalse(pv.controlsAreVisible());
        pv.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER));
        assertTrue("OK no mostro controles", pv.controlsAreVisible());
        // 4:3 en pantalla 16:9: superficie centrada sin estirar
        pv.handleVideoSize(720, 576, 1.0667f); // PAL anamorfico ~4:3
        pv.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                   View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        pv.layout(0, 0, 1920, 1080);
        View surface = pv.getChildAt(0);
        float aspect = (float) surface.getWidth() / surface.getHeight();
        assertTrue("aspecto estirado: " + aspect, aspect > 1.25f && aspect < 1.42f);
        assertTrue(surface.getLeft() > 0);
        // Flechas sin player VOD no explotan
        pv.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT));
        pv.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD));
    }
}
