package com.hatkid.mkxpz.ui;

import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Minimal "hamburger" navigation drawer that slides in from the left.
 * Framework-only replacement for AndroidX DrawerLayout.
 */
public class SideDrawer extends FrameLayout
{
    private final View scrim;
    private final LinearLayout panel;
    private final LinearLayout items;
    private boolean open;

    public SideDrawer(Context ctx)
    {
        super(ctx);
        setClickable(false);

        scrim = new View(ctx);
        scrim.setBackgroundColor(0x99000000);
        scrim.setVisibility(GONE);
        scrim.setOnClickListener(v -> close());
        addView(scrim, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Ui.COLOR_SURFACE);
        panel.setClickable(true);
        if (Build.VERSION.SDK_INT >= 21)
            panel.setElevation(Ui.dp(ctx, 16));

        ScrollView scroll = new ScrollView(ctx);
        items = new LinearLayout(ctx);
        items.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(items);
        panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        int width = Math.min(Ui.dp(ctx, 300),
            (int) (ctx.getResources().getDisplayMetrics().widthPixels * 0.82f));
        LayoutParams lp = new LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START);
        addView(panel, lp);
        panel.setVisibility(INVISIBLE);
        Ui.applySystemBarInsets(panel);
    }

    public void addHeader(String title, String subtitle)
    {
        Context ctx = getContext();
        LinearLayout h = new LinearLayout(ctx);
        h.setOrientation(LinearLayout.VERTICAL);
        h.setBackgroundColor(Ui.COLOR_BAR);
        int p = Ui.dp(ctx, 20);
        h.setPadding(p, Ui.dp(ctx, 28), p, p);
        TextView t = Ui.text(ctx, title, 22, Color.WHITE);
        h.addView(t);
        if (subtitle != null) {
            TextView s = Ui.text(ctx, subtitle, 13, Ui.COLOR_TEXT_DIM);
            s.setPadding(0, Ui.dp(ctx, 4), 0, 0);
            h.addView(s);
        }
        items.addView(h);
    }

    public void addSection(String title)
    {
        Context ctx = getContext();
        items.addView(Ui.divider(ctx));
        TextView t = Ui.text(ctx, title, 13, Ui.COLOR_ACCENT);
        t.setPadding(Ui.dp(ctx, 20), Ui.dp(ctx, 12), Ui.dp(ctx, 20), Ui.dp(ctx, 4));
        items.addView(t);
    }

    public View addItem(int icon, String label, Runnable action)
    {
        Context ctx = getContext();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(ctx, 48));
        row.setPadding(Ui.dp(ctx, 20), 0, Ui.dp(ctx, 16), 0);
        row.setBackgroundResource(com.hatkid.mkxpz.R.drawable.ripple_rect);

        ImageView iv = new ImageView(ctx);
        if (icon != 0)
            iv.setImageResource(icon);
        row.addView(iv, new LinearLayout.LayoutParams(Ui.dp(ctx, 24), Ui.dp(ctx, 24)));

        TextView tv = Ui.text(ctx, label, 15, Ui.COLOR_TEXT);
        tv.setPadding(Ui.dp(ctx, 24), 0, 0, 0);
        row.addView(tv);

        row.setOnClickListener(v -> {
            close();
            action.run();
        });
        items.addView(row);
        return row;
    }

    public void clearItems()
    {
        items.removeAllViews();
    }

    public boolean isOpen()
    {
        return open;
    }

    public void toggle()
    {
        if (open) close(); else open();
    }

    public void open()
    {
        if (open)
            return;
        open = true;
        bringToFront();
        scrim.setVisibility(VISIBLE);
        scrim.setAlpha(0f);
        scrim.animate().alpha(1f).setDuration(200).start();
        panel.setVisibility(VISIBLE);
        panel.setTranslationX(-panel.getLayoutParams().width);
        panel.animate().translationX(0).setDuration(220).start();
    }

    public void close()
    {
        if (!open)
            return;
        open = false;
        scrim.animate().alpha(0f).setDuration(180).withEndAction(() -> scrim.setVisibility(GONE)).start();
        panel.animate().translationX(-panel.getLayoutParams().width).setDuration(200)
            .withEndAction(() -> panel.setVisibility(INVISIBLE)).start();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev)
    {
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev)
    {
        // Let touches go through to the content below when closed
        return open && super.onTouchEvent(ev);
    }
}
