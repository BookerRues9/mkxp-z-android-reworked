package com.hatkid.mkxpz.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.hatkid.mkxpz.R;

import java.text.DecimalFormat;

/** Small UI toolkit (no AndroidX, works from Android 4.4 to 17). */
public final class Ui
{
    public static final int COLOR_BG = 0xFF121212;
    public static final int COLOR_SURFACE = 0xFF1E1E1E;
    public static final int COLOR_BAR = 0xFF1A1A2E;
    public static final int COLOR_ACCENT = 0xFFF5C542;
    public static final int COLOR_TEXT = 0xFFEEEEEE;
    public static final int COLOR_TEXT_DIM = 0xFF9E9E9E;
    public static final int COLOR_DIVIDER = 0x22FFFFFF;
    public static final int COLOR_SELECTED = 0x44F5C542;

    private Ui() {}

    public static int dp(Context ctx, float v)
    {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
            ctx.getResources().getDisplayMetrics());
    }

    /**
     * Pads {@code root} with the system bar insets. Needed because apps that
     * target Android 15+ are always drawn edge-to-edge.
     */
    public static void applySystemBarInsets(View root)
    {
        if (Build.VERSION.SDK_INT >= 20) {
            final int l = root.getPaddingLeft(), t = root.getPaddingTop(),
                r = root.getPaddingRight(), b = root.getPaddingBottom();
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                v.setPadding(l + insetLeft(insets), t + insetTop(insets),
                    r + insetRight(insets), b + insetBottom(insets));
                return insets;
            });
            root.requestApplyInsets();
        } else {
            root.setFitsSystemWindows(true);
        }
    }

    @SuppressWarnings("deprecation")
    private static int insetLeft(WindowInsets i)
    {
        if (Build.VERSION.SDK_INT >= 30)
            return i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()).left;
        return i.getSystemWindowInsetLeft();
    }

    @SuppressWarnings("deprecation")
    private static int insetTop(WindowInsets i)
    {
        if (Build.VERSION.SDK_INT >= 30)
            return i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()).top;
        return i.getSystemWindowInsetTop();
    }

    @SuppressWarnings("deprecation")
    private static int insetRight(WindowInsets i)
    {
        if (Build.VERSION.SDK_INT >= 30)
            return i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()).right;
        return i.getSystemWindowInsetRight();
    }

    @SuppressWarnings("deprecation")
    private static int insetBottom(WindowInsets i)
    {
        if (Build.VERSION.SDK_INT >= 30)
            return i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime()).bottom;
        return i.getSystemWindowInsetBottom();
    }

    public static AlertDialog.Builder dialog(Context ctx)
    {
        if (Build.VERSION.SDK_INT >= 21)
            return new AlertDialog.Builder(ctx, android.R.style.Theme_Material_Dialog_Alert);
        return new AlertDialog.Builder(ctx, AlertDialog.THEME_HOLO_DARK);
    }

    public interface TextCallback
    {
        void onText(String text);
    }

    public static void askText(Activity a, String title, String initial, String hint, TextCallback cb)
    {
        final EditText et = new EditText(a);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if (initial != null) {
            et.setText(initial);
            int dot = initial.lastIndexOf('.');
            et.setSelection(0, dot > 0 ? dot : initial.length());
        }
        if (hint != null)
            et.setHint(hint);
        FrameLayout box = new FrameLayout(a);
        int p = dp(a, 20);
        box.setPadding(p, dp(a, 8), p, 0);
        box.addView(et);

        AlertDialog d = dialog(a)
            .setTitle(title)
            .setView(box)
            .setPositiveButton(android.R.string.ok, (di, w) -> {
                String t = et.getText().toString().trim();
                if (!t.isEmpty())
                    cb.onText(t);
            })
            .setNegativeButton(android.R.string.cancel, null)
            .create();
        d.setOnShowListener(di -> {
            et.requestFocus();
            if (d.getWindow() != null)
                d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        });
        d.show();
    }

    public static void confirm(Activity a, String title, String message, Runnable onYes)
    {
        dialog(a).setTitle(title).setMessage(message)
            .setPositiveButton(android.R.string.ok, (d, w) -> onYes.run())
            .setNegativeButton(android.R.string.cancel, null)
            .show();
    }

    public static void error(Activity a, String message)
    {
        if (a.isFinishing())
            return;
        dialog(a).setTitle(R.string.error).setMessage(message)
            .setPositiveButton(android.R.string.ok, null).show();
    }

    /** A cancellable progress dialog with a horizontal bar. */
    public static class Progress
    {
        public final AlertDialog dialog;
        private final ProgressBar bar;
        private final TextView label;
        private final TextView detail;

        public Progress(Activity a, String title, Runnable onCancel)
        {
            LinearLayout box = new LinearLayout(a);
            box.setOrientation(LinearLayout.VERTICAL);
            int p = dp(a, 20);
            box.setPadding(p, p, p, dp(a, 8));

            label = new TextView(a);
            label.setTextColor(COLOR_TEXT);
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            box.addView(label);

            bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(1000);
            bar.setIndeterminate(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(a, 12);
            box.addView(bar, lp);

            detail = new TextView(a);
            detail.setTextColor(COLOR_TEXT_DIM);
            detail.setTextSize(12);
            box.addView(detail);

            AlertDialog.Builder b = dialog(a).setTitle(title).setView(box).setCancelable(false);
            if (onCancel != null)
                b.setNegativeButton(android.R.string.cancel, (d, w) -> onCancel.run());
            dialog = b.create();
            dialog.setCanceledOnTouchOutside(false);
        }

        public void show()
        {
            dialog.show();
        }

        public void update(String current, long done, long total, int filesDone, int filesTotal)
        {
            label.setText(current == null ? "" : current);
            if (total > 0) {
                bar.setIndeterminate(false);
                bar.setProgress((int) (1000L * Math.min(done, total) / total));
                detail.setText(formatSize(done) + " / " + formatSize(total)
                    + (filesTotal > 0 ? "   ·   " + filesDone + " / " + filesTotal : ""));
            } else {
                bar.setIndeterminate(true);
                detail.setText(done > 0 ? formatSize(done) : "");
            }
        }

        public void dismiss()
        {
            try {
                dialog.dismiss();
            } catch (Exception ignored) {}
        }
    }

    public static String formatSize(long bytes)
    {
        if (bytes < 1024)
            return bytes + " B";
        String[] units = {"KB", "MB", "GB", "TB"};
        double v = bytes;
        int u = -1;
        while (v >= 1024 && u < units.length - 1) {
            v /= 1024;
            u++;
        }
        return new DecimalFormat(v >= 100 ? "0" : "0.#").format(v) + " " + units[u];
    }

    public static TextView text(Context ctx, CharSequence s, float sp, int color)
    {
        TextView tv = new TextView(ctx);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        return tv;
    }

    public static ImageButton iconButton(Context ctx, int drawable, String description)
    {
        ImageButton b = new ImageButton(ctx);
        b.setImageResource(drawable);
        b.setContentDescription(description);
        b.setBackgroundResource(R.drawable.ripple_round);
        int p = dp(ctx, 12);
        b.setPadding(p, p, p, p);
        return b;
    }

    public static Button flatButton(Context ctx, String label)
    {
        Button b = new Button(ctx);
        b.setText(label);
        b.setTextColor(COLOR_ACCENT);
        b.setBackgroundResource(R.drawable.ripple_rect);
        b.setAllCaps(true);
        return b;
    }

    public static View divider(Context ctx)
    {
        View v = new View(ctx);
        v.setBackgroundColor(COLOR_DIVIDER);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return v;
    }

    public static GradientDrawable rounded(int color, float radiusPx)
    {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    /** Top bar: [icon] Title ............ [actions] */
    public static LinearLayout toolbar(Context ctx)
    {
        LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(COLOR_BAR);
        bar.setMinimumHeight(dp(ctx, 56));
        bar.setPadding(dp(ctx, 4), 0, dp(ctx, 4), 0);
        if (Build.VERSION.SDK_INT >= 21)
            bar.setElevation(dp(ctx, 4));
        return bar;
    }

    public static TextView toolbarTitle(Context ctx, String title)
    {
        TextView tv = text(ctx, title, 20, Color.WHITE);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.START);
        tv.setPadding(dp(ctx, 12), 0, dp(ctx, 8), 0);
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return tv;
    }
}
