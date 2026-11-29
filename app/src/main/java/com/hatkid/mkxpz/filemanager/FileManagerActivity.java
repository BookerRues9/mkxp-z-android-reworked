package com.hatkid.mkxpz.filemanager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.UriPermission;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.hatkid.mkxpz.AppPaths;
import com.hatkid.mkxpz.MainActivity;
import com.hatkid.mkxpz.Prefs;
import com.hatkid.mkxpz.R;
import com.hatkid.mkxpz.Storage;
import com.hatkid.mkxpz.fs.FileOps;
import com.hatkid.mkxpz.fs.FsEntry;
import com.hatkid.mkxpz.fs.LocalEntry;
import com.hatkid.mkxpz.fs.Mime;
import com.hatkid.mkxpz.fs.SafEntry;
import com.hatkid.mkxpz.fs.ZipUtil;
import com.hatkid.mkxpz.oneshot.OneshotBridge;
import com.hatkid.mkxpz.provider.FilesProvider;
import com.hatkid.mkxpz.ui.BackHandler;
import com.hatkid.mkxpz.ui.SideDrawer;
import com.hatkid.mkxpz.ui.Ui;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Full file manager for the app storage (getFilesDir()), shared storage and
 * any folder linked through the Storage Access Framework.
 *
 * Copy / cut / paste / delete / rename / new folder / import (SAF) /
 * export (SAF) / ZIP / extract / share / open with / text editor / image viewer.
 * Copy and move work between every location (internal <-> external <-> SAF).
 */
public class FileManagerActivity extends Activity
{
    public static final String EXTRA_START_PATH = "start_path";
    public static final String EXTRA_FROM_GAME = "from_game";

    private static final int REQ_IMPORT_FILES = 701;
    private static final int REQ_IMPORT_FOLDER = 702;
    private static final int REQ_EXPORT = 703;
    private static final int REQ_LINK_TREE = 704;

    private static final int SORT_NAME = 0, SORT_DATE = 1, SORT_SIZE = 2;

    // Clipboard is static so it survives switching locations / activities
    private static final List<FsEntry> sClipboard = new ArrayList<>();
    private static boolean sClipboardCut;

    private SideDrawer mDrawer;
    private LinearLayout mToolbar, mSelectionBar;
    private TextView mTitle, mPath, mSelectionCount, mEmpty;
    private ImageButton mPasteButton;
    private ListView mList;
    private final List<FsEntry> mItems = new ArrayList<>();
    private final Set<FsEntry> mSelected = new HashSet<>();
    private final Adapter mAdapter = new Adapter();
    private FsEntry mCurrent;
    private FsEntry mRootOfLocation;
    private boolean mFromGame;
    private BackHandler mBack;
    private Ui.Progress mProgress;
    private List<FsEntry> mPendingExport;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        mFromGame = getIntent().getBooleanExtra(EXTRA_FROM_GAME, false);
        buildUi();

        String start = getIntent().getStringExtra(EXTRA_START_PATH);
        File startFile = start != null ? new File(start) : AppPaths.root(this);
        File root = AppPaths.isInside(startFile, AppPaths.root(this)) ? AppPaths.root(this) : AppPaths.externalRoot();
        if (!AppPaths.isInside(startFile, root)) {
            startFile = AppPaths.root(this);
            root = startFile;
        }
        mRootOfLocation = new LocalEntry(root, root);
        navigate(new LocalEntry(startFile, root));

