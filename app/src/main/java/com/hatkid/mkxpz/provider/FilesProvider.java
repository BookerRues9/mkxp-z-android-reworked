package com.hatkid.mkxpz.provider;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Point;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.provider.DocumentsProvider;

import com.hatkid.mkxpz.AppPaths;
import com.hatkid.mkxpz.R;
import com.hatkid.mkxpz.fs.LocalEntry;
import com.hatkid.mkxpz.fs.Mime;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.Locale;

/**
 * Exposes getFilesDir() (games, OneShot "home" with Documents/Desktop,
 * saves...) to the system file picker and file managers, so files can be
 * added, copied, moved, renamed and deleted from any app (Android 4.4+).
 *
 * Document ids are "root" or "root/relative/path".
 */
public class FilesProvider extends DocumentsProvider
{
    private static final String ROOT_ID = "mkxpz";
    private static final String ROOT_DOC = "root";

    private static final String[] DEFAULT_ROOT_PROJECTION = {
        Root.COLUMN_ROOT_ID, Root.COLUMN_FLAGS, Root.COLUMN_ICON, Root.COLUMN_TITLE,
        Root.COLUMN_SUMMARY, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_AVAILABLE_BYTES, Root.COLUMN_MIME_TYPES,
    };

    private static final String[] DEFAULT_DOCUMENT_PROJECTION = {
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE, Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS, Document.COLUMN_SIZE,
    };

    public static String authority(Context ctx)
    {
        return ctx.getPackageName() + ".documents";
    }

    /** content:// Uri of a file inside getFilesDir() (readable by other apps with a grant). */
    public static Uri uriFor(Context ctx, File file)
    {
        return DocumentsContract.buildDocumentUri(authority(ctx), docIdFor(ctx, file));
    }

    /** Tells pickers / file managers showing our storage to refresh. */
    public static void notifyChanged(Context ctx)
    {
        try {
            ctx.getContentResolver().notifyChange(DocumentsContract.buildRootsUri(authority(ctx)), null);
            ctx.getContentResolver().notifyChange(
                DocumentsContract.buildChildDocumentsUri(authority(ctx), ROOT_DOC), null);
        } catch (Exception ignored) {}
    }

    private File baseDir()
    {
        return AppPaths.root(getContext());
    }

    private static String docIdFor(Context ctx, File file)
    {
        String base = AppPaths.root(ctx).getAbsolutePath();
        String path = file.getAbsolutePath();
        if (path.equals(base))
            return ROOT_DOC;
        return ROOT_DOC + "/" + path.substring(base.length() + 1);
    }

    private String docIdFor(File file)
    {
        return docIdFor(getContext(), file);
    }

    private File fileFor(String docId) throws FileNotFoundException
    {
        File f;
        if (ROOT_DOC.equals(docId))
            f = baseDir();
        else if (docId != null && docId.startsWith(ROOT_DOC + "/"))
            f = new File(baseDir(), docId.substring(ROOT_DOC.length() + 1));
        else
            throw new FileNotFoundException("Unknown document " + docId);
        // Never leave getFilesDir()
        if (!AppPaths.isInside(f, baseDir()))
            throw new FileNotFoundException("Outside of root: " + docId);
        return f;
    }

    @Override
    public boolean onCreate()
    {
        return true;
    }

    // --------------------------------------------------------------- roots

    @Override
    public Cursor queryRoots(String[] projection)
    {
        MatrixCursor c = new MatrixCursor(projection != null ? projection : DEFAULT_ROOT_PROJECTION);
        MatrixCursor.RowBuilder row = c.newRow();
        int flags = Root.FLAG_SUPPORTS_CREATE | Root.FLAG_LOCAL_ONLY | Root.FLAG_SUPPORTS_SEARCH;
        if (Build.VERSION.SDK_INT >= 21)
            flags |= Root.FLAG_SUPPORTS_IS_CHILD;
        row.add(Root.COLUMN_ROOT_ID, ROOT_ID);
        row.add(Root.COLUMN_FLAGS, flags);
        row.add(Root.COLUMN_ICON, R.mipmap.ic_launcher);
        row.add(Root.COLUMN_TITLE, getContext().getString(R.string.app_name));
        row.add(Root.COLUMN_SUMMARY, getContext().getString(R.string.provider_summary));
        row.add(Root.COLUMN_DOCUMENT_ID, ROOT_DOC);
        row.add(Root.COLUMN_AVAILABLE_BYTES, baseDir().getFreeSpace());
        row.add(Root.COLUMN_MIME_TYPES, "*/*");
        c.setNotificationUri(getContext().getContentResolver(), DocumentsContract.buildRootsUri(authority(getContext())));
        return c;
    }

