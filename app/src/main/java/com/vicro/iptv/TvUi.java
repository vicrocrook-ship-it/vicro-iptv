package com.vicro.iptv;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import java.text.Normalizer;
import java.util.Locale;

/**
 * Vicro TV Premium — Fase 1: sistema visual independiente.
 * Tokens y helpers puros de presentación; sin estado, sin datos,
 * sin navegación ni reproducción. Los valores son exactamente los
 * ya validados en la APK e688fff: esta fase no cambia el aspecto.
 */
final class TvUi {
    private TvUi() {}

    // Paleta azul noche (identidad propia)
    static final int BG = 0xFF0A0E1A;
    static final int PANEL = 0xFF111827;
    static final int PANEL2 = 0xFF1B3A6B; // superficie / foco relleno
    static final int TXT = 0xFFF4F7FF;
    static final int MUT = 0xFF94A3B8;
    static final int ACCENT = 0xFF3B82F6;
    static final int BRAND_VIOLET = 0xFF9B7BFF; // solo marca
    static final int RED = 0xFFE5484D;
    static final int GREEN = 0xFF2ECC71;
    static final int FOCUS_BORDER = 0xFFFFFFFF;
    static final int PANEL_BORDER = 0xFF2A3852;
    static final int GRAD_START = 0xFF2563EB;

    // Radios y escala tipográfica TV (dp/sp)
    static final int RADIUS_CARD = 14;
    static final int RADIUS_CHIP = 18;
    static final int OVERSCAN_DP = 24;
    static final int TEXT_TITLE = 32, TEXT_SECTION = 24, TEXT_CARD = 20,
        TEXT_BODY = 16, TEXT_SMALL = 13;

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }
    static int heightDp(Context c) {
        int h = c.getResources().getConfiguration().screenHeightDp;
        return h > 0 ? h : Math.round(c.getResources().getDisplayMetrics().heightPixels
            / c.getResources().getDisplayMetrics().density);
    }
    static int widthDp(Context c) {
        int w = c.getResources().getConfiguration().screenWidthDp;
        return w > 0 ? w : Math.round(c.getResources().getDisplayMetrics().widthPixels
            / c.getResources().getDisplayMetrics().density);
    }
    static GradientDrawable round(Context c, int color, int r) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, r));
        return d;
    }
    /** Fondo con foco VISIBLE para control remoto: relleno + borde blanco. */
    static StateListDrawable focusBg(Context c, int color, int r) {
        int focusFill = (color == PANEL || color == Color.TRANSPARENT) ? PANEL2 : color;
        GradientDrawable focused = round(c, focusFill, r);
        focused.setStroke(dp(c, 2), FOCUS_BORDER);
        GradientDrawable pressed = round(c, PANEL2, r);
        pressed.setStroke(dp(c, 2), ACCENT);
        StateListDrawable st = new StateListDrawable();
        st.addState(new int[]{android.R.attr.state_focused}, focused);
        st.addState(new int[]{android.R.attr.state_pressed}, pressed);
        st.addState(new int[]{}, round(c, color, r));
        return st;
    }
    static GradientDrawable panelStrokeFocus(Context c, boolean has) {
        GradientDrawable d = round(c, PANEL, RADIUS_CARD);
        d.setStroke(dp(c, has ? 2 : 1), has ? FOCUS_BORDER : PANEL_BORDER);
        return d;
    }
    static GradientDrawable grad(Context c) {
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT, new int[]{GRAD_START, ACCENT});
        d.setCornerRadius(dp(c, RADIUS_CARD));
        return d;
    }
    static TextView tv(Context c, String s, int size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    static Button btn(Context c, String s, boolean primary) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(TXT);
        if (primary) {
            GradientDrawable f = grad(c);
            f.setStroke(dp(c, 3), FOCUS_BORDER);
            StateListDrawable st = new StateListDrawable();
            st.addState(new int[]{android.R.attr.state_focused}, f);
            st.addState(new int[]{}, grad(c));
            b.setBackground(st);
        } else {
            b.setBackground(focusBg(c, PANEL2, RADIUS_CARD));
        }
        b.setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));
        b.setFocusable(true);
        return b;
    }
    static EditText input(Context c, String hint, boolean password) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(MUT);
        e.setTextColor(TXT);
        e.setBackground(round(c, PANEL, RADIUS_CARD));
        e.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        e.setTextSize(16);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | (password
            ? InputType.TYPE_TEXT_VARIATION_PASSWORD
            : InputType.TYPE_TEXT_VARIATION_URI));
        e.setAutofillHints(password ? "password" : "username");
        e.setOnFocusChangeListener((v, has) -> e.setBackground(panelStrokeFocus(c, has)));
        return e;
    }
    static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }
    static String norm(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "");
    }
}
