package com.hatkid.mkxpz.fs;

import android.annotation.TargetApi;
import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * {@link FsEntry} for a document inside a Storage Access Framework tree
 * (ACTION_OPEN_DOCUMENT_TREE, Android 5.0+). Implemented directly on
 * DocumentsContract so the app does not need AndroidX.
 */
@TargetApi(21)
public class SafEntry extends FsEntry
{
    private static final String[] PROJECTION = {
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS,
    };

    private final Context ctx;
    public final Uri treeUri;
    public final String documentId;
    private final SafEntry parent;

    private String name;
    private String mime;
    private long size;
    private long modified;
    private int flags;
    private boolean loaded;

    /** Root of a tree returned by ACTION_OPEN_DOCUMENT_TREE. */
    public static SafEntry fromTree(Context ctx, Uri treeUri)
    {
        String docId = DocumentsContract.getTreeDocumentId(treeUri);
        if (Build.VERSION.SDK_INT >= 24 && DocumentsContract.isDocumentUri(ctx, treeUri))
            docId = DocumentsContract.getDocumentId(treeUri);
        SafEntry e = new SafEntry(ctx, treeUri, docId, null);
        e.load();
        return e;
    }

    private SafEntry(Context ctx, Uri treeUri, String documentId, SafEntry parent)
    {
        this.ctx = ctx.getApplicationContext();
        this.treeUri = treeUri;
        this.documentId = documentId;
        this.parent = parent;
    }

    public Uri uri()
    {
        return DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId);
    }

    private ContentResolver cr()
    {
        return ctx.getContentResolver();
    }

    private void load()
    {
        if (loaded)
            return;
        loaded = true;
        try (Cursor c = cr().query(uri(), PROJECTION, null, null, null)) {
            if (c != null && c.moveToFirst())
                fill(c);
        } catch (Exception ignored) {}
    }

    private void fill(Cursor c)
    {
        name = c.getString(1);
        mime = c.getString(2);
        size = c.isNull(3) ? 0 : c.getLong(3);
        modified = c.isNull(4) ? 0 : c.getLong(4);
        flags = c.isNull(5) ? 0 : c.getInt(5);
        loaded = true;
    }

    @Override public String getName() { load(); return name == null ? documentId : name; }
    @Override public boolean isDirectory() { load(); return Document.MIME_TYPE_DIR.equals(mime); }
    @Override public long length() { load(); return size; }
    @Override public long lastModified() { load(); return modified; }
    @Override public boolean exists() { load(); return name != null; }
    @Override public String mimeType() { load(); return mime == null ? super.mimeType() : mime; }

    public boolean supports(int flag)
    {
        load();
        return (flags & flag) != 0;
    }

    @Override
    public String key()
    {
        // Document ids of most providers are hierarchical ("primary:Games/OneShot")
        return "saf:" + treeUri.getAuthority() + "/" + documentId;
    }

    @Override
    public List<FsEntry> list() throws IOException
    {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId);
        List<FsEntry> out = new ArrayList<>();
        try (Cursor c = cr().query(children, PROJECTION, null, null, null)) {
            if (c == null)
                throw new IOException("Cannot list " + getName());
            while (c.moveToNext()) {
                SafEntry e = new SafEntry(ctx, treeUri, c.getString(0), this);
                e.fill(c);
                out.add(e);
            }
        } catch (SecurityException e) {
            throw new IOException("Permission lost for " + getName(), e);
        }
        return out;
    }

    @Override
    public FsEntry child(String childName) throws IOException
    {
        for (FsEntry e : list())
            if (e.getName().equals(childName))
                return e;
        return null;
    }

    @Override
    public FsEntry parent()
    {
        return parent;
    }

    @Override
    public InputStream openInput() throws IOException
    {
        InputStream in = cr().openInputStream(uri());
        if (in == null)
            throw new FileNotFoundException(getName());
        return in;
    }

    @Override
    public OutputStream openOutput() throws IOException
    {
        OutputStream out;
        try {
            out = cr().openOutputStream(uri(), "wt");
        } catch (Exception e) {
            out = cr().openOutputStream(uri(), "w");
        }
        if (out == null)
            throw new FileNotFoundException(getName());
        return out;
    }

    private SafEntry create(String mimeType, String displayName) throws IOException
    {
        Uri created;
        try {
            created = DocumentsContract.createDocument(cr(), uri(), mimeType, displayName);
        } catch (Exception e) {
            throw new IOException("Cannot create " + displayName, e);
        }
        if (created == null)
            throw new IOException("Cannot create " + displayName);
        SafEntry e = new SafEntry(ctx, treeUri, DocumentsContract.getDocumentId(created), this);
        e.load();
        return e;
    }

    @Override
    public FsEntry createFile(String fileName, String mimeType) throws IOException
    {
        // Using octet-stream prevents providers from appending an extension
        return create("application/octet-stream", fileName);
    }

    @Override
    public FsEntry mkdir(String dirName) throws IOException
    {
        FsEntry existing = child(dirName);
        if (existing != null && existing.isDirectory())
            return existing;
        return create(Document.MIME_TYPE_DIR, dirName);
    }

    @Override
    public boolean delete()
    {
        try {
            return DocumentsContract.deleteDocument(cr(), uri());
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public FsEntry rename(String newName) throws IOException
    {
        try {
            Uri renamed = DocumentsContract.renameDocument(cr(), uri(), newName);
            if (renamed == null)
                throw new IOException("Cannot rename " + getName());
            SafEntry e = new SafEntry(ctx, treeUri, DocumentsContract.getDocumentId(renamed), parent);
            e.load();
            return e;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Cannot rename " + getName(), e);
        }
    }

    @Override
    public FsEntry moveTo(FsEntry targetDir, String newName)
    {
        if (Build.VERSION.SDK_INT < 24 || !(targetDir instanceof SafEntry) || parent == null)
            return null;
        SafEntry target = (SafEntry) targetDir;
        if (!sameStore(target) || !newName.equals(getName()) || !supports(Document.FLAG_SUPPORTS_MOVE))
            return null;
        try {
            Uri moved = DocumentsContract.moveDocument(cr(), uri(), parent.uri(), target.uri());
            if (moved == null)
                return null;
            SafEntry e = new SafEntry(ctx, treeUri, DocumentsContract.getDocumentId(moved), target);
            e.load();
            return e;
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public boolean sameStore(FsEntry other)
    {
        return other instanceof SafEntry
            && ((SafEntry) other).treeUri.getAuthority() != null
            && ((SafEntry) other).treeUri.getAuthority().equals(treeUri.getAuthority());
    }
}