    // ----------------------------------------------------------- documents

    @Override
    public Cursor queryDocument(String documentId, String[] projection) throws FileNotFoundException
    {
        MatrixCursor c = new MatrixCursor(projection != null ? projection : DEFAULT_DOCUMENT_PROJECTION);
        addRow(c, documentId, fileFor(documentId));
        return c;
    }

    @Override
    public Cursor queryChildDocuments(String parentDocumentId, String[] projection, String sortOrder)
        throws FileNotFoundException
    {
        MatrixCursor c = new MatrixCursor(projection != null ? projection : DEFAULT_DOCUMENT_PROJECTION);
        File parent = fileFor(parentDocumentId);
        File[] children = parent.listFiles();
        if (children != null)
            for (File f : children)
                addRow(c, docIdFor(f), f);
        c.setNotificationUri(getContext().getContentResolver(),
            DocumentsContract.buildChildDocumentsUri(authority(getContext()), parentDocumentId));
        return c;
    }

    @Override
    public Cursor querySearchDocuments(String rootId, String query, String[] projection) throws FileNotFoundException
    {
        MatrixCursor c = new MatrixCursor(projection != null ? projection : DEFAULT_DOCUMENT_PROJECTION);
        String q = query.toLowerCase(Locale.ROOT);
        ArrayDeque<File> queue = new ArrayDeque<>();
        queue.add(baseDir());
        int found = 0;
        while (!queue.isEmpty() && found < 200) {
            File dir = queue.poll();
            File[] children = dir.listFiles();
            if (children == null)
                continue;
            for (File f : children) {
                if (f.getName().toLowerCase(Locale.ROOT).contains(q)) {
                    addRow(c, docIdFor(f), f);
                    found++;
                }
                if (f.isDirectory())
                    queue.add(f);
            }
        }
        return c;
    }

    private void addRow(MatrixCursor c, String docId, File f)
    {
        int flags;
        boolean isRoot = ROOT_DOC.equals(docId);
        if (f.isDirectory()) {
            flags = Document.FLAG_DIR_SUPPORTS_CREATE;
        } else {
            flags = Document.FLAG_SUPPORTS_WRITE;
            if (Mime.isImage(f.getName()))
                flags |= Document.FLAG_SUPPORTS_THUMBNAIL;
        }
        if (!isRoot) {
            flags |= Document.FLAG_SUPPORTS_DELETE;
            if (Build.VERSION.SDK_INT >= 21)
                flags |= Document.FLAG_SUPPORTS_RENAME;
            if (Build.VERSION.SDK_INT >= 24)
                flags |= Document.FLAG_SUPPORTS_COPY | Document.FLAG_SUPPORTS_MOVE | Document.FLAG_SUPPORTS_REMOVE;
        }

        MatrixCursor.RowBuilder row = c.newRow();
        row.add(Document.COLUMN_DOCUMENT_ID, docId);
        row.add(Document.COLUMN_DISPLAY_NAME, isRoot ? getContext().getString(R.string.app_name) : f.getName());
        row.add(Document.COLUMN_SIZE, f.isDirectory() ? null : f.length());
        row.add(Document.COLUMN_MIME_TYPE, f.isDirectory() ? Document.MIME_TYPE_DIR : Mime.fromName(f.getName()));
        row.add(Document.COLUMN_LAST_MODIFIED, f.lastModified());
        row.add(Document.COLUMN_FLAGS, flags);
    }

    @Override
    public String getDocumentType(String documentId) throws FileNotFoundException
    {
        File f = fileFor(documentId);
        return f.isDirectory() ? Document.MIME_TYPE_DIR : Mime.fromName(f.getName());
    }

    @Override
    public ParcelFileDescriptor openDocument(String documentId, String mode, CancellationSignal signal)
        throws FileNotFoundException
    {
        File f = fileFor(documentId);
        int m = ParcelFileDescriptor.parseMode(mode);
        ParcelFileDescriptor pfd = ParcelFileDescriptor.open(f, m);
        if ((m & ParcelFileDescriptor.MODE_WRITE_ONLY) != 0 || (m & ParcelFileDescriptor.MODE_READ_WRITE) != 0)
            notifyParent(f);
        return pfd;
    }

