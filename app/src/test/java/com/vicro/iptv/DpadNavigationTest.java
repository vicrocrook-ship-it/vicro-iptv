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
        // Robolectric puede dejar isFocused() viejo en vistas anteriores;
        // en Android real hay un solo foco. Si hay fila/tarjeta enfocada,
        // esa es el foco util del recorrido.
        java.util.List<View> all = new ArrayList<>();
        collectFocused(v, all);
        for (View f : all) {
            CharSequence cd = f.getContentDescription();
            if (cd != null && cd.toString().startsWith("item:")) return f;
        }
        for (View f : all) {
            Object tag = f.getTag();
            if (tag instanceof String && (((String) tag).startsWith("chip:")
                    || "liveSearch".equals(tag))) return f;
        }
        for (View f : all) {
            Object tag = f.getTag();
            if (!(tag instanceof String) || !Arrays.asList(
                    "home", "live", "movie", "series", "profile").contains(tag))
                return f;
        }
        return all.isEmpty() ? null : all.get(0);
    }
    private void collectFocused(View v, java.util.List<View> out) {
        if (v == null) return;
        if (v.isFocused()) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++)
                collectFocused(g.getChildAt(i), out);
        }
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
        // true a proposito: entrada D-pad chip->fila y movimiento de
        // ListView deben enfocar aunque conste modo tactil (fallo Ecuador).
        assertTrue(row.isFocusableInTouchMode());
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

    // ---------- Fase 2.1 ----------
    private Models.Item named(String id, String type) {
        Models.Item it = item(id, type);
        it.normName = "titulo " + id;
        return it;
    }

    @Test public void okTrapNeverActivatesCoveredView() {
        MainActivity a = activity();
        List<Models.Item> items = Arrays.asList(named("t1", "movie"));
        RecyclerView gv = grid(a, items);
        View card = gv.getChildAt(0);
        assertTrue(card.requestFocusFromTouch()); idle(a);
        shadowOf(a).setCurrentFocus(card);
        key(a, KeyEvent.KEYCODE_DPAD_CENTER);
        View overlay = a.rootFrame.findViewWithTag("overlay");
        assertNotNull(overlay);
        boolean fav = a.store.isFav(items.get(0));
        for (int code : new int[]{KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_DPAD_CENTER}) {
            // Foco fuera del overlay (fondo tapado): OK se consume y entra.
            shadowOf(a).setCurrentFocus(card);
            assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code)));
            assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code)));
            idle(a);
            assertSame(overlay, a.rootFrame.findViewWithTag("overlay"));
            assertNotNull("OK no llevo foco al overlay", focused(overlay));
            assertEquals(fav, a.store.isFav(items.get(0)));
        }
        a.onBackPressed(); idle(a);
        assertNull(a.rootFrame.findViewWithTag("overlay"));
    }

    @Test public void guideFocusInsideAndBackCloses() {
        MainActivity a = activity();
        a.live.add(named("g1", "live")); a.live.add(named("g2", "live"));
        a.showGuide(); idle(a);
        View overlay = a.rootFrame.findViewWithTag("overlay");
        assertNotNull(overlay);
        assertNotNull("guia sin foco dentro", focused(overlay));
        shadowOf(a).setCurrentFocus(focused(overlay));
        a.onBackPressed(); idle(a);
        assertNull(a.rootFrame.findViewWithTag("overlay"));
    }

    @Test public void favoritesFocusInsideAndBackCloses() {
        MainActivity a = activity();
        Models.Item it = named("f1", "movie");
        a.movies.add(it);
        if (!a.store.isFav(it)) a.store.toggleFav(it);
        a.showFavorites(); idle(a);
        View overlay = a.rootFrame.findViewWithTag("overlay");
        assertNotNull(overlay);
        assertNotNull("favoritos sin foco dentro", focused(overlay));
        shadowOf(a).setCurrentFocus(focused(overlay));
        a.onBackPressed(); idle(a);
        assertNull(a.rootFrame.findViewWithTag("overlay"));
    }

    @Test public void searchFocusImeFieldFiltersAndBackCloses() {
        MainActivity a = activity();
        a.movies.add(named("b1", "movie"));
        a.showSearch(); idle(a);
        View overlay = a.rootFrame.findViewWithTag("overlay");
        assertNotNull(overlay);
        View f = focused(overlay);
        assertTrue("buscador no enfoca el campo IME", f instanceof EditText);
        ((EditText) f).setText("titulo"); idle(a);
        RecyclerView rv = findRecycler(overlay);
        assertNotNull(rv);
        assertNotNull(rv.getAdapter());
        assertTrue("buscador no filtro", rv.getAdapter().getItemCount() > 0);
        shadowOf(a).setCurrentFocus(f);
        a.onBackPressed(); idle(a);
        assertNull(a.rootFrame.findViewWithTag("overlay"));
    }
    private RecyclerView findRecycler(View v) {
        if (v instanceof RecyclerView) return (RecyclerView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                RecyclerView r = findRecycler(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    @Test public void menuOnCardTogglesFavorite() {
        MainActivity a = activity();
        List<Models.Item> items = Arrays.asList(named("me1", "movie"));
        RecyclerView gv = grid(a, items);
        View card = gv.getChildAt(0);
        assertTrue(card.requestFocusFromTouch()); idle(a);
        shadowOf(a).setCurrentFocus(card);
        boolean before = a.store.isFav(items.get(0));
        key(a, KeyEvent.KEYCODE_MENU);
        assertEquals(!before, a.store.isFav(items.get(0)));
        assertNull(a.rootFrame.findViewWithTag("overlay"));
    }

    @Test public void realLongOkTogglesFavoriteWithoutOpening() {
        MainActivity a = activity();
        List<Models.Item> items = Arrays.asList(named("lo1", "movie"));
        RecyclerView gv = grid(a, items);
        View card = gv.getChildAt(0);
        assertTrue(card.requestFocusFromTouch()); idle(a);
        shadowOf(a).setCurrentFocus(card);
        boolean before = a.store.isFav(items.get(0));
        long t = android.os.SystemClock.uptimeMillis();
        a.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN,
            KeyEvent.KEYCODE_DPAD_CENTER, 0));
        shadowOf(Looper.getMainLooper()).idleFor(700, TimeUnit.MILLISECONDS);
        a.dispatchKeyEvent(new KeyEvent(t, t + 700, KeyEvent.ACTION_UP,
            KeyEvent.KEYCODE_DPAD_CENTER, 0));
        idle(a);
        assertEquals("long-OK real no alterno favorito", !before, a.store.isFav(items.get(0)));
        assertNull("long-OK abrio ficha", a.rootFrame.findViewWithTag("overlay"));
    }

    @Test public void shortOkOpensAndLongOkOnlyTogglesFavorite() {
        MainActivity a = activity();
        List<Models.Item> items = Arrays.asList(named("sl1", "movie"));
        RecyclerView gv = grid(a, items);
        View card = gv.getChildAt(0);
        assertTrue(card.requestFocusFromTouch()); idle(a);
        shadowOf(a).setCurrentFocus(card);
        boolean before = a.store.isFav(items.get(0));
        // Larga: DOWN, vence el temporizador explicito, UP no abre.
        long t = android.os.SystemClock.uptimeMillis();
        a.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN,
            KeyEvent.KEYCODE_DPAD_CENTER, 0));
        shadowOf(Looper.getMainLooper()).idleFor(700, TimeUnit.MILLISECONDS);
        assertEquals(!before, a.store.isFav(items.get(0)));
        a.dispatchKeyEvent(new KeyEvent(t, t + 700, KeyEvent.ACTION_UP,
            KeyEvent.KEYCODE_DPAD_CENTER, 0));
        idle(a);
        assertNull("UP tras long-OK abrio ficha", a.rootFrame.findViewWithTag("overlay"));
        // Corta: DOWN+UP inmediato abre y no toca favorito.
        shadowOf(a).setCurrentFocus(card);
        key(a, KeyEvent.KEYCODE_DPAD_CENTER);
        assertNotNull("OK corto no abrio ficha", a.rootFrame.findViewWithTag("overlay"));
        assertEquals(!before, a.store.isFav(items.get(0)));
        a.closeOverlay(); idle(a);
    }

    @Test public void playerNavigationPlayToSeekBarAndBack() {
        MainActivity a = activity();
        VicroPlayerView pv = new VicroPlayerView(a);
        a.rootFrame.addView(pv, new FrameLayout.LayoutParams(1920, 1080));
        pv.layout(0, 0, 1920, 1080); idle(a);
        android.widget.SeekBar seek = findSeekBar(pv);
        assertNotNull(seek);
        pv.showControlsAndFocus(); idle(a);
        View play = focused(pv);
        assertNotNull("Play sin foco", play);
        assertTrue(play instanceof Button);
        int seeks = pv.seekCountForTest;
        // RIGHT desde Play navega a SeekBar, sin saltar tiempo.
        pv.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT));
        idle(a);
        assertTrue("RIGHT no llego a SeekBar", seek.isFocused());
        assertEquals("navegar salto tiempo", seeks, pv.seekCountForTest);
        // Con SeekBar enfocada, RIGHT/LEFT ajustan la reproduccion.
        pv.dispatchKeyEvent(new KeyEvent(2000, 2000, KeyEvent.ACTION_DOWN,
            KeyEvent.KEYCODE_DPAD_RIGHT, 0));
        assertEquals(seeks + 1, pv.seekCountForTest);
        assertTrue(seek.isFocused());
        pv.dispatchKeyEvent(new KeyEvent(3000, 3000, KeyEvent.ACTION_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, 0));
        assertEquals(seeks + 2, pv.seekCountForTest);
        assertTrue(seek.isFocused());
        assertTrue(pv.controlsAreVisible());
        // UP vuelve a Play; DOWN regresa a SeekBar.
        pv.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP));
        idle(a);
        assertTrue("UP no volvio a Play", play.isFocused());
        pv.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN));
        idle(a);
        assertTrue("DOWN no volvio a SeekBar", seek.isFocused());
    }

    @Test @Config(qualifiers = "w1920dp-h1080dp-land-finger")
    public void touchscreenWithoutLeanbackStillNavigates() {
        MainActivity a = activity();
        List<Models.Item> items = Arrays.asList(named("ts1", "movie"), named("ts2", "movie"));
        RecyclerView gv = grid(a, items);
        View card = gv.getChildAt(0);
        assertTrue(card.isFocusable());
        assertTrue(card.requestFocusFromTouch()); idle(a);
        shadowOf(a).setCurrentFocus(card);
        key(a, KeyEvent.KEYCODE_DPAD_CENTER);
        assertNotNull("OK no abrio sin leanback", a.rootFrame.findViewWithTag("overlay"));
        a.onBackPressed(); idle(a);
        assertNull(a.rootFrame.findViewWithTag("overlay"));
    }

    @Test public void playerRepeatIsThrottledShortAndLong() {
        MainActivity a = activity();
        VicroPlayerView pv = new VicroPlayerView(a);
        a.rootFrame.addView(pv, new FrameLayout.LayoutParams(1920, 1080));
        pv.layout(0, 0, 1920, 1080);
        // Corta: una pulsacion = un salto
        pv.dispatchKeyEvent(new KeyEvent(1000, 1000, KeyEvent.ACTION_DOWN,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, 0));
        assertEquals(1, pv.seekCountForTest);
        // Larga: repeticiones cada 50 ms se limitan a 1 cada 400 ms
        for (int i = 1; i <= 10; i++)
            pv.dispatchKeyEvent(new KeyEvent(1000, 1000 + i * 50L, KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, i));
        assertEquals("repeticion sin throttle", 2, pv.seekCountForTest);
        pv.dispatchKeyEvent(new KeyEvent(1000, 1900, KeyEvent.ACTION_DOWN,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, 11));
        assertEquals(3, pv.seekCountForTest);
        assertTrue(pv.controlsAreVisible());
    }

    @Test public void fullscreenZapSeekBarAndBackToMiniplayer() {
        MainActivity a = activity();
        for (int i = 0; i < 3; i++) a.live.add(named("z" + i, "live"));
        a.openFullscreen(a.live.get(0), "http://127.0.0.1/z0.ts"); idle(a);
        View overlay = a.rootFrame.findViewWithTag("overlay");
        assertNotNull("fullscreen no abrio", overlay);
        assertTrue(a.fullscreenOpen);
        assertNotNull(focused(overlay));
        // OK muestra controles del reproductor
        a.playerView.setControls(false);
        a.playerView.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,
            KeyEvent.KEYCODE_DPAD_CENTER));
        assertTrue(a.playerView.controlsAreVisible());
        // SeekBar enfocable (Etapa B: se ocultan a los 3,5 s, ver test dedicado)
        android.widget.SeekBar seek = findSeekBar(a.playerView);
        assertNotNull(seek);
        assertTrue(seek.isFocusable());
        // Zapping conserva overlay/guía y cambia canal+título
        a.zap(1, (FrameLayout) overlay); idle(a);
        assertEquals("z1", a.nowPlaying.id);
        View title = overlay.findViewWithTag("fsTitle");
        assertTrue(((android.widget.TextView) title).getText().toString().contains("Titulo z1"));
        assertSame(overlay, a.rootFrame.findViewWithTag("overlay"));
        // BACK vuelve (miniplayer) sin cerrar la actividad
        shadowOf(a).setCurrentFocus(focused(overlay));
        a.onBackPressed(); idle(a);
        assertNull(a.rootFrame.findViewWithTag("overlay"));
        assertFalse(a.fullscreenOpen);
    }

    // ---------- Etapa A TV Box: TV en vivo dos columnas ----------
    private View liveAt(MainActivity a, int w, int h) {
        a.showShell(); idle(a);
        a.tab = "live"; a.showLive(); idle(a);
        a.rootFrame.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        a.rootFrame.layout(0, 0, w, h); idle(a);
        return a.rootFrame.findViewWithTag("liveRoot");
    }
    @Test public void liveTwoColumnsListVisible720And1080() {
        for (int[] dim : new int[][]{{1280,720},{1920,1080}}) {
            MainActivity a = activity();
            for (int i = 0; i < 8; i++) a.live.add(named("a" + dim[0] + "_" + i, "live"));
            a.liveLoadState = "ready";
            View root = liveAt(a, dim[0], dim[1]);
            assertNotNull(root);
            View left = root.findViewWithTag("liveLeftColumn");
            View right = root.findViewWithTag("liveRightColumn");
            View list = root.findViewWithTag("liveList");
            assertNotNull(left); assertNotNull(right); assertNotNull(list);
            assertTrue("lista 0px en " + dim[0] + "x" + dim[1], list.getHeight() > 0);
            assertTrue("lista sin ancho", list.getWidth() > 0);
            assertEquals(View.VISIBLE, list.getVisibility());
            assertTrue("canales no a la izquierda", left.getLeft() < right.getLeft());
            assertTrue("reproductor no a la derecha", right.getWidth() > left.getWidth());
            assertEquals(View.GONE, root.findViewWithTag("liveState").getVisibility());
            android.widget.ListView lv = (android.widget.ListView) list;
            assertEquals(8, lv.getAdapter().getCount());
        }
    }
    @Test public void liveLoadingEmptyAndErrorStates() {
        MainActivity a = activity();
        a.live.clear(); a.liveLoadState = "loading";
        View root = liveAt(a, 1280, 720);
        android.widget.TextView state = (android.widget.TextView) root.findViewWithTag("liveState");
        assertEquals(View.VISIBLE, state.getVisibility());
        assertTrue(state.getText().toString().contains("Cargando"));
        assertEquals(View.GONE, root.findViewWithTag("liveRetry").getVisibility());
        // Error con reintentar
        a.liveLoadState = "error"; a.liveLoadError = "sin red";
        root = liveAt(a, 1280, 720);
        state = (android.widget.TextView) root.findViewWithTag("liveState");
        assertTrue(state.getText().toString().contains("No se pudieron cargar"));
        assertEquals(View.VISIBLE, root.findViewWithTag("liveRetry").getVisibility());
        // Vacio por filtro (hay canales, ninguno coincide)
        a.live.add(named("e1", "live")); a.liveLoadState = "ready"; a.liveQuery = "zzz";
        root = liveAt(a, 1920, 1080);
        state = (android.widget.TextView) root.findViewWithTag("liveState");
        assertEquals(View.VISIBLE, state.getVisibility());
        assertTrue(state.getText().toString().contains("Sin canales"));
        a.liveQuery = "";
    }

    // ---------- Etapa B TV Box: controles se ocultan ----------
    @Test public void controlsAutoHideWithFocusAndOkReopens() {
        MainActivity a = activity();
        VicroPlayerView pv = new VicroPlayerView(a);
        a.rootFrame.addView(pv, new FrameLayout.LayoutParams(1920, 1080));
        pv.layout(0, 0, 1920, 1080); idle(a);
        pv.showControlsAndFocus(); idle(a);
        View play = focused(pv);
        assertNotNull(play); assertTrue(pv.controlsAreVisible());
        // 3,5 s con Play enfocado: se ocultan y el foco vuelve al reproductor
        shadowOf(Looper.getMainLooper()).idleFor(3600, TimeUnit.MILLISECONDS);
        assertFalse("controles no se ocultaron con foco", pv.controlsAreVisible());
        assertTrue("foco no volvio al reproductor", pv.isFocused());
        // OK reabre con foco en Play; navegacion Play<->SeekBar intacta
        pv.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER));
        idle(a);
        assertTrue(pv.controlsAreVisible());
        assertTrue("OK no enfoco Play", play.isFocused());
        android.widget.SeekBar seek = findSeekBar(pv);
        pv.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT));
        idle(a);
        assertTrue(seek.isFocused());
        // Flecha con controles ocultos tambien reabre sin perder foco util
        shadowOf(Looper.getMainLooper()).idleFor(3600, TimeUnit.MILLISECONDS);
        assertFalse(pv.controlsAreVisible());
        pv.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP));
        idle(a);
        assertTrue(pv.controlsAreVisible());
        assertNotNull(focused(pv));
    }
    @Test public void fullscreenTopBarHidesWithControlsAndBackWorks() {
        MainActivity a = activity();
        a.live.add(named("fb1", "live"));
        a.openFullscreen(a.live.get(0), "http://127.0.0.1/fb1.ts"); idle(a);
        View overlay = a.rootFrame.findViewWithTag("overlay");
        assertNotNull(overlay);
        View top = overlay.findViewWithTag("fsTop");
        assertNotNull(top);
        assertEquals(View.VISIBLE, top.getVisibility());
        a.playerView.showControlsAndFocus(); idle(a);
        shadowOf(Looper.getMainLooper()).idleFor(3600, TimeUnit.MILLISECONDS);
        assertFalse("controles fullscreen no se ocultaron", a.playerView.controlsAreVisible());
        assertEquals("barra superior no se oculto", View.GONE, top.getVisibility());
        // OK reabre controles + barra
        a.playerView.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,
            KeyEvent.KEYCODE_DPAD_CENTER));
        idle(a);
        assertTrue(a.playerView.controlsAreVisible());
        assertEquals(View.VISIBLE, top.getVisibility());
        // BACK sigue volviendo sin cerrar la actividad
        shadowOf(a).setCurrentFocus(focused(overlay));
        a.onBackPressed(); idle(a);
        assertNull(a.rootFrame.findViewWithTag("overlay"));
        assertFalse(a.fullscreenOpen);
    }
    private android.widget.SeekBar findSeekBar(View v) {
        if (v instanceof android.widget.SeekBar) return (android.widget.SeekBar) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.SeekBar r = findSeekBar(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    @Test public void redisenoTvEnVivoMedidas() {
        MainActivity a = activity();
        for (int i = 0; i < 8; i++) a.live.add(named("r" + i, "live"));
        a.liveLoadState = "ready";
        View root = liveAt(a, 1920, 1080);
        View left = root.findViewWithTag("liveLeftColumn");
        View right = root.findViewWithTag("liveRightColumn");
        assertTrue("columna canales estrecha: " + left.getWidth(), left.getWidth() >= 420);
        assertTrue("reproductor sin ancho", right.getWidth() > left.getWidth());
        View chips = root.findViewWithTag("liveChips");
        assertNotNull(chips);
        assertTrue("chips no en una fila compacta",
            ((ViewGroup) chips).getChildCount() == 0
                || ((ViewGroup) chips).getChildAt(0).getHeight() <= 40);
        assertNotNull(root.findViewWithTag("liveActionFs"));
        assertNotNull(root.findViewWithTag("liveEmpty"));
        android.widget.ListView lv =
            (android.widget.ListView) root.findViewWithTag("liveList");
        assertTrue("lista sin filas visibles", lv.getChildCount() > 0);
        assertEquals("fila no mide 64dp", 64, lv.getChildAt(0).getHeight());
        View video = root.findViewWithTag("liveVideoBox");
        assertTrue("video sin alto", video.getHeight() > 0);
        assertTrue("video aplasta acciones", video.getHeight() < right.getHeight());
    }
    @Test public void etapaCSideRailLoginTvAndHomeHero() {
        MainActivity a = activity(); // landscape television 1920x1080
        // Login TV: tarjeta dos columnas, foco D-pad sigue vivo
        assertNotNull("login TV sin tarjeta dos columnas",
            a.rootFrame.findViewWithTag("loginCardTv"));
        key(a, KeyEvent.KEYCODE_DPAD_DOWN);
        assertNotNull("login TV sin foco", focused(a.rootFrame));
        // Shell: riel lateral izquierdo, contenido a la derecha
        a.showShell(); idle(a);
        View rail = a.rootFrame.findViewWithTag("sideRail");
        assertNotNull("sin riel lateral en horizontal", rail);
        assertNull("barra inferior no debe existir en horizontal",
            a.rootFrame.findViewWithTag("bottomNav"));
        a.rootFrame.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        a.rootFrame.layout(0, 0, 1920, 1080); idle(a);
        assertTrue("riel sin ancho", rail.getWidth() > 0);
        assertTrue("contenido no esta a la derecha del riel",
            a.content.getLeft() >= rail.getRight() - 1);
        assertTrue("contenido aplastado", a.content.getWidth() > 1000);
        // Tabs del riel focusables y seleccionables con OK
        Button live = null;
        for (int i = 0; i < ((ViewGroup) rail).getChildCount(); i++) {
            View c = ((ViewGroup) rail).getChildAt(i);
            if ("live".equals(c.getTag())) live = (Button) c;
        }
        assertNotNull(live); assertTrue(live.isFocusable());
        // Inicio: hero bajo (196dp) no tapa las filas
        a.movies.add(item("c1", "movie"));
        a.selectTab("home"); idle(a);
        assertEquals("home", a.tab);
        assertNotNull("inicio sin foco tras riel", focused(a.rootFrame));
    }

    @Test public void fase1PremiumTvUiTokensYHelpers() {
        MainActivity a = activity();
        // Tokens exactos validados en e688fff: Fase 1 no cambia aspecto
        assertEquals(0xFF0A0E1A, TvUi.BG);
        assertEquals(0xFF111827, TvUi.PANEL);
        assertEquals(0xFF1B3A6B, TvUi.PANEL2);
        assertEquals(0xFF3B82F6, TvUi.ACCENT);
        assertEquals(TvUi.BG, MainActivity.BG);
        assertEquals(TvUi.ACCENT, MainActivity.ORANGE);
        // Helpers delegados conservan comportamiento y foco D-pad
        assertEquals(a.dp(10), TvUi.dp(a, 10));
        assertTrue(a.widthDp() > 0 && a.heightDp() > 0);
        Button b = a.btn("Ver ahora", true);
        assertTrue(b.isFocusable());
        assertNotNull(b.getBackground());
        assertNotNull(a.focusBg(MainActivity.PANEL, 14));
        assertEquals("pelicula", MainActivity.norm("Película"));
        assertEquals("", MainActivity.norm(null));
    }

    // ---------- Navegacion vertical de canales (fallo fisico Ecuador) ----------
    private void press(MainActivity a, int code) {
        shadowOf(a).setCurrentFocus(focused(a.rootFrame));
        key(a, code);
        shadowOf(a).setCurrentFocus(focused(a.rootFrame));
    }
    private String focusedItemId(MainActivity a) {
        View f = focused(a.rootFrame);
        if (f == null || f.getContentDescription() == null) return null;
        String cd = f.getContentDescription().toString();
        return cd.startsWith("item:live:") ? cd.substring("item:live:".length()) : null;
    }
    private String downUntilItem(MainActivity a) {
        for (int i = 0; i < 8 && focusedItemId(a) == null; i++)
            press(a, KeyEvent.KEYCODE_DPAD_DOWN);
        return focusedItemId(a);
    }

    @Test public void liveDpadEntersListAndMovesVertically() {
        MainActivity a = activity();
        Models.Category ec = new Models.Category();
        ec.id = "ec1"; ec.name = "EC | ECUADOR";
        a.liveCats.add(ec);
        for (int i = 0; i < 24; i++) {
            Models.Item it = named("ec" + i, "live");
            it.categoryId = "ec1"; it.ext = "ts";
            a.live.add(it);
        }
        a.liveLoadState = "ready";
        View root = liveAt(a, 1920, 1080);
        android.widget.ListView lv =
            (android.widget.ListView) root.findViewWithTag("liveList");
        assertTrue("itemsCanFocus bloquea las filas", lv.getItemsCanFocus());
        assertEquals(ViewGroup.FOCUS_AFTER_DESCENDANTS, lv.getDescendantFocusability());
        assertFalse(lv.isFocusable());
        assertTrue(lv.getChildAt(0).isFocusable());

        // Chip Ecuador -> OK pasa a categorias -> ABAJO entra a la lista
        View chip = a.rootFrame.findViewWithTag("chip:ecuador");
        assertNotNull("sin chip Ecuador", chip);
        assertTrue(chip.requestFocusFromTouch()); idle(a);
        press(a, KeyEvent.KEYCODE_DPAD_CENTER);
        // Diag: estado de foco justo tras elegir pais, antes de bajar.
        java.util.List<View> focPre = new ArrayList<>();
        collectFocused(a.rootFrame, focPre);
        StringBuilder diagPre = new StringBuilder(" pre=[");
        for (View v : focPre) diagPre.append(v.getClass().getSimpleName())
            .append("/").append(v.getTag()).append(" ");
        diagPre.append("] cats=").append(a.liveShowCats)
            .append(" group=").append(a.liveGroup)
            .append(" shadow=").append(a.getCurrentFocus() == null
                ? "null" : String.valueOf(a.getCurrentFocus().getTag()));
        View chipsPre = a.rootFrame.findViewWithTag("liveChips");
        if (chipsPre instanceof ViewGroup) {
            diagPre.append(" chips=[");
            ViewGroup cg = (ViewGroup) chipsPre;
            for (int i = 0; i < cg.getChildCount(); i++)
                diagPre.append(cg.getChildAt(i).getTag())
                    .append(cg.getChildAt(i).isFocused() ? "*" : "").append(" ");
            diagPre.append("]");
        }
        String entered = downUntilItem(a);
        View fdiag = focused(a.rootFrame);
        android.widget.ListView lvdiag =
            (android.widget.ListView) a.rootFrame.findViewWithTag("liveList");
        assertEquals("diag tab=" + a.tab + " focus=" + (fdiag == null ? "null"
            : fdiag.getClass().getSimpleName() + "/" + fdiag.getTag() + "/"
              + fdiag.getContentDescription())
            + " children=" + (lvdiag == null ? -1 : lvdiag.getChildCount())
            + " child0focusable=" + (lvdiag != null && lvdiag.getChildCount() > 0
              && lvdiag.getChildAt(0).isFocusable())
            + " child0focused=" + (lvdiag != null && lvdiag.getChildCount() > 0
              && lvdiag.getChildAt(0).isFocused())
            + " child0cd=" + (lvdiag != null && lvdiag.getChildCount() > 0
              ? lvdiag.getChildAt(0).getContentDescription() : null)
            + " overlay=" + (a.rootFrame.findViewWithTag("overlay") != null)
            + diagPre,
            "ec0", entered);
        // Vertical en orden y de vuelta
        press(a, KeyEvent.KEYCODE_DPAD_DOWN); assertEquals("ec1", focusedItemId(a));
        press(a, KeyEvent.KEYCODE_DPAD_DOWN); assertEquals("ec2", focusedItemId(a));
        press(a, KeyEvent.KEYCODE_DPAD_DOWN); assertEquals("ec3", focusedItemId(a));
        press(a, KeyEvent.KEYCODE_DPAD_UP);   assertEquals("ec2", focusedItemId(a));
        // Pasar el borde visible: scroll sin perder el foco
        int visible = lv.getChildCount();
        for (int i = 0; i < 16; i++) press(a, KeyEvent.KEYCODE_DPAD_DOWN);
        String deep = focusedItemId(a);
        assertNotNull("foco perdido al desplazar la lista", deep);
        assertTrue("no paso el borde visible: " + deep,
            Integer.parseInt(deep.substring(2)) >= visible);

        // OK corto reproduce exactamente el canal enfocado y conserva foco
        press(a, KeyEvent.KEYCODE_DPAD_CENTER);
        assertNotNull(a.nowPlaying);
        assertEquals(deep, a.nowPlaying.id);
        assertEquals("foco perdido tras OK", deep, focusedItemId(a));

        // OK largo: favorito sin cambiar de canal; MENU lo revierte
        Models.Item deepItem = null;
        for (Models.Item it : a.live) if (it.id.equals(deep)) deepItem = it;
        boolean favBefore = a.store.isFav(deepItem);
        long t = android.os.SystemClock.uptimeMillis();
        shadowOf(a).setCurrentFocus(focused(a.rootFrame));
        a.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN,
            KeyEvent.KEYCODE_DPAD_CENTER, 0));
        shadowOf(Looper.getMainLooper()).idleFor(700, TimeUnit.MILLISECONDS);
        a.dispatchKeyEvent(new KeyEvent(t, t + 700, KeyEvent.ACTION_UP,
            KeyEvent.KEYCODE_DPAD_CENTER, 0));
        idle(a);
        assertEquals(!favBefore, a.store.isFav(deepItem));
        assertEquals(deep, a.nowPlaying.id);
        press(a, KeyEvent.KEYCODE_MENU);
        assertEquals(favBefore, a.store.isFav(deepItem));

        // Categoria: chip de la categoria -> ABAJO entra a su primera fila
        root = liveAt(a, 1920, 1080);
        View catChip = a.rootFrame.findViewWithTag("chip:ec1");
        assertNotNull(catChip);
        assertTrue(catChip.requestFocusFromTouch()); idle(a);
        press(a, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals("ec0", downUntilItem(a));

        // Busqueda: solo el canal filtrado y ABAJO entra a el
        a.liveQuery = "titulo ec5";
        root = liveAt(a, 1920, 1080);
        View allChip = a.rootFrame.findViewWithTag("chip:all");
        assertTrue(allChip.requestFocusFromTouch()); idle(a);
        assertEquals("ec5", downUntilItem(a));
        // Sin resultados: lista oculta, el foco no entra en ella
        a.liveQuery = "zzz-sin-canal";
        root = liveAt(a, 1920, 1080);
        assertEquals(View.GONE, root.findViewWithTag("liveList").getVisibility());
        a.liveQuery = "";

        // Favoritos: ABAJO entra al primer favorito filtrado
        if (!a.store.isFav(a.live.get(2))) a.store.toggleFav(a.live.get(2));
        a.liveFavOnly = true;
        root = liveAt(a, 1280, 720);
        allChip = a.rootFrame.findViewWithTag("chip:all");
        assertTrue(allChip.requestFocusFromTouch()); idle(a);
        assertEquals("ec2", downUntilItem(a));
        a.liveFavOnly = false;
    }

    // ---------- Overlay de canales sobre la reproduccion ----------
    private boolean anyFocusedTag(MainActivity a, String tag) {
        java.util.List<View> all = new ArrayList<>();
        collectFocused(a.rootFrame, all);
        for (View v : all) if (tag.equals(v.getTag())) return true;
        return false;
    }
    private void pressSeeded(MainActivity a, View seed, int code) {
        shadowOf(a).setCurrentFocus(seed);
        key(a, code);
        shadowOf(a).setCurrentFocus(focused(a.rootFrame));
    }

    @Test public void livePanelOkLeftCountriesRightChannelsOkPicksBackCloses() {
        MainActivity a = activity();
        Models.Category ec = new Models.Category();
        ec.id = "ec1"; ec.name = "EC | ECUADOR"; a.liveCats.add(ec);
        Models.Category mx = new Models.Category();
        mx.id = "mx1"; mx.name = "MX | MEXICO"; a.liveCats.add(mx);
        for (int i = 0; i < 24; i++) {
            Models.Item it = named("ec" + i, "live");
            it.categoryId = "ec1"; it.ext = "ts"; a.live.add(it);
        }
        for (int i = 0; i < 3; i++) {
            Models.Item it = named("mx" + i, "live");
            it.categoryId = "mx1"; it.ext = "ts"; a.live.add(it);
        }
        a.liveGroup = "ecuador"; a.liveLoadState = "ready"; a.tab = "live";
        a.openFullscreen(a.live.get(0), "http://127.0.0.1/ec0.ts"); idle(a);
        a.rootFrame.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        a.rootFrame.layout(0, 0, 1920, 1080); idle(a);
        View overlay = a.rootFrame.findViewWithTag("overlay");
        View panel = overlay.findViewWithTag("liveChannelPanel");
        assertNotNull("sin panel de canales", panel);
        assertEquals(View.GONE, panel.getVisibility());
        // Ojo: un hijo GONE no se mide en FrameLayout (ancho 0); el ancho
        // real del panel se comprueba ya abierto, tras re-layout.

        // OK sobre el canal: lista encima, sin recargar, foco en el canal
        a.playerView.requestFocusFromTouch(); idle(a);
        pressSeeded(a, a.playerView, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals("OK no abrio el panel", View.VISIBLE, panel.getVisibility());
        a.rootFrame.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        a.rootFrame.layout(0, 0, 1920, 1080); idle(a);
        assertTrue("panel sin ancho al abrir: " + panel.getWidth(), panel.getWidth() > 0);
        assertTrue("panel tapa todo el video: " + panel.getWidth(), panel.getWidth() < 1920);
        assertEquals("abrir recargo el canal", "ec0", a.nowPlaying.id);
        assertEquals("ec0", focusedItemId(a));
        press(a, KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals("ec1", focusedItemId(a));

        // IZQUIERDA: paises; ABAJO al siguiente pais; OK filtra
        press(a, KeyEvent.KEYCODE_DPAD_LEFT);
        assertTrue("izquierda no fue a paises", anyFocusedTag(a, "panelMenu:ecuador"));
        View ecMenu = panel.findViewWithTag("panelMenu:ecuador");
        pressSeeded(a, ecMenu, KeyEvent.KEYCODE_DPAD_DOWN);
        assertTrue("abajo en menu no movio", anyFocusedTag(a, "panelMenu:mexico"));
        View mxMenu = panel.findViewWithTag("panelMenu:mexico");
        pressSeeded(a, mxMenu, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals("mexico", a.liveGroup);
        android.widget.ListView pl =
            (android.widget.ListView) panel.findViewWithTag("livePanelList");
        assertEquals(3, pl.getAdapter().getCount());
        assertEquals("elegir pais cambio el canal", "ec0", a.nowPlaying.id);

        // DERECHA: canales de Mexico; OK reproduce exacto y cierra el panel
        pressSeeded(a, mxMenu, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals("mx0", focusedItemId(a));
        press(a, KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals("mx1", focusedItemId(a));
        press(a, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals("mx1", a.nowPlaying.id);
        assertEquals("panel no cerro al elegir", View.GONE, panel.getVisibility());
        assertNotNull("salio del fullscreen al elegir",
            a.rootFrame.findViewWithTag("overlay"));
        assertTrue(a.fullscreenOpen);
        View title = overlay.findViewWithTag("fsTitle");
        assertTrue(((android.widget.TextView) title).getText().toString().contains("mx1"));

        // OK reabre en el canal actual; OK largo favorito sin cerrar
        pressSeeded(a, a.playerView, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals(View.VISIBLE, panel.getVisibility());
        assertEquals("mx1", focusedItemId(a));
        Models.Item mx1 = null;
        for (Models.Item it : a.live) if (it.id.equals("mx1")) mx1 = it;
        boolean favBefore = a.store.isFav(mx1);
        long t = android.os.SystemClock.uptimeMillis();
        shadowOf(a).setCurrentFocus(focused(a.rootFrame));
        a.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN,
            KeyEvent.KEYCODE_DPAD_CENTER, 0));
        shadowOf(Looper.getMainLooper()).idleFor(700, TimeUnit.MILLISECONDS);
        a.dispatchKeyEvent(new KeyEvent(t, t + 700, KeyEvent.ACTION_UP,
            KeyEvent.KEYCODE_DPAD_CENTER, 0));
        idle(a);
        assertEquals(!favBefore, a.store.isFav(mx1));
        assertEquals("mx1", a.nowPlaying.id);
        assertEquals(View.VISIBLE, panel.getVisibility());

        // BACK cierra solo el panel; segundo BACK sale del fullscreen
        a.onBackPressed(); idle(a);
        assertEquals(View.GONE, panel.getVisibility());
        assertNotNull(a.rootFrame.findViewWithTag("overlay"));
        assertTrue(a.fullscreenOpen);
        a.onBackPressed(); idle(a);
        assertNull(a.rootFrame.findViewWithTag("overlay"));
        assertFalse(a.fullscreenOpen);
    }

    // ---------- Fase A Premium: TV directo fullscreen, sin miniplayer ----------
    @Test public void faseAPremiumTvDirectoSinMiniplayer() {
        MainActivity a = activity();
        Models.Category ec = new Models.Category();
        ec.id = "ec1"; ec.name = "EC | ECUADOR"; a.liveCats.add(ec);
        for (int i = 0; i < 6; i++) {
            Models.Item it = named("d" + i, "live");
            it.categoryId = "ec1"; it.ext = "ts"; a.live.add(it);
        }
        a.liveLoadState = "ready";
        a.showShell(); idle(a);
        // Entrar a TV en vivo: directo fullscreen, primer canal, sin miniplayer
        a.selectTab("live"); idle(a);
        a.rootFrame.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        a.rootFrame.layout(0, 0, 1920, 1080); idle(a);
        View overlay = a.rootFrame.findViewWithTag("overlay");
        assertNotNull("TV no entro directo a fullscreen", overlay);
        assertTrue(a.fullscreenOpen);
        assertTrue(a.liveDirectFullscreen);
        assertEquals("d0", a.nowPlaying.id);
        assertNull("miniplayer sigue en el flujo",
            a.rootFrame.findViewWithTag("liveVideoBox"));
        assertNull(a.rootFrame.findViewWithTag("liveRoot"));
        View panel = overlay.findViewWithTag("liveChannelPanel");
        assertNotNull(panel);
        assertEquals(View.GONE, panel.getVisibility());
        // Buscador y favoritos dentro del overlay
        assertNotNull("sin buscador en overlay",
            panel.findViewWithTag("livePanelSearch"));
        assertNotNull(panel.findViewWithTag("panelMenu:__fav"));
        assertNotNull(panel.findViewWithTag("panelMenu:__search"));

        // CH+ cambia de canal sin salir del fullscreen
        pressSeeded(a, a.playerView, KeyEvent.KEYCODE_CHANNEL_UP);
        assertEquals("d1", a.nowPlaying.id);
        assertTrue(a.fullscreenOpen);

        // OK abre overlay en el canal actual; buscador filtra
        pressSeeded(a, a.playerView, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals(View.VISIBLE, panel.getVisibility());
        assertEquals("d1", focusedItemId(a));
        EditText search = (EditText) panel.findViewWithTag("livePanelSearch");
        search.setText("titulo d4"); idle(a);
        android.widget.ListView pl =
            (android.widget.ListView) panel.findViewWithTag("livePanelList");
        assertEquals("buscador no filtro", 1, pl.getAdapter().getCount());
        search.setText(""); idle(a);
        assertEquals(6, pl.getAdapter().getCount());

        // BACK cierra solo el panel; BACK sin panel -> inicio/riel
        a.onBackPressed(); idle(a);
        assertEquals(View.GONE, panel.getVisibility());
        assertTrue(a.fullscreenOpen);
        a.onBackPressed(); idle(a);
        assertNull(a.rootFrame.findViewWithTag("overlay"));
        assertFalse(a.fullscreenOpen);
        assertEquals("home", a.tab);
        assertNull("volvio al miniplayer",
            a.rootFrame.findViewWithTag("liveVideoBox"));

        // Reentrar: ultimo canal visto (d1), directo fullscreen
        a.selectTab("live"); idle(a);
        assertNotNull(a.rootFrame.findViewWithTag("overlay"));
        assertEquals("no abrio el ultimo canal", "d1", a.nowPlaying.id);
        assertTrue(a.liveDirectFullscreen);
    }

    // ---------- Series A+B+C: contexto, BACK y siguiente episodio ----------
    private Models.Item seedSeries(MainActivity a) {
        Models.Item serie = named("s1", "series");
        a.seriesCtxItem = serie;
        a.seriesCtxSeasons.clear(); a.seriesCtxEpisodes.clear();
        a.seriesCtxSeasons.add("1"); a.seriesCtxSeasons.add("2");
        List<Models.Item> t1 = new ArrayList<>(), t2 = new ArrayList<>();
        String[][] eps = {{"e1","1","1"},{"e2","1","2"},{"e3","2","1"}};
        for (String[] e : eps) {
            Models.Item ep = named(e[0], "episode");
            ep.seriesId = "s1"; ep.season = e[1];
            ep.episodeNum = Integer.parseInt(e[2]);
            ep.plot = "Capitulo " + e[0];
            (e[1].equals("1") ? t1 : t2).add(ep);
        }
        a.seriesCtxEpisodes.put("1", t1);
        a.seriesCtxEpisodes.put("2", t2);
        return serie;
    }
    private View findByCd(View v, String cd) {
        if (v == null) return null;
        CharSequence c = v.getContentDescription();
        if (c != null && cd.equals(c.toString())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findByCd(g.getChildAt(i), cd);
                if (r != null) return r;
            }
        }
        return null;
    }

    @Test public void seriesContextOrderAndRestoreSeason() {
        MainActivity a = activity();
        Models.Item serie = seedSeries(a);
        // Orden real y salto de temporada; ultimo sin siguiente
        assertEquals("e2", a.nextEpisodeAfter(a.seriesCtxEpisodes.get("1").get(0)).id);
        assertEquals("e3", a.nextEpisodeAfter(a.seriesCtxEpisodes.get("1").get(1)).id);
        assertNull(a.nextEpisodeAfter(a.seriesCtxEpisodes.get("2").get(0)));
        // Restaurar temporada 2 y foco del episodio al abrir la ficha
        a.seriesCtxSeason = "2"; a.seriesCtxEpisodeId = "e3";
        a.showShell(); idle(a); a.tab = "series";
        a.showSeriesDetail(serie); idle(a);
        View overlay = a.rootFrame.findViewWithTag("overlay");
        assertNotNull(overlay);
        View e3 = findByCd(overlay, "item:episode:e3");
        assertNotNull("no restauro temporada 2", e3);
        assertNull("mostro temporada 1", findByCd(overlay, "item:episode:e1"));
        assertTrue("foco no volvio al episodio", e3.isFocused());
    }

    @Test public void seriesBackReturnsToSameSeasonAndFocus() {
        MainActivity a = activity();
        Models.Item serie = seedSeries(a);
        a.showShell(); idle(a); a.tab = "series";
        a.showSeriesDetail(serie); idle(a);
        View overlay = a.rootFrame.findViewWithTag("overlay");
        View e2 = findByCd(overlay, "item:episode:e2");
        assertNotNull(e2);
        e2.performClick(); idle(a);
        assertTrue(a.fullscreenOpen);
        assertEquals("e2", a.nowPlaying.id);
        // BACK: misma serie y temporada, foco en el episodio
        a.onBackPressed(); idle(a);
        overlay = a.rootFrame.findViewWithTag("overlay");
        assertNotNull("BACK salto al catalogo", overlay);
        assertFalse(a.fullscreenOpen);
        View e2Again = findByCd(overlay, "item:episode:e2");
        assertNotNull("no volvio a la temporada 1", e2Again);
        assertTrue("foco no volvio al episodio", e2Again.isFocused());
        // BACK desde la ficha: catalogo de series
        a.onBackPressed(); idle(a);
        assertNull(a.rootFrame.findViewWithTag("overlay"));
        assertEquals("series", a.tab);
    }

    @Test public void seriesNextEpisodeManualSeasonJumpNoDouble() {
        MainActivity a = activity();
        seedSeries(a);
        a.showShell(); idle(a); a.tab = "series";
        Models.Item e2 = a.seriesCtxEpisodes.get("1").get(1);
        a.openFullscreen(e2, a.client.seriesUrl(e2.id, e2.ext)); idle(a);
        View overlay = a.rootFrame.findViewWithTag("overlay");
        View btn = overlay.findViewWithTag("nextEpisode");
        assertNotNull(btn);
        assertEquals(View.GONE, btn.getVisibility());
        // Termina e2: boton visible una sola vez (doble ENDED no duplica)
        a.handleEpisodeEnded(); idle(a);
        assertEquals(View.VISIBLE, btn.getVisibility());
        assertTrue(btn.isFocused());
        a.handleEpisodeEnded(); idle(a);
        assertEquals("e2", a.nowPlaying.id);
        // OK manual: salta a temporada 2 episodio 1, mismo reproductor
        btn.performClick(); idle(a);
        assertEquals("e3", a.nowPlaying.id);
        assertEquals("2", a.seriesCtxSeason);
        assertTrue(a.fullscreenOpen);
        // Ultimo episodio: al terminar no hay boton
        overlay = a.rootFrame.findViewWithTag("overlay");
        View btn2 = overlay.findViewWithTag("nextEpisode");
        a.handleEpisodeEnded(); idle(a);
        assertEquals(View.GONE, btn2.getVisibility());
        // BACK desde e3 vuelve a la serie en temporada 2
        a.onBackPressed(); idle(a);
        overlay = a.rootFrame.findViewWithTag("overlay");
        assertNotNull(overlay);
        assertNotNull(findByCd(overlay, "item:episode:e3"));
    }
}