        mBack = new BackHandler(this, () -> {
            if (mDrawer.isOpen()) {
                mDrawer.close();
                return true;
            }
            if (!mSelected.isEmpty()) {
                clearSelection();
                return true;
            }
            FsEntry parent = mCurrent == null ? null : mCurrent.parent();
            if (parent != null) {
                navigate(parent);
                return true;
            }
            return false;
        });
    }

    @Override
    protected void onDestroy()
    {
        mBack.unregister();
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed()
    {
        if (!mBack.handle())
            super.onBackPressed();
    }

    @Override
    protected void onResume()
    {
        super.onResume();
        buildDrawer();
        if (mCurrent != null)
            reload();
    }

    // ------------------------------------------------------------------ UI

    private void buildUi()
    {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.COLOR_BG);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        // Normal toolbar
        mToolbar = Ui.toolbar(this);
        ImageButton menu = Ui.iconButton(this, R.drawable.ic_menu, getString(R.string.locations));
        menu.setOnClickListener(v -> mDrawer.toggle());
        mToolbar.addView(menu);
        mTitle = Ui.toolbarTitle(this, getString(R.string.file_manager));
        mToolbar.addView(mTitle);
        mPasteButton = Ui.iconButton(this, R.drawable.ic_check, getString(R.string.paste));
        mPasteButton.setOnClickListener(v -> paste());
        mToolbar.addView(mPasteButton);
        ImageButton add = Ui.iconButton(this, R.drawable.ic_add, getString(R.string.new_folder));
        add.setOnClickListener(this::showAddMenu);
        mToolbar.addView(add);
        ImageButton more = Ui.iconButton(this, R.drawable.ic_more, getString(R.string.more));
        more.setOnClickListener(this::showMainMenu);
        mToolbar.addView(more);
        content.addView(mToolbar);

        // Selection toolbar
        mSelectionBar = Ui.toolbar(this);
        mSelectionBar.setBackgroundColor(0xFF3A3000);
        ImageButton close = Ui.iconButton(this, R.drawable.ic_close, getString(R.string.close));
        close.setOnClickListener(v -> clearSelection());
        mSelectionBar.addView(close);
        mSelectionCount = Ui.toolbarTitle(this, "");
        mSelectionBar.addView(mSelectionCount);
        addTextAction(mSelectionBar, R.string.copy, () -> toClipboard(false));
        addTextAction(mSelectionBar, R.string.cut, () -> toClipboard(true));
        addTextAction(mSelectionBar, R.string.delete, this::deleteSelected);
        ImageButton selMore = Ui.iconButton(this, R.drawable.ic_more, getString(R.string.more));
        selMore.setOnClickListener(this::showSelectionMenu);
        mSelectionBar.addView(selMore);
        mSelectionBar.setVisibility(View.GONE);
        content.addView(mSelectionBar);

        // Path bar
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        mPath = Ui.text(this, "", 12, Ui.COLOR_TEXT_DIM);
        mPath.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 6));
        mPath.setSingleLine(true);
        hs.addView(mPath);
        hs.setBackgroundColor(Ui.COLOR_SURFACE);
        content.addView(hs);

        FrameLayout listBox = new FrameLayout(this);
        mList = new ListView(this);
        mList.setDivider(null);
        mList.setAdapter(mAdapter);
        mList.setOnItemClickListener((p, v, pos, id) -> {
            FsEntry e = mItems.get(pos);
            if (!mSelected.isEmpty())
                toggleSelected(e);
            else
                open(e);
        });
        mList.setOnItemLongClickListener((p, v, pos, id) -> {
            toggleSelected(mItems.get(pos));
            return true;
        });
        listBox.addView(mList);
        mEmpty = Ui.text(this, getString(R.string.empty_folder), 15, Ui.COLOR_TEXT_DIM);
        mEmpty.setGravity(Gravity.CENTER);
        listBox.addView(mEmpty, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        content.addView(listBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(content);
        Ui.applySystemBarInsets(content);
        mDrawer = new SideDrawer(this);
        root.addView(mDrawer);
        setContentView(root);
        updateBars();
    }

    private void addTextAction(LinearLayout bar, int label, Runnable r)
    {
        TextView t = Ui.text(this, getString(label).toUpperCase(), 13, Ui.COLOR_ACCENT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14));
        t.setBackgroundResource(R.drawable.ripple_rect);
        t.setOnClickListener(v -> r.run());
        bar.addView(t);
    }

    private void buildDrawer()
    {
        mDrawer.clearItems();
        mDrawer.addHeader(getString(R.string.file_manager), getString(R.string.fm_subtitle));
        mDrawer.addSection(getString(R.string.app_storage));
        addLocalLocation(R.drawable.ic_storage, getString(R.string.loc_app_root), AppPaths.root(this), AppPaths.root(this));
        addLocalLocation(R.drawable.ic_play, getString(R.string.games), AppPaths.games(this), AppPaths.root(this));
        addLocalLocation(R.drawable.ic_folder, getString(R.string.loc_documents), AppPaths.documents(this), AppPaths.root(this));
        addLocalLocation(R.drawable.ic_desktop, getString(R.string.loc_desktop), AppPaths.desktop(this), AppPaths.root(this));

        mDrawer.addSection(getString(R.string.external_storage));
        if (Storage.hasAccess(this)) {
            addLocalLocation(R.drawable.ic_storage, getString(R.string.loc_external), AppPaths.externalRoot(), AppPaths.externalRoot());
            addLocalLocation(R.drawable.ic_folder, AppPaths.traditional().getAbsolutePath(),
                AppPaths.ensure(AppPaths.traditional()), AppPaths.externalRoot());
        } else {
            mDrawer.addItem(R.drawable.ic_storage, getString(R.string.grant_access), () -> Storage.request(this));
        }

        if (Build.VERSION.SDK_INT >= 21) {
            mDrawer.addSection(getString(R.string.saf_folders));
            for (UriPermission perm : getContentResolver().getPersistedUriPermissions()) {
                final Uri uri = perm.getUri();
                // DocumentsContract.isTreeUri() is API 24+; tree Uris look like content://auth/tree/<id>
                if (uri.getPathSegments().size() < 2 || !"tree".equals(uri.getPathSegments().get(0)))
                    continue;
                String label = Uri.decode(uri.getLastPathSegment() == null ? uri.toString() : uri.getLastPathSegment());
                View row = mDrawer.addItem(R.drawable.ic_folder, label, () -> openTree(uri));
                row.setOnLongClickListener(v -> {
                    Ui.confirm(this, getString(R.string.unlink), label, () -> {
                        try {
                            getContentResolver().releasePersistableUriPermission(uri,
                                perm.isWritePermission() ? Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION : Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        } catch (Exception ignored) {}
                        mDrawer.close();
                        buildDrawer();
                    });
                    return true;
                });
            }
            mDrawer.addItem(R.drawable.ic_add, getString(R.string.link_saf_folder), () -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                startActivityForResult(i, REQ_LINK_TREE);
            });
        }
        if (mFromGame) {
            mDrawer.addSection(getString(R.string.tools));
            mDrawer.addItem(R.drawable.ic_play, getString(R.string.back_to_game), this::finish);
        }
    }

    private void addLocalLocation(int icon, String label, File dir, File root)
    {
        mDrawer.addItem(icon, label, () -> {
            mRootOfLocation = new LocalEntry(root, root);
            navigate(new LocalEntry(dir, root));
        });
    }

    private void openTree(Uri uri)
    {
        try {
            SafEntry e = SafEntry.fromTree(this, uri);
            mRootOfLocation = e;
            navigate(e);
        } catch (Exception ex) {
            Ui.error(this, String.valueOf(ex.getMessage()));
        }
    }

    // ---------------------------------------------------------- navigation

    private void navigate(FsEntry dir)
    {
        mCurrent = dir;
        mSelected.clear();
        reload();
    }

    private void reload()
    {
        final FsEntry dir = mCurrent;
        mTitle.setText(dir.parent() == null ? locationName(dir) : dir.getName());
        mPath.setText(displayPath(dir));
        new Thread(() -> {
            List<FsEntry> list;
            String error = null;
            try {
                list = dir.list();
            } catch (Exception e) {
                list = new ArrayList<>();
                error = e.getMessage();
            }
            boolean hidden = Prefs.showHidden(this);
            List<FsEntry> filtered = new ArrayList<>();
            for (FsEntry e : list)
                if (hidden || !e.getName().startsWith("."))
                    filtered.add(e);
            sort(filtered);
            final String fError = error;
            final List<FsEntry> fList = filtered;
            runOnUiThread(() -> {
                if (dir != mCurrent)
                    return;
                mItems.clear();
                mItems.addAll(fList);
                mSelected.retainAll(fList);
                mAdapter.notifyDataSetChanged();
                mEmpty.setText(fError != null ? getString(R.string.cannot_read, fError) : getString(R.string.empty_folder));
                mEmpty.setVisibility(mItems.isEmpty() ? View.VISIBLE : View.GONE);
                updateBars();
            });
        }, "mkxpz-list").start();
    }

    private String locationName(FsEntry e)
    {
        if (e instanceof LocalEntry) {
            File f = ((LocalEntry) e).file;
            if (f.equals(AppPaths.root(this)))
                return getString(R.string.loc_app_root);
            if (f.equals(AppPaths.externalRoot()))
                return getString(R.string.loc_external);
        }
        return e.getName();
    }

    private String displayPath(FsEntry e)
    {
        if (e instanceof LocalEntry) {
            File f = ((LocalEntry) e).file;
            String root = AppPaths.root(this).getAbsolutePath();
            String p = f.getAbsolutePath();
            if (p.startsWith(root))
                return getString(R.string.loc_app_root) + p.substring(root.length());
            return p;
        }
        StringBuilder sb = new StringBuilder();
        for (FsEntry c = e; c != null; c = c.parent())
            sb.insert(0, "/" + c.getName());
        return "SAF:" + sb;
    }

    private void sort(List<FsEntry> list)
    {
        final int mode = Prefs.fmSort(this);
        Collections.sort(list, new Comparator<FsEntry>() {
            @Override
            public int compare(FsEntry a, FsEntry b)
            {
                if (a.isDirectory() != b.isDirectory())
                    return a.isDirectory() ? -1 : 1;
                switch (mode) {
                    case SORT_DATE:
                        return Long.compare(b.lastModified(), a.lastModified());
                    case SORT_SIZE:
                        int c = Long.compare(b.length(), a.length());
                        if (c != 0)
                            return c;
                        break;
                }
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
    }

    // ----------------------------------------------------------- selection

    private void toggleSelected(FsEntry e)
    {
        if (!mSelected.remove(e))
            mSelected.add(e);
        mAdapter.notifyDataSetChanged();
        updateBars();
    }

    private void clearSelection()
    {
        mSelected.clear();
        mAdapter.notifyDataSetChanged();
        updateBars();
    }

    private void updateBars()
    {
        boolean sel = !mSelected.isEmpty();
        mSelectionBar.setVisibility(sel ? View.VISIBLE : View.GONE);
        mToolbar.setVisibility(sel ? View.GONE : View.VISIBLE);
        mSelectionCount.setText(getString(R.string.n_selected, mSelected.size()));
        mPasteButton.setVisibility(sClipboard.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private List<FsEntry> selection()
    {
        List<FsEntry> out = new ArrayList<>();
        for (FsEntry e : mItems)
            if (mSelected.contains(e))
                out.add(e);
        return out;
    }

    private class Adapter extends BaseAdapter
    {
        @Override public int getCount() { return mItems.size(); }
        @Override public Object getItem(int i) { return mItems.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent)
        {
            Holder h;
            if (convert == null) {
                h = new Holder();
                LinearLayout row = new LinearLayout(FileManagerActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(Ui.dp(FileManagerActivity.this, 56));
                row.setPadding(Ui.dp(FileManagerActivity.this, 16), 0, Ui.dp(FileManagerActivity.this, 16), 0);
                h.icon = new ImageView(FileManagerActivity.this);
                int s = Ui.dp(FileManagerActivity.this, 28);
                row.addView(h.icon, new LinearLayout.LayoutParams(s, s));
                LinearLayout texts = new LinearLayout(FileManagerActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(Ui.dp(FileManagerActivity.this, 16), Ui.dp(FileManagerActivity.this, 6), 0,
                    Ui.dp(FileManagerActivity.this, 6));
                h.name = Ui.text(FileManagerActivity.this, "", 15, Ui.COLOR_TEXT);
                h.name.setSingleLine(true);
                h.name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                texts.addView(h.name);
                h.info = Ui.text(FileManagerActivity.this, "", 12, Ui.COLOR_TEXT_DIM);
                texts.addView(h.info);
                row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.setTag(h);
                convert = row;
            } else {
                h = (Holder) convert.getTag();
            }
            FsEntry e = mItems.get(pos);
            h.name.setText(e.getName());
            String date = e.lastModified() > 0
                ? DateFormat.getDateFormat(FileManagerActivity.this).format(e.lastModified()) + " "
                + DateFormat.getTimeFormat(FileManagerActivity.this).format(e.lastModified()) : "";
            h.info.setText(e.isDirectory() ? date : Ui.formatSize(e.length()) + "   " + date);
            h.icon.setImageResource(iconFor(e));
            convert.setBackgroundColor(mSelected.contains(e) ? Ui.COLOR_SELECTED : 0);
            return convert;
        }
    }

    private static class Holder
    {
        ImageView icon;
        TextView name, info;
    }

    private static int iconFor(FsEntry e)
    {
        if (e.isDirectory())
            return R.drawable.ic_folder;
        String n = e.getName();
        if (Mime.isImage(n))
            return R.drawable.ic_image;
        String ext = Mime.extension(n);
        if (ext.equals("ogg") || ext.equals("wav") || ext.equals("mp3") || ext.equals("mid") || ext.equals("midi"))
            return R.drawable.ic_audio;
        if (ext.equals("zip") || ext.equals("7z") || ext.equals("rgssad") || ext.equals("rgss2a") || ext.equals("rgss3a"))
            return R.drawable.ic_archive;
        if (n.equals("_______.exe"))
            return R.drawable.ic_book;
        return R.drawable.ic_file;
    }

    // --------------------------------------------------------------- menus

    private void showAddMenu(View anchor)
    {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        m.add(0, 1, 0, R.string.new_folder);
        m.add(0, 2, 0, R.string.new_file);
        m.add(0, 3, 0, R.string.import_files);
        if (Build.VERSION.SDK_INT >= 21)
            m.add(0, 4, 0, R.string.import_folder);
        pm.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    Ui.askText(this, getString(R.string.new_folder), "", null, name -> runOp(R.string.working, () -> {
                        mCurrent.mkdir(name);
                        return null;
                    }));
                    break;
                case 2:
                    Ui.askText(this, getString(R.string.new_file), "", "nuevo.txt", name -> runOp(R.string.working, () -> {
                        if (mCurrent.child(name) != null)
                            throw new Exception(getString(R.string.already_exists, name));
                        mCurrent.createFile(name, Mime.fromName(name));
                        return null;
                    }));
                    break;
                case 3: {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    startActivityForResult(i, REQ_IMPORT_FILES);
                    break;
                }
                case 4: {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(i, REQ_IMPORT_FOLDER);
                    break;
                }
            }
            return true;
        });
        pm.show();
    }

    private void showMainMenu(View anchor)
    {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        m.add(0, 1, 0, R.string.select_all);
        m.add(0, 2, 0, R.string.sort_by);
        m.add(0, 3, 0, Prefs.showHidden(this) ? R.string.hide_hidden : R.string.show_hidden);
        m.add(0, 4, 0, R.string.refresh);
        if (!sClipboard.isEmpty())
            m.add(0, 5, 0, R.string.clear_clipboard);
        m.add(0, 6, 0, R.string.go_to_root);
        pm.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    mSelected.addAll(mItems);
                    mAdapter.notifyDataSetChanged();
                    updateBars();
                    break;
                case 2:
                    Ui.dialog(this).setTitle(R.string.sort_by)
                        .setSingleChoiceItems(new String[] {getString(R.string.sort_name),
                            getString(R.string.sort_date), getString(R.string.sort_size)}, Prefs.fmSort(this), (d, w) -> {
                            Prefs.setFmSort(this, w);
                            d.dismiss();
                            reload();
                        }).show();
                    break;
                case 3:
                    Prefs.setShowHidden(this, !Prefs.showHidden(this));
                    reload();
                    break;
                case 4:
                    reload();
                    break;
                case 5:
                    sClipboard.clear();
                    updateBars();
                    break;
                case 6:
                    navigate(mRootOfLocation);
                    break;
            }
            return true;
        });
        pm.show();
    }

    private void showSelectionMenu(View anchor)
    {
        final List<FsEntry> sel = selection();
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        if (sel.size() == 1)
            m.add(0, 1, 0, R.string.rename);
        m.add(0, 2, 0, R.string.select_all);
        m.add(0, 3, 0, R.string.share);
        if (Build.VERSION.SDK_INT >= 21)
            m.add(0, 4, 0, R.string.export_saf);
        m.add(0, 5, 0, R.string.compress_zip);
        if (sel.size() == 1 && Mime.extension(sel.get(0).getName()).equals("zip"))
            m.add(0, 6, 0, R.string.extract_here);
        m.add(0, 7, 0, R.string.properties);
        pm.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: rename(sel.get(0)); break;
                case 2:
                    mSelected.addAll(mItems);
                    mAdapter.notifyDataSetChanged();
                    updateBars();
                    break;
                case 3: share(sel); break;
                case 4: {
                    mPendingExport = sel;
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(i, REQ_EXPORT);
                    break;
                }
                case 5: compress(sel); break;
                case 6: extract(sel.get(0)); break;
                case 7: properties(sel); break;
            }
            return true;
        });
        pm.show();
    }

    // ---------------------------------------------------------- operations

    private interface Op
    {
        Object run() throws Exception;
    }

    /** Runs a short operation in the background, then reloads the folder. */
    private void runOp(int title, Op op)
    {
        final Ui.Progress p = new Ui.Progress(this, getString(title), null);
        p.show();
        new Thread(() -> {
            String err = null;
            try {
                op.run();
            } catch (Exception e) {
                err = e.getMessage();
            }
            final String fErr = err;
            runOnUiThread(() -> {
                p.dismiss();
                if (fErr != null)
                    Ui.error(this, fErr);
                FilesProvider.notifyChanged(this);
                reload();
            });
        }).start();
    }

    private interface LongOp
    {
        void run(FileOps ops) throws Exception;
    }

    /** Runs a long cancellable operation with byte progress. */
    private void runLong(String title, LongOp op, Runnable onDone)
    {
        final FileOps[] holder = new FileOps[1];
        mProgress = new Ui.Progress(this, title, () -> {
            if (holder[0] != null)
                holder[0].cancel();
        });
        holder[0] = new FileOps((cur, done, total, fd, ft) -> runOnUiThread(() ->
            mProgress.update(cur, done, total, fd, ft)));
        mProgress.show();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        new Thread(() -> {
            String err = null;
            try {
                op.run(holder[0]);
            } catch (FileOps.CancelledException e) {
                err = getString(R.string.cancelled);
            } catch (Exception e) {
                err = String.valueOf(e.getMessage());
            }
            final String fErr = err;
            runOnUiThread(() -> {
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                mProgress.dismiss();
                if (fErr != null)
                    Ui.error(this, fErr);
                if (onDone != null)
                    onDone.run();
                FilesProvider.notifyChanged(this);
                reload();
            });
        }, "mkxpz-fileop").start();
    }

    private void toClipboard(boolean cut)
    {
        sClipboard.clear();
        sClipboard.addAll(selection());
        sClipboardCut = cut;
        Toast.makeText(this, getString(cut ? R.string.n_cut : R.string.n_copied, sClipboard.size()),
            Toast.LENGTH_SHORT).show();
        clearSelection();
    }

    private void paste()
    {
        if (sClipboard.isEmpty())
            return;
        final List<FsEntry> items = new ArrayList<>(sClipboard);
        final boolean cut = sClipboardCut;
        final FsEntry target = mCurrent;

        // Ask once what to do with name conflicts
        new Thread(() -> {
            int conflicts = 0;
            for (FsEntry e : items) {
                try {
                    FsEntry parent = e.parent();
                    if (target.child(e.getName()) != null && !(cut && parent != null && parent.equals(target)))
                        conflicts++;
                } catch (Exception ignored) {}
            }
            final int fConflicts = conflicts;
            runOnUiThread(() -> {
                if (fConflicts == 0) {
                    doPaste(items, cut, target, FileOps.Conflict.KEEP_BOTH);
                    return;
                }
                Ui.dialog(this).setTitle(getString(R.string.conflicts_title, fConflicts))
                    .setItems(new String[] {getString(R.string.conflict_replace), getString(R.string.conflict_skip),
                        getString(R.string.conflict_keep_both)}, (d, w) -> doPaste(items, cut, target,
                        w == 0 ? FileOps.Conflict.REPLACE : w == 1 ? FileOps.Conflict.SKIP : FileOps.Conflict.KEEP_BOTH))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            });
        }).start();
    }

    private void doPaste(List<FsEntry> items, boolean cut, FsEntry target, FileOps.Conflict conflict)
    {
        runLong(getString(cut ? R.string.moving : R.string.copying_files), ops -> {
            ops.measure(items);
            for (FsEntry e : items) {
                if (cut)
                    ops.move(e, target, conflict);
                else
                    ops.copy(e, target, e.getName(), conflict);
            }
        }, () -> {
            if (cut)
                sClipboard.clear();
            updateBars();
        });
    }

    private void deleteSelected()
    {
        final List<FsEntry> sel = selection();
        Ui.confirm(this, getString(R.string.delete), getString(R.string.delete_n_confirm, sel.size()), () ->
            runLong(getString(R.string.deleting), ops -> {
                for (FsEntry e : sel)
                    ops.delete(e);
            }, this::clearSelection));
    }

    private void rename(FsEntry e)
    {
        Ui.askText(this, getString(R.string.rename), e.getName(), null, name -> runOp(R.string.working, () -> {
            if (name.contains("/"))
                throw new Exception(getString(R.string.invalid_name));
            e.rename(name);
            return null;
        }));
        clearSelection();
    }

    private void compress(List<FsEntry> sel)
    {
        String def = (sel.size() == 1 ? sel.get(0).getName() : mCurrent.getName()) + ".zip";
        Ui.askText(this, getString(R.string.compress_zip), def, null, name -> {
            final FsEntry dir = mCurrent;
            runLong(getString(R.string.compressing), ops -> {
                String n = dir.child(name) == null ? name : FileOps.uniqueName(dir, name, false);
                FsEntry zip = dir.createFile(n, "application/zip");
                try (OutputStream out = zip.openOutput()) {
                    ZipUtil.compress(sel, out, new ZipUtil.Listener() {
                        @Override public void onEntry(String entry, long bytes) {
                            runOnUiThread(() -> mProgress.update(entry, bytes, 0, 0, 0));
                        }
                        @Override public boolean isCancelled() { return ops.isCancelled(); }
                    });
                } catch (Exception ex) {
                    zip.delete();
                    throw ex;
                }
            }, this::clearSelection);
        });
    }

    private void extract(FsEntry zip)
    {
        if (!(mCurrent instanceof LocalEntry)) {
            Ui.error(this, getString(R.string.extract_local_only));
            return;
        }
        String base = zip.getName().replaceAll("(?i)\\.zip$", "");
        final File dest = AppPaths.uniqueChild(((LocalEntry) mCurrent).file, base);
        runLong(getString(R.string.extracting, zip.getName()), ops -> {
            if (!dest.mkdirs())
                throw new Exception(getString(R.string.cannot_create, dest.getName()));
            ZipUtil.extract(zip::openInput, dest, new ZipUtil.Listener() {
                @Override public void onEntry(String entry, long bytes) {
                    runOnUiThread(() -> mProgress.update(entry, bytes, 0, 0, 0));
                }
                @Override public boolean isCancelled() { return ops.isCancelled(); }
            });
        }, this::clearSelection);
    }

    private void properties(List<FsEntry> sel)
    {
        new Thread(() -> {
            long[] acc = {0, 0, 0}; // bytes, files, folders
            for (FsEntry e : sel)
                measure(e, acc);
            String path = sel.size() == 1 ? displayPath(sel.get(0)) : displayPath(mCurrent);
            String msg = getString(R.string.properties_text, path, Ui.formatSize(acc[0]), acc[0], acc[1], acc[2]);
            runOnUiThread(() -> Ui.dialog(this).setTitle(sel.size() == 1 ? sel.get(0).getName()
                : getString(R.string.n_selected, sel.size())).setMessage(msg)
                .setPositiveButton(android.R.string.ok, null).show());
        }).start();
    }

    private static void measure(FsEntry e, long[] acc)
    {
        if (e.isDirectory()) {
            acc[2]++;
            try {
                for (FsEntry c : e.list())
                    measure(c, acc);
            } catch (Exception ignored) {}
        } else {
            acc[0] += Math.max(0, e.length());
            acc[1]++;
        }
    }

    /** content:// Uri other apps can read, or null. */
    private Uri shareUri(FsEntry e)
    {
        if (e instanceof SafEntry)
            return ((SafEntry) e).uri();
        if (e instanceof LocalEntry) {
            File f = ((LocalEntry) e).file;
            if (AppPaths.isInside(f, AppPaths.root(this)))
                return FilesProvider.uriFor(this, f);
            if (Build.VERSION.SDK_INT < 24)
                return Uri.fromFile(f);
        }
        return null;
    }

    private void share(List<FsEntry> sel)
    {
        ArrayList<Uri> uris = new ArrayList<>();
        for (FsEntry e : sel) {
            if (e.isDirectory())
                continue;
            Uri u = shareUri(e);
            if (u != null)
                uris.add(u);
        }
        if (uris.isEmpty()) {
            Toast.makeText(this, R.string.cannot_share, Toast.LENGTH_LONG).show();
            return;
        }
        Intent i;
        if (uris.size() == 1) {
            i = new Intent(Intent.ACTION_SEND);
            i.putExtra(Intent.EXTRA_STREAM, uris.get(0));
            i.setType(sel.get(0).mimeType());
        } else {
            i = new Intent(Intent.ACTION_SEND_MULTIPLE);
            i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            i.setType("*/*");
        }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(i, getString(R.string.share)));
        } catch (Exception ex) {
            Toast.makeText(this, R.string.no_app, Toast.LENGTH_LONG).show();
        }
        clearSelection();
    }

    // ---------------------------------------------------------------- open

    private void open(FsEntry e)
    {
        if (e.isDirectory()) {
            navigate(e);
            return;
        }
        String name = e.getName();
        if (name.equals("_______.exe")) {
            openJournal();
            return;
        }
        if (Mime.isImage(name)) {
            viewImage(e);
            return;
        }
        if (Mime.isText(name) && e.length() < 2 * 1024 * 1024) {
            viewText(e);
            return;
        }
        if (Mime.extension(name).equals("zip")) {
            Ui.dialog(this).setTitle(name)
                .setItems(new String[] {getString(R.string.extract_here), getString(R.string.open_with)}, (d, w) -> {
                    if (w == 0)
                        extract(e);
                    else
                        openWith(e);
                }).show();
            return;
        }
        openWith(e);
    }

    private void openWith(FsEntry e)
    {
        Uri u = shareUri(e);
        if (u == null) {
            Toast.makeText(this, R.string.cannot_share, Toast.LENGTH_LONG).show();
            return;
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(u, e.mimeType());
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(i, getString(R.string.open_with)));
        } catch (Exception ex) {
            Toast.makeText(this, R.string.no_app, Toast.LENGTH_LONG).show();
        }
    }

    /** OneShot's "_______.exe": show the journal. */
    private void openJournal()
    {
        if (mFromGame) {
            Intent i = new Intent(this, MainActivity.class);
            i.setAction(MainActivity.ACTION_OPEN_JOURNAL);
            i.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            startActivity(i);
            finish();
            return;
        }
        String[] state = OneshotBridge.readJournalState(this);
        Bitmap bmp = state == null ? null
            : OneshotBridge.loadJournalPage(new File(state[0]), state[1], state[2].isEmpty() ? "default" : state[2]);
        if (bmp == null) {
            Toast.makeText(this, R.string.journal_open_game, Toast.LENGTH_LONG).show();
            return;
        }
        showBitmap("_______", bmp);
    }

    private void viewImage(FsEntry e)
    {
        new Thread(() -> {
            Bitmap bmp = null;
            try (InputStream in = e.openInput()) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inScaled = false;
                bmp = BitmapFactory.decodeStream(in, null, o);
            } catch (Exception ignored) {}
            final Bitmap fBmp = bmp;
            runOnUiThread(() -> {
                if (fBmp == null)
                    openWith(e);
                else
                    showBitmap(e.getName(), fBmp);
            });
        }).start();
    }

    private void showBitmap(String title, Bitmap bmp)
    {
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(bmp);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setAdjustViewBounds(true);
        iv.setBackgroundColor(0xFF000000);
        Ui.dialog(this).setTitle(title + "  (" + bmp.getWidth() + "×" + bmp.getHeight() + ")").setView(iv)
            .setPositiveButton(android.R.string.ok, null).show();
    }

    private void viewText(FsEntry e)
    {
        new Thread(() -> {
            String text;
            try (InputStream in = e.openInput()) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int r;
                while ((r = in.read(buf)) > 0)
                    bos.write(buf, 0, r);
                text = bos.toString("UTF-8");
            } catch (Exception ex) {
                text = null;
            }
            final String fText = text;
            runOnUiThread(() -> {
                if (fText == null) {
                    Ui.error(this, getString(R.string.cannot_read, e.getName()));
                    return;
                }
                final EditText et = new EditText(this);
                et.setText(fText);
                et.setTypeface(Typeface.MONOSPACE);
                et.setTextSize(13);
                et.setGravity(Gravity.TOP | Gravity.START);
                et.setHorizontallyScrolling(false);
                ScrollView sv = new ScrollView(this);
                sv.addView(et);
                AlertDialog d = Ui.dialog(this).setTitle(e.getName()).setView(sv)
                    .setPositiveButton(R.string.save, (di, w) -> runOp(R.string.working, () -> {
                        try (OutputStream out = e.openOutput()) {
                            out.write(et.getText().toString().getBytes("UTF-8"));
                        }
                        return null;
                    }))
                    .setNegativeButton(R.string.close, null)
                    .create();
                d.show();
            });
        }).start();
    }

    // ------------------------------------------------------ activity results

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == Storage.REQUEST_ALL_FILES) {
            buildDrawer();
            return;
        }
        if (resultCode != RESULT_OK || data == null)
            return;

        if (requestCode == REQ_IMPORT_FILES) {
            final List<Uri> uris = new ArrayList<>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++)
                    uris.add(data.getClipData().getItemAt(i).getUri());
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            importUris(uris);
            return;
        }

        Uri uri = data.getData();
        if (uri == null || Build.VERSION.SDK_INT < 21)
            return;

        switch (requestCode) {
            case REQ_IMPORT_FOLDER: {
                final FsEntry target = mCurrent;
                runLong(getString(R.string.importing, ""), ops -> {
                    SafEntry src = SafEntry.fromTree(this, uri);
                    ops.measure(Collections.singletonList(src));
                    ops.copy(src, target, src.getName(), FileOps.Conflict.KEEP_BOTH);
                }, null);
                break;
            }
            case REQ_EXPORT: {
                final List<FsEntry> items = mPendingExport;
                mPendingExport = null;
                if (items == null)
                    return;
                try {
                    getContentResolver().takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                } catch (Exception ignored) {}
                runLong(getString(R.string.exporting, ""), ops -> {
                    SafEntry dst = SafEntry.fromTree(this, uri);
                    ops.measure(items);
                    for (FsEntry e : items)
                        ops.copy(e, dst, e.getName(), FileOps.Conflict.KEEP_BOTH);
                }, this::clearSelection);
                break;
            }
            case REQ_LINK_TREE:
                try {
                    getContentResolver().takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                } catch (Exception ex) {
                    try {
                        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (Exception ignored) {}
                }
                buildDrawer();
                openTree(uri);
                break;
        }
    }

    private void importUris(List<Uri> uris)
    {
        final FsEntry target = mCurrent;
        runLong(getString(R.string.importing, ""), ops -> {
            byte[] buf = new byte[256 * 1024];
            for (Uri u : uris) {
                if (ops.isCancelled())
                    throw new FileOps.CancelledException();
                String name = queryName(u);
                if (target.child(name) != null)
                    name = FileOps.uniqueName(target, name, false);
                FsEntry dst = target.createFile(name, Mime.fromName(name));
                final String fName = name;
                try (InputStream in = getContentResolver().openInputStream(u); OutputStream out = dst.openOutput()) {
                    if (in == null)
                        throw new Exception(getString(R.string.cannot_read, name));
                    long done = 0;
                    int r;
                    while ((r = in.read(buf)) > 0) {
                        if (ops.isCancelled())
                            throw new FileOps.CancelledException();
                        out.write(buf, 0, r);
                        done += r;
                    }
                    final long fDone = done;
                    runOnUiThread(() -> mProgress.update(fName, fDone, 0, 0, 0));
                } catch (Exception ex) {
                    dst.delete();
                    throw ex;
                }
            }
        }, null);
    }

    private String queryName(Uri uri)
    {
        try (android.database.Cursor c = getContentResolver().query(uri,
            new String[] {android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null)
                return c.getString(0);
        } catch (Exception ignored) {}
        String last = uri.getLastPathSegment();
        if (last == null)
            return "file";
        int slash = last.lastIndexOf('/');
        return slash >= 0 ? last.substring(slash + 1) : last;
    }
}