    @Override
    public AssetFileDescriptor openDocumentThumbnail(String documentId, Point sizeHint, CancellationSignal signal)
        throws FileNotFoundException
    {
        File f = fileFor(documentId);
        ParcelFileDescriptor pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
        return new AssetFileDescriptor(pfd, 0, AssetFileDescriptor.UNKNOWN_LENGTH);
    }

    @Override
    public String createDocument(String parentDocumentId, String mimeType, String displayName)
        throws FileNotFoundException
    {
        File parent = fileFor(parentDocumentId);
        String name = AppPaths.sanitizeName(displayName);
        boolean dir = Document.MIME_TYPE_DIR.equals(mimeType);
        File f = AppPaths.uniqueChild(parent, name);
        try {
            if (dir ? !f.mkdirs() : !f.createNewFile())
                throw new FileNotFoundException("Cannot create " + name);
        } catch (IOException e) {
            throw new FileNotFoundException("Cannot create " + name + ": " + e.getMessage());
        }
        notifyParent(f);
        return docIdFor(f);
    }

    @Override
    public void deleteDocument(String documentId) throws FileNotFoundException
    {
        if (ROOT_DOC.equals(documentId))
            throw new FileNotFoundException("Cannot delete the root");
        File f = fileFor(documentId);
        if (!LocalEntry.deleteRecursive(f))
            throw new FileNotFoundException("Cannot delete " + f.getName());
        notifyParent(f);
    }

    @Override
    public void removeDocument(String documentId, String parentDocumentId) throws FileNotFoundException
    {
        deleteDocument(documentId);
    }

    @Override
    public String renameDocument(String documentId, String displayName) throws FileNotFoundException
    {
        if (ROOT_DOC.equals(documentId))
            throw new FileNotFoundException("Cannot rename the root");
        File f = fileFor(documentId);
        File target = new File(f.getParentFile(), AppPaths.sanitizeName(displayName));
        if (target.exists() || !f.renameTo(target))
            throw new FileNotFoundException("Cannot rename " + f.getName());
        notifyParent(target);
        return docIdFor(target);
    }

    @Override
    public String moveDocument(String sourceDocumentId, String sourceParentDocumentId, String targetParentDocumentId)
        throws FileNotFoundException
    {
        File src = fileFor(sourceDocumentId);
        File dstDir = fileFor(targetParentDocumentId);
        if (AppPaths.isInside(dstDir, src))
            throw new FileNotFoundException("Cannot move a folder into itself");
        File dst = AppPaths.uniqueChild(dstDir, src.getName());
        if (!src.renameTo(dst))
            throw new FileNotFoundException("Cannot move " + src.getName());
        notifyParent(src);
        notifyParent(dst);
        return docIdFor(dst);
    }

    @Override
    public String copyDocument(String sourceDocumentId, String targetParentDocumentId) throws FileNotFoundException
    {
        File src = fileFor(sourceDocumentId);
        File dstDir = fileFor(targetParentDocumentId);
        if (AppPaths.isInside(dstDir, src))
            throw new FileNotFoundException("Cannot copy a folder into itself");
        File dst = AppPaths.uniqueChild(dstDir, src.getName());
        try {
            copyRecursive(src, dst);
        } catch (IOException e) {
            LocalEntry.deleteRecursive(dst);
            throw new FileNotFoundException(e.getMessage());
        }
        notifyParent(dst);
        return docIdFor(dst);
    }

    private static void copyRecursive(File src, File dst) throws IOException
    {
        if (src.isDirectory()) {
            if (!dst.mkdirs() && !dst.isDirectory())
                throw new IOException("Cannot create " + dst.getName());
            File[] children = src.listFiles();
            if (children != null)
                for (File c : children)
                    copyRecursive(c, new File(dst, c.getName()));
            return;
        }
        try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[256 * 1024];
            int r;
            while ((r = in.read(buf)) > 0)
                out.write(buf, 0, r);
        }
    }

    @Override
    public boolean isChildDocument(String parentDocumentId, String documentId)
    {
        try {
            return AppPaths.isInside(fileFor(documentId), fileFor(parentDocumentId));
        } catch (FileNotFoundException e) {
            return false;
        }
    }

    private void notifyParent(File f)
    {
        File parent = f.getParentFile();
        if (parent == null || !AppPaths.isInside(parent, baseDir()))
            return;
        getContext().getContentResolver().notifyChange(
            DocumentsContract.buildChildDocumentsUri(authority(getContext()), docIdFor(parent)), null);
    }
}
