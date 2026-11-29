package com.hatkid.mkxpz.oneshot;

import android.animation.ObjectAnimator;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.hatkid.mkxpz.AppPaths;
import com.hatkid.mkxpz.MainActivity;
import com.hatkid.mkxpz.Prefs;
import com.hatkid.mkxpz.R;
import com.hatkid.mkxpz.ui.Ui;

import java.io.File;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Android side of the OneShot compatibility layer
 * (app/src/main/assets/oneshot/oneshot_android.rb).
 *
 * PC feature          -> Android adaptation
 *  user name          -> player name from settings / device name
 *  message boxes      -> native AlertDialogs
 *  journal program    -> floating journal panel inside the game
 *  desktop wallpaper  -> real device wallpaper (opt-in) or a "Desktop" view
 *  window shake       -> view shake + vibration
 *  Documents folder   -> getFilesDir()/home/Documents (file manager / DocumentsProvider)
 */
public class OneshotBridge
{
    /** Oneshot.allow_exit (read by MainActivity's quit item). */
    public static volatile boolean allowExit = true;

    private static final Handler UI = new Handler(Looper.getMainLooper());

    private final MainActivity activity;
    private final File gameDir;
    private final RelativeLayout layout;

    // Journal ("_______.exe")
    private volatile String journalPage = "";
    private volatile String journalLang = "";
    private volatile boolean journalRunning = false;
    private FrameLayout journalPanel;
    private ImageView journalImage;
    private ImageButton journalButton;

    // Desktop
    private FrameLayout desktopView;

    private static String yes = "Yes", no = "No";

    public OneshotBridge(MainActivity activity, File gameDir, RelativeLayout layout)
    {
        this.activity = activity;
        this.gameDir = gameDir;
        this.layout = layout;
        AppPaths.documents(activity);
        AppPaths.myGames(activity);
        AppPaths.desktop(activity);
        buildJournalButton();
        updateJournalButton();
    }

    public void onDestroy()
    {
        saveJournalState();
    }

    /** Journal state for the standalone viewer of the file manager (other process). */
    private void saveJournalState()
    {
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(
                new File(AppPaths.runtime(activity), "journal_state"))) {
            out.write((gameDir.getAbsolutePath() + "\n" + journalLang + "\n" + journalPage).getBytes("UTF-8"));
        } catch (Exception ignored) {}
    }

    /** Reads the state saved by {@link #saveJournalState()}: {gameDir, lang, page}. */
    public static String[] readJournalState(android.content.Context c)
    {
        File f = new File(AppPaths.runtime(c), "journal_state");
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] raw = new byte[(int) f.length()];
            int off = 0, r;
            while (off < raw.length && (r = in.read(raw, off, raw.length - off)) > 0)
                off += r;
            String[] p = new String(raw, "UTF-8").split("\n", -1);
            if (p.length >= 3)
                return p;
        } catch (Exception ignored) {}
        return null;
    }

    /** Back gesture: close overlays first. */
    public boolean onBack()
    {
        if (desktopView != null && desktopView.getVisibility() == View.VISIBLE) {
            desktopView.setVisibility(View.GONE);
            return true;
        }
        if (journalPanel != null && journalPanel.getVisibility() == View.VISIBLE) {
            journalPanel.setVisibility(View.GONE);
            return true;
        }
        return false;
    }

    // -------------------------------------------------------------- bridge

    public static String handle(MainActivity a, String cmd, String arg)
    {
        OneshotBridge b = a == null ? null : a.oneshot();
        switch (cmd) {
            case "user_name":
                return a == null ? "Android" : Prefs.playerName(a);
            case "lang":
                return Locale.getDefault().getLanguage() + "_" + Locale.getDefault().getCountry();
            case "steam_lang":
                return steamLang();
            case "save_path":
                return a == null ? "" : AppPaths.saves(a, "OneShot").getAbsolutePath();
            case "docs_path":
                return a == null ? "" : AppPaths.documents(a).getAbsolutePath();
            case "game_path":
                return a == null ? "" : AppPaths.myGames(a).getAbsolutePath();
            case "desktop_path":
                return a == null ? "" : AppPaths.desktop(a).getAbsolutePath();
            case "set_yes_no": {
                String[] p = arg.split("\n", 2);
                yes = p[0];
                no = p.length > 1 ? p[1] : no;
                return "";
            }
            case "msgbox":
                return a == null ? "1" : msgbox(a, arg);
            case "text_input":
                return a == null ? "" : textInput(a, arg);
            case "allow_exit":
                allowExit = "1".equals(arg);
                return "";
            case "vibrate":
                try {
                    MainActivity.vibrate(Integer.parseInt(arg.trim()));
                } catch (Exception ignored) {}
                return "";
            case "toast":
                if (a != null)
                    UI.post(() -> Toast.makeText(a, arg, Toast.LENGTH_LONG).show());
                return "";
            case "achievement":
                if (a != null)
                    UI.post(() -> Toast.makeText(a, a.getString(R.string.achievement_unlocked, arg),
                        Toast.LENGTH_LONG).show());
                return "";
            case "fps":
                if (a != null)
                    a.reportFps(arg);
                return "";
            case "obscure_hint":
                if (a != null)
                    UI.post(() -> Toast.makeText(a, R.string.obscure_hint, Toast.LENGTH_LONG).show());
                return "";
            case "gamepad":
                if (a != null)
                    UI.post(() -> {
                        if (a.touch() != null)
                            a.touch().setVisibility("1".equals(arg) && a.gamepadWanted() ? android.view.View.VISIBLE : android.view.View.GONE);
                    });
                return "";
        }
        if (b == null)
            return "";
        switch (cmd) {
            case "shake":
                UI.post(b::shake);
                return "";
            case "wallpaper_set": {
                String[] p = arg.split("\n", 2);
                int color = 0;
                try {
                    color = p.length > 1 ? Integer.parseInt(p[1].trim()) : 0;
                } catch (Exception ignored) {}
                final int c = color;
                UI.post(() -> Wallpapers.set(a, p[0], c));
                return "";
            }
            case "wallpaper_reset":
                UI.post(() -> Wallpapers.reset(a));
                return "";
            case "journal_set":
                b.journalPage = arg;
                UI.post(b::onJournalChanged);
                return "";
            case "journal_lang":
                b.journalLang = arg;
                UI.post(b::onJournalChanged);
                return "";
            case "journal_active":
                return b.journalRunning ? "1" : "0";
        }
        return "";
    }

    private static String steamLang()
    {
        Locale l = Locale.getDefault();
        String lang = l.getLanguage();
        String country = l.getCountry();
        if ("zh".equals(lang)) {
            String script = android.os.Build.VERSION.SDK_INT >= 21 ? l.getScript() : "";
            if ("Hant".equals(script) || "TW".equals(country) || "HK".equals(country) || "MO".equals(country))
                return "zh_CHT";
            return "zh_CN";
        }
        if ("pt".equals(lang))
            return "pt_BR";
        if ("in".equals(lang))
            return "id";
        return lang;
    }

    /** Blocking message box. arg = "type\ntext"; returns "1" for Yes/OK. */
    private static String msgbox(MainActivity a, String arg)
    {
        String[] p = arg.split("\n", 2);
        final int type = parseInt(p[0], 0);
        final String text = p.length > 1 ? p[1].trim() : "";
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<String> res = new AtomicReference<>("0");

        UI.post(() -> {
            AlertDialog.Builder b = Ui.dialog(a).setMessage(text).setCancelable(false);
            // Msg::INFO = 0, YESNO = 1, WARN = 2, ERR = 3
            if (type == 1) {
                b.setPositiveButton(yes, (d, w) -> res.set("1"));
                b.setNegativeButton(no, (d, w) -> res.set("0"));
            } else {
                res.set("1");
                b.setPositiveButton(android.R.string.ok, null);
                if (type == 3)
                    b.setIcon(android.R.drawable.ic_dialog_alert);
                else if (type == 2)
                    b.setIcon(android.R.drawable.ic_dialog_alert);
                else
                    b.setIcon(android.R.drawable.ic_dialog_info);
            }
            AlertDialog d = b.create();
            d.setOnDismissListener(di -> latch.countDown());
            try {
                d.show();
            } catch (Exception e) {
                latch.countDown();
            }
        });
        try {
            latch.await();
        } catch (InterruptedException ignored) {}
        return res.get();
    }

    /** Blocking text input. arg = "prompt\ndefault". */
    private static String textInput(MainActivity a, String arg)
    {
        String[] p = arg.split("\n", 2);
        final String prompt = p[0];
        final String def = p.length > 1 ? p[1] : "";
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<String> res = new AtomicReference<>(def);

        UI.post(() -> {
            final EditText et = new EditText(a);
            et.setSingleLine(true);
            et.setInputType(InputType.TYPE_CLASS_TEXT);
            et.setText(def);
            FrameLayout box = new FrameLayout(a);
            int pad = Ui.dp(a, 20);
            box.setPadding(pad, Ui.dp(a, 8), pad, 0);
            box.addView(et);
            AlertDialog d = Ui.dialog(a).setTitle(prompt).setView(box).setCancelable(false)
                .setPositiveButton(android.R.string.ok, (di, w) -> res.set(et.getText().toString()))
                .create();
            d.setOnDismissListener(di -> latch.countDown());
            try {
                d.show();
            } catch (Exception e) {
                latch.countDown();
            }
        });
        try {
            latch.await();
        } catch (InterruptedException ignored) {}
        return res.get();
    }

    private static int parseInt(String s, int def)
    {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    // --------------------------------------------------------------- shake

    private void shake()
    {
        float d = Ui.dp(activity, 14);
        ObjectAnimator anim = ObjectAnimator.ofFloat(layout, "translationX",
            0, d, -d, d * 0.8f, -d * 0.8f, d * 0.5f, -d * 0.5f, d * 0.2f, 0);
        anim.setDuration(600);
        anim.start();
        MainActivity.vibrate(350);
    }

    // ------------------------------------------------------------- journal

    private File journalFileInstalled()
    {
        return new File(AppPaths.myGames(activity), "Oneshot/_______.exe");
    }

    private void buildJournalButton()
    {
        journalButton = new ImageButton(activity);
        journalButton.setImageResource(R.drawable.ic_book);
        journalButton.setBackground(Ui.rounded(0x66000000, Ui.dp(activity, 20)));
        journalButton.setAlpha(0.7f);
        int p = Ui.dp(activity, 8);
        journalButton.setPadding(p, p, p, p);
        journalButton.setContentDescription("_______");
        journalButton.setOnClickListener(v -> toggleJournal());
        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(Ui.dp(activity, 40), Ui.dp(activity, 40));
        // Right next to the ☰ button (CENTER_HORIZONTAL ignores margins, which
        // put this button exactly on top of the menu button).
        int menuId = activity.menuButtonId();
        if (menuId != View.NO_ID) {
            lp.addRule(RelativeLayout.RIGHT_OF, menuId);
            lp.addRule(RelativeLayout.ALIGN_TOP, menuId);
            lp.setMargins(Ui.dp(activity, 12), 0, 0, 0);
        } else {
            lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            lp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
            lp.setMargins(0, Ui.dp(activity, 6), Ui.dp(activity, 96), 0);
        }
        layout.addView(journalButton, lp);
    }

    private void updateJournalButton()
    {
        boolean installed = journalFileInstalled().exists() || journalRunning;
        journalButton.setVisibility(installed ? View.VISIBLE : View.GONE);
    }

    public void toggleJournal()
    {
        if (journalPanel != null && journalPanel.getVisibility() == View.VISIBLE)
            journalPanel.setVisibility(View.GONE);
        else
            openJournal();
    }

    /** Equivalent of launching _______.exe on PC. */
    public void openJournal()
    {
        if (!journalFileInstalled().exists() && !journalRunning) {
            Toast.makeText(activity, R.string.journal_not_found, Toast.LENGTH_LONG).show();
            return;
        }
        journalRunning = true;
        if (journalPanel == null)
            buildJournalPanel();
        journalPanel.setVisibility(View.VISIBLE);
        journalPanel.bringToFront();
        onJournalChanged();
    }

    private void closeJournal()
    {
        journalRunning = false;
        if (journalPanel != null)
            journalPanel.setVisibility(View.GONE);
        updateJournalButton();
    }

    private void buildJournalPanel()
    {
        journalPanel = new FrameLayout(activity);
        journalPanel.setBackgroundColor(0xF0000000);
        journalPanel.setClickable(true);

        journalImage = new ImageView(activity);
        journalImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        journalPanel.addView(journalImage, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xAA000000);
        TextView t = Ui.text(activity, "_______", 14, Color.WHITE);
        t.setPadding(Ui.dp(activity, 12), 0, 0, 0);
        bar.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton min = Ui.iconButton(activity, R.drawable.ic_back, activity.getString(R.string.minimize));
        min.setOnClickListener(v -> journalPanel.setVisibility(View.GONE));
        bar.addView(min);
        ImageButton close = Ui.iconButton(activity, R.drawable.ic_close, activity.getString(R.string.close));
        close.setOnClickListener(v -> closeJournal());
        bar.addView(close);
        journalPanel.addView(bar, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // Right half of the screen, like a second window next to the game
        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
            (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.45f),
            ViewGroup.LayoutParams.MATCH_PARENT);
        lp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
        layout.addView(journalPanel, lp);
        journalPanel.setVisibility(View.GONE);
    }

    private void onJournalChanged()
    {
        updateJournalButton();
        saveJournalState();
        if (journalPage == null || journalPage.isEmpty()) {
            // Journal.set '' : the game closes the journal
            if (journalPanel != null && journalPanel.getVisibility() == View.VISIBLE && journalRunning)
                closeJournal();
            return;
        }
        if (journalImage == null)
            return;
        Bitmap bmp = loadJournalPage(gameDir, journalLang, journalPage);
        if (bmp != null)
            journalImage.setImageBitmap(bmp);
    }

    /** The PC journal is a shaped window: pure green (#00FF00) is transparent. */
    private static Bitmap keyOutGreen(Bitmap src)
    {
        int w = src.getWidth(), h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        boolean any = false;
        for (int i = 0; i < px.length; i++) {
            if ((px[i] & 0x00FFFFFF) == 0x0000FF00) {
                px[i] = 0;
                any = true;
            }
        }
        if (!any)
            return src;
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        return out;
    }

    public static Bitmap loadJournalPage(File gameDir, String lang, String page)
    {
        File base = new File(gameDir, "Graphics/Journal");
        String l = lang == null ? "" : lang.toLowerCase(Locale.ROOT);
        String[] dirs = l.isEmpty() ? new String[] {""} : new String[] {l + "/", l.split("_")[0] + "/", ""};
        for (String d : dirs) {
            for (String ext : new String[] {".png", ".bmp"}) {
                File f = new File(base, d + page + ext);
                if (f.isFile()) {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inScaled = false;
                    Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                    if (b != null)
                        return keyOutGreen(b);
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------- desktop

    public void showDesktop()
    {
        if (desktopView == null) {
            desktopView = new FrameLayout(activity);
            desktopView.setClickable(true);
            desktopView.setOnClickListener(v -> desktopView.setVisibility(View.GONE));
            layout.addView(desktopView, new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        desktopView.removeAllViews();
        int w = layout.getWidth() > 0 ? layout.getWidth() : activity.getResources().getDisplayMetrics().widthPixels;
        int h = layout.getHeight() > 0 ? layout.getHeight() : activity.getResources().getDisplayMetrics().heightPixels;
        Bitmap composed = Wallpapers.composeCurrent(activity, w, h);
        ImageView iv = new ImageView(activity);
        iv.setScaleType(ImageView.ScaleType.FIT_XY);
        if (composed != null)
            iv.setImageBitmap(composed);
        else
            iv.setBackgroundColor(0xFF008080);
        desktopView.addView(iv);
        TextView hint = Ui.text(activity, activity.getString(R.string.desktop_hint), 12, Color.WHITE);
        hint.setBackgroundColor(0x88000000);
        hint.setPadding(Ui.dp(activity, 10), Ui.dp(activity, 6), Ui.dp(activity, 10), Ui.dp(activity, 6));
        desktopView.addView(hint, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        desktopView.setVisibility(View.VISIBLE);
        desktopView.bringToFront();
    }
}
